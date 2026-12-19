package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class RejectedRequestTest {

    public static void main(String[] args) {

        TransactionService service = new TransactionService();

//        // Test 1: Negative deposit amount
//        service.deposit(
//                "TEST-REJECT-001",
//                1L,
//                new BigDecimal("-500.00")
//        );
//
//        // Test 2: Zero withdrawal amount
//        service.withdraw(
//                "TEST-REJECT-002",
//                1L,
//                BigDecimal.ZERO
//        );
//
//        // Test 3: Same-account transfer
//        service.transfer(
//                "TEST-REJECT-003",
//                1L,
//                1L,
//                new BigDecimal("500.00")
//        );
//
//        // Test 4: Invalid transaction ID
//        service.deposit(
//                null,
//                1L,
//                new BigDecimal("500.00")
//        );

        // Test 5: Deposit into nonexistent account
        service.deposit(
                "TEST-REJECT-005",
                99999L,
                new BigDecimal("500.00")
        );

// Test 6: Withdrawal from nonexistent account
        service.withdraw(
                "TEST-REJECT-006",
                99999L,
                new BigDecimal("500.00")
        );

// Test 7: Transfer to nonexistent account
        service.transfer(
                "TEST-REJECT-007",
                1L,
                99999L,
                new BigDecimal("500.00")
        );
    }
}