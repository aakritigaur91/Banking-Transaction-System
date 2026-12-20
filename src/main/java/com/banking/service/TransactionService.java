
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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TransactionService {

    private static final BigDecimal MAX_BALANCE =
            new BigDecimal("9999999999999.99");

    private static final Logger logger =
            LoggerFactory.getLogger(TransactionService.class);

    private final AccountDAO accountDAO = new AccountDAO();
    private final TransactionDAO transactionDAO = new TransactionDAO();
    private final TransactionAuditDAO transactionAuditDAO =
            new TransactionAuditDAO();
    private final RejectedRequestDAO rejectedRequestDAO =
            new RejectedRequestDAO();
    private final FailedTransactionDAO failedTransactionDAO =
            new FailedTransactionDAO();

    private void logTransaction(
            String transactionId,
            Long sourceAccountId,
            Long destinationAccountId,
            String operation,
            String result,
            String errorCategory,
            long startTime) {

        transactionId = transactionId == null
                ? "NULL"
                : transactionId.matches("[a-zA-Z0-9_-]{1,36}")
                ? transactionId
                : "[REDACTED]";

        long durationMs = TimeUnit.NANOSECONDS.toMillis(
                System.nanoTime() - startTime);

        String message = "transactionId={} sourceAccountId={} " +
                "destinationAccountId={} operation={} result={} " +
                "durationMs={} errorCategory={}";

        if ("SUCCESS".equals(result) ||
                "DUPLICATE".equals(result)) {
            logger.info(message, transactionId, sourceAccountId,
                    destinationAccountId, operation, result,
                    durationMs, errorCategory);
        } else if ("REJECTED".equals(result)) {
            logger.warn(message, transactionId, sourceAccountId,
                    destinationAccountId, operation, result,
                    durationMs, errorCategory);
        } else {
            logger.error(message, transactionId, sourceAccountId,
                    destinationAccountId, operation, result,
                    durationMs, errorCategory);
        }
    }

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
            String reason,
            long startTime) {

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
                logger.error("Rejection record could not be saved.");
            }

        } catch (SQLException e) {
            logger.error("Rejection recording failed: SQLState={} errorCode={}",
                    e.getSQLState(), e.getErrorCode());
        }

        logTransaction(
                transactionId,
                sourceAccountId,
                destinationAccountId,
                transactionType,
                "REJECTED",
                errorCategory,
                startTime
        );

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

        logTransaction(
                transactionId,
                sourceAccountId,
                destinationAccountId,
                transactionType,
                status,
                errorCategory,
                startTime
        );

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

                    boolean sameRequest =
                            transactionType.equals(existingTransaction.getTransactionType())
                                    && Objects.equals(sourceAccountId,
                                    existingTransaction.getSourceAccountId())
                                    && Objects.equals(destinationAccountId,
                                    existingTransaction.getDestinationAccountId())
                                    && existingTransaction.getAmount().compareTo(amount) == 0;

                    if (!sameRequest) {
                        logTransaction(
                                transactionId, sourceAccountId, destinationAccountId,
                                transactionType, "REJECTED",
                                "TRANSACTION_ID_CONFLICT", startTime
                        );
                        return false;
                    }

                    logTransaction(
                            transactionId, sourceAccountId, destinationAccountId,
                            transactionType, "DUPLICATE",
                            "EXISTING_" + existingTransaction.getStatus(),
                            startTime
                    );

                    return "SUCCESS".equals(existingTransaction.getStatus());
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
                    logTransaction(
                            transactionId, sourceAccountId, destinationAccountId,
                            transactionType, "UNKNOWN",
                            "COMMIT_OUTCOME_UNKNOWN", startTime
                    );
                    return false;
                }

                logTransaction(
                        transactionId, sourceAccountId, destinationAccountId,
                        transactionType, "UNKNOWN",
                        "FAILURE_RECORDING_ERROR", startTime
                );
                return false;
            }

        } catch (SQLException e) {
            logTransaction(
                    transactionId, sourceAccountId, destinationAccountId,
                    transactionType, "UNKNOWN",
                    "DATABASE_ERROR", startTime
            );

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
                    "Invalid transaction ID.",
                    startTime

            );
        }

        if (!isValidAmount(amount)) {

            return rejectRequest(
                    transactionId, null, accountId,
                    "DEPOSIT", amount,
                    "INVALID_AMOUNT",
                    "Invalid deposit amount.",
                    startTime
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
                        logTransaction(
                                transactionId, null, accountId,
                                "DEPOSIT", "REJECTED",
                                "TRANSACTION_ID_CONFLICT", startTime
                        );
                        return false;
                    }

                    logTransaction(
                            transactionId, null, accountId,
                            "DEPOSIT", "DUPLICATE",
                            "EXISTING_" + existingTransaction.getStatus(),
                            startTime
                    );

                    return "SUCCESS".equals(existingTransaction.getStatus());
                }

                if (account == null) {
                    connection.rollback();

                    return rejectRequest(
                            transactionId, null, accountId,
                            "DEPOSIT", amount,
                            "ACCOUNT_NOT_FOUND",
                            "Account not found.",
                            startTime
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

                logTransaction(
                        transactionId, null, accountId,
                        "DEPOSIT", "SUCCESS", "NONE", startTime
                );

                return true;

            } catch (SQLIntegrityConstraintViolationException e) {

                connection.rollback();

                if (commitAttempted) {
                    logTransaction(
                            transactionId, null, accountId,
                            "DEPOSIT", "UNKNOWN",
                            "COMMIT_OUTCOME_UNKNOWN", startTime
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
                                "DEPOSIT".equals(existingTransaction.getTransactionType())
                                        && existingTransaction.getSourceAccountId() == null
                                        && Objects.equals(
                                        existingTransaction.getDestinationAccountId(),
                                        accountId)
                                        && existingTransaction.getAmount().compareTo(amount) == 0;

                        if (sameRequest) {
                            logTransaction(
                                    transactionId, null, accountId,
                                    "DEPOSIT", "DUPLICATE",
                                    "EXISTING_" + existingTransaction.getStatus(),
                                    startTime
                            );

                            return "SUCCESS".equals(existingTransaction.getStatus());
                        }

                        logTransaction(
                                transactionId, null, accountId,
                                "DEPOSIT", "REJECTED",
                                "TRANSACTION_ID_CONFLICT", startTime
                        );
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
                    logTransaction(
                            transactionId, null, accountId,
                            "DEPOSIT", "UNKNOWN",
                            "COMMIT_OUTCOME_UNKNOWN", startTime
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
            logTransaction(
                    transactionId, null, accountId,
                    "DEPOSIT", "UNKNOWN",
                    "DATABASE_ERROR", startTime
            );

            logTransaction(
                    transactionId, null, accountId,
                    "DEPOSIT", "UNKNOWN",
                    "DATABASE_ERROR", startTime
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
                    "Invalid transaction ID.",
                    startTime
            );
        }

        if (!isValidAmount(amount)) {

            return rejectRequest(
                    transactionId, accountId, null,
                    "WITHDRAWAL", amount,
                    "INVALID_AMOUNT",
                    "Invalid withdrawal amount.",
                    startTime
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
                        logTransaction(
                                transactionId, accountId, null,
                                "WITHDRAWAL", "REJECTED",
                                "TRANSACTION_ID_CONFLICT", startTime
                        );
                        return false;
                    }

                    logTransaction(
                            transactionId, accountId, null,
                            "WITHDRAWAL", "DUPLICATE",
                            "EXISTING_" + existingTransaction.getStatus(),
                            startTime
                    );

                    return "SUCCESS".equals(existingTransaction.getStatus());
                }

                if (account == null) {
                    connection.rollback();

                    return rejectRequest(
                            transactionId, accountId, null,
                            "WITHDRAWAL", amount,
                            "ACCOUNT_NOT_FOUND",
                            "Account not found.",
                            startTime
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

                logTransaction(
                        transactionId, accountId, null,
                        "WITHDRAWAL", "SUCCESS", "NONE", startTime
                );

                return true;

            } catch (SQLIntegrityConstraintViolationException e) {

                connection.rollback();

                if (commitAttempted) {
                    logTransaction(
                            transactionId, accountId, null,
                            "WITHDRAWAL", "UNKNOWN",
                            "COMMIT_OUTCOME_UNKNOWN", startTime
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
                            logTransaction(
                                    transactionId, accountId, null,
                                    "WITHDRAWAL", "DUPLICATE",
                                    "EXISTING_" + existingTransaction.getStatus(),
                                    startTime
                            );

                            return "SUCCESS".equals(existingTransaction.getStatus());
                        }

                        logTransaction(
                                transactionId, accountId, null,
                                "WITHDRAWAL", "REJECTED",
                                "TRANSACTION_ID_CONFLICT", startTime
                        );

                        return false;
                    }
                }

                return recordTechnicalFailure(
                        transactionId, accountId, null,
                        "WITHDRAWAL", amount,
                        "CONSTRAINT_VIOLATION",
                        "Withdrawal database constraint violation.",
                        startTime
                );

            } catch (Exception e) {
                connection.rollback();

                if (commitAttempted || e instanceof CommitOutcomeUnknownException) {
                    logTransaction(
                            transactionId, accountId, null,
                            "WITHDRAWAL", "UNKNOWN",
                            "COMMIT_OUTCOME_UNKNOWN", startTime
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
            logTransaction(
                    transactionId, accountId, null,
                    "WITHDRAWAL", "UNKNOWN",
                    "DATABASE_ERROR", startTime
            );

            logTransaction(
                    transactionId, accountId, null,
                    "WITHDRAWAL", "UNKNOWN",
                    "DATABASE_ERROR", startTime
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
                    "Invalid transaction ID.",
                    startTime
            );
        }

        if (!isValidAmount(amount)) {

            return rejectRequest(
                    transactionId, sourceAccountId,
                    destinationAccountId,
                    "TRANSFER", amount,
                    "INVALID_AMOUNT",
                    "Invalid transfer amount.",
                    startTime
            );
        }

        if (sourceAccountId == destinationAccountId) {

            return rejectRequest(
                    transactionId, sourceAccountId,
                    destinationAccountId,
                    "TRANSFER", amount,
                    "SAME_ACCOUNT_TRANSFER",
                    "Cannot transfer to the same account.",
                    startTime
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
                        logTransaction(
                                transactionId, sourceAccountId, destinationAccountId,
                                "TRANSFER", "REJECTED",
                                "TRANSACTION_ID_CONFLICT", startTime
                        );
                        return false;
                    }

                    logTransaction(
                            transactionId, sourceAccountId, destinationAccountId,
                            "TRANSFER", "DUPLICATE",
                            "EXISTING_" + existingTransaction.getStatus(),
                            startTime
                    );

                    return "SUCCESS".equals(existingTransaction.getStatus());

                }
                if (sourceAccount == null || destinationAccount == null) {
                    connection.rollback();

                    return rejectRequest(
                            transactionId, sourceAccountId,
                            destinationAccountId,
                            "TRANSFER", amount,
                            "ACCOUNT_NOT_FOUND",
                            "Source or destination account not found.",
                            startTime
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

                commitAttempted = true;
                connection.commit();

                logTransaction(
                        transactionId, sourceAccountId, destinationAccountId,
                        "TRANSFER", "SUCCESS", "NONE", startTime
                );

                return true;

            } catch (SQLIntegrityConstraintViolationException e) {

                connection.rollback();

                if (commitAttempted) {
                    logTransaction(
                            transactionId, sourceAccountId, destinationAccountId,
                            "TRANSFER", "UNKNOWN",
                            "COMMIT_OUTCOME_UNKNOWN", startTime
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
                            logTransaction(
                                    transactionId, sourceAccountId, destinationAccountId,
                                    "TRANSFER", "DUPLICATE",
                                    "EXISTING_" + existingTransaction.getStatus(),
                                    startTime
                            );

                            return "SUCCESS".equals(existingTransaction.getStatus());
                        }

                        logTransaction(
                                transactionId, sourceAccountId, destinationAccountId,
                                "TRANSFER", "REJECTED",
                                "TRANSACTION_ID_CONFLICT", startTime
                        );

                        return false;
                    }
                }

                return recordTechnicalFailure(
                        transactionId, sourceAccountId,
                        destinationAccountId,
                        "TRANSFER", amount,
                        "CONSTRAINT_VIOLATION",
                        "Transfer database constraint violation.",
                        startTime
                );

            } catch (Exception e) {
                connection.rollback();

                if (commitAttempted || e instanceof CommitOutcomeUnknownException) {
                    logTransaction(
                            transactionId, sourceAccountId, destinationAccountId,
                            "TRANSFER", "UNKNOWN",
                            "COMMIT_OUTCOME_UNKNOWN", startTime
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
            logTransaction(
                    transactionId, sourceAccountId, destinationAccountId,
                    "TRANSFER", "UNKNOWN",
                    "DATABASE_ERROR", startTime
            );

            logTransaction(
                    transactionId, sourceAccountId, destinationAccountId,
                    "TRANSFER", "UNKNOWN",
                    "DATABASE_ERROR", startTime
            );

            return false;
        }
    }

}
