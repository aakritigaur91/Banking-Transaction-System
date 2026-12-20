package com.banking.controller;

import com.banking.database.DBConnection;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.sql.*;
import java.util.*;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    @GetMapping
    public List<Map<String, Object>> getAccounts() {

        String sql = """
                SELECT a.account_id,
                       a.customer_id,
                       c.name AS customer_name,
                       a.balance,
                       a.status
                FROM ACCOUNT a
                JOIN CUSTOMER c
                  ON a.customer_id = c.customer_id
                ORDER BY a.account_id
                """;

        List<Map<String, Object>> accounts =
                new ArrayList<>();

        try (Connection connection = DBConnection.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {

            while (rs.next()) {

                Map<String, Object> account =
                        new LinkedHashMap<>();

                account.put("accountId",
                        rs.getLong("account_id"));

                account.put("customerId",
                        rs.getInt("customer_id"));

                account.put("customerName",
                        rs.getString("customer_name"));

                account.put("balance",
                        rs.getBigDecimal("balance"));

                account.put("status",
                        rs.getString("status"));

                accounts.add(account);
            }

            return accounts;

        } catch (SQLException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to retrieve accounts"
            );
        }
    }
}