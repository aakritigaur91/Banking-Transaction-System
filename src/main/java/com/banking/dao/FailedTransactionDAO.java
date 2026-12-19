
package com.banking.dao;

import com.banking.database.DBConnection;
import com.banking.model.FailedTransaction;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public class FailedTransactionDAO {

    public boolean saveFailedTransaction(Connection connection,
                                         FailedTransaction failedTransaction)
            throws SQLException {

        String sql = "INSERT INTO FAILED_TRANSACTION " +
                "(transaction_id, error_category, reason) " +
                "VALUES (?, ?, ?)";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, failedTransaction.getTransactionId());
            statement.setString(2, failedTransaction.getErrorCategory());
            statement.setString(3, failedTransaction.getReason());

            return statement.executeUpdate() > 0;
        }
    }

    public boolean saveFailedTransaction(FailedTransaction failedTransaction) {

        try (Connection connection = DBConnection.getConnection()) {

            return saveFailedTransaction(connection, failedTransaction);

        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }
}
