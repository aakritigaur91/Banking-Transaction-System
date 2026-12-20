# Multi-Threaded Banking Transaction Processing System

A full-stack banking transaction processing application
built using Java, Spring Boot, JDBC and MySQL.

The system demonstrates concurrent financial transaction
processing, database consistency, idempotency, audit
logging, SQL reporting and performance benchmarking.

## Features

### Banking Operations

- Deposit funds
- Withdraw funds
- Transfer funds between accounts
- Account status and balance validation
- Insufficient balance prevention
- Duplicate transaction prevention
- Transaction history
- Audit and failure tracking

### Concurrency

- Fixed-size worker thread pool
- Bounded transaction queue
- Submission backpressure
- Database row-level locking
- Deterministic account lock ordering
- Explicit JDBC transaction management
- Commit and rollback handling

### Web Dashboard

- Database statistics
- Customer account information
- Interactive transaction forms
- Recent transaction history
- Multithreaded transaction simulator
- Performance benchmark visualization

## Technology Stack

| Technology | Purpose |
|---|---|
| Java 21 | Core application |
| Spring Boot | REST API and web server |
| JDBC | Database connectivity |
| MySQL 8.0 | Relational database |
| Maven | Build and dependency management |
| HTML | Frontend structure |
| CSS | Frontend styling |
| JavaScript | Frontend functionality |
| SLF4J and Logback | Structured logging |
| JUnit 5 | Automated testing |
| Git and GitHub | Version control |

## Project Structure

```text
Banking-Transaction-System/
├── src/
│   ├── main/
│   │   ├── java/com/banking/
│   │   │   ├── concurrent/
│   │   │   ├── controller/
│   │   │   ├── dao/
│   │   │   ├── database/
│   │   │   ├── model/
│   │   │   ├── service/
│   │   │   ├── simulator/
│   │   │   └── BankingApplication.java
│   │   └── resources/
│   │       ├── static/
│   │       │   ├── index.html
│   │       │   ├── styles.css
│   │       │   └── app.js
│   │       ├── application.properties
│   │       └── logback.xml
│   └── test/
│       └── java/com/banking/
├── docs/
│   ├── ER_DIAGRAM.md
│   ├── ARCHITECTURE.md
│   ├── DESIGN_DOCUMENT.md
│   └── PERFORMANCE_ANALYSIS.md
├── database_setup.sql
├── seed_data.sql
├── reporting_queries.sql
├── benchmark_results.csv
├── pom.xml
├── .gitignore
└── README.md
```

## Prerequisites

- Java Development Kit 21
- Apache Maven
- MySQL Server 8.0.16 or later in the 8.0 series
- MySQL Workbench or MySQL command-line client
- Git
- Modern web browser

## Installation and Setup

### 1. Clone the Repository

```bash
git clone https://github.com/aakritigaur91/Banking-Transaction-System.git
cd Banking-Transaction-System
```

### 2. Create the Database

Open MySQL Workbench and execute:

1. database_setup.sql
2. seed_data.sql

The scripts create the banking_system database and
populate it with synthetic customer and account records.

Execute the seed script only against a fresh database.

### 3. Configure Database Credentials

The default database configuration is:

| Property | Value |
|---|---|
| Host | localhost |
| Port | 3306 |
| Database | banking_system |
| Username | root |

The database password is supplied using the DB_PASSWORD
environment variable.

Windows PowerShell:

```powershell
$env:DB_PASSWORD = Read-Host "Enter MySQL password"
```

Linux or macOS:

```bash
read -rs DB_PASSWORD
export DB_PASSWORD
```

Do not commit database passwords to the repository.

When running through IntelliJ IDEA, configure DB_PASSWORD
in the application Run Configuration environment variables.

### 4. Build the Application

```bash
mvn clean package -DskipTests
```

The test database must be configured separately before
executing the complete integration test suite.

### 5. Run the Application

```bash
mvn spring-boot:run
```

Alternatively, run BankingApplication.java through
IntelliJ IDEA.

### 6. Open the Dashboard

Navigate to:

http://127.0.0.1:8081/

The frontend and REST APIs are served by the same
Spring Boot application.

## REST API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | /api/health | Application health |
| GET | /api/dashboard/stats | Dashboard statistics |
| GET | /api/accounts | List bank accounts |
| GET | /api/transactions | Recent transactions |
| POST | /api/transactions | Process transaction |
| POST | /api/simulation/start | Start simulation |
| GET | /api/simulation/status | Simulation results |

### Example Deposit Request

POST /api/transactions

Content-Type: application/json

```json
{
    "transactionId": "550e8400-e29b-41d4-a716-446655440000",
    "transactionType": "DEPOSIT",
    "sourceAccountId": null,
    "destinationAccountId": 1,
    "amount": 500.00
}
```

Use a new transaction ID for each independent operation.
Reuse the original ID and payload when retrying an
unconfirmed request.

## Database Design

The database contains six tables:

| Table | Purpose |
|---|---|
| CUSTOMER | Customer information |
| ACCOUNT | Account balances and status |
| TRANSACTION | Financial transaction records |
| TRANSACTION_AUDIT | Transaction audit events |
| FAILED_TRANSACTION | Failure categories and reasons |
| REJECTED_REQUEST | Invalid request records |

Refer to [ER Diagram](docs/ER_DIAGRAM.md) for the
complete database relationship model.

## Multithreaded Simulation

The dashboard supports the following worker configurations:

- 1 worker
- 5 workers
- 10 workers
- 20 workers

The transaction count can range from 1 to 50,000.

Simulations run asynchronously and display:

- Total transactions
- Successful transactions
- Unsuccessful transactions
- Execution errors
- Execution duration
- Throughput
- Success rate

Dashboard simulations modify demo accounts 1 and 2.

## Performance Benchmark

A controlled benchmark was performed using 50,000
transactions per worker configuration.

| Workers | Transactions | Duration (s) | Throughput (tx/s) | Success Rate |
|---:|---:|---:|---:|---:|
| 1 | 50000 | 1402.766 | 35.64 | 100% |
| 5 | 50000 | 495.070 | 101.00 | 100% |
| 10 | 50000 | 543.752 | 91.95 | 100% |
| 20 | 50000 | 495.872 | 100.83 | 100% |

### Key Results

- Total benchmark transactions: 200,000
- Successful benchmark transactions: 200,000
- Execution errors: 0
- Highest measured throughput: 101 transactions/second
- Best measured speedup: approximately 2.83x
- Execution time reduction: approximately 64.7%
- Aggregate balance verification: Passed

Five workers achieved the best measured throughput
for this particular workload.

See [Performance Analysis](docs/PERFORMANCE_ANALYSIS.md)
and [Benchmark Results](benchmark_results.csv).

## Test and Benchmark Database Setup

The project uses separate databases to isolate application
data, automated testing and performance benchmarking.

### Test Database

1. Create a database named banking_system_test.
2. Open a temporary copy of database_setup.sql.
3. Replace banking_system with banking_system_test.
4. Execute the modified script.
5. Open a temporary copy of seed_data.sql.
6. Replace banking_system with banking_system_test.
7. Execute the modified seed script.

The MySQL user must have permission to create and drop
triggers because the rollback integration test uses a
temporary database trigger.

### Benchmark Database

1. Create a database named banking_system_benchmark.
2. Open a temporary copy of database_setup.sql.
3. Replace banking_system with banking_system_benchmark.
4. Execute the modified script.
5. Open a temporary copy of seed_data.sql.
6. Replace banking_system with banking_system_benchmark.
7. Execute the modified seed script.

Run BenchmarkRunner.java from:

    src/main/java/com/banking/simulator/BenchmarkRunner.java

Configure the DB_PASSWORD environment variable before
running the benchmark.

The benchmark runner resets transaction records and
participating account balances in the benchmark database.

Results are written to benchmark_results.csv.

A complete benchmark may take approximately 49 minutes
based on the original testing environment.

Do not run the benchmark against the main application
database.


## Testing

The project includes JUnit 5 tests for transaction
generation, banking operations, idempotency, concurrency
and rollback behavior.

Database integration tests require a separate database
named banking_system_test.

The integration tests reset transaction data and
participating account balances in the test database.

Never configure integration tests to use a database
containing important financial data.

After configuring the test database and DB_PASSWORD:

```bash
mvn clean test
```

## SQL Reporting

The reporting_queries.sql file contains queries for:

1. Top accounts by transaction activity.
2. Failure and rejection categories.
3. Daily transaction totals by operation.
4. Accounts exceeding a transaction count threshold.
5. Customer transaction history.

Query execution plans and indexing observations are
documented in the performance analysis.

## Logging

Structured transaction logs are generated using
SLF4J and Logback.

Default log location:

    logs/banking.log

Logs contain transaction identifiers, operation types,
account identifiers, thread names, processing results,
execution durations and error categories.

Generated logs are excluded from version control.

## Documentation

- [System Architecture](docs/ARCHITECTURE.md)
- [Entity Relationship Diagram](docs/ER_DIAGRAM.md)
- [Technical Design Document](docs/DESIGN_DOCUMENT.md)
- [Performance Analysis](docs/PERFORMANCE_ANALYSIS.md)

## Assumptions and Limitations

- The application is intended for educational use.
- Monetary values use two decimal places.
- A single MySQL server is used.
- Demo accounts are created through seed data.
- Authentication and authorization are not implemented.
- The application is accessible through localhost only.
- JDBC connection pooling is not implemented.
- Benchmark results are specific to the measured workload.
- Simulation status is maintained in application memory.
- The dashboard displays historical benchmark measurements.
- - Dependency resolution and functional testing have been
    verified. Known dependency security updates and a
    comprehensive vulnerability audit remain outstanding.

## Future Enhancements

- Authentication and role-based authorization
- Database connection pooling
- Persistent simulation job tracking
- Automated REST and frontend testing
- Advanced performance monitoring
- Per-account ledger reconciliation
- Distributed transaction processing

## Author

**Aakriti Gaur**

B.Tech - Computer Science and Engineering (IoT)

GitHub: https://github.com/aakritigaur91
