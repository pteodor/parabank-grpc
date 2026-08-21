#!/usr/bin/env python3
"""
ParaBank Loan Advisor MCP Server

A Model Context Protocol (MCP) server that provides AI-powered financial advice
for loan decisions. The server exposes a single tool `get_loan_advice` that
dynamically explains risks related to loan terms, or advises on improving
a denied loan application.

Transport: streamable-http (default port 8090)

LLM Integration (optional):
  - Set OPENAI_API_KEY env var to use GPT-4o-mini
  - Set ANTHROPIC_API_KEY env var to use Claude
  - Without an API key, template-based advice is generated locally

Usage:
  python loan_advisor.py [--host HOST] [--port PORT]
"""

import argparse
import os

from mcp.server.mcpserver import MCPServer

mcp = MCPServer("ParaBank Loan Advisor")


@mcp.tool()
def get_loan_advice(
    loan_amount: float,
    down_payment: float,
    available_funds: float,
    approved: bool,
) -> str:
    """
    Generate personalized financial advice for a loan decision.

    Analyzes the loan terms and account balance to provide actionable insights:
    - For approved loans: explains risks, down payment quality, and management tips
    - For denied loans: explains the reason for denial and steps to improve

    Args:
        loan_amount: The requested loan amount in US dollars
        down_payment: The customer's down payment amount in US dollars
        available_funds: The customer's current account balance in US dollars
        approved: True if the loan was approved, False if denied

    Returns:
        A concise (2-4 sentences) financial advice text tailored to the decision
    """
    openai_key = os.environ.get("OPENAI_API_KEY")
    anthropic_key = os.environ.get("ANTHROPIC_API_KEY")

    if openai_key:
        return _get_openai_advice(loan_amount, down_payment, available_funds, approved, openai_key)
    elif anthropic_key:
        return _get_anthropic_advice(loan_amount, down_payment, available_funds, approved, anthropic_key)
    else:
        return _get_template_advice(loan_amount, down_payment, available_funds, approved)


def _get_template_advice(
    loan_amount: float,
    down_payment: float,
    available_funds: float,
    approved: bool,
) -> str:
    """Generate rule-based financial advice without an LLM."""
    down_pct = (down_payment / loan_amount * 100) if loan_amount > 0 else 0
    debt_ratio = (loan_amount / available_funds) if available_funds > 0 else float("inf")

    if approved:
        parts = [f"Congratulations! Your ${loan_amount:,.2f} loan has been approved."]

        if down_pct >= 20:
            parts.append(
                f"Your {down_pct:.1f}% down payment (${down_payment:,.2f}) is excellent — "
                "it significantly reduces your interest costs and monthly payments."
            )
        elif down_pct >= 10:
            parts.append(
                f"Your {down_pct:.1f}% down payment is solid. "
                "Consider making extra principal payments early to reduce your total interest paid."
            )
        else:
            parts.append(
                f"Your down payment of {down_pct:.1f}% is on the lower side. "
                "Be prepared for higher monthly payments and consider building equity quickly "
                "through extra principal payments."
            )

        if debt_ratio > 5:
            parts.append(
                "Your loan is significantly larger than your current balance — "
                "ensure you maintain a separate emergency fund of 3-6 months of expenses."
            )
        else:
            parts.append("Set up automatic payments to protect your credit score and avoid late fees.")
    else:
        parts = [f"Your application for a ${loan_amount:,.2f} loan has been declined."]

        if available_funds < down_payment:
            shortfall = down_payment - available_funds
            parts.append(
                f"Your available balance (${available_funds:,.2f}) does not cover the required "
                f"down payment (${down_payment:,.2f}). You need ${shortfall:,.2f} more in savings."
            )
        elif down_pct < 10:
            parts.append(
                f"Your down payment of {down_pct:.1f}% is below the minimum threshold. "
                f"Try saving for a down payment of at least 10–20% of the loan amount."
            )
        else:
            parts.append(
                "Based on the ratio of the loan to your available funds, "
                "the application did not meet the lending criteria at this time."
            )

        parts.append(
            "To strengthen a future application: increase your savings, reduce outstanding debts, "
            "consider a smaller loan amount, and consult with a financial advisor for a personalized plan."
        )

    return " ".join(parts)


def _build_prompt(
    loan_amount: float,
    down_payment: float,
    available_funds: float,
    approved: bool,
) -> str:
    status = "approved" if approved else "denied"
    action = (
        "Briefly explain the key financial risks and 1-2 actionable tips for responsibly managing this loan."
        if approved
        else "Briefly explain why the application was likely denied and give 2-3 specific steps to improve eligibility."
    )
    return (
        f"A bank loan application was {status}. "
        f"Loan amount: ${loan_amount:,.2f}. "
        f"Down payment: ${down_payment:,.2f} ({(down_payment/loan_amount*100) if loan_amount else 0:.1f}%). "
        f"Customer's available account balance: ${available_funds:,.2f}. "
        f"{action} "
        f"Keep the response to 2-4 sentences, plain language, no bullet points."
    )


def _get_openai_advice(
    loan_amount: float,
    down_payment: float,
    available_funds: float,
    approved: bool,
    api_key: str,
) -> str:
    """Generate advice using OpenAI GPT-4o-mini."""
    try:
        from openai import OpenAI

        client = OpenAI(api_key=api_key)
        response = client.chat.completions.create(
            model="gpt-4o-mini",
            messages=[{"role": "user", "content": _build_prompt(loan_amount, down_payment, available_funds, approved)}],
            max_tokens=220,
            temperature=0.7,
        )
        return response.choices[0].message.content.strip()
    except Exception as e:
        print(f"OpenAI error: {e}. Falling back to template advice.")
        return _get_template_advice(loan_amount, down_payment, available_funds, approved)


def _get_anthropic_advice(
    loan_amount: float,
    down_payment: float,
    available_funds: float,
    approved: bool,
    api_key: str,
) -> str:
    """Generate advice using Anthropic Claude."""
    try:
        import anthropic

        client = anthropic.Anthropic(api_key=api_key)
        message = client.messages.create(
            model="claude-3-5-haiku-latest",
            max_tokens=220,
            messages=[{"role": "user", "content": _build_prompt(loan_amount, down_payment, available_funds, approved)}],
        )
        return message.content[0].text.strip()
    except Exception as e:
        print(f"Anthropic error: {e}. Falling back to template advice.")
        return _get_template_advice(loan_amount, down_payment, available_funds, approved)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="ParaBank Loan Advisor MCP Server")
    parser.add_argument("--host", default="0.0.0.0", help="Host to bind to (default: 0.0.0.0)")
    parser.add_argument("--port", type=int, default=8090, help="Port to listen on (default: 8090)")
    args = parser.parse_args()

    llm_info = "none (using template advice)"
    if os.environ.get("OPENAI_API_KEY"):
        llm_info = "OpenAI GPT-4o-mini"
    elif os.environ.get("ANTHROPIC_API_KEY"):
        llm_info = "Anthropic Claude"

    print(f"Starting ParaBank Loan Advisor MCP Server")
    print(f"  Listening on: http://{args.host}:{args.port}/mcp")
    print(f"  LLM backend:  {llm_info}")
    print(f"  Tool:         get_loan_advice")
    print()

    mcp.run(transport="streamable-http", host=args.host, port=args.port)
