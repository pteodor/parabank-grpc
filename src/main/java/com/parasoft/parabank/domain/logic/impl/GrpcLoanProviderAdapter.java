package com.parasoft.parabank.domain.logic.impl;

import com.parasoft.parabank.domain.LoanRequest;
import com.parasoft.parabank.domain.LoanResponse;
import com.parasoft.parabank.domain.logic.AdminManager;
import com.parasoft.parabank.domain.logic.AdminParameters;
import com.parasoft.parabank.domain.logic.LoanProvider;

/**
 * Adapter for GrpcLoanProvider that retrieves host and port from admin settings
 */
public class GrpcLoanProviderAdapter implements LoanProvider {
    
    private AdminManager adminManager;
    private GrpcLoanProvider grpcLoanProvider;
    private String currentHost;
    private String currentPort;
    
    public void setAdminManager(AdminManager adminManager) {
        this.adminManager = adminManager;
    }
    
    @Override
    public LoanResponse requestLoan(LoanRequest loanRequest) {
        // Get current settings from admin
        String host = adminManager.getParameter(AdminParameters.GRPC_HOST);
        String portStr = adminManager.getParameter(AdminParameters.GRPC_PORT);
        
        // Use defaults if not set
        if (host == null || host.isEmpty()) {
            host = "localhost";
        }
        if (portStr == null || portStr.isEmpty()) {
            portStr = "50051";
        }
        
        // Recreate provider if settings changed
        if (grpcLoanProvider == null || !host.equals(currentHost) || !portStr.equals(currentPort)) {
            // Shutdown old provider if exists
            if (grpcLoanProvider != null) {
                try {
                    grpcLoanProvider.shutdown();
                } catch (InterruptedException e) {
                    // Log but continue
                    System.err.println("Error shutting down gRPC connection: " + e.getMessage());
                }
            }
            
            // Create new provider with updated settings
            try {
                int port = Integer.parseInt(portStr);
                grpcLoanProvider = new GrpcLoanProvider(host, port);
                currentHost = host;
                currentPort = portStr;
            } catch (NumberFormatException e) {
                throw new RuntimeException("Invalid gRPC port: " + portStr, e);
            }
        }
        
        // Delegate to the actual provider
        return grpcLoanProvider.requestLoan(loanRequest);
    }
    
    /**
     * Cleanup method for shutting down gRPC channel
     */
    public void destroy() {
        if (grpcLoanProvider != null) {
            try {
                grpcLoanProvider.shutdown();
            } catch (InterruptedException e) {
                System.err.println("Error during cleanup: " + e.getMessage());
            }
        }
    }
}
