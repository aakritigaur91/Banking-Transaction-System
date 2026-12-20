# Entity Relationship Diagram

## Banking Transaction Processing System

```mermaid
erDiagram
    CUSTOMER ||--o{ ACCOUNT : owns
    ACCOUNT o|--o{ TRANSACTION : source
    ACCOUNT o|--o{ TRANSACTION : destination
    TRANSACTION ||--o{ TRANSACTION_AUDIT : records
    TRANSACTION ||--o| FAILED_TRANSACTION : has

    CUSTOMER {
        INT customer_id PK
        VARCHAR name
        VARCHAR email UK
        VARCHAR phone
    }

    ACCOUNT {
        BIGINT account_id PK
        INT customer_id FK
        DECIMAL balance
        ENUM status
    }

    TRANSACTION {
        CHAR transaction_id PK
        BIGINT source_account_id FK
        BIGINT destination_account_id FK
        ENUM transaction_type
        DECIMAL amount
        ENUM status
        TIMESTAMP created_at
    }

    TRANSACTION_AUDIT {
        BIGINT audit_id PK
        CHAR transaction_id FK
        VARCHAR event
        TIMESTAMP timestamp
        VARCHAR thread_name
        BIGINT duration
    }

    FAILED_TRANSACTION {
        BIGINT failure_id PK
        CHAR transaction_id FK, UK
        VARCHAR error_category
        VARCHAR reason
    }

    REJECTED_REQUEST {
        BIGINT request_id PK
        TEXT transaction_id
        BIGINT source_account_id
        BIGINT destination_account_id
        VARCHAR transaction_type
        TEXT requested_amount
        VARCHAR error_category
        VARCHAR reason
        VARCHAR thread_name
        TIMESTAMP created_at
    }
```

## Entity Relationships

| Relationship | Cardinality |
|---|---|
| Customer to Account | One-to-Many |
| Account to Source Transactions | One-to-Many |
| Account to Destination Transactions | One-to-Many |
| Transaction to Transaction Audit | One-to-Many |
| Transaction to Failed Transaction | One-to-Zero-or-One |
| Rejected Request | Independent entity |

## Design Decisions

- Transaction IDs are primary keys to support idempotency.
- Account balances use DECIMAL to avoid floating-point errors.
- Foreign keys enforce referential integrity.
- CHECK constraints prevent negative balances and invalid transaction amounts.
- Transaction account constraints enforce valid deposit, withdrawal and transfer configurations.
- Source and destination accounts are individually optional depending on transaction type.
- Failed transactions have a unique transaction reference.
- Rejected requests have no foreign keys because malformed requests may contain invalid account or transaction identifiers.
- InnoDB supports ACID transactions and row-level locking.
