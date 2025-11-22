# Java MCP Client

A standalone Java implementation demonstrating how to use the MCP "chat" tool with manual HTTP/JSON-RPC communication.

**Note**: This implementation uses manual HTTP/JSON-RPC handling instead of the official SDK because:
- The official MCP Java SDK (`io.modelcontextprotocol.sdk:mcp`) only supports **SSE mode** (persistent bidirectional SSE connections)
- **SSE mode is deprecated** in favor of HTTP mode (request/response pattern)
- HTTP mode is the **current standard** and what most MCP servers use by default
- This manual implementation works with the standard HTTP mode, making it more practical for real-world use

## Prerequisites

- Java 17 or higher
- Gradle 7.0 or higher
- A running MCP server with the "chat" tool (works with default HTTP mode)

## Installation

Build the project using Gradle:

```bash
gradle build
```

## Dependencies

- **Gson 2.11.0** - JSON processing
- **Log4j2 2.23.1** - Logging framework (replaces System.out.println with proper logging)

**Note:** This implementation uses standard Java with manual MCP JSON-RPC protocol handling. This approach:
- Works with the **current HTTP mode** (request/response pattern) - the standard for MCP servers
- Is more transparent and easier to understand
- Shows exactly how MCP protocol works under the hood
- Demonstrates session management explicitly
- Works with plain Java (no Kotlin required)
- Easier to debug and troubleshoot

**Why not use the official SDK?**
The official MCP Java SDK (`io.modelcontextprotocol.sdk:mcp`) documentation mentions `HttpClientStreamableHttpTransport` which would work with HTTP mode, but this transport is **not available in version 0.10.0** (the latest version as of this writing). The SDK only provides:
- `HttpClientSseClientTransport` - requires deprecated SSE mode
- `StdioClientTransport` - for in-process communication

Since HTTP mode is the current standard and the Streamable-HTTP transport isn't available yet, this manual implementation is more practical for real-world use. Once the SDK adds Streamable-HTTP transport support, we can migrate to it.

## Usage

### Basic Usage

**Recommended**: Run the JAR directly for best experience (properly hides API keys, no Gradle progress indicators):

```bash
# Build the JAR (includes all dependencies)
gradle build

# Run the JAR directly
java -jar build/libs/mcp-client-1.0.0.jar --model llama
```

**Alternative**: Run with Gradle (use `--console=plain` to disable progress indicators):

```bash
gradle run --console=plain --args="--model llama"
```

**Note**: 
- When running with `gradle run`, Gradle shows progress indicators (`<=========---->`) during interactive input
- Use `--console=plain` to disable them, or run the JAR directly for cleaner output
- API key input is properly hidden when running the JAR directly (uses `System.console()`)
- When running through Gradle, the code attempts to hide input using `stty` on Unix/Mac systems

### Using Cloud AI Models

```bash
# Anthropic Claude
gradle run --args="--model anthropic"

# OpenAI GPT
gradle run --args="--model openai"

# Google Gemini
gradle run --args="--model gemini"
```

### List Available Tools

```bash
gradle run --args="--list-tools"
```

### Custom MCP Server URL

```bash
gradle run --args="--model llama --mcp-url https://your-server.com"
```

### Debug Mode

Show sensitive data like API keys in output (for troubleshooting):

```bash
gradle run --args="--model anthropic --debug"
```

## Command-Line Options

- `--mcp-url <url>`: MCP server URL (default: http://localhost:8085)
- `--model <model>`: AI model to use (llama, anthropic, openai, gemini)
- `--namespace <ns>`: Kubernetes namespace for scoped queries
- `--list-tools`: List all available MCP tools
- `--debug`: Enable debug mode (shows sensitive data like API keys)
- `--help`: Show help message

## Implementation Notes

This implementation demonstrates MCP integration using standard Java libraries:
- Uses standard **Java HttpURLConnection** for HTTP requests
- **Gson 2.11.0** for JSON processing and serialization
- **Log4j2** for structured logging (replaces System.out.println)
- Manual MCP JSON-RPC protocol handling
- **Header-based session management** using `Mcp-Session-Id` header
- **SSE (Server-Sent Events) response parsing** with multi-event support
- Built with Gradle for modern Java dependency management

### Logging

This implementation uses **Log4j2** for structured logging:
- **INFO level**: General informational messages (server status, tool calls, etc.)
- **DEBUG level**: Detailed debug information (enabled with `--debug` flag)
- **ERROR level**: Error messages and exceptions
- **WARN level**: Warning messages

User prompts and interactive messages still use `System.out` for console visibility.

The log4j2 configuration is in `src/main/resources/log4j2.xml` and can be customized as needed.

### Session Management

This implementation uses the **`Mcp-Session-Id` header** (not cookies!) for session management:

1. **Initialize session**: Send `initialize` JSON-RPC request to `/mcp` endpoint
2. **Capture session ID**: Server returns session ID in `Mcp-Session-Id` response header
3. **Use session ID**: Send session ID in `Mcp-Session-Id` request header for all subsequent requests

This header-based approach works better than cookies for serverless architectures, load balancers, and proxies.

### SSE Response Parsing

The implementation includes robust SSE (Server-Sent Events) parsing that handles:
- **Comment lines**: Lines starting with `:` (e.g., `: ping - timestamp`)
- **Multiple events**: `ping` events for keepalive, `message` events for data
- **Event tracking**: Only captures data from `message` events
- **Last message**: Returns the final message event's data

This is especially important when using cloud AI models (Anthropic, OpenAI, Gemini) which stream responses with multiple SSE events.

### Why Manual HTTP Instead of SDK?

This manual HTTP approach:
- Is more transparent and easier to understand
- Shows exactly how MCP protocol works
- Demonstrates session management explicitly
- Works with plain Java (no Kotlin required)
- Easier to debug and troubleshoot
- **Works with HTTP mode** (current standard) instead of deprecated SSE mode

Compare with the Python FastMCP implementation to see what the library abstracts away!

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

## Building

### Standard Build

```bash
gradle build
```

### Clean Build

```bash
gradle clean build
```

### Run Directly

```bash
gradle run --args="--model llama"
```

### Create JAR

```bash
gradle jar
```

## Example Session

```bash
$ gradle run --args="--model llama"

================================================================================
MCP Chat Tool Client (Java)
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
Ensure you have Java 17+ and Gradle 7.0+:
```bash
java -version
gradle --version
```

### Connection Refused
Ensure your MCP server is running:
```bash
curl http://localhost:8085/health
```

### SSE Parsing Errors
The implementation now handles:
- Comment lines (`: ping - timestamp`)
- Multiple event types (`ping`, `message`)
- Only captures data from `message` events

If you still see parsing errors, use `--debug` to see raw responses.

### Session ID Issues
The SDK handles session management automatically. Use `--debug` to see detailed connection information:
```bash
gradle run --args="--list-tools --debug"
```

### SSE Parsing Errors
The SDK automatically handles SSE parsing. If you encounter issues, use `--debug` to see detailed error information.

## Key Learnings

1. **Not cookies**: MCP uses custom `Mcp-Session-Id` header, not HTTP cookies
2. **Stateless-friendly**: Header-based sessions work better with modern architectures
3. **SSE complexity**: Server responses include multiple event types that must be handled
4. **Server-side sessions**: The MCP server manages session state
5. **Client responsibility**: Client must capture and send session ID in every request

## See Also

- [Main README](../README.md) - Overview of all implementations
- [Python README](../python/README.md) - FastMCP high-level library
- [Go README](../go/README.md) - Go implementation with standard libraries
