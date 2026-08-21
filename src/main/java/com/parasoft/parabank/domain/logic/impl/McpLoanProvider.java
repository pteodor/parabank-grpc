package com.parasoft.parabank.domain.logic.impl;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.parasoft.parabank.domain.LoanRequest;
import com.parasoft.parabank.domain.LoanResponse;
import com.parasoft.parabank.domain.logic.AdminManager;
import com.parasoft.parabank.domain.logic.AdminParameters;
import com.parasoft.parabank.domain.logic.LoanProvider;

/**
 * MCP-based LoanProvider that uses an MCP AI server to augment loan decisions
 * with intelligent financial advice.
 *
 * The loan approval decision is delegated to the configured inner loan provider
 * (local processor), while the MCP server provides dynamic AI-generated advice
 * explaining the decision and offering actionable recommendations.
 */
public class McpLoanProvider implements LoanProvider {

    private static final Logger log = LoggerFactory.getLogger(McpLoanProvider.class);
    private static final String DEFAULT_MCP_ENDPOINT = "http://localhost:8090";
    private static final String MCP_PROVIDER_NAME = "MCP AI Loan Advisor";

    private LoanProvider innerLoanProvider;
    private AdminManager adminManager;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public void setInnerLoanProvider(final LoanProvider innerLoanProvider) {
        this.innerLoanProvider = innerLoanProvider;
    }

    public void setAdminManager(final AdminManager adminManager) {
        this.adminManager = adminManager;
    }

    @Override
    public LoanResponse requestLoan(final LoanRequest loanRequest) {
        // Get loan decision from inner provider (local processor)
        final LoanResponse response = innerLoanProvider.requestLoan(loanRequest);
        response.setLoanProviderName(MCP_PROVIDER_NAME);

        // Augment with AI advice from MCP server
        // Pre-set a fallback so aiAdvice is always non-null even if an unexpected error occurs
        response.setAiAdvice("AI advice temporarily unavailable. Please contact your loan officer.");
        try {
            final String advice = callMcpForAdvice(loanRequest, response);
            if (advice != null && !advice.isEmpty()) {
                response.setAiAdvice(advice);
            }
        } catch (final Throwable e) {
            log.warn("Failed to get AI advice from MCP server: {}", e.getMessage());
            // fallback already set above
        }

        return response;
    }

    private String callMcpForAdvice(final LoanRequest loanRequest, final LoanResponse loanResponse) throws Exception {
        String endpoint = adminManager.getParameter(AdminParameters.MCP_ENDPOINT);
        if (endpoint == null || endpoint.trim().isEmpty()) {
            endpoint = DEFAULT_MCP_ENDPOINT;
        }
        final String baseUrl = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
        final String mcpUrl = baseUrl + "/mcp";

        // Step 1: Initialize MCP session
        final String sessionId = initializeMcpSession(mcpUrl);

        // Step 2: Call the get_loan_advice tool
        return callLoanAdviceTool(mcpUrl, sessionId, loanRequest, loanResponse);
    }

    private String initializeMcpSession(final String mcpUrl) throws Exception {
        final ObjectNode initRequest = objectMapper.createObjectNode();
        initRequest.put("jsonrpc", "2.0");
        initRequest.put("id", 1);
        initRequest.put("method", "initialize");
        final ObjectNode params = initRequest.putObject("params");
        params.put("protocolVersion", "2024-11-05");
        params.putObject("capabilities");
        final ObjectNode clientInfo = params.putObject("clientInfo");
        clientInfo.put("name", "ParaBank MCP Client");
        clientInfo.put("version", "1.0.0");

        final HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(mcpUrl))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(initRequest)))
                .timeout(Duration.ofSeconds(15))
                .build();

        final HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        return response.headers().firstValue("Mcp-Session-Id").orElse(null);
    }

    private String callLoanAdviceTool(final String mcpUrl, final String sessionId,
            final LoanRequest loanRequest, final LoanResponse loanResponse) throws Exception {

        final ObjectNode toolCallRequest = objectMapper.createObjectNode();
        toolCallRequest.put("jsonrpc", "2.0");
        toolCallRequest.put("id", 2);
        toolCallRequest.put("method", "tools/call");
        final ObjectNode params = toolCallRequest.putObject("params");
        params.put("name", "get_loan_advice");
        final ObjectNode arguments = params.putObject("arguments");
        arguments.put("loan_amount", loanRequest.getLoanAmount().doubleValue());
        arguments.put("down_payment", loanRequest.getDownPayment().doubleValue());
        arguments.put("available_funds", loanRequest.getAvailableFunds().doubleValue());
        arguments.put("approved", loanResponse.isApproved());

        final HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(mcpUrl))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(toolCallRequest)))
                .timeout(Duration.ofSeconds(30));

        if (sessionId != null) {
            requestBuilder.header("Mcp-Session-Id", sessionId);
        }

        final HttpResponse<String> response = httpClient.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
        String body = response.body();

        // Handle SSE format if the server returns it
        if (body != null && (body.startsWith("data:") || body.startsWith("event:") || body.contains("\ndata:"))) {
            body = extractJsonFromSse(body);
        }

        return extractAdviceText(body);
    }

    private String extractJsonFromSse(final String sseBody) {
        final StringBuilder jsonBuilder = new StringBuilder();
        for (final String line : sseBody.split("\n")) {
            if (line.startsWith("data: ")) {
                final String data = line.substring(6).trim();
                if (!data.isEmpty() && !"[DONE]".equals(data)) {
                    jsonBuilder.append(data);
                }
            }
        }
        return jsonBuilder.toString();
    }

    private String extractAdviceText(final String responseBody) {
        try {
            final JsonNode jsonResponse = objectMapper.readTree(responseBody);
            final JsonNode result = jsonResponse.get("result");
            if (result != null && result.has("content")) {
                final JsonNode content = result.get("content");
                if (content.isArray() && content.size() > 0) {
                    final JsonNode firstContent = content.get(0);
                    if (firstContent.has("text")) {
                        return firstContent.get("text").asText();
                    }
                }
            }
            // Check for error
            final JsonNode error = jsonResponse.get("error");
            if (error != null) {
                log.warn("MCP server returned error: {}", error.toString());
            }
        } catch (final Exception e) {
            log.warn("Failed to parse MCP response: {}", e.getMessage());
        }
        return "AI advice could not be retrieved at this time.";
    }
}
