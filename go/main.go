package main

import (
	"bufio"
	"bytes"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"net/http"
	"os"
	"strconv"
	"strings"
	"syscall"
	"time"

	"golang.org/x/term"
)

// Sample queries for testing
var sampleQueries = []string{
	"What is the current CPU usage in the cluster?",
	"Any alerts firing?",
	"Show me memory usage trends",
	"What's the GPU utilization?",
	"List all running pods",
	"What metrics are available?",
	"Analyze cluster performance",
}

// ModelConfig represents configuration for an AI model
type ModelConfig struct {
	ModelName      string
	RequiresAPIKey bool
	APIKeyProvider string
	DisplayName    string
}

var modelConfigs = map[string]ModelConfig{
	"llama": {
		ModelName:      "meta-llama/Llama-3.2-3B-Instruct",
		RequiresAPIKey: false,
		DisplayName:    "Local Llama Model",
	},
	"anthropic": {
		ModelName:      "anthropic/claude-3-5-haiku-20241022",
		RequiresAPIKey: true,
		APIKeyProvider: "Anthropic",
		DisplayName:    "Anthropic Claude",
	},
	"openai": {
		ModelName:      "openai/gpt-4o-mini",
		RequiresAPIKey: true,
		APIKeyProvider: "OpenAI",
		DisplayName:    "OpenAI GPT",
	},
	"gemini": {
		ModelName:      "google/gemini-2.5-flash",
		RequiresAPIKey: true,
		APIKeyProvider: "Google Gemini",
		DisplayName:    "Google Gemini",
	},
}

// ChatResult represents the parsed chat response
type ChatResult struct {
	Model       string        `json:"model"`
	Response    string        `json:"response"`
	Iterations  int           `json:"iterations"`
	Timestamp   string        `json:"timestamp"`
	ProgressLog []ProgressLog `json:"progress_log,omitempty"`
	Error       string        `json:"error,omitempty"`
}

// ProgressLog represents a progress log entry
type ProgressLog struct {
	Timestamp string `json:"timestamp"`
	Message   string `json:"message"`
}

// MCPRequest represents an MCP JSON-RPC request
type MCPRequest struct {
	JSONRPC string      `json:"jsonrpc"`
	ID      int         `json:"id"`
	Method  string      `json:"method"`
	Params  interface{} `json:"params,omitempty"`
}

// MCPResponse represents an MCP JSON-RPC response
type MCPResponse struct {
	JSONRPC string          `json:"jsonrpc"`
	ID      int             `json:"id"`
	Result  json.RawMessage `json:"result,omitempty"`
	Error   *MCPError       `json:"error,omitempty"`
}

// MCPError represents an MCP error
type MCPError struct {
	Code    int    `json:"code"`
	Message string `json:"message"`
}

// Tool represents an MCP tool
type Tool struct {
	Name string `json:"name"`
}

// ToolsListResult represents the result of listing tools
type ToolsListResult struct {
	Tools []Tool `json:"tools"`
}

// ToolResult represents the result from calling a tool
type ToolResult struct {
	Content []ContentBlock `json:"content"`
}

// ContentBlock represents a content block
type ContentBlock struct {
	Type string `json:"type"`
	Text string `json:"text"`
}

// Global HTTP client and session ID for MCP session management
var httpClient *http.Client
var sessionID string
var debugMode bool

func init() {
	httpClient = &http.Client{
		Timeout: 30 * time.Second,
	}
}

func main() {
	mcpURL := flag.String("mcp-url", "http://localhost:8085", "MCP server URL")
	model := flag.String("model", "llama", "Model to use: llama, anthropic, openai, gemini")
	namespace := flag.String("namespace", "", "Kubernetes namespace for scoped queries")
	listTools := flag.Bool("list-tools", false, "List all available MCP tools and exit")
	debug := flag.Bool("debug", false, "Enable debug mode (shows sensitive data like API keys)")
	help := flag.Bool("help", false, "Show help message")

	flag.Parse()

	debugMode = *debug

	if *help {
		printHelp()
		os.Exit(0)
	}

	printBanner(*mcpURL, *namespace)

	// Health check
	if !testHealthCheck(*mcpURL) {
		fmt.Println("\nServer health check failed. Exiting.")
		os.Exit(1)
	}

	// Initialize session
	if err := initializeSession(*mcpURL); err != nil {
		fmt.Printf("\nFailed to initialize session: %v\n", err)
		os.Exit(1)
	}

	// List tools if requested
	if *listTools {
		found := testListTools(*mcpURL)
		if found {
			os.Exit(0)
		} else {
			os.Exit(1)
		}
	}

	// Invoke chat with selected model
	success := testChatWithModel(*mcpURL, *model, *namespace)
	if success {
		os.Exit(0)
	} else {
		os.Exit(1)
	}
}

func printBanner(mcpURL, namespace string) {
	fmt.Println()
	fmt.Println(strings.Repeat("=", 80))
	fmt.Println("MCP Chat Tool Client (Go)")
	fmt.Println(strings.Repeat("=", 80))
	fmt.Printf("MCP Server: %s\n", mcpURL)
	if namespace != "" {
		fmt.Printf("Namespace: %s\n", namespace)
	}
	fmt.Println(strings.Repeat("=", 80))
}

func printHelp() {
	fmt.Println("Usage: go run main.go [OPTIONS]")
	fmt.Println("\nOptions:")
	fmt.Println("  --mcp-url <url>      MCP server URL (default: http://localhost:8085)")
	fmt.Println("  --model <model>      Model to use: llama, anthropic, openai, gemini (default: llama)")
	fmt.Println("  --namespace <ns>     Kubernetes namespace for scoped queries")
	fmt.Println("  --list-tools         List all available MCP tools and exit")
	fmt.Println("  --debug              Enable debug mode (shows sensitive data like API keys)")
	fmt.Println("  --help               Show this help message")
}

func testHealthCheck(mcpURL string) bool {
	fmt.Println()
	fmt.Println(strings.Repeat("=", 80))
	fmt.Println("Testing MCP Server Health")
	fmt.Println(strings.Repeat("=", 80))

	resp, err := http.Get(mcpURL + "/health")
	if err != nil {
		fmt.Printf("Health check failed: %v\n", err)
		return false
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK {
		fmt.Printf("Health check failed with status: %d\n", resp.StatusCode)
		return false
	}

	var health map[string]interface{}
	if err := json.NewDecoder(resp.Body).Decode(&health); err != nil {
		fmt.Printf("Failed to decode health response: %v\n", err)
		return false
	}

	fmt.Printf("Server Status: %v\n", health["status"])
	fmt.Printf("   Service: %v\n", health["service"])
	fmt.Printf("   Transport: %v\n", health["transport_protocol"])
	fmt.Printf("   MCP Endpoint: %v\n", health["mcp_endpoint"])

	return health["status"] == "healthy"
}

func initializeSession(mcpURL string) error {
	params := map[string]interface{}{
		"protocolVersion": "2024-11-05",
		"capabilities":    map[string]interface{}{},
		"clientInfo": map[string]interface{}{
			"name":    "mcp-go-client",
			"version": "1.0.0",
		},
	}

	request := MCPRequest{
		JSONRPC: "2.0",
		ID:      1,
		Method:  "initialize",
		Params:  params,
	}

	resp, err := callMCPWithSession(mcpURL+"/mcp", request)
	if err != nil {
		return err
	}

	if sessionID != "" {
		fmt.Printf("Session initialized successfully\n")
		fmt.Printf("Session ID: %s\n", sessionID)
	} else {
		return fmt.Errorf("failed to obtain session ID from server")
	}

	_ = resp // Read response to complete the request
	return nil
}

func testListTools(mcpURL string) bool {
	fmt.Println()
	fmt.Println(strings.Repeat("=", 80))
	fmt.Println("Listing Available MCP Tools")
	fmt.Println(strings.Repeat("=", 80))

	request := MCPRequest{
		JSONRPC: "2.0",
		ID:      1,
		Method:  "tools/list",
	}

	response, err := callMCP(mcpURL+"/mcp", request)
	if err != nil {
		fmt.Printf("Error listing tools: %v\n", err)
		return false
	}

	var result ToolsListResult
	if err := json.Unmarshal(response.Result, &result); err != nil {
		fmt.Printf("Failed to parse tools list: %v\n", err)
		return false
	}

	fmt.Printf("Found %d tools:\n", len(result.Tools))
	chatFound := false
	for _, tool := range result.Tools {
		fmt.Printf("  - %s\n", tool.Name)
		if tool.Name == "chat" {
			chatFound = true
		}
	}

	if !chatFound {
		fmt.Println("\n'chat' tool NOT found in available tools")
	}

	return chatFound
}

func testChatWithModel(mcpURL, modelKey, namespace string) bool {
	config, ok := modelConfigs[modelKey]
	if !ok {
		fmt.Printf("Unknown model key: %s\n", modelKey)
		return false
	}

	fmt.Println()
	fmt.Println(strings.Repeat("=", 80))
	fmt.Printf("Chat with %s\n", config.DisplayName)
	fmt.Println(strings.Repeat("=", 80))

	// Get API key if required
	var apiKey string
	if config.RequiresAPIKey {
		apiKey = getAPIKey(config.APIKeyProvider)
		if strings.TrimSpace(apiKey) == "" {
			fmt.Println("API key cannot be empty.")
			return false
		}
	}

	// Interactive query selection
	query := selectQuery()

	// Build arguments
	arguments := map[string]interface{}{
		"model_name": config.ModelName,
		"message":    query,
	}
	if apiKey != "" {
		arguments["api_key"] = apiKey
	}
	if namespace != "" {
		arguments["namespace"] = namespace
	}

	// Call chat tool
	result, err := callChatTool(mcpURL, arguments)
	if err != nil {
		fmt.Printf("Error: %v\n", err)
		return false
	}

	printChatResult(result)
	return result.Error == ""
}

func selectQuery() string {
	scanner := bufio.NewScanner(os.Stdin)

	fmt.Println()
	fmt.Println(strings.Repeat("=", 80))
	fmt.Println("Select a query to test:")
	fmt.Println(strings.Repeat("=", 80))

	for i, query := range sampleQueries {
		fmt.Printf("  %d. %s\n", i+1, query)
	}
	fmt.Printf("  %d. Enter custom query\n", len(sampleQueries)+1)

	for {
		fmt.Printf("\nEnter your choice (1-%d): ", len(sampleQueries)+1)
		scanner.Scan()
		input := strings.TrimSpace(scanner.Text())

		choice, err := strconv.Atoi(input)
		if err != nil {
			fmt.Println("Invalid input. Please enter a number.")
			continue
		}

		if choice >= 1 && choice <= len(sampleQueries) {
			selected := sampleQueries[choice-1]
			fmt.Printf("\nSelected: %s\n", selected)
			return selected
		} else if choice == len(sampleQueries)+1 {
			fmt.Print("\nEnter your custom query: ")
			scanner.Scan()
			custom := strings.TrimSpace(scanner.Text())
			if custom != "" {
				fmt.Printf("\nCustom query: %s\n", custom)
				return custom
			}
			fmt.Println("Query cannot be empty. Please try again.")
		} else {
			fmt.Printf("Invalid choice. Please enter a number between 1 and %d.\n", len(sampleQueries)+1)
		}
	}
}

func getAPIKey(provider string) string {
	fmt.Printf("Enter %s API key (input hidden): ", provider)

	// Read password without echoing
	bytePassword, err := term.ReadPassword(int(syscall.Stdin))
	fmt.Println() // Add newline after hidden input

	if err != nil {
		fmt.Printf("Error reading API key: %v\n", err)
		return ""
	}

	return string(bytePassword)
}

func callChatTool(mcpURL string, arguments map[string]interface{}) (*ChatResult, error) {
	fmt.Println()
	fmt.Println(strings.Repeat("=", 80))
	fmt.Println("Calling tool: chat")

	// Mask API key in output unless debug mode is enabled
	displayArgs := make(map[string]interface{})
	for k, v := range arguments {
		if k == "api_key" && !debugMode {
			displayArgs[k] = "***REDACTED***"
		} else {
			displayArgs[k] = v
		}
	}

	argsJSON, _ := json.MarshalIndent(displayArgs, "", "  ")
	fmt.Printf("Arguments: %s\n", string(argsJSON))
	fmt.Println(strings.Repeat("=", 80))
	fmt.Println()

	params := map[string]interface{}{
		"name":      "chat",
		"arguments": arguments,
	}

	request := MCPRequest{
		JSONRPC: "2.0",
		ID:      1,
		Method:  "tools/call",
		Params:  params,
	}

	response, err := callMCP(mcpURL+"/mcp", request)
	if err != nil {
		return nil, fmt.Errorf("failed to call tool: %w", err)
	}

	var toolResult ToolResult
	if err := json.Unmarshal(response.Result, &toolResult); err != nil {
		return nil, fmt.Errorf("failed to parse tool result: %w", err)
	}

	if len(toolResult.Content) == 0 {
		return nil, fmt.Errorf("no content in tool result")
	}

	// Parse the text content as JSON
	var chatResult ChatResult
	if err := json.Unmarshal([]byte(toolResult.Content[0].Text), &chatResult); err != nil {
		return nil, fmt.Errorf("failed to parse chat result: %w", err)
	}

	return &chatResult, nil
}

// parseSSEResponse extracts JSON from SSE (Server-Sent Events) response
// It handles multiple events and extracts data from the last "message" event
func parseSSEResponse(body string) (string, error) {
	// Check if response is SSE format (starts with :, event:, or data:)
	if !strings.HasPrefix(body, ":") && !strings.HasPrefix(body, "event:") && !strings.HasPrefix(body, "data:") {
		// Plain JSON response
		return body, nil
	}

	// Parse SSE format - look for the last message event's data
	lines := strings.Split(body, "\n")
	var currentEvent string
	var lastMessageData string

	for _, line := range lines {
		line = strings.TrimSpace(line)

		// Skip empty lines and SSE comments (lines starting with :)
		if line == "" || strings.HasPrefix(line, ":") {
			continue
		}

		if strings.HasPrefix(line, "event: ") {
			currentEvent = strings.TrimPrefix(line, "event: ")
		} else if strings.HasPrefix(line, "data: ") {
			data := strings.TrimPrefix(line, "data: ")
			// Only capture data from message events, ignore ping and other events
			if currentEvent == "message" || currentEvent == "" {
				lastMessageData = data
			}
		}
	}

	if lastMessageData == "" {
		return "", fmt.Errorf("no valid data found in SSE response")
	}

	return lastMessageData, nil
}

func callMCP(url string, request MCPRequest) (*MCPResponse, error) {
	requestData, err := json.Marshal(request)
	if err != nil {
		return nil, fmt.Errorf("failed to marshal request: %w", err)
	}

	req, err := http.NewRequest("POST", url, bytes.NewBuffer(requestData))
	if err != nil {
		return nil, fmt.Errorf("failed to create request: %w", err)
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json, text/event-stream")

	// Add session ID header if we have one
	if sessionID != "" {
		req.Header.Set("Mcp-Session-Id", sessionID)
	}

	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, fmt.Errorf("HTTP request failed: %w", err)
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, fmt.Errorf("failed to read response body: %w", err)
	}

	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("HTTP request failed with status %d: %s", resp.StatusCode, string(body))
	}

	// Parse SSE response
	responseJSON, err := parseSSEResponse(string(body))
	if err != nil {
		return nil, fmt.Errorf("failed to parse SSE response: %w", err)
	}

	var response MCPResponse
	if err := json.Unmarshal([]byte(responseJSON), &response); err != nil {
		return nil, fmt.Errorf("failed to decode response (body: %s): %w", responseJSON, err)
	}

	if response.Error != nil {
		return nil, fmt.Errorf("MCP error: %s", response.Error.Message)
	}

	return &response, nil
}

// callMCPWithSession makes an MCP request and captures the session ID from the response
func callMCPWithSession(url string, request MCPRequest) (*MCPResponse, error) {
	requestData, err := json.Marshal(request)
	if err != nil {
		return nil, fmt.Errorf("failed to marshal request: %w", err)
	}

	req, err := http.NewRequest("POST", url, bytes.NewBuffer(requestData))
	if err != nil {
		return nil, fmt.Errorf("failed to create request: %w", err)
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json, text/event-stream")

	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, fmt.Errorf("HTTP request failed: %w", err)
	}
	defer resp.Body.Close()

	// Capture session ID from response header
	if sessionIDHeader := resp.Header.Get("Mcp-Session-Id"); sessionIDHeader != "" {
		sessionID = sessionIDHeader
	}

	body, err := io.ReadAll(resp.Body)
	if err != nil {
		return nil, fmt.Errorf("failed to read response body: %w", err)
	}

	if resp.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("HTTP request failed with status %d: %s", resp.StatusCode, string(body))
	}

	// Parse SSE response
	responseJSON, err := parseSSEResponse(string(body))
	if err != nil {
		return nil, fmt.Errorf("failed to parse SSE response: %w", err)
	}

	var response MCPResponse
	if err := json.Unmarshal([]byte(responseJSON), &response); err != nil {
		return nil, fmt.Errorf("failed to decode response (body: %s): %w", responseJSON, err)
	}

	if response.Error != nil {
		return nil, fmt.Errorf("MCP error: %s", response.Error.Message)
	}

	return &response, nil
}

func printChatResult(result *ChatResult) {
	if result == nil {
		fmt.Println("\nNo result received")
		return
	}

	if result.Error != "" {
		fmt.Printf("\nError: %s\n", result.Error)
		if len(result.ProgressLog) > 0 {
			fmt.Println("\nProgress Log:")
			for _, entry := range result.ProgressLog {
				fmt.Printf("  [%s] %s\n", entry.Timestamp, entry.Message)
			}
		}
		return
	}

	fmt.Println("\nChat Response:")
	fmt.Printf("   Model: %s\n", result.Model)
	fmt.Printf("   Iterations: %d\n", result.Iterations)
	fmt.Printf("   Timestamp: %s\n", result.Timestamp)

	fmt.Println("\nResponse:")
	fmt.Println(strings.Repeat("-", 80))
	fmt.Println(result.Response)
	fmt.Println(strings.Repeat("-", 80))

	if len(result.ProgressLog) > 0 {
		fmt.Printf("\nProgress Log (%d entries):\n", len(result.ProgressLog))
		for i, entry := range result.ProgressLog {
			fmt.Printf("  %d. [%s] %s\n", i+1, entry.Timestamp, entry.Message)
		}
	}
}
