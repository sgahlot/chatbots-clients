package com.example.mcpclient;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

/**
 * Standalone Java MCP Client.
 *
 * Note: This implementation uses manual HTTP/JSON-RPC handling.
 * The official Java MCP SDK (io.modelcontextprotocol.sdk:mcp) is available
 * but is written in Kotlin and requires more complex setup for pure Java projects.
 *
 * For production use with Spring Boot, consider using the official SDK.
 */
public class MCPClient {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // Session ID for MCP requests (sent via Mcp-Session-Id header)
    private static String sessionId = null;

    // Debug mode flag
    private static boolean debugMode = false;

    private static final String[] SAMPLE_QUERIES = {
        "What is the current CPU usage in the cluster?",
        "Any alerts firing?",
        "Show me memory usage trends",
        "What's the GPU utilization?",
        "List all running pods",
        "What metrics are available?",
        "Analyze cluster performance"
    };

    private static final Map<String, ModelConfig> MODEL_CONFIGS = new HashMap<>();

    static {
        MODEL_CONFIGS.put("llama", new ModelConfig(
            "meta-llama/Llama-3.2-3B-Instruct",
            false,
            null,
            "Local Llama Model"
        ));
        MODEL_CONFIGS.put("anthropic", new ModelConfig(
            "anthropic/claude-3-5-haiku-20241022",
            true,
            "Anthropic",
            "Anthropic Claude"
        ));
        MODEL_CONFIGS.put("openai", new ModelConfig(
            "openai/gpt-4o-mini",
            true,
            "OpenAI",
            "OpenAI GPT"
        ));
        MODEL_CONFIGS.put("gemini", new ModelConfig(
            "google/gemini-2.5-flash",
            true,
            "Google Gemini",
            "Google Gemini"
        ));
    }

    static class ModelConfig {
        String modelName;
        boolean requiresApiKey;
        String apiKeyProvider;
        String displayName;

        ModelConfig(String modelName, boolean requiresApiKey, String apiKeyProvider, String displayName) {
            this.modelName = modelName;
            this.requiresApiKey = requiresApiKey;
            this.apiKeyProvider = apiKeyProvider;
            this.displayName = displayName;
        }
    }

    static class ChatResult {
        String model;
        String response;
        int iterations;
        String timestamp;
        String error;
    }

    public static void main(String[] args) {
        String mcpUrl = "http://localhost:8085";
        String model = "llama";
        String namespace = null;
        boolean listTools = false;

        // Parse command line arguments
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--mcp-url":
                    if (i + 1 < args.length) mcpUrl = args[++i];
                    break;
                case "--model":
                    if (i + 1 < args.length) model = args[++i];
                    break;
                case "--namespace":
                    if (i + 1 < args.length) namespace = args[++i];
                    break;
                case "--list-tools":
                    listTools = true;
                    break;
                case "--debug":
                    debugMode = true;
                    break;
                case "--help":
                    printHelp();
                    System.exit(0);
                    break;
            }
        }

        printBanner(mcpUrl, namespace);

        // Health check
        if (!testHealthCheck(mcpUrl)) {
            System.out.println("\nServer health check failed. Exiting.");
            System.exit(1);
        }

        // Initialize session (to get session cookie)
        try {
            initializeSession(mcpUrl);
        } catch (IOException e) {
            System.out.println("Failed to initialize session: " + e.getMessage());
            System.exit(1);
        }

        // List tools if requested
        if (listTools) {
            boolean found = testListTools(mcpUrl);
            System.exit(found ? 0 : 1);
        }

        // Invoke chat with selected model
        boolean success = testChatWithModel(mcpUrl, model, namespace);
        System.exit(success ? 0 : 1);
    }

    private static void printBanner(String mcpUrl, String namespace) {
        System.out.println("\n" + "=".repeat(80));
        System.out.println("MCP Chat Tool Client (Java)");
        System.out.println("=".repeat(80));
        System.out.println("MCP Server: " + mcpUrl);
        if (namespace != null) {
            System.out.println("Namespace: " + namespace);
        }
        System.out.println("=".repeat(80));
    }

    private static void printHelp() {
        System.out.println("Usage: gradle run --args=\"[OPTIONS]\"");
        System.out.println("\nOptions:");
        System.out.println("  --mcp-url <url>      MCP server URL (default: http://localhost:8085)");
        System.out.println("  --model <model>      Model to use: llama, anthropic, openai, gemini (default: llama)");
        System.out.println("  --namespace <ns>     Kubernetes namespace for scoped queries");
        System.out.println("  --list-tools         List all available MCP tools and exit");
        System.out.println("  --debug              Enable debug mode (shows sensitive data like API keys)");
        System.out.println("  --help               Show this help message");
    }

    private static boolean testHealthCheck(String mcpUrl) {
        System.out.println("\n" + "=".repeat(80));
        System.out.println("Testing MCP Server Health");
        System.out.println("=".repeat(80));

        try {
            String response = httpGet(mcpUrl + "/health");
            JsonObject health = GSON.fromJson(response, JsonObject.class);

            System.out.println("Server Status: " + health.get("status").getAsString());
            System.out.println("   Service: " + health.get("service").getAsString());
            System.out.println("   Transport: " + health.get("transport_protocol").getAsString());
            System.out.println("   MCP Endpoint: " + health.get("mcp_endpoint").getAsString());

            return "healthy".equals(health.get("status").getAsString());
        } catch (Exception e) {
            System.out.println("Health check failed: " + e.getMessage());
            return false;
        }
    }

    private static void initializeSession(String mcpUrl) throws IOException {
        System.out.println("\n" + "=".repeat(80));
        System.out.println("Initializing MCP Session");
        System.out.println("=".repeat(80));

        JsonObject clientInfo = new JsonObject();
        clientInfo.addProperty("name", "mcp-java-client");
        clientInfo.addProperty("version", "1.0.0");

        JsonObject params = new JsonObject();
        params.addProperty("protocolVersion", "2024-11-05");
        params.add("capabilities", new JsonObject());
        params.add("clientInfo", clientInfo);

        JsonObject request = new JsonObject();
        request.addProperty("jsonrpc", "2.0");
        request.addProperty("id", 1);
        request.addProperty("method", "initialize");
        request.add("params", params);

        // Initialize session and capture session ID from response header
        sessionId = httpPostWithSessionCapture(mcpUrl + "/mcp", request.toString());

        if (sessionId != null && !sessionId.isEmpty()) {
            System.out.println("Session initialized successfully");
            System.out.println("Session ID: " + sessionId);
        } else {
            throw new IOException("Failed to obtain session ID from server");
        }
    }

    private static boolean testListTools(String mcpUrl) {
        System.out.println("\n" + "=".repeat(80));
        System.out.println("Listing Available MCP Tools");
        System.out.println("=".repeat(80));

        try {
            JsonObject request = new JsonObject();
            request.addProperty("jsonrpc", "2.0");
            request.addProperty("id", 1);
            request.addProperty("method", "tools/list");

            String response = httpPost(mcpUrl + "/mcp", request.toString());
            JsonObject result = GSON.fromJson(response, JsonObject.class);

            if (result.has("result") && result.get("result").getAsJsonObject().has("tools")) {
                JsonArray tools = result.get("result").getAsJsonObject().get("tools").getAsJsonArray();
                System.out.println("Found " + tools.size() + " tools:");

                boolean chatFound = false;
                for (JsonElement tool : tools) {
                    String toolName = tool.getAsJsonObject().get("name").getAsString();
                    System.out.println("  - " + toolName);
                    if ("chat".equals(toolName)) {
                        chatFound = true;
                    }
                }

                if (!chatFound) {
                    System.out.println("\n'chat' tool NOT found in available tools");
                }
                return chatFound;
            }
            return false;
        } catch (Exception e) {
            System.out.println("Error listing tools: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    private static boolean testChatWithModel(String mcpUrl, String modelKey, String namespace) {
        ModelConfig config = MODEL_CONFIGS.get(modelKey);
        if (config == null) {
            System.out.println("Unknown model key: " + modelKey);
            return false;
        }

        System.out.println("\n" + "=".repeat(80));
        System.out.println("Chat with " + config.displayName);
        System.out.println("=".repeat(80));

        // Get API key if required
        String apiKey = null;
        if (config.requiresApiKey) {
            apiKey = getApiKey(config.apiKeyProvider);
            if (apiKey == null || apiKey.trim().isEmpty()) {
                System.out.println("API key cannot be empty.");
                return false;
            }
        }

        // Interactive query selection
        String query = selectQuery();

        // Build arguments
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("model_name", config.modelName);
        arguments.put("message", query);
        if (apiKey != null) {
            arguments.put("api_key", apiKey);
        }
        if (namespace != null) {
            arguments.put("namespace", namespace);
        }

        JsonObject result = callMCPTool(mcpUrl, "chat", arguments);

        if (result == null || result.has("error")) {
            printChatResult(result);
            return false;
        }

        printChatResult(result);
        return true;
    }

    private static String selectQuery() {
        Scanner scanner = new Scanner(System.in);

        System.out.println("\n" + "=".repeat(80));
        System.out.println("Select a query to test:");
        System.out.println("=".repeat(80));

        for (int i = 0; i < SAMPLE_QUERIES.length; i++) {
            System.out.println("  " + (i + 1) + ". " + SAMPLE_QUERIES[i]);
        }
        System.out.println("  " + (SAMPLE_QUERIES.length + 1) + ". Enter custom query");

        while (true) {
            System.out.print("\nEnter your choice (1-" + (SAMPLE_QUERIES.length + 1) + "): ");
            String input = scanner.nextLine().trim();

            try {
                int choice = Integer.parseInt(input);

                if (choice >= 1 && choice <= SAMPLE_QUERIES.length) {
                    String selected = SAMPLE_QUERIES[choice - 1];
                    System.out.println("\nSelected: " + selected);
                    return selected;
                } else if (choice == SAMPLE_QUERIES.length + 1) {
                    System.out.print("\nEnter your custom query: ");
                    String custom = scanner.nextLine().trim();
                    if (!custom.isEmpty()) {
                        System.out.println("\nCustom query: " + custom);
                        return custom;
                    } else {
                        System.out.println("Query cannot be empty. Please try again.");
                    }
                } else {
                    System.out.println("Invalid choice. Please enter a number between 1 and " + (SAMPLE_QUERIES.length + 1) + ".");
                }
            } catch (NumberFormatException e) {
                System.out.println("Invalid input. Please enter a number.");
            }
        }
    }

    private static String getApiKey(String provider) {
        Console console = System.console();
        if (console == null) {
            System.out.print("Enter " + provider + " API key: ");
            Scanner scanner = new Scanner(System.in);
            return scanner.nextLine();
        } else {
            char[] password = console.readPassword("Enter " + provider + " API key (input hidden): ");
            return new String(password);
        }
    }

    private static JsonObject callMCPTool(String mcpUrl, String toolName, Map<String, Object> arguments) {
        System.out.println("\n" + "=".repeat(80));
        System.out.println("Calling tool: " + toolName);

        // Mask API key in output unless debug mode is enabled
        Map<String, Object> displayArgs = new HashMap<>(arguments);
        if (displayArgs.containsKey("api_key") && !debugMode) {
            displayArgs.put("api_key", "***REDACTED***");
        }

        System.out.println("Arguments: " + GSON.toJson(displayArgs));
        System.out.println("=".repeat(80) + "\n");

        try {
            JsonObject request = new JsonObject();
            request.addProperty("jsonrpc", "2.0");
            request.addProperty("id", 1);
            request.addProperty("method", "tools/call");

            JsonObject params = new JsonObject();
            params.addProperty("name", toolName);
            params.add("arguments", GSON.toJsonTree(arguments));
            request.add("params", params);

            System.out.println("DEBUG: Sending JSON-RPC request:");
            System.out.println(GSON.toJson(request));
            System.out.println();

            String response = httpPost(mcpUrl + "/mcp", request.toString());
            JsonObject result = GSON.fromJson(response, JsonObject.class);

            if (result.has("result")) {
                JsonObject toolResult = result.get("result").getAsJsonObject();
                if (toolResult.has("content")) {
                    JsonArray content = toolResult.get("content").getAsJsonArray();
                    if (content.size() > 0 && content.get(0).getAsJsonObject().has("text")) {
                        String text = content.get(0).getAsJsonObject().get("text").getAsString();
                        return GSON.fromJson(text, JsonObject.class);
                    }
                }
            }

            return result;
        } catch (Exception e) {
            System.out.println("Error calling tool: " + e.getMessage());
            e.printStackTrace();
            JsonObject error = new JsonObject();
            error.addProperty("error", e.getMessage());
            return error;
        }
    }

    private static void printChatResult(JsonObject result) {
        if (result == null) {
            System.out.println("\nNo result received");
            return;
        }

        if (result.has("error")) {
            System.out.println("\nError: " + result.get("error").getAsString());
            if (result.has("progress_log")) {
                System.out.println("\nProgress Log:");
                JsonArray logs = result.get("progress_log").getAsJsonArray();
                for (JsonElement log : logs) {
                    JsonObject entry = log.getAsJsonObject();
                    System.out.println("  [" + entry.get("timestamp").getAsString() + "] " +
                                     entry.get("message").getAsString());
                }
            }
            return;
        }

        System.out.println("\nChat Response:");
        System.out.println("   Model: " + result.get("model").getAsString());
        System.out.println("   Iterations: " + result.get("iterations").getAsInt());
        System.out.println("   Timestamp: " + result.get("timestamp").getAsString());

        System.out.println("\nResponse:");
        System.out.println("-".repeat(80));
        System.out.println(result.get("response").getAsString());
        System.out.println("-".repeat(80));

        if (result.has("progress_log")) {
            JsonArray logs = result.get("progress_log").getAsJsonArray();
            if (logs.size() > 0) {
                System.out.println("\nProgress Log (" + logs.size() + " entries):");
                int i = 1;
                for (JsonElement log : logs) {
                    JsonObject entry = log.getAsJsonObject();
                    System.out.println("  " + i++ + ". [" + entry.get("timestamp").getAsString() + "] " +
                                     entry.get("message").getAsString());
                }
            }
        }
    }

    private static String httpGet(String urlString) throws IOException {
        URL url = URI.create(urlString).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);

        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            throw new IOException("HTTP GET failed with code: " + responseCode);
        }

        return readResponse(conn);
    }

    private static String httpPostWithSessionCapture(String urlString, String jsonBody) throws IOException {
        URL url = URI.create(urlString).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json, text/event-stream");
        conn.setDoOutput(true);
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(30000);

        try (OutputStream os = conn.getOutputStream()) {
            byte[] input = jsonBody.getBytes(StandardCharsets.UTF_8);
            os.write(input, 0, input.length);
        }

        int responseCode = conn.getResponseCode();

        // Capture session ID from Mcp-Session-Id header
        String capturedSessionId = conn.getHeaderField("Mcp-Session-Id");
        System.out.println("DEBUG: Mcp-Session-Id header: " + capturedSessionId);

        if (responseCode != 200) {
            String errorBody = "";
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                errorBody = sb.toString();
            } catch (Exception e) {
                // Ignore
            }
            throw new IOException("HTTP POST failed with code: " + responseCode +
                                ", body: " + errorBody);
        }

        readResponse(conn); // Read and discard response body
        return capturedSessionId;
    }

    private static String httpPost(String urlString, String jsonBody) throws IOException {
        URL url = URI.create(urlString).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json, text/event-stream");

        // Send session ID if we have one
        if (sessionId != null && !sessionId.isEmpty()) {
            conn.setRequestProperty("Mcp-Session-Id", sessionId);
            System.out.println("DEBUG: Sending Mcp-Session-Id: " + sessionId);
        }

        conn.setDoOutput(true);
        conn.setConnectTimeout(30000);
        conn.setReadTimeout(30000);

        try (OutputStream os = conn.getOutputStream()) {
            byte[] input = jsonBody.getBytes(StandardCharsets.UTF_8);
            os.write(input, 0, input.length);
        }

        int responseCode = conn.getResponseCode();

        if (responseCode != 200) {
            // Try to read error response body
            String errorBody = "";
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                errorBody = sb.toString();
            } catch (Exception e) {
                // Ignore
            }
            throw new IOException("HTTP POST failed with code: " + responseCode +
                                ", body: " + errorBody);
        }

        return readResponse(conn);
    }

    private static String readResponse(HttpURLConnection conn) throws IOException {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder response = new StringBuilder();
            String line;
            String jsonData = null;

            while ((line = br.readLine()) != null) {
                // Check for SSE format
                if (line.startsWith("data: ")) {
                    jsonData = line.substring(6); // Remove "data: " prefix
                } else if (!line.startsWith("event:") && !line.trim().isEmpty()) {
                    // Plain JSON response
                    response.append(line.trim());
                }
            }

            // If we found SSE data, return that; otherwise return accumulated response
            return jsonData != null ? jsonData : response.toString();
        }
    }
}
