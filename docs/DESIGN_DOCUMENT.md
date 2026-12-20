# Technical Design Document

## Multi-Threaded Banking Transaction Processing System

### 1. Project Objective

The objective of this project is to implement a banking
transaction processing system capable of handling concurrent
deposits, withdrawals and fund transfers while maintaining
database consistency, transaction integrity, auditability
and measurable performance.

### 2. Technology Stack

| Component | Technology |
|---|---|
| Programming Language | Java 21 |
| Build Tool | Apache Maven |
| Web Framework | Spring Boot |
| Database | MySQL 8.0 |
| Database Connectivity | JDBC |
| Concurrency | Java Executor Framework |
| Logging | SLF4J and Logback |
| Testing | JUnit 5 |
| Frontend | HTML, CSS and JavaScript |
| Version Control | Git and GitHub |

### 3. Functional Requirements

- Process deposits, withdrawals and fund transfers.
- Validate transaction amounts and account identifiers.
- Prevent transactions involving inactive or blocked accounts.
- Prevent withdrawals and transfers with insufficient funds.
- Prevent transfers between the same account.
- Support idempotent transaction processing.
- Record transaction outcomes and failure reasons.
- Maintain transaction audit records.
- Execute concurrent transaction simulations.
- Provide SQL-based reporting.
- Display account and transaction information through a web dashboard.

### 4. Database Design

The system uses six relational database tables:

- CUSTOMER
- ACCOUNT
- TRANSACTION
- TRANSACTION_AUDIT
- FAILED_TRANSACTION
- REJECTED_REQUEST

Primary keys, foreign keys, unique constraints and CHECK
constraints enforce structural database integrity.

Monetary values are represented using Java BigDecimal
and MySQL DECIMAL(15,2).

### 5. Transaction Management

JDBC transactions are managed explicitly by disabling
auto-commit during transaction processing.

Successful financial operations and their associated
transaction and audit records are committed together.

When a processing exception occurs, rollback is attempted
to prevent partial financial updates.

A commit communication failure can leave the outcome
uncertain. Such an outcome must be checked using the
original transaction identifier rather than assumed to
be a definite failure.

### 6. Concurrency and Thread Safety

The system uses a fixed-size ThreadPoolExecutor to
process multiple transactions concurrently.

An ArrayBlockingQueue limits queued tasks, while a
Semaphore provides submission backpressure.

Account records are locked using SELECT FOR UPDATE
within database transactions.

Transfers acquire locks in ascending account ID order,
regardless of transfer direction.

This strategy reduces deadlock risk and prevents
concurrent transactions from overwriting each other's
balance updates.

### 7. Idempotency

Every admitted transaction has a unique transaction ID.

Before applying financial changes, the service checks
whether the transaction ID already exists.

Repeated requests with matching transaction details
return the existing outcome without applying another
financial update.

Requests that reuse an existing ID with different
transaction details are rejected.

The transaction primary key provides an additional
database-level uniqueness guarantee.

Malformed requests recorded in REJECTED_REQUEST are
not covered by the same global idempotency guarantee.

### 8. Validation and Failure Handling

Validation includes:

- Missing or invalid transaction identifiers.
- Non-positive or unsupported monetary amounts.
- Invalid or nonexistent accounts.
- Inactive and blocked accounts.
- Insufficient account balance.
- Identical source and destination accounts.
- Balance overflow.

Malformed requests that cannot satisfy the transaction
table constraints are recorded in REJECTED_REQUEST.

Admitted transactions rejected by business rules are
recorded with rejection status and associated failure
information.

Technical processing failures trigger rollback and
failure recording where the outcome can be established.

### 9. Audit and Logging

The TRANSACTION_AUDIT table stores transaction-related
events, timestamps, thread names and execution durations.

FAILED_TRANSACTION stores failure categories and reasons
for admitted transactions.

REJECTED_REQUEST stores malformed requests independently.

Structured application logs include:

- Timestamp
- Transaction identifier
- Source and destination account identifiers
- Thread name
- Transaction operation
- Processing result
- Execution duration
- Error category

Passwords and customer contact details are not included
in structured transaction log messages.

Logback provides rolling file logging.

### 10. REST API Design

| Method | Endpoint | Description |
|---|---|---|
| GET | /api/health | Application availability |
| GET | /api/dashboard/stats | Dashboard statistics |
| GET | /api/accounts | Account information |
| GET | /api/transactions | Recent transaction history |
| POST | /api/transactions | Process a transaction |
| POST | /api/simulation/start | Start a simulation |
| GET | /api/simulation/status | Retrieve simulation status and results |

The frontend communicates with the backend using
JavaScript Fetch API and JSON.

The simulator executes asynchronously so that HTTP
requests do not need to wait for the entire simulation
to finish.

Only one simulation can be active at a time.

### 11. Testing Strategy

The project includes transaction generator tests,
database integration tests and concurrency tests.

Testing covers:

- Deposit, withdrawal and transfer operations.
- Invalid amounts and insufficient balances.
- Inactive accounts.
- Duplicate transaction requests.
- Audit and failure records.
- Concurrent deposits.
- Concurrent transfers in opposite directions.
- Concurrent duplicate requests.
- Rollback following an induced database failure.

Integration tests use a separate test database.

REST APIs and frontend workflows are also verified
through manual functional testing.

### 12. Performance Evaluation

Performance benchmarking uses an isolated database
with controlled starting balances.

Each benchmark configuration processes 50,000
transactions using one of the following worker counts:

- 1 worker
- 5 workers
- 10 workers
- 20 workers

Measurements include execution duration, throughput,
successful transactions and execution errors.

Aggregate balance reconciliation and transaction record
verification are performed after each benchmark run.

### 13. Security Considerations

- Database passwords are supplied through an environment variable.
- SQL parameters are passed through prepared statements.
- Transaction amounts and account identifiers are validated.
- The HTTP server is bound to the local loopback interface.
- Generated application logs should not be committed to Git.
- Frontend table content is rendered using textContent.

### 14. Assumptions and Limitations

- The application is intended for educational and local demonstration use.
- Authentication and role-based authorization are not implemented.
- A single MySQL database server is used.
- Database connections are created through JDBC without connection pooling.
- The simulator uses predefined demo accounts.
- Simulation status is stored in application memory.
- Pending frontend retry information does not survive a page reload.
- Benchmark results represent one run per configuration.
- Benchmark values displayed in the dashboard are recorded historical results.
- Aggregate balance reconciliation is not a complete per-account ledger audit.
- Comprehensive crash recovery and commit uncertainty testing are outside the current scope.

### 15. Future Enhancements

- JDBC connection pooling using HikariCP.
- Authentication and role-based access control.
- Persistent simulation job tracking.
- Improved transaction outcome and error response models.
- Automated frontend and REST integration tests.
- Repeated performance measurements and latency percentiles.
- Per-account financial reconciliation.
- Monitoring and operational metrics.
- Distributed transaction processing.
