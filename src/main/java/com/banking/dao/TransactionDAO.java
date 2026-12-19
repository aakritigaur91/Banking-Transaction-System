
package com.banking.dao;

import java.sql.ResultSet;
import com.banking.database.DBConnection;
import com.banking.model.Transaction;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

public class TransactionDAO {


    public boolean saveTransaction(Connection connection, Transaction transaction)
            throws SQLException {

        String sql = "INSERT INTO `TRANSACTION` " +
                "(transaction_id, source_account_id, destination_account_id, " +
                "transaction_type, amount, status) " +
                "VALUES (?, ?, ?, ?, ?, ?)";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, transaction.getTransactionId());

            if (transaction.getSourceAccountId() != null) {
                statement.setLong(2, transaction.getSourceAccountId());
            } else {
                statement.setNull(2, java.sql.Types.BIGINT);
            }

            if (transaction.getDestinationAccountId() != null) {
                statement.setLong(3, transaction.getDestinationAccountId());
            } else {
                statement.setNull(3, java.sql.Types.BIGINT);
            }

            statement.setString(4, transaction.getTransactionType());
            statement.setBigDecimal(5, transaction.getAmount());
            statement.setString(6, transaction.getStatus());

            return statement.executeUpdate() > 0;
        }
    }

    public Transaction getTransactionById(Connection connection,
                                          String transactionId)
            throws SQLException {

        String sql = "SELECT * FROM `TRANSACTION` WHERE transaction_id = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, transactionId);

            try (ResultSet resultSet = statement.executeQuery()) {

                if (resultSet.next()) {

                    Transaction transaction = new Transaction();

                    transaction.setTransactionId(
                            resultSet.getString("transaction_id"));

                    transaction.setSourceAccountId(
                            resultSet.getObject("source_account_id", Long.class));

                    transaction.setDestinationAccountId(
                            resultSet.getObject("destination_account_id", Long.class));

                    transaction.setTransactionType(
                            resultSet.getString("transaction_type"));

                    transaction.setAmount(
                            resultSet.getBigDecimal("amount"));

                    transaction.setStatus(
                            resultSet.getString("status"));

                    transaction.setCreatedAt(
                            resultSet.getTimestamp("created_at").toLocalDateTime());

                    return transaction;
                }
            }
        }

        return null;
    }

}
