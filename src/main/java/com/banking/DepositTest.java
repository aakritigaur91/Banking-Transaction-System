package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class DepositTest {

    public static void main(String[] args) {

        TransactionService transactionService =
                new TransactionService();

        boolean result = transactionService.deposit(
                "TEST-AUDIT-001",
                1,
                new BigDecimal("500.00")
        );

        System.out.println("Deposit result: " + result);
    }
}