-- Multi-Threaded Banking Transaction Processing System
-- Database: MySQL 8.0
-- Creates the database schema without deleting existing data.

CREATE DATABASE IF NOT EXISTS banking_system
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE banking_system;

-- ========================================
-- 1. CUSTOMER
-- ========================================

CREATE TABLE IF NOT EXISTS customer (
                                        customer_id INT NOT NULL AUTO_INCREMENT,
                                        name VARCHAR(100) NOT NULL,
    email VARCHAR(100) NOT NULL,
    phone VARCHAR(15) NOT NULL,

    PRIMARY KEY (customer_id),
    UNIQUE KEY email (email)
    ) ENGINE=InnoDB;

-- ========================================
-- 2. ACCOUNT
-- ========================================

CREATE TABLE IF NOT EXISTS account (
                                       account_id BIGINT NOT NULL AUTO_INCREMENT,
                                       customer_id INT NOT NULL,
                                       balance DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    status ENUM('ACTIVE', 'INACTIVE', 'BLOCKED')
    NOT NULL DEFAULT 'ACTIVE',

    PRIMARY KEY (account_id),
    KEY fk_account_customer (customer_id),

    CONSTRAINT fk_account_customer
    FOREIGN KEY (customer_id)
    REFERENCES customer(customer_id),

    CONSTRAINT chk_account_balance
    CHECK (balance >= 0)
    ) ENGINE=InnoDB;

-- ========================================
-- 3. TRANSACTION
-- ========================================

CREATE TABLE IF NOT EXISTS `transaction` (
                                             transaction_id CHAR(36) NOT NULL,
    source_account_id BIGINT DEFAULT NULL,
    destination_account_id BIGINT DEFAULT NULL,

    transaction_type
    ENUM('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')
    NOT NULL,

    amount DECIMAL(15,2) NOT NULL,

    status ENUM('PENDING', 'SUCCESS', 'FAILED', 'REJECTED')
    NOT NULL DEFAULT 'PENDING',

    created_at TIMESTAMP(6)
    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    PRIMARY KEY (transaction_id),

    KEY idx_transaction_source (source_account_id),
    KEY idx_transaction_destination (destination_account_id),

    CONSTRAINT fk_transaction_source
    FOREIGN KEY (source_account_id)
    REFERENCES account(account_id),

    CONSTRAINT fk_transaction_destination
    FOREIGN KEY (destination_account_id)
    REFERENCES account(account_id),

    CONSTRAINT chk_transaction_amount
    CHECK (amount > 0),

    CONSTRAINT chk_transaction_accounts CHECK (
(
                                                  transaction_type = 'DEPOSIT'
                                                  AND source_account_id IS NULL
                                                  AND destination_account_id IS NOT NULL
)
    OR
(
    transaction_type = 'WITHDRAWAL'
    AND source_account_id IS NOT NULL
    AND destination_account_id IS NULL
)
    OR
(
    transaction_type = 'TRANSFER'
    AND source_account_id IS NOT NULL
    AND destination_account_id IS NOT NULL
    AND source_account_id <> destination_account_id
)
    )
    ) ENGINE=InnoDB;

-- ========================================
-- 4. TRANSACTION AUDIT
-- ========================================

CREATE TABLE IF NOT EXISTS transaction_audit (
                                                 audit_id BIGINT NOT NULL AUTO_INCREMENT,
                                                 transaction_id CHAR(36) NOT NULL,
    event VARCHAR(50) NOT NULL,

    `timestamp` TIMESTAMP(6)
    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    thread_name VARCHAR(100) DEFAULT NULL,
    duration BIGINT DEFAULT NULL,

    PRIMARY KEY (audit_id),
    KEY fk_audit_transaction (transaction_id),

    CONSTRAINT fk_audit_transaction
    FOREIGN KEY (transaction_id)
    REFERENCES `transaction`(transaction_id)
    ) ENGINE=InnoDB;

-- ========================================
-- 5. FAILED TRANSACTION
-- ========================================

CREATE TABLE IF NOT EXISTS failed_transaction (
                                                  failure_id BIGINT NOT NULL AUTO_INCREMENT,
                                                  transaction_id CHAR(36) NOT NULL,
    error_category VARCHAR(50) NOT NULL,
    reason VARCHAR(255) NOT NULL,

    PRIMARY KEY (failure_id),
    UNIQUE KEY transaction_id (transaction_id),

    CONSTRAINT fk_failed_transaction
    FOREIGN KEY (transaction_id)
    REFERENCES `transaction`(transaction_id)
    ) ENGINE=InnoDB;

-- ========================================
-- 6. REJECTED REQUEST
-- ========================================

CREATE TABLE IF NOT EXISTS rejected_request (
                                                request_id BIGINT NOT NULL AUTO_INCREMENT,
                                                transaction_id TEXT,
                                                source_account_id BIGINT DEFAULT NULL,
                                                destination_account_id BIGINT DEFAULT NULL,
                                                transaction_type VARCHAR(20) NOT NULL,
    requested_amount TEXT,
    error_category VARCHAR(50) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    thread_name VARCHAR(100) NOT NULL,

    created_at TIMESTAMP(6)
    NULL DEFAULT CURRENT_TIMESTAMP(6),

    PRIMARY KEY (request_id)
    ) ENGINE=InnoDB;