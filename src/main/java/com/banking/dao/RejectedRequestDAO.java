package com.banking.dao;

import com.banking.database.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.math.BigDecimal;

public class RejectedRequestDAO {

    public boolean saveRejectedRequest(
            String transactionId,
            Long sourceAccountId,
            Long destinationAccountId,
            String transactionType,
            BigDecimal amount,
            String errorCategory,
            String reason) throws SQLException {

        String sql = "INSERT INTO REJECTED_REQUEST " +
                "(transaction_id, source_account_id, " +
                "destination_account_id, transaction_type, " +
                "requested_amount, error_category, reason, thread_name) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, transactionId);

            if (sourceAccountId != null) {
                statement.setLong(2, sourceAccountId);
            } else {
                statement.setNull(2, Types.BIGINT);
            }

            if (destinationAccountId != null) {
                statement.setLong(3, destinationAccountId);
            } else {
                statement.setNull(3, Types.BIGINT);
            }

            statement.setString(4, transactionType);

            statement.setString(5,
                    amount == null ? null : amount.toString());

            statement.setString(6, errorCategory);
            statement.setString(7, reason);
            statement.setString(8, Thread.currentThread().getName());

            return statement.executeUpdate() > 0;
        }
    }
}