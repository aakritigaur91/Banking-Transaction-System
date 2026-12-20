package com.banking.dao;

import com.banking.database.DBConnection;

import java.sql.Connection;
import java.sql.Statement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

public class DashboardDAO {

    public Map<String, Object> getDashboardStats()
            throws SQLException {

        String sql = """
                SELECT
                    (SELECT COUNT(*) FROM CUSTOMER)
                        AS total_customers,

                    (SELECT COUNT(*) FROM ACCOUNT)
                        AS total_accounts,

                    (SELECT COUNT(*) FROM `TRANSACTION`)
                        AS total_transactions,

                    (SELECT COUNT(*) FROM `TRANSACTION`
                     WHERE status = 'SUCCESS')
                        AS successful_transactions,

                    (SELECT COUNT(*) FROM `TRANSACTION`
                     WHERE status = 'FAILED')
                        AS failed_transactions,

                    (SELECT COUNT(*) FROM `TRANSACTION`
                     WHERE status = 'REJECTED')
                        AS rejected_transactions,

                    (SELECT COUNT(*) FROM REJECTED_REQUEST)
                        AS rejected_requests,

                    (SELECT COALESCE(SUM(balance), 0)
                     FROM ACCOUNT)
                        AS total_balance
                """;

        Map<String, Object> stats = new LinkedHashMap<>();

        try (Connection connection = DBConnection.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {

            if (rs.next()) {
                stats.put("totalCustomers",
                        rs.getLong("total_customers"));

                stats.put("totalAccounts",
                        rs.getLong("total_accounts"));

                stats.put("totalTransactions",
                        rs.getLong("total_transactions"));

                stats.put("successfulTransactions",
                        rs.getLong("successful_transactions"));

                stats.put("failedTransactions",
                        rs.getLong("failed_transactions"));

                stats.put("rejectedTransactions",
                        rs.getLong("rejected_transactions"));

                stats.put("rejectedRequests",
                        rs.getLong("rejected_requests"));

                stats.put("totalBalance",
                        rs.getBigDecimal("total_balance"));
            }
        }

        return stats;
    }
}