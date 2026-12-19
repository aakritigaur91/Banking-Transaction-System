package com.banking.simulator;

import com.banking.model.SimulationResult;

import java.util.List;

public class SimulationRunner {

    public static void main(String[] args)
            throws InterruptedException {

        TransactionSimulator simulator =
                new TransactionSimulator();

        int workerCount = 5;
        int transactionCount = 50000;
        int queueCapacity = 100;
        long seed = 42L;

        List<Long> accountIds = List.of(1L, 2L);

        SimulationResult result = simulator.runSimulation(
                workerCount,
                transactionCount,
                queueCapacity,
                accountIds,
                seed
        );

        printResult(result);
    }

    private static void printResult(SimulationResult result) {

        System.out.println("\n================================");
        System.out.println("   BANKING SIMULATION RESULTS");
        System.out.println("================================");

        System.out.println("Worker threads: "
                + result.workerCount());

        System.out.println("Total transactions: "
                + result.totalTransactions());

        System.out.println("Successful transactions: "
                + result.successfulTransactions());

        System.out.println("Unsuccessful transactions: "
                + result.unsuccessfulTransactions());

        System.out.println("Execution errors: "
                + result.executionErrors());

        System.out.printf("Execution time: %.3f seconds%n",
                result.durationSeconds());

        System.out.printf("Throughput: %.2f transactions/sec%n",
                result.throughput());

        System.out.printf("Success rate: %.2f%%%n",
                result.successRate());

        System.out.println("================================");
    }
}