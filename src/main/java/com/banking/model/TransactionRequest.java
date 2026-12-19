package com.banking.model;

import java.math.BigDecimal;

public record TransactionRequest(
        String transactionId,
        Long sourceAccountId,
        Long destinationAccountId,
        String transactionType,
        BigDecimal amount
) {
}