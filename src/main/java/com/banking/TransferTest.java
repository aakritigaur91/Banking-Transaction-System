package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class TransferTest {

    public static void main(String[] args) {

        TransactionService transactionService =
                new TransactionService();

        String transactionId = "TEST-TRANSFER-001";

        boolean firstResult = transactionService.transfer(
                transactionId, 1, 2, new BigDecimal("1000.00")
        );

        boolean secondResult = transactionService.transfer(
                transactionId, 1, 2, new BigDecimal("1000.00")
        );

        System.out.println("First request: " + firstResult);
        System.out.println("Second request: " + secondResult);
    }
}