
package com.banking.service;

import com.banking.dao.AccountDAO;
import com.banking.dao.TransactionDAO;
import com.banking.database.DBConnection;
import com.banking.model.Account;
import com.banking.model.Transaction;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

public class TransactionService {

    private final AccountDAO accountDAO = new AccountDAO();
    private final TransactionDAO transactionDAO = new TransactionDAO();

    public boolean deposit(long accountId, BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            System.out.println("Invalid deposit amount.");
            return false;
        }

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                Account account = accountDAO.getAccountById(connection, accountId);

                if (account == null) {
                    throw new IllegalArgumentException("Account not found.");
                }

                if (!"ACTIVE".equalsIgnoreCase(account.getStatus())) {
                    throw new IllegalArgumentException("Account is inactive.");
                }

                BigDecimal newBalance = account.getBalance().add(amount);

                boolean updated = accountDAO.updateBalance(
                        connection, accountId, newBalance
                );

                if (!updated) {
                    throw new SQLException("Account balance update failed.");
                }

                Transaction transaction = new Transaction();

                transaction.setTransactionId(UUID.randomUUID().toString());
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

                connection.commit();

                System.out.println("Deposit successful!");
                System.out.println("New balance: " + newBalance);

                return true;

            } catch (Exception e) {
                connection.rollback();
                System.out.println("Deposit failed: " + e.getMessage());
                return false;
            }

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            return false;
        }
    }


    public boolean withdraw(long accountId, BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            System.out.println("Invalid withdrawal amount.");
            return false;
        }

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                Account account = accountDAO.getAccountById(connection, accountId);

                if (account == null) {
                    throw new IllegalArgumentException("Account not found.");
                }

                if (!"ACTIVE".equalsIgnoreCase(account.getStatus())) {
                    throw new IllegalArgumentException("Account is inactive.");
                }

                if (account.getBalance().compareTo(amount) < 0) {
                    throw new IllegalArgumentException("Insufficient balance.");
                }

                BigDecimal newBalance = account.getBalance().subtract(amount);

                boolean updated = accountDAO.updateBalance(
                        connection, accountId, newBalance
                );

                if (!updated) {
                    throw new SQLException("Account balance update failed.");
                }

                Transaction transaction = new Transaction();

                transaction.setTransactionId(UUID.randomUUID().toString());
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

                connection.commit();

                System.out.println("Withdrawal successful!");
                System.out.println("New balance: " + newBalance);

                return true;

            } catch (Exception e) {
                connection.rollback();
                System.out.println("Withdrawal failed: " + e.getMessage());
                return false;
            }

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            return false;
        }
    }

    public boolean transfer(long sourceAccountId,
                            long destinationAccountId,
                            BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            System.out.println("Invalid transfer amount.");
            return false;
        }

        if (sourceAccountId == destinationAccountId) {
            System.out.println("Cannot transfer to the same account.");
            return false;
        }

        try (Connection connection = DBConnection.getConnection()) {

            connection.setAutoCommit(false);

            try {
                Account sourceAccount =
                        accountDAO.getAccountById(connection, sourceAccountId);

                Account destinationAccount =
                        accountDAO.getAccountById(connection, destinationAccountId);

                if (sourceAccount == null || destinationAccount == null) {
                    throw new IllegalArgumentException("Account not found.");
                }

                if (!"ACTIVE".equalsIgnoreCase(sourceAccount.getStatus()) ||
                        !"ACTIVE".equalsIgnoreCase(destinationAccount.getStatus())) {

                    throw new IllegalArgumentException("Account is inactive.");
                }

                if (sourceAccount.getBalance().compareTo(amount) < 0) {
                    throw new IllegalArgumentException("Insufficient balance.");
                }

                BigDecimal newSourceBalance =
                        sourceAccount.getBalance().subtract(amount);

                BigDecimal newDestinationBalance =
                        destinationAccount.getBalance().add(amount);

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

                transaction.setTransactionId(UUID.randomUUID().toString());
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

                connection.commit();

                System.out.println("Transfer successful!");
                System.out.println("Source account balance: " + newSourceBalance);
                System.out.println("Destination account balance: " + newDestinationBalance);

                return true;

            } catch (Exception e) {
                connection.rollback();
                System.out.println("Transfer failed: " + e.getMessage());
                return false;
            }

        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            return false;
        }
    }

}
