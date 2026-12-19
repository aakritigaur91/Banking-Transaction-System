package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class TechnicalFailureTest {

    public static void main(String[] args) {

        TransactionService service = new TransactionService();

        boolean result = service.transfer(
                "TEST-FAILURE-001",
                1L,
                2L,
                new BigDecimal("1000.00")
        );

        System.out.println("Result: " + result);
    }
}