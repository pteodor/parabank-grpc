# Introduction
The ParaBank demo web application and associated web services (SOAP and REST) from Parasoft.

# Build and Install
1. Build the ParaBank application using Maven (`mvn clean install`). After a successful build, deploy the `parabank.war` (located in `/target`) into an Apache Tomcat container.

NOTE: if using the coverage agent when running the functional/manual tests (see below), execute the build using "mvn -Dmaven.test.skip=true clean install jtest:monitor"

* ParaBank uses a built-in HyperSQL database. You must shut down all running instances of **ParaBank** and *HyperSQL* for the build to succeed. Otherwise several tests may fail, since there are a number of ports that are shared between the test instances and the real thing. See [changing default ports](#changing-default-ports).

# MCP AI Loan Advisor

The ParaBank application can delegate loan decisions to an AI via the **Model Context Protocol (MCP)**.  
This adds an **AI Advice** field to the loan confirmation page explaining the decision and offering actionable financial recommendations.

## Prerequisites

### Java / Tomcat
- **Java 17** (Oracle JDK or Zulu OpenJDK recommended)
- **Apache Tomcat 10.1**
- **BouncyCastle JARs** must be in Tomcat's `lib/` directory (not inside the WAR):
  - `bcprov-jdk18on-1.84.jar`
  - `bcpkix-jdk18on-1.84.jar`

### Python (MCP server)
- **Python 3.10+**
- **`mcp` package** (required):
  ```
  pip install "mcp[cli]>=2.0.0"
  ```
- **LLM backend package** (optional — for dynamic AI-generated advice, pick one):
  ```
  pip install openai       # uses GPT-4o-mini; requires OPENAI_API_KEY
  pip install anthropic    # uses Claude;      requires ANTHROPIC_API_KEY
  ```
  Without either package the server falls back to deterministic template-based advice.

A `requirements.txt` is provided in `mcp-server/` for convenience:
```
pip install -r mcp-server/requirements.txt
```

## Steps

1. **Install Python dependencies** (see Prerequisites above).

2. **Set LLM API key** *(optional — skip to use template advice)*:
   ```bat
   :: Windows
   set OPENAI_API_KEY=sk-...          :: GPT-4o-mini
   set ANTHROPIC_API_KEY=sk-ant-...   :: Claude (alternative)
   ```
   ```bash
   # Linux/macOS
   export OPENAI_API_KEY=sk-...
   export ANTHROPIC_API_KEY=sk-ant-...
   ```

3. **Start the MCP server** (must be running before Tomcat processes a loan request):
   ```
   python mcp-server/loan_advisor.py
   ```
   The server listens on `http://0.0.0.0:8090/mcp` by default.  
   The startup banner shows which backend is active:
   ```
   LLM backend:  openai        ← real AI advice
   LLM backend:  none          ← template advice (no API key set)
   ```

4. **Build the app** (skip tests and Cargo plugin to avoid a second embedded Tomcat):
   ```
   mvn install -DskipTests -Dcargo.maven.skip=true
   ```

5. **Deploy** `target/parabank.war` to Tomcat and start Tomcat.

6. **Configure** in the Admin view (`http://localhost:18080/parabank/admin.htm`):
   - Set **LoanProcessor Service Provider Type** to **MCP (AI Advisor)**.
   - Optionally adjust the **MCP Server Endpoint** (default: `http://localhost:8090`).
   - Click **Submit**.

7. **Request a loan** — the *Loan Request Processed* confirmation page will show an **AI Advice** field with personalized financial guidance.

---

# gRPC / protobuf

In order to use gRPC for Loan Service:
1. Run gRPC server run-grpc-server.bat / run-grpc-server.sh script. By default it will start up on port 50051.
2. Run Tomcat with parabank.war deployed.
3. In the Admin view change LoanProcessor Service Provider Type from SOAP to gRPC.

If you want to use SOAVirt with Protobuf Message Format Extension, you will need to rebuild its jar with appropriate .proto files. They are located in src/main/proto directory.

For more details check GRPC_SETUP.md file.

## Apache Tomcat notes
* Java `17` is recommended. Oracle JDK or Zulu OpenJDK is preferred.

* Apache Tomcat `10.1` is recommended.

* To prevent verbose cache warnings in the tomcat log::

 ```text
 Oct 06, 2016 3:53:33 PM org.apache.catalina.webresources.Cache getResource
 WARNING: Unable to add the resource at [/WEB-INF/lib/wss4j-ws-security-stax-2.1.3.jar] to the cache because there was insufficient free space available after evicting expired cache entries - consider increasing the maximum size of the cache
 ```

Add the following to the `<tomcat install>/config/context.xml` make sure to place this block before `</Context>` tag. This setting will provide `100 MB`  for caching:

  ```xml
  <Resources cachingAllowed="true" cacheMaxSize="102400" />
  ```
* To support clean re-deployments of **ParaBank** please add the following to the `<Context>` tag of the `<tomcat install>/config/context.xml`

 ```xml
 <Context antiResourceLocking="true">
 ```

## Changing default ports
HyperSQL listens on the default port number `9001`. This port number can conflict with other instances of HyperSQL and may conflict with certain other applications such as the "Intel(R) Graphics Command Center Service". To change the port number to something else like `9002` , modify the following files located under "src/main/resources" or in a deployed WAR under "WEB-INF/classes":

* **applicationContext-hsqldb.xml**: This file configures HyperSQL. Look for the "hsqldb" bean and its "props". Add the following "prop", giving it the desired port number:

```
<prop key="server.port">9002</prop>
```

* **jdbc.properties**: This file configures the JDBC client connection used by ParaBank. Change "jdbc.url" to include the desired port number:

```
jdbc.url=jdbc:hsqldb:hsql://localhost:9002/parabank
```

* **jdbcBookstore.properties**: This file configures the JDBC client connection used by Bookstore. Change the following properties to include the desired port number:

```
jdbc.bookstoreURL=jdbc:hsqldb:hsql://localhost:9002/bookstore
jdbc.bookstorePort=9002
```

Apache ActiveMQ listens on the default port number `61616`. This port number can conflict with other instances of ActiveMQ. To change the default port number to something else like `61617`, modify the following file located under "src/main/resources" or in a deployed WAR under "WEB-INF/classes":

* **applicationContext-jms.xml**: This file configures ActiveMQ. Modify the port number in the "uri" for the transportConnector:

```
<amq:transportConnector uri="tcp://0.0.0.0:61617?transport.daemon=true" />
```

# Test scripts
* All scripts exist in two flavors (.bat and .sh) for Windows and Linux respectively.
* All scripts should be executed from project directory and require the following Parasoft products (and versions)
** Parasoft DTP 5.3.2
** Parasoft Jtest 10.3.2
** Parasoft SOAtest 9.10.1

Script                                 | Description
-------------------------------------- | -----------
__deploy-jtest-monitor(.sh\|.bat)__    | Deploys the Jtest Monitor package (created using mvn goal jtest:monitor) into directory specified by APP_COVERAGE_DIR in `set-vars(.sh|.bat)`
__jtest-ft-cov(.sh\|.bat)__            | Executes Parasoft Jtest DTP Engine for processing monitored coverage during functional testing with SOAtest
__jtest-mt-cov(.sh\|.bat)__            | Uploads results from manual testing efforts (managed using the Parasoft Coverage Agent Manager) and processing coverage data captured during manual testing
__jtest-sa-ut(.sh\|.bat)__             | Executes Parasoft Jtest DTP Engine for Static Analysis and Unit Testing results/coverage
__jtest-sa-ut-delta(.sh\|.bat)__       | Same operation as `jtest-sa-ut(.sh|.bat)` but used to rescan code based for localized changes - used for demonstration purposes when scanning 'dirty' branch
__set-vars(.sh\|.bat)__                | Utility script called by other scripts to consistently set BUILD_ID and the Project name sent to DTP
__soatest(.sh\|.bat)__                 | Executes Parasoft SOAtest API and Web functional tests (including integration with Jtest DTP Engine for monitoring code coverage)

## Setup
set-vars.(.sh\|.bat): setup JTEST_HOME and SOATEST_HOME environment variable before running any script.
all reports will be stored under target/report/<build ID> directory.
on Windows, 7zip must be installed (default to C:\Program Files\7-zip) to run deploy-jtest-monitor.bat script.
