-- Sample data for a fresh banking database.
-- Execute only after database_setup.sql.

USE banking_system;

START TRANSACTION;

INSERT INTO customer
(customer_id, name, email, phone)
VALUES
    (1, 'Demo Customer 1', 'customer1@example.com', '9000000001'),
    (2, 'Demo Customer 2', 'customer2@example.com', '9000000002'),
    (3, 'Demo Customer 3', 'customer3@example.com', '9000000003'),
    (4, 'Demo Customer 4', 'customer4@example.com', '9000000004'),
    (5, 'Demo Customer 5', 'customer5@example.com', '9000000005');

INSERT INTO account
(account_id, customer_id, balance, status)
VALUES
    (1, 1, 15000.00, 'ACTIVE'),
    (2, 2, 30000.00, 'ACTIVE'),
    (3, 3, 25000.00, 'ACTIVE'),
    (4, 4, 10000.00, 'INACTIVE'),
    (5, 5, 20000.00, 'BLOCKED'),
    (6, 1, 50000.00, 'ACTIVE');

COMMIT;