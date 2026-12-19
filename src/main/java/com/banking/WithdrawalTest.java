package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class WithdrawalTest {

    public static void main(String[] args) {

        TransactionService transactionService =
                new TransactionService();

        String transactionId = "TEST-WITHDRAWAL-001";

        boolean firstResult = transactionService.withdraw(
                transactionId, 1, new BigDecimal("500.00")
        );

        boolean secondResult = transactionService.withdraw(
                transactionId, 1, new BigDecimal("500.00")
        );

        System.out.println("First request: " + firstResult);
        System.out.println("Second request: " + secondResult);
    }
}