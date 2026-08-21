# ParaBank Loan Advisor MCP Server

A [Model Context Protocol (MCP)](https://modelcontextprotocol.io) server that provides AI-powered financial advice for loan decisions made by ParaBank.

## Overview

This server exposes a single MCP tool — `get_loan_advice` — that dynamically generates personalized financial advice based on loan parameters and the approval outcome.

| Parameter | Description |
|---|---|
| `loan_amount` | Requested loan amount (USD) |
| `down_payment` | Down payment amount (USD) |
| `available_funds` | Customer's current account balance (USD) |
| `approved` | `true` = loan approved, `false` = denied |

**Approved loans:** explains risks, down-payment quality, and management tips.  
**Denied loans:** explains the likely reason and concrete steps to improve eligibility.

## Requirements

- Python 3.10+
- `mcp[cli]` package

## Setup

```bash
cd mcp-server

# Create and activate a virtual environment (recommended)
python -m venv .venv
.venv\Scripts\activate      # Windows
# source .venv/bin/activate # Linux/macOS

pip install -r requirements.txt
```

### Optional: LLM Backend

Without an API key the server uses template-based advice (no external calls).

```bash
# For GPT-4o-mini:
pip install openai
set OPENAI_API_KEY=sk-...        # Windows
# export OPENAI_API_KEY=sk-...   # Linux/macOS

# For Claude:
pip install anthropic
set ANTHROPIC_API_KEY=sk-ant-... # Windows
```

## Running

```bash
python loan_advisor.py
# Listens on http://0.0.0.0:8090/mcp/

python loan_advisor.py --host localhost --port 8090
```

## ParaBank Integration

1. Start this server before starting ParaBank.
2. In the ParaBank **Admin** page, set **Loan Provider Type** to **MCP (AI Advisor)**.
3. Set the **MCP Server Endpoint** to `http://localhost:8090` (or wherever the server runs).
4. Submit a loan request — the **Loan Request Processed** page will show an **AI Advice** field.

## MCP Endpoint

- **URL:** `http://<host>:<port>/mcp`
- **Transport:** Streamable HTTP (JSON-RPC 2.0)
- **Tool:** `get_loan_advice`
