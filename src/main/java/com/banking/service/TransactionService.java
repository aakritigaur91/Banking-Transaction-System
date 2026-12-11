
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

}
