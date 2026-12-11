
package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class DepositTest {

    public static void main(String[] args) {

        TransactionService transactionService = new TransactionService();

        boolean result = transactionService.deposit(
                1,
                new BigDecimal("500.00")
        );

        if (result) {
            System.out.println("Deposit test passed!");
        } else {
            System.out.println("Deposit test failed!");
        }
    }
}
