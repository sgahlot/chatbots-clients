# Python MCP Client

A standalone Python implementation demonstrating how to use the MCP "chat" tool with the FastMCP client library.

## Prerequisites

- Python 3.11 or higher
- uv (for dependency management)
- A running MCP server with the "chat" tool

## Installation

Install dependencies using uv:

```bash
uv sync
```

## Usage

### Basic Usage

Run with default local Llama model:

```bash
uv run mcp_client.py --model llama
```

### Using Cloud AI Models

```bash
# Anthropic Claude
uv run mcp_client.py --model anthropic

# OpenAI GPT
uv run mcp_client.py --model openai

# Google Gemini
uv run mcp_client.py --model gemini
```

### List Available Tools

```bash
uv run mcp_client.py --list-tools
```

### Custom MCP Server URL

```bash
uv run mcp_client.py --model llama --mcp-url https://your-server.com
```

### Debug Mode

Show sensitive data like API keys in output (for troubleshooting):

```bash
uv run mcp_client.py --model anthropic --debug
```

## Command-Line Options

- `--mcp-url`: MCP server URL (default: http://localhost:8085)
- `--model`: AI model to use (llama, anthropic, openai, gemini)
- `--namespace`: Kubernetes namespace for scoped queries
- `--list-tools`: List all available MCP tools
- `--debug`: Enable debug mode (shows sensitive data like API keys)
- `--help`: Show help message

## Dependencies

- `fastmcp>=2.11` - FastMCP client library for MCP protocol
- `requests>=2.32.0` - HTTP library for health checks

## Features

- **FastMCP Integration**: Uses the FastMCP library which handles:
  - MCP protocol details (JSON-RPC)
  - Session management (automatic)
  - SSE response parsing
  - Error handling

- **Interactive Interface**: Choose from sample queries or enter custom questions

- **Secure API Key Handling**:
  - Hidden input (no echo to terminal)
  - Masked in console output by default
  - Use `--debug` to show for troubleshooting

- **Multiple AI Models**: Supports local (Llama) and cloud models (Anthropic, OpenAI, Gemini)

## Implementation Notes

This is the **simplest** implementation among the three languages because FastMCP abstracts away the complexity of MCP protocol communication. The library handles:
- Session initialization and management
- JSON-RPC request/response formatting
- SSE (Server-Sent Events) parsing
- Error handling

Compare with Java and Go implementations to see what FastMCP does behind the scenes!

## Example Session

```bash
$ uv run mcp_client.py --model llama

================================================================================
MCP Chat Tool Client
================================================================================
MCP Server: http://localhost:8085
================================================================================

================================================================================
Select a query to test:
================================================================================
  1. What is the current CPU usage in the cluster?
  2. Any alerts firing?
  3. Show me memory usage trends
  4. What's the GPU utilization?
  5. List all running pods
  6. What metrics are available?
  7. Analyze cluster performance
  8. Enter custom query

Enter your choice (1-8): 1

Selected: What is the current CPU usage in the cluster?

================================================================================
Calling tool: chat
Arguments: {
  "model_name": "meta-llama/Llama-3.2-3B-Instruct",
  "message": "What is the current CPU usage in the cluster?"
}
================================================================================

Chat Response:
   Model: meta-llama/Llama-3.2-3B-Instruct
   Iterations: 3
   Timestamp: 2025-11-22T19:00:00.123456

Response:
--------------------------------------------------------------------------------
The current CPU usage in the cluster is 6.07% with 9.86 cores being used...
--------------------------------------------------------------------------------
```

## Troubleshooting

### ModuleNotFoundError
Make sure you've run `uv sync` to install dependencies.

### Connection Refused
Ensure your MCP server is running:
```bash
curl http://localhost:8085/health
```

### Tool Not Found
List available tools to verify "chat" is present:
```bash
uv run mcp_client.py --list-tools
```

## See Also

- [Main README](../README.md) - Overview of all implementations
- [Java README](../java/README.md) - Manual HTTP/JSON-RPC implementation
- [Go README](../go/README.md) - Go implementation with standard libraries
