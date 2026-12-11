
package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class WithdrawalTest {

    public static void main(String[] args) {

        TransactionService transactionService = new TransactionService();

        boolean result = transactionService.withdraw(
                1,
                new BigDecimal("999999.00")
        );

        if (result) {
            System.out.println("Withdrawal test passed!");
        } else {
            System.out.println("Withdrawal test failed!");
        }
    }
}
