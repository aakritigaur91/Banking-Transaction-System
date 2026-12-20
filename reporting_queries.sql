-- ==========================================
-- BANKING TRANSACTION PROCESSING SYSTEM
-- Reporting and Analytical Queries
-- ==========================================

USE banking_system;

-- REPORT 1: Top 10 accounts by transaction volume

SELECT
    account_id,
    COUNT(*) AS transaction_count,
    SUM(amount) AS total_transaction_amount
FROM (
         SELECT source_account_id AS account_id, amount
         FROM `TRANSACTION`
         WHERE source_account_id IS NOT NULL
           AND status = 'SUCCESS'

         UNION ALL

         SELECT destination_account_id AS account_id, amount
         FROM `TRANSACTION`
         WHERE destination_account_id IS NOT NULL
           AND status = 'SUCCESS'
     ) AS account_transactions
GROUP BY account_id
ORDER BY transaction_count DESC, account_id
    LIMIT 10;

-- REPORT 2: Failed and rejected transactions by reason

SELECT
    error_category,
    SUM(failure_count) AS total_failures
FROM (
         SELECT error_category, COUNT(*) AS failure_count
         FROM FAILED_TRANSACTION
         GROUP BY error_category

         UNION ALL

         SELECT error_category, COUNT(*) AS failure_count
         FROM REJECTED_REQUEST
         GROUP BY error_category
     ) AS failure_summary
GROUP BY error_category
ORDER BY total_failures DESC;

-- REPORT 3: Daily transaction amount by type

SELECT
    DATE(created_at) AS transaction_date,
    transaction_type,
    COUNT(*) AS transaction_count,
    SUM(amount) AS total_amount
FROM `TRANSACTION`
WHERE status = 'SUCCESS'
GROUP BY DATE(created_at), transaction_type
ORDER BY transaction_date DESC, transaction_type;

-- REPORT 4: Accounts with more than N transactions

SET @min_transactions = 100;

SELECT
    account_id,
    COUNT(*) AS transaction_count
FROM (
         SELECT source_account_id AS account_id
         FROM `TRANSACTION`
         WHERE source_account_id IS NOT NULL
           AND status = 'SUCCESS'

         UNION ALL

         SELECT destination_account_id AS account_id
         FROM `TRANSACTION`
         WHERE destination_account_id IS NOT NULL
           AND status = 'SUCCESS'
     ) AS account_activity
GROUP BY account_id
HAVING COUNT(*) > @min_transactions
ORDER BY transaction_count DESC;

-- REPORT 5: Customer transaction history

SET @customer_id = 1;

SELECT
    c.customer_id,
    c.name AS customer_name,
    t.transaction_id,
    t.source_account_id,
    t.destination_account_id,
    t.transaction_type,
    t.amount,
    t.status,
    t.created_at
FROM `TRANSACTION` t
         JOIN CUSTOMER c
              ON c.customer_id = @customer_id
WHERE EXISTS (
    SELECT 1
    FROM ACCOUNT a
    WHERE a.customer_id = c.customer_id
      AND (
        a.account_id = t.source_account_id
            OR a.account_id = t.destination_account_id
        )
)
ORDER BY t.created_at DESC, t.transaction_id;