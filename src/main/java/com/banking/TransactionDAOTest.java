
package com.banking;

import com.banking.dao.TransactionDAO;
import com.banking.database.DBConnection;
import com.banking.model.Transaction;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;

public class TransactionDAOTest {

    public static void main(String[] args) {

        Transaction transaction = new Transaction();

        transaction.setTransactionId("TEST-20261127-001");
        transaction.setSourceAccountId(null);
        transaction.setDestinationAccountId(1L);
        transaction.setTransactionType("DEPOSIT");
        transaction.setAmount(new BigDecimal("500.00"));
        transaction.setStatus("SUCCESS");

        TransactionDAO transactionDAO = new TransactionDAO();

        boolean result = false;

        try (Connection connection = DBConnection.getConnection()) {

            result = transactionDAO.saveTransaction(
                    connection, transaction
            );

        } catch (SQLException e) {
            e.printStackTrace();
        }

        if (result) {
            System.out.println("Transaction saved successfully!");
        } else {
            System.out.println("Transaction could not be saved.");
        }
    }
}
