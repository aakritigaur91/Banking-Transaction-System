
package com.banking.service;

import com.banking.dao.AccountDAO;
import com.banking.dao.TransactionDAO;
import com.banking.database.DBConnection;
import com.banking.model.Account;
import com.banking.model.Transaction;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.sql.SQLIntegrityConstraintViolationException;

import com.banking.dao.TransactionAuditDAO;
import com.banking.model.TransactionAudit;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import com.banking.dao.RejectedRequestDAO;

import com.banking.dao.FailedTransactionDAO;
import com.banking.model.FailedTransaction;

public class TransactionService {

    private static final BigDecimal MAX_BALANCE =
            new BigDecimal("9999999999999.99");

    private final AccountDAO accountDAO = new AccountDAO();
    private final TransactionDAO transactionDAO = new TransactionDAO();
    private final TransactionAuditDAO transactionAuditDAO =
            new TransactionAuditDAO();
    private final RejectedRequestDAO rejectedRequestDAO =
            new RejectedRequestDAO();
    private final FailedTransactionDAO failedTransactionDAO =
            new FailedTransactionDAO();

    private static class CommitOutcomeUnknownException
            extends SQLException {

        public CommitOutcomeUnknownException(SQLException cause) {
            super("Commit outcome uncertain.", cause);
        }
    }

    private boolean isValidAmount(BigDecimal amount) {

        if (amount == null ||
                amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }

        return amount.stripTrailingZeros().scale() <= 2
                && amount.compareTo(
                new BigDecimal("9999999999999.99")) <= 0;
    }

    private void recordAudit(Connection connection,
                             String transactionId,
                             String event,
                             long startTime)
            throws SQLException {

        TransactionAudit audit = new TransactionAudit();

        audit.setTransactionId(transactionId);
        audit.setEvent(event);
        audit.setTimestamp(LocalDateTime.now());
        audit.setThreadName(Thread.currentThread().getName());

        audit.setDuration(
                TimeUnit.NANOSECONDS.toMillis(
                        System.nanoTime() - startTime)
        );

        boolean saved = transactionAuditDAO.saveAudit(
                connection, audit
        );

        if (!saved) {
            throw new SQLException("Audit record could not be saved.");
        }
    }

    private boolean rejectRequest(
            String transactionId,
            Long sourceAccountId,
            Long destinationAccountId,
            String transactionType,
            BigDecimal amount,
            String errorCategory,
            String reason) {

        try {
            boolean saved = rejectedRequestDAO.saveRejectedRequest(
                    transactionId,
                    sourceAccountId,
                    destinationAccountId,
                    transactionType,
                    amount,
                    errorCategory,
                    reason
            );

            if (!saved) {
                System.err.println("Rejection record could not be saved.");
            }

        } catch (SQLException e) {
            System.err.println("Rejection recording failed: "
                    + e.getErrorCode());
        }

        System.out.println("Request rejected: " + reason);

        return false;
    }

    private boolean recordUnsuccessfulTransaction(
            Connection connection,
            String transactionId,
            Long sourceAccountId,
            Long destinationAccountId,
            String transactionType,
            BigDecimal amount,
            String status,
            String errorCategory,
            String reason,
            long startTime) throws SQLException {

        Transaction transaction = new Transaction();

        transaction.setTransactionId(transactionId);
        transaction.setSourceAccountId(sourceAccountId);
        transaction.setDestinationAccountId(destinationAccountId);
        transaction.setTransactionType(transactionType);
        transaction.setAmount(amount);
        transaction.setStatus(status);

        if (!transactionDAO.saveTransaction(connection, transaction)) {
            throw new SQLException("Rejected transaction could not be saved.");
        }

        FailedTransaction failure = new FailedTransaction();

        failure.setTransactionId(transactionId);
        failure.setErrorCategory(errorCategory);
        failure.setReason(reason);

        if (!failedTransactionDAO.saveFailedTransaction(connection, failure)) {
            throw new SQLException("Failure details could not be saved.");
        }

        recordAudit(
                connection,
                transactionId,
                "TRANSACTION_" + status,
                startTime
        );

        try {
            connection.commit();
        } catch (SQLException e) {
            throw new CommitOutcomeUnknownException(e);
        }

        System.out.println("Transaction " + status + ": " + reason);

        return false;
    }

    private boolean recordTechnicalFailure(
            String transactionId,
            Long sourceAccountId,
            Long destinationAccountId,
            String transactionType,
            BigDecimal amount,
            String errorCategory,
            String reason,
            long startTime) {

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                Transaction existingTransaction =
                        transactionDAO.getTransactionById(
                                connection, transactionId);

                if (existingTransaction != null) {
                    connection.rollback();

                    System.out.println("Existing transaction status: "
                            + existingTransaction.getStatus());

                    return "SUCCESS".equals(existingTransaction.getStatus())
                            && transactionType.equals(
                            existingTransaction.getTransactionType())
                            && Objects.equals(sourceAccountId,
                            existingTransaction.getSourceAccountId())
                            && Objects.equals(destinationAccountId,
                            existingTransaction.getDestinationAccountId())
                            && existingTransaction.getAmount().compareTo(amount) == 0;
                }

                return recordUnsuccessfulTransaction(
                        connection,
                        transactionId,
                        sourceAccountId,
                        destinationAccountId,
                        transactionType,
                        amount,
                        "FAILED",
                        errorCategory,
                        reason,
                        startTime
                );

            } catch (SQLException e) {
                connection.rollback();

                if (e instanceof CommitOutcomeUnknownException) {
                    System.err.println(
                            "Commit outcome uncertain. Retry using the same transaction ID."
                    );
                    return false;
                }

                System.err.println("Failure recording unsuccessful: "
                        + e.getErrorCode());
                return false;
            }

        } catch (SQLException e) {
            System.err.println("Database unavailable or inaccessible: "
                    + e.getErrorCode());

            return false;
        }
    }


    public boolean deposit(String transactionId,
                           long accountId,
                           BigDecimal amount) {

        long startTime = System.nanoTime();

        if (transactionId == null || transactionId.isBlank()
                || transactionId.length() > 36) {

            return rejectRequest(
                    transactionId, null, accountId,
                    "DEPOSIT", amount,
                    "INVALID_TRANSACTION_ID",
                    "Invalid transaction ID."
            );
        }

        if (!isValidAmount(amount)) {

            return rejectRequest(
                    transactionId, null, accountId,
                    "DEPOSIT", amount,
                    "INVALID_AMOUNT",
                    "Invalid deposit amount."
            );
        }

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            boolean commitAttempted = false;

            try {
                Account account = accountDAO.getAccountByIdForUpdate(connection, accountId);

                Transaction existingTransaction =
                        transactionDAO.getTransactionById(connection, transactionId);

                if (existingTransaction != null) {

                    boolean sameRequest =
                            "DEPOSIT".equals(existingTransaction.getTransactionType())
                                    && existingTransaction.getSourceAccountId() == null
                                    && Objects.equals(
                                    existingTransaction.getDestinationAccountId(),
                                    accountId)
                                    && existingTransaction.getAmount().compareTo(amount) == 0;

                    connection.rollback();

                    if (!sameRequest) {
                        System.out.println("Transaction ID conflict.");
                        return false;
                    }

                    System.out.println("Transaction already processed. Status: "
                            + existingTransaction.getStatus());

                    return "SUCCESS".equals(existingTransaction.getStatus());
                }

                if (account == null) {
                    connection.rollback();

                    return rejectRequest(
                            transactionId, null, accountId,
                            "DEPOSIT", amount,
                            "ACCOUNT_NOT_FOUND",
                            "Account not found."
                    );
                }

                if (!"ACTIVE".equalsIgnoreCase(account.getStatus())) {
                    return recordUnsuccessfulTransaction(
                            connection, transactionId, null, accountId,
                            "DEPOSIT", amount,
                            "REJECTED",
                            "INACTIVE_ACCOUNT",
                            "Account is inactive.",
                            startTime
                    );
                }

                BigDecimal newBalance = account.getBalance().add(amount);

                if (newBalance.compareTo(MAX_BALANCE) > 0) {
                    return recordUnsuccessfulTransaction(
                            connection, transactionId, null, accountId,
                            "DEPOSIT", amount,
                            "REJECTED",
                            "BALANCE_LIMIT_EXCEEDED",
                            "Maximum balance exceeded.",
                            startTime
                    );
                }

                boolean updated = accountDAO.updateBalance(
                        connection, accountId, newBalance
                );

                if (!updated) {
                    throw new SQLException("Account balance update failed.");
                }

                Transaction transaction = new Transaction();

                transaction.setTransactionId(transactionId);
                transaction.setSourceAccountId(null);
                transaction.setDestinationAccountId(accountId);
                transaction.setTransactionType("DEPOSIT");
                transaction.setAmount(amount);
                transaction.setStatus("SUCCESS");

                boolean saved = transactionDAO.saveTransaction(
                        connection, transaction
                );

                if (!saved) {
                    throw new SQLException("Transaction record could not be saved.");
                }

                recordAudit(
                        connection,
                        transactionId,
                        "TRANSACTION_COMPLETED",
                        startTime
                );

                commitAttempted = true;
                connection.commit();

                System.out.println("Deposit successful!");
                System.out.println("New balance: " + newBalance);

                return true;

            } catch (SQLIntegrityConstraintViolationException e) {

                connection.rollback();

                if (e.getErrorCode() == 1062) {

                    Transaction existingTransaction =
                            transactionDAO.getTransactionById(
                                    connection, transactionId);

                    connection.rollback();

                    if (commitAttempted) {
                        System.err.println(
                                "Commit outcome uncertain. Retry using the same transaction ID."
                        );
                        return false;
                    }

                    if (existingTransaction != null) {

                        boolean sameRequest =
                                "DEPOSIT".equals(existingTransaction.getTransactionType())
                                        && existingTransaction.getSourceAccountId() == null
                                        && Objects.equals(
                                        existingTransaction.getDestinationAccountId(),
                                        accountId)
                                        && existingTransaction.getAmount().compareTo(amount) == 0;

                        if (sameRequest) {
                            System.out.println("Transaction already processed.");
                            return "SUCCESS".equals(existingTransaction.getStatus());
                        }

                        System.out.println("Transaction ID conflict.");
                        return false;
                    }
                }

                return recordTechnicalFailure(
                        transactionId, null, accountId,
                        "DEPOSIT", amount,
                        "CONSTRAINT_VIOLATION",
                        "Deposit database constraint violation.",
                        startTime
                );

            } catch (Exception e) {
                connection.rollback();

                if (commitAttempted || e instanceof CommitOutcomeUnknownException) {
                    System.err.println(
                            "Commit outcome uncertain. Retry using the same transaction ID."
                    );
                    return false;
                }

                return recordTechnicalFailure(
                        transactionId, null, accountId,
                        "DEPOSIT", amount,
                        "PROCESSING_ERROR",
                        "Deposit processing failed.",
                        startTime
                );
            }

        } catch (SQLException e) {
            System.err.println(
                    "Database operation failed. Transaction ID: "
                            + transactionId
                            + ", SQLState: " + e.getSQLState()
                            + ", Error code: " + e.getErrorCode()
            );

            return false;
        }
    }


    public boolean withdraw(String transactionId,
                            long accountId,
                            BigDecimal amount) {

        long startTime = System.nanoTime();

        if (transactionId == null || transactionId.isBlank()
                || transactionId.length() > 36) {

            return rejectRequest(
                    transactionId, accountId, null,
                    "WITHDRAWAL", amount,
                    "INVALID_TRANSACTION_ID",
                    "Invalid transaction ID."
            );
        }

        if (!isValidAmount(amount)) {

            return rejectRequest(
                    transactionId, accountId, null,
                    "WITHDRAWAL", amount,
                    "INVALID_AMOUNT",
                    "Invalid withdrawal amount."
            );
        }

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            boolean commitAttempted = false;

            try {
                Account account = accountDAO.getAccountByIdForUpdate(connection, accountId);

                Transaction existingTransaction =
                        transactionDAO.getTransactionById(connection, transactionId);

                if (existingTransaction != null) {

                    boolean sameRequest =
                            "WITHDRAWAL".equals(existingTransaction.getTransactionType())
                                    && Objects.equals(
                                    existingTransaction.getSourceAccountId(),
                                    accountId)
                                    && existingTransaction.getDestinationAccountId() == null
                                    && existingTransaction.getAmount().compareTo(amount) == 0;

                    connection.rollback();

                    if (!sameRequest) {
                        System.out.println("Transaction ID conflict.");
                        return false;
                    }

                    System.out.println("Transaction already processed. Status: "
                            + existingTransaction.getStatus());

                    return "SUCCESS".equals(existingTransaction.getStatus());
                }

                if (account == null) {
                    connection.rollback();

                    return rejectRequest(
                            transactionId, accountId, null,
                            "WITHDRAWAL", amount,
                            "ACCOUNT_NOT_FOUND",
                            "Account not found."
                    );
                }

                if (!"ACTIVE".equalsIgnoreCase(account.getStatus())) {
                    return recordUnsuccessfulTransaction(
                            connection, transactionId, accountId, null,
                            "WITHDRAWAL", amount,
                            "REJECTED",
                            "INACTIVE_ACCOUNT",
                            "Account is inactive.",
                            startTime
                    );
                }

                if (account.getBalance().compareTo(amount) < 0) {
                    return recordUnsuccessfulTransaction(
                            connection, transactionId, accountId, null,
                            "WITHDRAWAL", amount,
                            "REJECTED",
                            "INSUFFICIENT_BALANCE",
                            "Insufficient balance.",
                            startTime
                    );
                }

                BigDecimal newBalance = account.getBalance().subtract(amount);

                boolean updated = accountDAO.updateBalance(
                        connection, accountId, newBalance
                );

                if (!updated) {
                    throw new SQLException("Account balance update failed.");
                }

                Transaction transaction = new Transaction();

                transaction.setTransactionId(transactionId);
                transaction.setSourceAccountId(accountId);
                transaction.setDestinationAccountId(null);
                transaction.setTransactionType("WITHDRAWAL");
                transaction.setAmount(amount);
                transaction.setStatus("SUCCESS");

                boolean saved = transactionDAO.saveTransaction(
                        connection, transaction
                );

                if (!saved) {
                    throw new SQLException("Transaction record could not be saved.");
                }

                recordAudit(
                        connection,
                        transactionId,
                        "TRANSACTION_COMPLETED",
                        startTime
                );

                commitAttempted = true;
                connection.commit();

                System.out.println("Withdrawal successful!");
                System.out.println("New balance: " + newBalance);

                return true;

            } catch (SQLIntegrityConstraintViolationException e) {

                connection.rollback();

                if (commitAttempted) {
                    System.err.println(
                            "Commit outcome uncertain. Retry using the same transaction ID."
                    );
                    return false;
                }

                if (e.getErrorCode() == 1062) {

                    Transaction existingTransaction =
                            transactionDAO.getTransactionById(
                                    connection, transactionId);

                    connection.rollback();

                    if (existingTransaction != null) {

                        boolean sameRequest =
                                "WITHDRAWAL".equals(existingTransaction.getTransactionType())
                                        && Objects.equals(
                                        existingTransaction.getSourceAccountId(),
                                        accountId)
                                        && existingTransaction.getDestinationAccountId() == null
                                        && existingTransaction.getAmount().compareTo(amount) == 0;

                        if (sameRequest) {
                            System.out.println("Transaction already processed.");
                            return "SUCCESS".equals(existingTransaction.getStatus());
                        }

                        return recordTechnicalFailure(
                                transactionId, accountId, null,
                                "WITHDRAWAL", amount,
                                "CONSTRAINT_VIOLATION",
                                "Withdrawal database constraint violation.",
                                startTime
                        );
                    }
                }

                System.out.println("Withdrawal constraint violation: " + e.getMessage());
                return false;

            } catch (Exception e) {
                connection.rollback();

                if (commitAttempted || e instanceof CommitOutcomeUnknownException) {
                    System.err.println(
                            "Commit outcome uncertain. Retry using the same transaction ID."
                    );
                    return false;
                }

                return recordTechnicalFailure(
                        transactionId, accountId, null,
                        "WITHDRAWAL", amount,
                        "PROCESSING_ERROR",
                        "Withdrawal processing failed.",
                        startTime
                );
            }

        } catch (SQLException e) {
            System.err.println(
                    "Database operation failed. Transaction ID: "
                            + transactionId
                            + ", SQLState: " + e.getSQLState()
                            + ", Error code: " + e.getErrorCode()
            );

            return false;
        }
    }

    public boolean transfer(String transactionId,
                            long sourceAccountId,
                            long destinationAccountId,
                            BigDecimal amount) {

        long startTime = System.nanoTime();

        if (transactionId == null || transactionId.isBlank()
                || transactionId.length() > 36) {

            return rejectRequest(
                    transactionId, sourceAccountId,
                    destinationAccountId,
                    "TRANSFER", amount,
                    "INVALID_TRANSACTION_ID",
                    "Invalid transaction ID."
            );
        }

        if (!isValidAmount(amount)) {

            return rejectRequest(
                    transactionId, sourceAccountId,
                    destinationAccountId,
                    "TRANSFER", amount,
                    "INVALID_AMOUNT",
                    "Invalid transfer amount."
            );
        }

        if (sourceAccountId == destinationAccountId) {

            return rejectRequest(
                    transactionId, sourceAccountId,
                    destinationAccountId,
                    "TRANSFER", amount,
                    "SAME_ACCOUNT_TRANSFER",
                    "Cannot transfer to the same account."
            );
        }

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            boolean commitAttempted = false;

            try {
                long firstAccountId = Math.min(sourceAccountId, destinationAccountId);
                long secondAccountId = Math.max(sourceAccountId, destinationAccountId);

                Account firstAccount =
                        accountDAO.getAccountByIdForUpdate(connection, firstAccountId);

                Account secondAccount =
                        accountDAO.getAccountByIdForUpdate(connection, secondAccountId);

                Account sourceAccount;
                Account destinationAccount;

                if (sourceAccountId == firstAccountId) {
                    sourceAccount = firstAccount;
                    destinationAccount = secondAccount;
                } else {
                    sourceAccount = secondAccount;
                    destinationAccount = firstAccount;
                }

                Transaction existingTransaction =
                        transactionDAO.getTransactionById(connection, transactionId);

                if (existingTransaction != null) {

                    boolean sameRequest =
                            "TRANSFER".equals(existingTransaction.getTransactionType())
                                    && Objects.equals(
                                    existingTransaction.getSourceAccountId(),
                                    sourceAccountId)
                                    && Objects.equals(
                                    existingTransaction.getDestinationAccountId(),
                                    destinationAccountId)
                                    && existingTransaction.getAmount().compareTo(amount) == 0;

                    connection.rollback();

                    if (!sameRequest) {
                        System.out.println("Transaction ID conflict.");
                        return false;
                    }

                    System.out.println("Transaction already processed. Status: "
                            + existingTransaction.getStatus());

                    return "SUCCESS".equals(existingTransaction.getStatus());
                }

                if (sourceAccount == null || destinationAccount == null) {
                    connection.rollback();

                    return rejectRequest(
                            transactionId, sourceAccountId,
                            destinationAccountId,
                            "TRANSFER", amount,
                            "ACCOUNT_NOT_FOUND",
                            "Source or destination account not found."
                    );
                }

                if (!"ACTIVE".equalsIgnoreCase(sourceAccount.getStatus()) ||
                        !"ACTIVE".equalsIgnoreCase(destinationAccount.getStatus())) {

                    return recordUnsuccessfulTransaction(
                            connection, transactionId,
                            sourceAccountId, destinationAccountId,
                            "TRANSFER", amount,
                            "REJECTED",
                            "INACTIVE_ACCOUNT",
                            "Account is inactive.",
                            startTime
                    );
                }

                if (sourceAccount.getBalance().compareTo(amount) < 0) {
                    return recordUnsuccessfulTransaction(
                            connection, transactionId,
                            sourceAccountId, destinationAccountId,
                            "TRANSFER", amount,
                            "REJECTED",
                            "INSUFFICIENT_BALANCE",
                            "Insufficient balance.",
                            startTime
                    );
                }

                BigDecimal newSourceBalance =
                        sourceAccount.getBalance().subtract(amount);

                BigDecimal newDestinationBalance =
                        destinationAccount.getBalance().add(amount);

                if (newDestinationBalance.compareTo(MAX_BALANCE) > 0) {
                    return recordUnsuccessfulTransaction(
                            connection, transactionId,
                            sourceAccountId, destinationAccountId,
                            "TRANSFER", amount,
                            "REJECTED",
                            "BALANCE_LIMIT_EXCEEDED",
                            "Destination account balance limit exceeded.",
                            startTime
                    );
                }

                boolean sourceUpdated = accountDAO.updateBalance(
                        connection, sourceAccountId, newSourceBalance
                );

                if (!sourceUpdated) {
                    throw new SQLException("Source account update failed.");
                }

                boolean destinationUpdated = accountDAO.updateBalance(
                        connection, destinationAccountId, newDestinationBalance
                );

                if (!destinationUpdated) {
                    throw new SQLException("Destination account update failed.");
                }

                Transaction transaction = new Transaction();

                transaction.setTransactionId(transactionId);
                transaction.setSourceAccountId(sourceAccountId);
                transaction.setDestinationAccountId(destinationAccountId);
                transaction.setTransactionType("TRANSFER");
                transaction.setAmount(amount);
                transaction.setStatus("SUCCESS");

                boolean saved = transactionDAO.saveTransaction(
                        connection, transaction
                );

                if (!saved) {
                    throw new SQLException("Transaction record could not be saved.");
                }

                recordAudit(
                        connection,
                        transactionId,
                        "TRANSACTION_COMPLETED",
                        startTime
                );

                connection.commit();

                commitAttempted = true;
                connection.commit();

                System.out.println("Transfer successful!");
                System.out.println("Source account balance: " + newSourceBalance);
                System.out.println("Destination account balance: " + newDestinationBalance);

                return true;

            } catch (SQLIntegrityConstraintViolationException e) {

                connection.rollback();

                if (commitAttempted) {
                    System.err.println(
                            "Commit outcome uncertain. Retry using the same transaction ID."
                    );
                    return false;
                }

                if (e.getErrorCode() == 1062) {

                    Transaction existingTransaction =
                            transactionDAO.getTransactionById(
                                    connection, transactionId);

                    connection.rollback();

                    if (existingTransaction != null) {

                        boolean sameRequest =
                                "TRANSFER".equals(existingTransaction.getTransactionType())
                                        && Objects.equals(
                                        existingTransaction.getSourceAccountId(),
                                        sourceAccountId)
                                        && Objects.equals(
                                        existingTransaction.getDestinationAccountId(),
                                        destinationAccountId)
                                        && existingTransaction.getAmount().compareTo(amount) == 0;

                        if (sameRequest) {
                            System.out.println("Transaction already processed.");
                            return "SUCCESS".equals(existingTransaction.getStatus());
                        }

                        return recordTechnicalFailure(
                                transactionId, sourceAccountId,
                                destinationAccountId,
                                "TRANSFER", amount,
                                "CONSTRAINT_VIOLATION",
                                "Transfer database constraint violation.",
                                startTime
                        );
                    }
                }

                System.out.println("Transfer constraint violation: " + e.getMessage());
                return false;

            } catch (Exception e) {
                connection.rollback();

                if (commitAttempted || e instanceof CommitOutcomeUnknownException) {
                    System.err.println(
                            "Commit outcome uncertain. Retry using the same transaction ID."
                    );
                    return false;
                }

                return recordTechnicalFailure(
                        transactionId, sourceAccountId,
                        destinationAccountId,
                        "TRANSFER", amount,
                        "PROCESSING_ERROR",
                        "Transfer processing failed.",
                        startTime
                );
            }

        } catch (SQLException e) {
            System.err.println(
                    "Database operation failed. Transaction ID: "
                            + transactionId
                            + ", SQLState: " + e.getSQLState()
                            + ", Error code: " + e.getErrorCode()
            );

            return false;
        }
    }

}
