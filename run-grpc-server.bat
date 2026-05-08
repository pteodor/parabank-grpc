@echo off
REM Script to run the gRPC Loan Service Server
REM This server listens on port 50051 by default

echo Starting gRPC Loan Service Server...
echo.

REM First compile the project to generate gRPC stubs
echo Compiling project and generating gRPC stubs...
call mvn clean compile
if errorlevel 1 (
    echo Failed to compile project
    pause
    exit /b 1
)

echo.
echo Starting gRPC server on port 50051...
echo Press Ctrl+C to stop the server
echo.

REM Run the server
mvn exec:java -Dexec.mainClass="com.parasoft.parabank.grpc.server.LoanServiceServer"
