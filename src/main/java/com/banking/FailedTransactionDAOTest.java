
package com.banking;

import com.banking.dao.TransactionDAO;
import com.banking.dao.FailedTransactionDAO;
import com.banking.database.DBConnection;
import com.banking.model.Transaction;
import com.banking.model.FailedTransaction;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;

public class FailedTransactionDAOTest {

    public static void main(String[] args) {

        String transactionId = "TEST-20261127-003";

        // First, save the rejected transaction
        Transaction transaction = new Transaction();

        transaction.setTransactionId(transactionId);
        transaction.setSourceAccountId(1L);
        transaction.setDestinationAccountId(null);
        transaction.setTransactionType("WITHDRAWAL");
        transaction.setAmount(new BigDecimal("20000.00"));
        transaction.setStatus("REJECTED");

        TransactionDAO transactionDAO = new TransactionDAO();

        boolean transactionSaved = false;

        try (Connection connection = DBConnection.getConnection()) {

            transactionSaved = transactionDAO.saveTransaction(
                    connection, transaction
            );

        } catch (SQLException e) {
            e.printStackTrace();
        }

        if (!transactionSaved) {
            System.out.println("Could not save transaction.");
            return;
        }

        // Now, save the rejection details
        FailedTransaction failedTransaction = new FailedTransaction();

        failedTransaction.setTransactionId(transactionId);
        failedTransaction.setErrorCategory("INSUFFICIENT_BALANCE");
        failedTransaction.setReason(
                "Account has insufficient balance for withdrawal."
        );

        FailedTransactionDAO failedDAO = new FailedTransactionDAO();

        boolean result = failedDAO.saveFailedTransaction(failedTransaction);

        if (result) {
            System.out.println(
                    "Failed transaction record saved successfully!"
            );
        } else {
            System.out.println(
                    "Failed transaction record could not be saved."
            );
        }
    }
}
