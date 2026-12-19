package com.banking;

import com.banking.service.TransactionService;
import java.math.BigDecimal;

public class BusinessRejectionTest {

    public static void main(String[] args) {

        TransactionService service = new TransactionService();

        service.withdraw(
                "TEST-BUSINESS-001",
                1L,
                new BigDecimal("9999999999999.99")
        );

        service.transfer(
                "TEST-BUSINESS-002",
                1L,
                2L,
                new BigDecimal("9999999999999.99")
        );
    }
}