# MCP Chatbots Multi-Language Client Examples

This project demonstrates how easy it is to communicate with MCP (Model Context Protocol) servers across different programming languages. Each implementation showcases how to consume the "chat" MCP tool using idiomatic patterns for Python, Java, and Go.

## Purpose

This is a demonstration/educational project showing how MCP tools can be easily consumed from different programming languages. The project focuses on the "chat" tool, which provides access to various AI models (local and cloud-based) for querying observability data.

Each implementation:
- Is completely self-contained with no shared code
- Uses language-specific best practices and patterns
- Demonstrates the same functionality across languages
- Shows both simple (Python) and manual (Java, Go) approaches to MCP protocol

## Project Structure

```
chatbots-ex/
├── python/                 # Python implementation using FastMCP
│   ├── mcp_client.py
│   ├── pyproject.toml
│   └── README.md
├── java/                   # Java implementation with manual HTTP/JSON-RPC
│   ├── src/main/java/...
│   ├── build.gradle
│   └── README.md
├── go/                     # Go implementation with manual HTTP/JSON-RPC
│   ├── main.go
│   ├── go.mod
│   └── README.md
└── README.md              # This file
```

## Features (All Implementations)

- **Multiple AI Models**:
  - Local Llama models (via vLLM)
  - Anthropic Claude
  - OpenAI GPT
  - Google Gemini

- **Interactive Interface**:
  - Pre-configured sample queries
  - Custom query input
  - Query selection menu

- **MCP Protocol Support**:
  - Server health checks
  - Tool discovery/listing
  - JSON-RPC communication
  - Session management
  - SSE response parsing

- **Security**:
  - Secure API key input (hidden)
  - API key masking in console output
  - Debug mode for troubleshooting
  - No credentials stored

- **Observability Features**:
  - Namespace scoping for Kubernetes queries
  - Cluster metrics and performance analysis
  - Progress logging and iteration tracking

## Quick Start

### Python

```bash
cd python
uv sync
uv run mcp_client.py --model llama
```

**Dependencies:** Python 3.11+, uv, fastmcp, requests

### Java

```bash
cd java
gradle build
gradle run --args="--model llama"
```

**Dependencies:** Java 17+, Gradle 7.0+, Gson

### Go

```bash
cd go
go mod tidy
go run main.go --model llama
```

**Dependencies:** Go 1.21+, golang.org/x/term

## Common Command-Line Options

All implementations support the same command-line interface:

- `--mcp-url <url>`: MCP server URL (default: http://localhost:8085)
- `--model <model>`: AI model to use (llama, anthropic, openai, gemini)
- `--namespace <ns>`: Kubernetes namespace for scoped queries
- `--list-tools`: List all available MCP tools
- `--debug`: Enable debug mode (shows sensitive data like API keys)
- `--help`: Show help message

## Sample Queries

All implementations include these pre-configured sample queries for observability:

1. What is the current CPU usage in the cluster?
2. Any alerts firing?
3. Show me memory usage trends
4. What's the GPU utilization?
5. List all running pods
6. What metrics are available?
7. Analyze cluster performance

You can also enter custom queries at runtime.

## How It Works

Each implementation follows the same workflow:

1. **Health Check**: Verifies the MCP server is running via `/health` endpoint
2. **Session Initialization**: Establishes MCP session and obtains session ID
3. **Tool Discovery** (optional): Lists available MCP tools via JSON-RPC
4. **Query Selection**: Interactive menu to choose from samples or enter custom query
5. **API Key Handling**: Securely prompts for API keys when using cloud models
6. **MCP Communication**: Calls the "chat" tool via JSON-RPC over HTTP
7. **Response Display**: Formats and displays the chatbot response with metadata

## MCP Protocol

All implementations use the MCP JSON-RPC protocol over HTTP:

- **Health Check**: `GET /health`
- **Initialize Session**: `POST /mcp` with `initialize` method
- **List Tools**: `POST /mcp` with `tools/list` method
- **Call Tool**: `POST /mcp` with `tools/call` method

Example JSON-RPC request:
```json
{
  "jsonrpc": "2.0",
  "id": 1,
  "method": "tools/call",
  "params": {
    "name": "chat",
    "arguments": {
      "model_name": "meta-llama/Llama-3.2-3B-Instruct",
      "message": "What is the current CPU usage?",
      "namespace": "default"
    }
  }
}
```

## Implementation Details

### Python
- Uses **FastMCP** client library for simplified MCP communication
- Abstracts MCP protocol details (session management, SSE parsing)
- Modern Python with `uv` for dependency management
- Cleanest and most concise implementation
- See [python/README.md](python/README.md) for details

### Java
- Uses **manual HTTP/JSON-RPC** implementation with standard Java
- Demonstrates explicit session management with `Mcp-Session-Id` header
- Built with Gradle and Gson for JSON processing
- Shows enterprise Java patterns
- SSE (Server-Sent Events) response parsing
- See [java/README.md](java/README.md) for details

### Go
- Uses **manual HTTP/JSON-RPC** with Go standard libraries
- Explicit session management and SSE parsing
- Idiomatic Go patterns and error handling
- Single binary compilation with `go build`
- See [go/README.md](go/README.md) for details

## Prerequisites

You need a running MCP server with the "chat" tool enabled. This could be:
- An observability MCP server (for cluster metrics queries)
- Any MCP server that implements the "chat" tool

The server should be accessible at `http://localhost:8085` (default) or specify a custom URL with `--mcp-url`.

## Security Notes

All implementations:
- Use secure password/API key input (no echo to terminal)
- **Mask API keys** in console output by default
- Use `--debug` flag to show sensitive data for troubleshooting
- Store API keys only in memory temporarily
- Support HTTPS for production MCP servers
- Never commit credentials to source control

## Troubleshooting

### Connection Refused
Ensure your MCP server is running and accessible at the specified URL:
```bash
curl http://localhost:8085/health
```

### Chat Tool Not Found
Verify the 'chat' tool is available by listing tools:
```bash
# Python
uv run mcp_client.py --list-tools

# Java
gradle run --args="--list-tools"

# Go
go run main.go --list-tools
```

### Session Management Issues
All implementations use the `Mcp-Session-Id` header for session management:
- Session ID is obtained from the `initialize` request
- Must be sent in all subsequent requests
- Use `--debug` to see session IDs in output

### Language-Specific Issues
See the README.md in each language subdirectory for specific troubleshooting.

## Learning MCP

This project is ideal for learning MCP protocol because:
- **Three different approaches**: From high-level (Python FastMCP) to low-level (manual Java/Go)
- **Complete examples**: Each implementation is fully functional
- **Real-world use case**: Demonstrates practical chatbot integration
- **Best practices**: Security, error handling, session management

Compare implementations to understand:
- How FastMCP simplifies MCP communication (Python)
- What happens under the hood (Java, Go)
- Session management techniques
- SSE response parsing
- Error handling patterns

## Contributing

This is a demonstration/educational project. Feel free to:
- Report issues or improvements
- Add examples for other languages
- Enhance documentation
- Suggest additional features

## License

This is a demonstration project provided for educational purposes.
