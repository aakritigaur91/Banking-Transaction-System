package com.banking.concurrent;

import com.banking.model.TransactionRequest;
import com.banking.service.TransactionService;

import java.util.concurrent.Callable;

public class TransactionTask implements Callable<Boolean> {

    private final TransactionRequest request;
    private final TransactionService transactionService;

    public TransactionTask(
            TransactionRequest request,
            TransactionService transactionService) {

        this.request = request;
        this.transactionService = transactionService;
    }

    @Override
    public Boolean call() {

        return switch (request.transactionType()) {

            case "DEPOSIT" -> transactionService.deposit(
                    request.transactionId(),
                    request.destinationAccountId(),
                    request.amount()
            );

            case "WITHDRAWAL" -> transactionService.withdraw(
                    request.transactionId(),
                    request.sourceAccountId(),
                    request.amount()
            );

            case "TRANSFER" -> transactionService.transfer(
                    request.transactionId(),
                    request.sourceAccountId(),
                    request.destinationAccountId(),
                    request.amount()
            );

            default -> throw new IllegalArgumentException(
                    "Invalid transaction type."
            );
        };
    }
}