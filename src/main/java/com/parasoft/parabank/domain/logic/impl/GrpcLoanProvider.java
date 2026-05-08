package com.parasoft.parabank.domain.logic.impl;

import java.util.Date;
import java.util.concurrent.TimeUnit;

import com.google.protobuf.Timestamp;
import com.parasoft.parabank.domain.LoanRequest;
import com.parasoft.parabank.domain.LoanResponse;
import com.parasoft.parabank.domain.logic.LoanProvider;
import com.parasoft.parabank.grpc.LoanServiceGrpc;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;

/**
 * gRPC-based implementation of LoanProvider that connects to a remote gRPC Loan Service
 */
public class GrpcLoanProvider implements LoanProvider {
    
    private final ManagedChannel channel;
    private final LoanServiceGrpc.LoanServiceBlockingStub blockingStub;
    
    /**
     * Construct client for accessing LoanService server at {@code host:port}.
     *
     * @param host the gRPC server host
     * @param port the gRPC server port
     */
    public GrpcLoanProvider(String host, int port) {
        this(ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .build());
    }
    
    /**
     * Construct client for accessing LoanService server using the existing channel.
     */
    public GrpcLoanProvider(ManagedChannel channel) {
        this.channel = channel;
        this.blockingStub = LoanServiceGrpc.newBlockingStub(channel);
    }
    
    /**
     * Shutdown the gRPC channel
     */
    public void shutdown() throws InterruptedException {
        channel.shutdown().awaitTermination(5, TimeUnit.SECONDS);
    }
    
    @Override
    public LoanResponse requestLoan(LoanRequest loanRequest) {
        // Convert domain LoanRequest to Protobuf LoanRequest
        com.parasoft.parabank.grpc.LoanRequest grpcRequest = convertToGrpcRequest(loanRequest);
        
        try {
            // Make gRPC call
            com.parasoft.parabank.grpc.LoanResponse grpcResponse = blockingStub.requestLoan(grpcRequest);
            
            // Convert Protobuf LoanResponse to domain LoanResponse
            return convertToDomainResponse(grpcResponse);
        } catch (StatusRuntimeException e) {
            // Handle gRPC errors
            throw new RuntimeException("gRPC call failed: " + e.getStatus(), e);
        }
    }
    
    /**
     * Convert domain LoanRequest to Protobuf LoanRequest
     */
    private com.parasoft.parabank.grpc.LoanRequest convertToGrpcRequest(LoanRequest domainRequest) {
        com.parasoft.parabank.grpc.LoanRequest.Builder builder = 
            com.parasoft.parabank.grpc.LoanRequest.newBuilder();
        
        // Convert request date
        if (domainRequest.getRequestDate() != null) {
            builder.setRequestDate(convertToTimestamp(domainRequest.getRequestDate()));
        }
        
        // Set customer ID
        builder.setCustomerId(domainRequest.getCustomerId());
        
        // Convert BigDecimal values to String to preserve precision
        if (domainRequest.getAvailableFunds() != null) {
            builder.setAvailableFunds(domainRequest.getAvailableFunds().toString());
        }
        
        if (domainRequest.getLoanAmount() != null) {
            builder.setLoanAmount(domainRequest.getLoanAmount().toString());
        }
        
        if (domainRequest.getDownPayment() != null) {
            builder.setDownPayment(domainRequest.getDownPayment().toString());
        }
        
        return builder.build();
    }
    
    /**
     * Convert Protobuf LoanResponse to domain LoanResponse
     */
    private LoanResponse convertToDomainResponse(com.parasoft.parabank.grpc.LoanResponse grpcResponse) {
        LoanResponse domainResponse = new LoanResponse();
        
        // Convert response date
        if (grpcResponse.hasResponseDate()) {
            domainResponse.setResponseDate(convertToDate(grpcResponse.getResponseDate()));
        }
        
        // Set loan provider name
        if (grpcResponse.getLoanProviderName() != null && !grpcResponse.getLoanProviderName().isEmpty()) {
            domainResponse.setLoanProviderName(grpcResponse.getLoanProviderName());
        }
        
        // Set approval status
        domainResponse.setApproved(grpcResponse.getApproved());
        
        // Set message (if any)
        if (grpcResponse.getMessage() != null && !grpcResponse.getMessage().isEmpty()) {
            domainResponse.setMessage(grpcResponse.getMessage());
        }
        
        // Set account ID
        if (grpcResponse.getAccountId() != 0) {
            domainResponse.setAccountId(grpcResponse.getAccountId());
        }
        
        return domainResponse;
    }
    
    /**
     * Convert Java Date to Protobuf Timestamp
     */
    private Timestamp convertToTimestamp(Date date) {
        long millis = date.getTime();
        return Timestamp.newBuilder()
                .setSeconds(millis / 1000)
                .setNanos((int) ((millis % 1000) * 1000000))
                .build();
    }
    
    /**
     * Convert Protobuf Timestamp to Java Date
     */
    private Date convertToDate(Timestamp timestamp) {
        return new Date(timestamp.getSeconds() * 1000 + timestamp.getNanos() / 1000000);
    }
}
