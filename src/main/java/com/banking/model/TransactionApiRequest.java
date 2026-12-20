package com.banking.model;

import java.math.BigDecimal;

public record TransactionApiRequest(
        String transactionId,
        String transactionType,
        Long sourceAccountId,
        Long destinationAccountId,
        BigDecimal amount
) {
}