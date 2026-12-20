package com.banking.controller;

import com.banking.database.DBConnection;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.sql.*;
import java.util.*;
import com.banking.model.TransactionApiRequest;
import com.banking.service.TransactionService;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService =
            new TransactionService();

    @GetMapping
    public List<Map<String, Object>> getTransactions(
            @RequestParam(defaultValue = "50") int limit) {

        if (limit < 1 || limit > 500) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Limit must be between 1 and 500"
            );
        }

        String sql = """
                SELECT transaction_id,
                       source_account_id,
                       destination_account_id,
                       transaction_type,
                       amount,
                       status,
                       created_at
                FROM `TRANSACTION`
                ORDER BY created_at DESC,
                         transaction_id DESC
                LIMIT ?
                """;

        List<Map<String, Object>> transactions =
                new ArrayList<>();

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, limit);

            try (ResultSet rs = statement.executeQuery()) {

                while (rs.next()) {

                    Map<String, Object> transaction =
                            new LinkedHashMap<>();

                    transaction.put("transactionId",
                            rs.getString("transaction_id"));

                    transaction.put("sourceAccountId",
                            rs.getObject("source_account_id"));

                    transaction.put("destinationAccountId",
                            rs.getObject("destination_account_id"));

                    transaction.put("transactionType",
                            rs.getString("transaction_type"));

                    transaction.put("amount",
                            rs.getBigDecimal("amount"));

                    transaction.put("status",
                            rs.getString("status"));

                    transaction.put("createdAt",
                            rs.getTimestamp("created_at")
                                    .toLocalDateTime());

                    transactions.add(transaction);
                }
            }

            return transactions;

        } catch (SQLException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to retrieve transactions"
            );
        }
    }

    @PostMapping
    public Map<String, Object> processTransaction(
            @RequestBody TransactionApiRequest request) {

        if (request.transactionType() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Transaction type is required"
            );
        }

        boolean result;

        switch (request.transactionType()) {

            case "DEPOSIT" -> {

                if (request.destinationAccountId() == null
                        || request.sourceAccountId() != null) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Invalid deposit account configuration"
                    );
                }

                result = transactionService.deposit(
                        request.transactionId(),
                        request.destinationAccountId(),
                        request.amount()
                );
            }

            case "WITHDRAWAL" -> {

                if (request.sourceAccountId() == null
                        || request.destinationAccountId() != null) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Invalid withdrawal account configuration"
                    );
                }

                result = transactionService.withdraw(
                        request.transactionId(),
                        request.sourceAccountId(),
                        request.amount()
                );
            }

            case "TRANSFER" -> {

                if (request.sourceAccountId() == null
                        || request.destinationAccountId() == null) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Both accounts are required"
                    );
                }

                result = transactionService.transfer(
                        request.transactionId(),
                        request.sourceAccountId(),
                        request.destinationAccountId(),
                        request.amount()
                );
            }

            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported transaction type"
            );
        }

        Map<String, Object> response = new LinkedHashMap<>();

        response.put("transactionId", request.transactionId());
        response.put("success", result);

        response.put("message", result
                ? "Transaction successful"
                : "Transaction not confirmed. Check transaction history before retrying.");

        return response;
    }
}