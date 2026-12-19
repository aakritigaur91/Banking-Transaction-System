package com.banking.simulator;

import com.banking.concurrent.TransactionProcessor;
import com.banking.model.SimulationResult;
import com.banking.model.TransactionRequest;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

public class TransactionSimulator {

    public SimulationResult runSimulation(
            int workerCount,
            int transactionCount,
            int queueCapacity,
            List<Long> accountIds,
            long seed) throws InterruptedException {

        if (transactionCount <= 0) {
            throw new IllegalArgumentException(
                    "Transaction count must be positive."
            );
        }

        TransactionGenerator generator =
                new TransactionGenerator(accountIds, seed);

        TransactionProcessor processor =
                new TransactionProcessor(workerCount, queueCapacity);

        Deque<Future<Boolean>> results = new ArrayDeque<>();

        int successful = 0;
        int unsuccessful = 0;
        int executionErrors = 0;

        int maxOutstanding =
                Math.addExact(workerCount, queueCapacity);

        long startTime = System.nanoTime();

        try {
            for (int i = 0; i < transactionCount; i++) {

                TransactionRequest request =
                        generator.generateTransaction();

                results.addLast(
                        processor.submitTransaction(request)
                );

                if (results.size() >= maxOutstanding) {
                    try {
                        if (results.removeFirst().get()) {
                            successful++;
                        } else {
                            unsuccessful++;
                        }
                    } catch (ExecutionException e) {
                        executionErrors++;
                    }
                }
            }

            while (!results.isEmpty()) {
                try {
                    if (results.removeFirst().get()) {
                        successful++;
                    } else {
                        unsuccessful++;
                    }
                } catch (ExecutionException e) {
                    executionErrors++;
                }
            }

        } finally {
            processor.shutdown();
        }

        long duration = System.nanoTime() - startTime;

        return new SimulationResult(
                workerCount,
                successful + unsuccessful + executionErrors,
                successful,
                unsuccessful,
                executionErrors,
                duration
        );
    }
}