package com.banking.service;

import com.banking.database.DBConnection;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.*;

import com.banking.dao.AccountDAO;
import java.math.BigDecimal;
import java.util.UUID;

import java.sql.PreparedStatement;
import java.sql.ResultSet;

import com.banking.concurrent.TransactionProcessor;
import com.banking.model.TransactionRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import java.sql.Statement;

import org.junit.jupiter.api.BeforeEach;

class TransactionServiceTest {

    private static String previousUrl;

    private final TransactionService transactionService =
            new TransactionService();

    private final AccountDAO accountDAO =
            new AccountDAO();


    @BeforeAll
    static void setup() throws Exception {

        previousUrl = System.getProperty("db.url");

        System.setProperty(
                "db.url",
                "jdbc:mysql://localhost:3306/banking_system_test"
        );

        try (Connection connection = DBConnection.getConnection()) {

            assertEquals(
                    "banking_system_test",
                    connection.getCatalog()
            );
        }
    }

    @AfterAll
    static void cleanup() {

        if (previousUrl == null) {
            System.clearProperty("db.url");
        } else {
            System.setProperty("db.url", previousUrl);
        }
    }

    @BeforeEach
    void resetTestData() throws Exception {

        try (Connection connection = DBConnection.getConnection();
             Statement statement = connection.createStatement()) {

            // Safety check before modifying any data
            assertEquals("banking_system_test",
                    connection.getCatalog());

            connection.setAutoCommit(false);

            try {

                statement.executeUpdate(
                        "DELETE FROM TRANSACTION_AUDIT");

                statement.executeUpdate(
                        "DELETE FROM FAILED_TRANSACTION");

                statement.executeUpdate(
                        "DELETE FROM REJECTED_REQUEST");

                statement.executeUpdate(
                        "DELETE FROM `TRANSACTION`");

                statement.executeUpdate("""
                    UPDATE ACCOUNT
                    SET balance = 15000.00, status = 'ACTIVE'
                    WHERE account_id = 1
                    """);

                statement.executeUpdate("""
                    UPDATE ACCOUNT
                    SET balance = 30000.00, status = 'ACTIVE'
                    WHERE account_id = 2
                    """);

                connection.commit();

            } catch (Exception e) {

                connection.rollback();
                throw e;
            }
        }
    }

    @Test
    void shouldConnectToTestDatabase() throws Exception {

        try (Connection connection = DBConnection.getConnection()) {

            assertFalse(connection.isClosed());

            assertEquals(
                    "banking_system_test",
                    connection.getCatalog()
            );
        }
    }

    @Test
    void shouldDepositSuccessfully() throws Exception {

        long accountId = 1L;

        BigDecimal amount = new BigDecimal("500.00");

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        String transactionId = UUID.randomUUID().toString();

        boolean result = transactionService.deposit(
                transactionId, accountId, amount
        );

        BigDecimal finalBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertTrue(result);

        assertEquals(
                0,
                initialBalance.add(amount).compareTo(finalBalance)
        );
    }

    @Test
    void shouldWithdrawSuccessfully() throws Exception {

        long accountId = 1L;

        BigDecimal amount = new BigDecimal("300.00");

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertTrue(initialBalance.compareTo(amount) >= 0);

        String transactionId = UUID.randomUUID().toString();

        boolean result = transactionService.withdraw(
                transactionId, accountId, amount
        );

        BigDecimal finalBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertTrue(result);

        assertEquals(
                0,
                initialBalance.subtract(amount).compareTo(finalBalance)
        );
    }

    @Test
    void shouldTransferSuccessfully() throws Exception {

        long sourceId = 1L;
        long destinationId = 2L;

        BigDecimal amount = new BigDecimal("1000.00");

        BigDecimal initialSource =
                accountDAO.getAccountById(sourceId).getBalance();

        BigDecimal initialDestination =
                accountDAO.getAccountById(destinationId).getBalance();

        boolean result = transactionService.transfer(
                UUID.randomUUID().toString(),
                sourceId,
                destinationId,
                amount
        );

        BigDecimal finalSource =
                accountDAO.getAccountById(sourceId).getBalance();

        BigDecimal finalDestination =
                accountDAO.getAccountById(destinationId).getBalance();

        assertTrue(result);

        assertEquals(0,
                initialSource.subtract(amount).compareTo(finalSource));

        assertEquals(0,
                initialDestination.add(amount).compareTo(finalDestination));

        assertEquals(0,
                initialSource.add(initialDestination)
                        .compareTo(finalSource.add(finalDestination)));
    }

    @Test
    void shouldRejectInsufficientBalance() throws Exception {

        long accountId = 1L;

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        BigDecimal amount = initialBalance.add(BigDecimal.ONE);

        boolean result = transactionService.withdraw(
                UUID.randomUUID().toString(),
                accountId,
                amount
        );

        BigDecimal finalBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertFalse(result);

        assertEquals(0, initialBalance.compareTo(finalBalance));
    }

    @Test
    void shouldPreventDuplicateDeposit() throws Exception {

        long accountId = 1L;

        BigDecimal amount = new BigDecimal("500.00");

        String transactionId = UUID.randomUUID().toString();

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        boolean firstResult = transactionService.deposit(
                transactionId, accountId, amount
        );

        boolean secondResult = transactionService.deposit(
                transactionId, accountId, amount
        );

        BigDecimal finalBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertTrue(firstResult);
        assertTrue(secondResult);

        assertEquals(0,
                initialBalance.add(amount).compareTo(finalBalance));
    }

    @Test
    void shouldRecordSuccessfulTransactionAndAudit()
            throws Exception {

        String transactionId = UUID.randomUUID().toString();

        assertTrue(transactionService.deposit(
                transactionId, 1L, new BigDecimal("100.00")
        ));

        String sql = """
            SELECT t.status, a.event
            FROM `TRANSACTION` t
            JOIN TRANSACTION_AUDIT a
            ON t.transaction_id = a.transaction_id
            WHERE t.transaction_id = ?
            """;

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, transactionId);

            try (ResultSet rs = statement.executeQuery()) {

                assertTrue(rs.next());

                assertEquals("SUCCESS", rs.getString("status"));

                assertEquals("TRANSACTION_COMPLETED",
                        rs.getString("event"));

                assertFalse(rs.next());
            }
        }
    }

    @Test
    void shouldRecordRejectedTransactionAndReason()
            throws Exception {

        String transactionId = UUID.randomUUID().toString();

        BigDecimal balance =
                accountDAO.getAccountById(1L).getBalance();

        assertFalse(transactionService.withdraw(
                transactionId, 1L, balance.add(BigDecimal.ONE)
        ));

        String sql = """
            SELECT t.status, f.error_category, a.event
            FROM `TRANSACTION` t
            JOIN FAILED_TRANSACTION f
            ON t.transaction_id = f.transaction_id
            JOIN TRANSACTION_AUDIT a
            ON t.transaction_id = a.transaction_id
            WHERE t.transaction_id = ?
            """;

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, transactionId);

            try (ResultSet rs = statement.executeQuery()) {

                assertTrue(rs.next());

                assertEquals("REJECTED", rs.getString("status"));

                assertEquals("INSUFFICIENT_BALANCE",
                        rs.getString("error_category"));

                assertEquals("TRANSACTION_REJECTED",
                        rs.getString("event"));

                assertFalse(rs.next());
            }
        }
    }

    @Test
    void shouldRejectInactiveAccount() throws Exception {

        long accountId = 1L;

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        String sql = "UPDATE ACCOUNT SET status = ? WHERE account_id = ?";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, "INACTIVE");
            statement.setLong(2, accountId);

            assertEquals(1, statement.executeUpdate());

            try {

                boolean result = transactionService.deposit(
                        UUID.randomUUID().toString(),
                        accountId,
                        new BigDecimal("500.00")
                );

                assertFalse(result);

                BigDecimal finalBalance =
                        accountDAO.getAccountById(accountId).getBalance();

                assertEquals(0,
                        initialBalance.compareTo(finalBalance));

            } finally {

                statement.setString(1, "ACTIVE");
                statement.setLong(2, accountId);
                statement.executeUpdate();
            }
        }
    }

    @Test
    void shouldRejectInvalidAmounts() throws Exception {

        long accountId = 1L;

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertFalse(transactionService.deposit(
                UUID.randomUUID().toString(),
                accountId,
                new BigDecimal("-500.00")
        ));

        assertFalse(transactionService.withdraw(
                UUID.randomUUID().toString(),
                accountId,
                BigDecimal.ZERO
        ));

        assertFalse(transactionService.deposit(
                UUID.randomUUID().toString(),
                accountId,
                new BigDecimal("100.123")
        ));

        BigDecimal finalBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertEquals(0,
                initialBalance.compareTo(finalBalance));
    }
    @Test
    void shouldHandleConcurrentDeposits() throws Exception {

        long accountId = 1L;
        int transactionCount = 100;

        BigDecimal amount = new BigDecimal("100.00");

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        TransactionProcessor processor =
                new TransactionProcessor(10, 20);

        List<Future<Boolean>> results = new ArrayList<>();

        try {

            for (int i = 0; i < transactionCount; i++) {

                TransactionRequest request =
                        new TransactionRequest(
                                UUID.randomUUID().toString(),
                                null,
                                accountId,
                                "DEPOSIT",
                                amount
                        );

                results.add(processor.submitTransaction(request));
            }

            for (Future<Boolean> result : results) {
                assertTrue(result.get(60, TimeUnit.SECONDS));
            }

        } finally {
            processor.shutdown();
        }

        BigDecimal finalBalance =
                accountDAO.getAccountById(accountId).getBalance();

        BigDecimal expectedBalance = initialBalance.add(
                amount.multiply(BigDecimal.valueOf(transactionCount))
        );

        assertEquals(0, expectedBalance.compareTo(finalBalance));
    }

    @Test
    void shouldHandleConcurrentTransfers() throws Exception {

        BigDecimal amount = new BigDecimal("100.00");

        BigDecimal initialBalance1 =
                accountDAO.getAccountById(1L).getBalance();

        BigDecimal initialBalance2 =
                accountDAO.getAccountById(2L).getBalance();

        TransactionProcessor processor =
                new TransactionProcessor(10, 20);

        List<Future<Boolean>> results = new ArrayList<>();

        try {

            for (int i = 0; i < 100; i++) {

                long sourceId = i % 2 == 0 ? 1L : 2L;
                long destinationId = i % 2 == 0 ? 2L : 1L;

                TransactionRequest request =
                        new TransactionRequest(
                                UUID.randomUUID().toString(),
                                sourceId,
                                destinationId,
                                "TRANSFER",
                                amount
                        );

                results.add(processor.submitTransaction(request));
            }

            for (Future<Boolean> result : results) {
                assertTrue(result.get(60, TimeUnit.SECONDS));
            }

        } finally {
            processor.shutdown();
        }

        BigDecimal finalBalance1 =
                accountDAO.getAccountById(1L).getBalance();

        BigDecimal finalBalance2 =
                accountDAO.getAccountById(2L).getBalance();

        assertEquals(0,
                initialBalance1.compareTo(finalBalance1));

        assertEquals(0,
                initialBalance2.compareTo(finalBalance2));
    }

    @Test
    void shouldPreventConcurrentDuplicateTransactions()
            throws Exception {

        long accountId = 1L;

        BigDecimal amount = new BigDecimal("500.00");

        String transactionId = UUID.randomUUID().toString();

        BigDecimal initialBalance =
                accountDAO.getAccountById(accountId).getBalance();

        TransactionProcessor processor =
                new TransactionProcessor(10, 20);

        List<Future<Boolean>> results = new ArrayList<>();

        TransactionRequest request =
                new TransactionRequest(
                        transactionId,
                        null,
                        accountId,
                        "DEPOSIT",
                        amount
                );

        try {

            for (int i = 0; i < 20; i++) {
                results.add(processor.submitTransaction(request));
            }

            for (Future<Boolean> result : results) {
                assertTrue(result.get(60, TimeUnit.SECONDS));
            }

        } finally {
            processor.shutdown();
        }

        BigDecimal finalBalance =
                accountDAO.getAccountById(accountId).getBalance();

        assertEquals(0,
                initialBalance.add(amount).compareTo(finalBalance));
    }

    @Test
    void shouldRollbackFailedTransfer() throws Exception {

        BigDecimal amount = new BigDecimal("500.00");

        BigDecimal initialSource =
                accountDAO.getAccountById(1L).getBalance();

        BigDecimal initialDestination =
                accountDAO.getAccountById(2L).getBalance();

        String transactionId = UUID.randomUUID().toString();

        String triggerSql = """
            CREATE TRIGGER test_transfer_failure
            BEFORE UPDATE ON ACCOUNT
            FOR EACH ROW
            BEGIN
                IF OLD.account_id = 2
                   AND NEW.balance > OLD.balance THEN
                    SIGNAL SQLSTATE '45000'
                    SET MESSAGE_TEXT = 'Simulated failure';
                END IF;
            END
            """;

        try (Connection connection = DBConnection.getConnection();
             Statement statement = connection.createStatement()) {

            assertEquals("banking_system_test",
                    connection.getCatalog());

            statement.execute(
                    "DROP TRIGGER IF EXISTS test_transfer_failure");

            statement.execute(triggerSql);

            try {

                boolean result = transactionService.transfer(
                        transactionId, 1L, 2L, amount
                );

                assertFalse(result);

                BigDecimal finalSource =
                        accountDAO.getAccountById(1L).getBalance();

                BigDecimal finalDestination =
                        accountDAO.getAccountById(2L).getBalance();

                assertEquals(0,
                        initialSource.compareTo(finalSource));

                assertEquals(0,
                        initialDestination.compareTo(finalDestination));

                String failureSql = """
        SELECT t.status, f.error_category, a.event
        FROM `TRANSACTION` t
        JOIN FAILED_TRANSACTION f
        ON t.transaction_id = f.transaction_id
        JOIN TRANSACTION_AUDIT a
        ON t.transaction_id = a.transaction_id
        WHERE t.transaction_id = ?
        """;

                try (PreparedStatement ps =
                             connection.prepareStatement(failureSql)) {

                    ps.setString(1, transactionId);

                    try (ResultSet rs = ps.executeQuery()) {

                        assertTrue(rs.next());

                        assertEquals("FAILED",
                                rs.getString("status"));

                        assertEquals("PROCESSING_ERROR",
                                rs.getString("error_category"));

                        assertEquals("TRANSACTION_FAILED",
                                rs.getString("event"));

                        assertFalse(rs.next());
                    }
                }

            } finally {

                statement.execute(
                        "DROP TRIGGER IF EXISTS test_transfer_failure");
            }
        }
    }
}