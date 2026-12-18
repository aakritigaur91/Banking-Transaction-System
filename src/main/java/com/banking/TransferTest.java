package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class TransferTest {

    public static void main(String[] args) {

        TransactionService transactionService =
                new TransactionService();

        boolean result = transactionService.transfer(
                1,
                2,
                new BigDecimal("2000.00")
        );

        if (result) {
            System.out.println("Transfer test passed!");
        } else {
            System.out.println("Transfer test failed!");
        }
    }
}