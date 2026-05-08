package com.parasoft.parabank.grpc.server;

import com.parasoft.parabank.grpc.LoanRequest;
import com.parasoft.parabank.grpc.LoanResponse;
import com.parasoft.parabank.grpc.LoanServiceGrpc;

import com.google.protobuf.Timestamp;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.stub.StreamObserver;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * Example gRPC Loan Service Server Implementation
 * 
 * This is a standalone server that implements the Loan Service using gRPC.
 * It can be run independently to test the gRPC integration.
 * 
 * To run this server:
 * 1. Compile the project with: mvn clean compile
 * 2. Run: mvn exec:java -Dexec.mainClass="com.parasoft.parabank.grpc.server.LoanServiceServer"
 */
public class LoanServiceServer {
    private static final Logger logger = Logger.getLogger(LoanServiceServer.class.getName());
    
    private Server server;
    private final int port;
    
    public LoanServiceServer(int port) {
        this.port = port;
    }
    
    /**
     * Start the gRPC server
     */
    public void start() throws IOException {
        server = ServerBuilder.forPort(port)
                .addService(new LoanServiceImpl())
                .build()
                .start();
        
        logger.info("gRPC Loan Service Server started, listening on port " + port);
        
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.err.println("Shutting down gRPC server since JVM is shutting down");
            try {
                LoanServiceServer.this.stop();
            } catch (InterruptedException e) {
                e.printStackTrace(System.err);
            }
            System.err.println("Server shut down");
        }));
    }
    
    /**
     * Stop the gRPC server
     */
    public void stop() throws InterruptedException {
        if (server != null) {
            server.shutdown().awaitTermination(30, TimeUnit.SECONDS);
        }
    }
    
    /**
     * Await termination on the main thread
     */
    public void blockUntilShutdown() throws InterruptedException {
        if (server != null) {
            server.awaitTermination();
        }
    }
    
    /**
     * Main method to start the server
     */
    public static void main(String[] args) throws IOException, InterruptedException {
        int port = 50051; // Default gRPC port
        
        // Allow port to be specified via command line argument
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }
        
        final LoanServiceServer server = new LoanServiceServer(port);
        server.start();
        server.blockUntilShutdown();
    }
    
    /**
     * Implementation of the LoanService gRPC service
     */
    static class LoanServiceImpl extends LoanServiceGrpc.LoanServiceImplBase {
        
        @Override
        public void requestLoan(LoanRequest request, StreamObserver<LoanResponse> responseObserver) {
            logger.info("Received loan request for customer: " + request.getCustomerId());
            
            // Process the loan request
            LoanResponse response = processLoanRequest(request);
            
            // Send the response back to the client
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            
            logger.info("Loan request processed. Approved: " + response.getApproved());
        }
        
        /**
         * Process the loan request and determine approval
         * 
         * This is a simple implementation that approves loans based on available funds.
         * You can customize this logic based on your requirements.
         */
        private LoanResponse processLoanRequest(LoanRequest request) {
            LoanResponse.Builder responseBuilder = LoanResponse.newBuilder();
            
            try {
                // Parse the BigDecimal values from strings
                BigDecimal availableFunds = new BigDecimal(request.getAvailableFunds());
                BigDecimal loanAmount = new BigDecimal(request.getLoanAmount());
                BigDecimal downPayment = new BigDecimal(request.getDownPayment());
                
                // Calculate remaining funds after down payment
                BigDecimal remainingFunds = availableFunds.subtract(downPayment);
                BigDecimal loanBalance = loanAmount.subtract(downPayment);
                
                // Set response timestamp
                Instant now = Instant.now();
                Timestamp timestamp = Timestamp.newBuilder()
                        .setSeconds(now.getEpochSecond())
                        .setNanos(now.getNano())
                        .build();
                responseBuilder.setResponseDate(timestamp);
                
                // Set loan provider name
                responseBuilder.setLoanProviderName("gRPC Loan Service");
                
                // Loan approval logic: approve if remaining funds >= loan balance
                boolean approved = remainingFunds.compareTo(loanBalance) >= 0;
                responseBuilder.setApproved(approved);
                
                if (approved) {
                    // Generate a simple account ID (in production, this would come from a database)
                    int accountId = generateAccountId();
                    responseBuilder.setAccountId(accountId);
                    logger.info("Loan approved. Account ID: " + accountId);
                } else {
                    // Set error message if not approved
                    responseBuilder.setMessage("error.insufficient.funds");
                    logger.info("Loan denied: insufficient funds");
                }
                
            } catch (NumberFormatException e) {
                // Handle invalid number format
                responseBuilder.setApproved(false);
                responseBuilder.setMessage("error.invalid.amount");
                logger.warning("Invalid amount format in loan request: " + e.getMessage());
            }
            
            return responseBuilder.build();
        }
        
        private int generateAccountId() {
            Random random = new Random();
            return 10000 + random.nextInt(90000);
        }
    }
}
