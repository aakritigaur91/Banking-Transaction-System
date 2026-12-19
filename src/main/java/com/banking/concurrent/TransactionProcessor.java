package com.banking.concurrent;

import com.banking.service.TransactionService;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import com.banking.model.TransactionRequest;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;

public class TransactionProcessor {

    private final ThreadPoolExecutor executor;
    private final TransactionService transactionService;
    private final Semaphore availableSlots;

    public TransactionProcessor(int workerCount, int queueCapacity) {

        if (workerCount <= 0 || queueCapacity <= 0) {
            throw new IllegalArgumentException(
                    "Worker count and queue capacity must be positive."
            );
        }

        this.transactionService = new TransactionService();

        this.availableSlots = new Semaphore(
                Math.addExact(workerCount, queueCapacity),
                true
        );

        this.executor = new ThreadPoolExecutor(
                workerCount,
                workerCount,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new ThreadPoolExecutor.AbortPolicy()
        );
    }

    public Future<Boolean> submitTransaction(
            TransactionRequest request) throws InterruptedException {

        validateRequest(request);

        FutureTask<Boolean> futureTask = new FutureTask<>(
                new TransactionTask(request, transactionService)
        );

        availableSlots.acquire();

        boolean submitted = false;

        try {
            while (true) {
                try {
                    executor.execute(() -> {
                        try {
                            futureTask.run();
                        } finally {
                            availableSlots.release();
                        }
                    });

                    submitted = true;
                    return futureTask;

                } catch (RejectedExecutionException e) {
                    if (executor.isShutdown()) {
                        throw e;
                    }

                    TimeUnit.MILLISECONDS.sleep(1);
                }
            }
        } finally {
            if (!submitted) {
                availableSlots.release();
            }
        }
    }

    private void validateRequest(TransactionRequest request) {

        if (request == null || request.transactionType() == null) {
            throw new IllegalArgumentException(
                    "Transaction request or type cannot be null."
            );
        }

        boolean valid = switch (request.transactionType()) {

            case "DEPOSIT" ->
                    request.sourceAccountId() == null
                            && request.destinationAccountId() != null;

            case "WITHDRAWAL" ->
                    request.sourceAccountId() != null
                            && request.destinationAccountId() == null;

            case "TRANSFER" ->
                    request.sourceAccountId() != null
                            && request.destinationAccountId() != null;

            default -> false;
        };

        if (!valid) {
            throw new IllegalArgumentException(
                    "Invalid transaction type or account configuration."
            );
        }
    }

    public void shutdown() {

        executor.shutdown();

        try {
            if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {

                System.err.println(
                        "Transactions are still processing. "
                                + "Waiting for completion."
                );

                while (!executor.awaitTermination(
                        60, TimeUnit.SECONDS)) {

                    System.err.println(
                            "Waiting for remaining transactions."
                    );
                }
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            System.err.println(
                    "Shutdown wait interrupted. "
                            + "Accepted transactions may still be processing."
            );
        }
    }
}