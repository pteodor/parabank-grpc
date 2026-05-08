# gRPC + Protobuf Integration for Loan Service

This document describes the gRPC + Protobuf integration added to the ParaBank Loan Service.

## Overview

The ParaBank application has been modified to support gRPC + Protobuf for the Loan Service. The implementation allows the application to communicate with a remote gRPC server running on localhost.

## Files Added/Modified

### New Files

1. **src/main/proto/loan_service.proto**
   - Protocol Buffer definition for the Loan Service
   - Defines `LoanRequest` and `LoanResponse` messages
   - Defines `LoanService` RPC service with `RequestLoan` method

2. **src/main/java/com/parasoft/parabank/domain/logic/impl/GrpcLoanProvider.java**
   - gRPC client implementation of the `LoanProvider` interface
   - Connects to gRPC server at `localhost:50051`
   - Handles conversion between domain objects and Protobuf messages

### Modified Files

1. **pom.xml**
   - Added gRPC and Protobuf dependencies
   - Added `protobuf-maven-plugin` for code generation
   - Added `os-maven-plugin` for platform detection

2. **src/main/resources/applicationContext-base.xml**
   - Added `grpcLoanProvider` bean configuration
   - Registered gRPC provider as option in `loanProvider` map

## gRPC Server Configuration

The gRPC client is configured to connect to:
- **Host**: `localhost`
- **Port**: `50051`

You can change these settings in [applicationContext-base.xml](src/main/resources/applicationContext-base.xml) by modifying the `grpcLoanProvider` bean constructor arguments.

## Building the Project

After making these changes, build the project to generate the gRPC stubs from the .proto file:

```bash
mvn clean compile
```

This will generate the following Java classes in `target/generated-sources/protobuf/`:
- `LoanRequest`
- `LoanResponse`
- `LoanServiceGrpc` (with client and server stubs)

## Using the gRPC Loan Provider

To use the gRPC loan provider, set the `loanProvider` parameter to `grpc` in the ParaBank admin settings.

The application will then route all loan requests through the gRPC client to your remote gRPC server.

## Deploying a gRPC Server

You need to deploy a gRPC server that implements the `LoanService` defined in `loan_service.proto`. The server should:

1. Listen on `localhost:50051` (or modify the configuration)
2. Implement the `RequestLoan` RPC method
3. Accept `LoanRequest` messages with:
   - `request_date`: Timestamp of the request
   - `customer_id`: Customer ID (int32)
   - `available_funds`: Available funds as string (for BigDecimal precision)
   - `loan_amount`: Requested loan amount as string
   - `down_payment`: Down payment amount as string

4. Return `LoanResponse` messages with:
   - `response_date`: Timestamp of the response
   - `loan_provider_name`: Name of the loan provider
   - `approved`: Boolean indicating approval status
   - `message`: Optional message (e.g., error message)
   - `account_id`: Account ID if approved (int32)

## Example Server Implementation (Python)

Here's a sample Python gRPC server implementation:

```python
from concurrent import futures
import grpc
import loan_service_pb2
import loan_service_pb2_grpc
from google.protobuf.timestamp_pb2 import Timestamp
import time

class LoanServiceServicer(loan_service_pb2_grpc.LoanServiceServicer):
    def RequestLoan(self, request, context):
        # Simple approval logic based on available funds
        available = float(request.available_funds)
        loan_amount = float(request.loan_amount)
        down_payment = float(request.down_payment)
        
        approved = (available - down_payment) >= (loan_amount - down_payment)
        
        response = loan_service_pb2.LoanResponse()
        response.response_date.GetCurrentTime()
        response.loan_provider_name = "gRPC Loan Provider"
        response.approved = approved
        
        if approved:
            response.account_id = 12345  # Generate actual account ID
        else:
            response.message = "error.insufficient.funds"
            
        return response

def serve():
    server = grpc.server(futures.ThreadPoolExecutor(max_workers=10))
    loan_service_pb2_grpc.add_LoanServiceServicer_to_server(
        LoanServiceServicer(), server)
    server.add_insecure_port('[::]:50051')
    server.start()
    print("gRPC Loan Service started on port 50051")
    server.wait_for_termination()

if __name__ == '__main__':
    serve()
```

## Troubleshooting

**Build fails with protobuf errors:**
- Ensure Maven can download the protoc compiler
- Try running `mvn clean` before `mvn compile`

**Connection refused error:**
- Verify the gRPC server is running on localhost:50051
- Check firewall settings
- Verify the host/port configuration in applicationContext-base.xml

**Generated code not found:**
- Make sure to run `mvn compile` to generate the gRPC stubs
- Check that `target/generated-sources/protobuf/` contains the generated files
- Your IDE may need to refresh/reimport the Maven project

## Dependencies

- gRPC Java: 1.68.2
- Protocol Buffers: 4.29.2
- Java: 17+
