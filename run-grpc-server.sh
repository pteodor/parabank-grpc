#!/bin/bash
# Script to run the gRPC Loan Service Server
# This server listens on port 50051 by default

echo "Starting gRPC Loan Service Server..."
echo ""

# First compile the project to generate gRPC stubs
echo "Compiling project and generating gRPC stubs..."
mvn clean compile
if [ $? -ne 0 ]; then
    echo "Failed to compile project"
    exit 1
fi

echo ""
echo "Starting gRPC server on port 50051..."
echo "Press Ctrl+C to stop the server"
echo ""

# Run the server
mvn exec:java -Dexec.mainClass="com.parasoft.parabank.grpc.server.LoanServiceServer"
