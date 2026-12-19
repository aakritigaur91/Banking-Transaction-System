package com.banking.simulator;

import com.banking.model.TransactionRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public class TransactionGenerator {

    private final Random random;
    private final List<Long> accountIds;

    public TransactionGenerator(List<Long> accountIds, long seed) {

        if (accountIds == null || accountIds.size() < 2) {
            throw new IllegalArgumentException(
                    "At least two distinct accounts are required."
            );
        }

        this.accountIds = accountIds.stream()
                .distinct()
                .toList();

        if (this.accountIds.size() < 2
                || this.accountIds.stream().anyMatch(id -> id == null)) {
            throw new IllegalArgumentException(
                    "Invalid account list."
            );
        }

        this.random = new Random(seed);
    }

    public TransactionRequest generateTransaction() {

        String transactionId = UUID.randomUUID().toString();

        BigDecimal amount = BigDecimal.valueOf(
                random.nextInt(1000) + 1
        );

        int operation = random.nextInt(100);

        Long sourceAccountId = null;
        Long destinationAccountId = null;
        String transactionType;

        if (operation < 40) {

            transactionType = "DEPOSIT";
            destinationAccountId = randomAccount();

        } else if (operation < 70) {

            transactionType = "WITHDRAWAL";
            sourceAccountId = randomAccount();

        } else {

            transactionType = "TRANSFER";
            sourceAccountId = randomAccount();

            do {
                destinationAccountId = randomAccount();
            } while (sourceAccountId.equals(destinationAccountId));
        }

        return new TransactionRequest(
                transactionId,
                sourceAccountId,
                destinationAccountId,
                transactionType,
                amount
        );
    }

    private Long randomAccount() {
        return accountIds.get(
                random.nextInt(accountIds.size())
        );
    }
}