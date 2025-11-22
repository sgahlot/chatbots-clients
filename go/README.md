# Go MCP Client

A standalone Go implementation demonstrating how to use the MCP "chat" tool with manual HTTP/JSON-RPC communication.

## Prerequisites

- Go 1.21 or higher
- A running MCP server with the "chat" tool

## Installation

Install dependencies:

```bash
go mod tidy
```

## Dependencies

- `golang.org/x/term` - Terminal utilities for secure password input (part of Go's extended standard library)

**Note:** This implementation uses manual HTTP/JSON-RPC handling with Go standard libraries. This approach shows exactly how the MCP protocol works under the hood.

## Usage

### Basic Usage

Run with default local Llama model:

```bash
go run main.go --model llama
```

Or build and run the binary:

```bash
go build -o mcp-client
./mcp-client --model llama
```

### Using Cloud AI Models

```bash
# Anthropic Claude
go run main.go --model anthropic

# OpenAI GPT
go run main.go --model openai

# Google Gemini
go run main.go --model gemini
```

### List Available Tools

```bash
go run main.go --list-tools
```

### Custom MCP Server URL

```bash
go run main.go --model llama --mcp-url https://your-server.com
```

### Debug Mode

Show sensitive data like API keys in output (for troubleshooting):

```bash
go run main.go --model anthropic --debug
```

## Command-Line Options

- `--mcp-url <url>`: MCP server URL (default: http://localhost:8085)
- `--model <model>`: AI model to use (llama, anthropic, openai, gemini)
- `--namespace <ns>`: Kubernetes namespace for scoped queries
- `--list-tools`: List all available MCP tools
- `--debug`: Enable debug mode (shows sensitive data like API keys)
- `--help`: Show help message

## Implementation Notes

This implementation demonstrates MCP protocol communication using Go standard libraries:
- Uses `net/http` package for HTTP requests
- Handles MCP JSON-RPC protocol manually
- **Header-based session management** using `Mcp-Session-Id` header
- **SSE (Server-Sent Events) response parsing** with multi-event support
- Demonstrates idiomatic Go patterns and error handling

### Session Management

This implementation uses the **`Mcp-Session-Id` header** (not cookies!) for session management:

1. **Initialize session**: Send `initialize` JSON-RPC request to `/mcp` endpoint
2. **Capture session ID**: Server returns session ID in `Mcp-Session-Id` response header
3. **Use session ID**: Send session ID in `Mcp-Session-Id` request header for all subsequent requests

The code demonstrates this explicitly:
- `callMCPWithSession()` - Captures session ID from response header
- `callMCP()` - Sends session ID in request header for subsequent calls

### SSE Response Parsing

The implementation includes robust SSE (Server-Sent Events) parsing via the `parseSSEResponse()` function that handles:
- **Comment lines**: Lines starting with `:` (e.g., `: ping - timestamp`)
- **Multiple events**: `ping` events for keepalive, `message` events for data
- **Event tracking**: Only captures data from `message` events
- **Last message**: Returns the final message event's data

This is especially important when using cloud AI models (Anthropic, OpenAI, Gemini) which stream responses with multiple SSE events.

### Why Manual HTTP Instead of SDK?

This manual HTTP approach:
- Shows exactly how MCP protocol works
- Demonstrates session management explicitly
- Uses only Go standard libraries (minimal dependencies)
- Easier to understand and debug
- Produces a single standalone binary

Compare with the Python FastMCP implementation to see what gets abstracted away!

## Features

- **Manual MCP Protocol**: Full control over JSON-RPC communication
- **Explicit Session Management**: Shows how `Mcp-Session-Id` header works
- **Robust SSE Parsing**: Handles all SSE event types and comment lines
- **Secure API Key Handling**:
  - Hidden input (no echo to terminal)
  - Masked in console output by default
  - Use `--debug` to show for troubleshooting
- **Multiple AI Models**: Supports local (Llama) and cloud models
- **Interactive Interface**: Choose from sample queries or enter custom questions
- **Single Binary**: Compile once, run anywhere (no dependencies)

## Building

To build a standalone binary:

```bash
go build -o mcp-client main.go
```

This creates a self-contained executable that can be distributed without Go installed.

### Cross-Platform Build

```bash
# For Linux
GOOS=linux GOARCH=amd64 go build -o mcp-client-linux main.go

# For Windows
GOOS=windows GOARCH=amd64 go build -o mcp-client.exe main.go

# For macOS ARM (M1/M2)
GOOS=darwin GOARCH=arm64 go build -o mcp-client-macos-arm main.go
```

## Example Session

```bash
$ go run main.go --model llama

================================================================================
MCP Chat Tool Client (Go)
================================================================================
MCP Server: http://localhost:8085
================================================================================

================================================================================
Testing MCP Server Health
================================================================================
Server Status: healthy
   Service: observability-mcp-server
   Transport: http
   MCP Endpoint: /mcp
Session initialized successfully
Session ID: d99aaf28dc13443cbf5d256243776c13

================================================================================
Chat with Local Llama Model
================================================================================

Select a query to test:
  1. What is the current CPU usage in the cluster?
  2. Any alerts firing?
  ...

Enter your choice (1-8): 1

================================================================================
Calling tool: chat
Arguments: {
  "model_name": "meta-llama/Llama-3.2-3B-Instruct",
  "message": "What is the current CPU usage in the cluster?",
  "api_key": "***REDACTED***"
}
================================================================================

Chat Response:
   Model: meta-llama/Llama-3.2-3B-Instruct
   Iterations: 3
   Timestamp: 2025-11-22T19:00:00.123456
...
```

## Troubleshooting

### Build Failures
Ensure you have Go 1.21+:
```bash
go version
```

### Dependency Issues
Run `go mod tidy` to resolve dependencies:
```bash
go mod tidy
```

### Connection Refused
Ensure your MCP server is running:
```bash
curl http://localhost:8085/health
```

### Session ID Issues
Use `--debug` to see session management in action:
```bash
go run main.go --list-tools --debug
```

### SSE Parsing Errors
The implementation now handles:
- Comment lines (`: ping - timestamp`)
- Multiple event types (`ping`, `message`)
- Only captures data from `message` events

If you still see parsing errors, use `--debug` to see raw responses.

## Code Highlights

### Session Management (main.go:236-267)
```go
func initializeSession(mcpURL string) error {
    // ... initialize request ...
    resp, err := callMCPWithSession(mcpURL+"/mcp", request)
    if sessionID != "" {
        fmt.Printf("Session ID: %s\n", sessionID)
    }
    return nil
}
```

### SSE Parsing (main.go:458-496)
```go
func parseSSEResponse(body string) (string, error) {
    // Skip empty lines and SSE comments
    if line == "" || strings.HasPrefix(line, ":") {
        continue
    }
    // Only capture data from message events
    if currentEvent == "message" || currentEvent == "" {
        lastMessageData = data
    }
}
```

## Key Learnings

1. **Not cookies**: MCP uses custom `Mcp-Session-Id` header, not HTTP cookies
2. **Stateless-friendly**: Header-based sessions work better with modern architectures
3. **SSE complexity**: Server responses include multiple event types that must be handled
4. **Server-side sessions**: The MCP server manages session state
5. **Client responsibility**: Client must capture and send session ID in every request

## See Also

- [Main README](../README.md) - Overview of all implementations
- [Python README](../python/README.md) - FastMCP high-level library
- [Java README](../java/README.md) - Java implementation with manual HTTP
