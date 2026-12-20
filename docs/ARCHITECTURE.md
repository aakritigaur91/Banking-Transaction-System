# System Architecture

## Multi-Threaded Banking Transaction Processing System

### 1. High-Level Architecture

```mermaid
flowchart TD
    UI["Frontend: HTML, CSS, JavaScript"]
    API["Spring Boot REST Controllers"]
    SIM["Transaction Simulator"]
    GEN["Transaction Generator"]
    POOL["Fixed Thread Pool and Bounded Queue"]
    TASK["Transaction Task"]
    SERVICE["Transaction Service"]
    DAO["Data Access Layer"]
    JDBC["JDBC / DBConnection"]
    DB[("MySQL Database")]
    LOG["SLF4J and Logback"]
    BENCH["Benchmark Runner"]
    CSV["Benchmark Results CSV"]

    UI <-->|HTTP / JSON| API
    API --> SERVICE
    API --> DAO
    API --> SIM
    SIM --> GEN
    GEN --> POOL
    POOL --> TASK
    TASK --> SERVICE
    SERVICE --> DAO
    SERVICE --> LOG
    DAO --> JDBC
    JDBC --> DB
    BENCH --> SIM
    BENCH --> CSV
```

### 2. Architecture Layers

| Layer | Responsibility |
|---|---|
| Presentation | Dashboard, forms, account details and performance visualization |
| Controller | REST endpoints and HTTP request handling |
| Service | Business validation, transaction processing and idempotency |
| Concurrency | Worker threads, task execution and bounded queue management |
| Data Access | SQL queries and database operations |
| Database | Persistent storage, constraints and row-level locking |
| Logging | Structured transaction logs and error information |
| Benchmarking | Performance measurement and consistency verification |

### 3. Transaction Processing Flow

```mermaid
flowchart TD
    A["Receive Transaction Request"] --> B["Validate Request"]
    B --> C{"Valid Request?"}
    C -->|No| D["Record Rejected Request"]
    C -->|Yes| E["Begin Database Transaction"]
    E --> F["Acquire Account Row Locks"]
    F --> G["Check Existing Transaction ID"]
    G --> H{"Existing Transaction?"}
    H -->|Yes| I["Check Payload and Return Existing Outcome"]
    H -->|No| J["Validate Account Status and Balance"]
    J --> K{"Business Rules Satisfied?"}
    K -->|No| L["Record Rejection and Audit"]
    K -->|Yes| M["Update Account Balances"]
    M --> N["Save Transaction and Audit"]
    L --> O["Commit"]
    N --> O
    O --> P["Return Result"]
    I --> P
    D --> P
    E -.->|Processing Exception| Q["Rollback and Handle Failure"]
    M -.->|Processing Exception| Q
    N -.->|Processing Exception| Q
    Q --> P
```

### 4. Concurrency Architecture

```mermaid
flowchart TD
    A["Transaction Generator"] --> B["Bounded Task Queue"]
    B --> W1["Worker Thread 1"]
    B --> W2["Worker Thread 2"]
    B --> W3["Worker Thread 3"]
    B --> WN["Worker Thread N"]

    W1 --> S["Transaction Service"]
    W2 --> S
    W3 --> S
    WN --> S

    S --> L["Database Row-Level Locks"]
    L --> DB[("MySQL InnoDB")]
```

The transaction processor uses a fixed-size thread pool,
a bounded blocking queue and submission backpressure.

Each transaction executes using its own JDBC connection.
Database row locks coordinate concurrent updates to shared
accounts.

Transfers acquire account locks in ascending account ID
order to reduce the risk of deadlocks.

### 5. Deployment Architecture

The application runs locally as a Spring Boot application.

- Frontend and REST APIs use the same HTTP server.
- Application address: 127.0.0.1:8081.
- MySQL server: localhost:3306.
- Database communication uses JDBC.
- Separate databases are used for integration testing
  and controlled performance benchmarking.

The application is an educational banking simulator,
not a production banking platform.
