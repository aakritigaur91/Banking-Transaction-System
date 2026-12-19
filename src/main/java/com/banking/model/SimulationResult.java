package com.banking.model;

public record SimulationResult(
        int workerCount,
        int totalTransactions,
        int successfulTransactions,
        int unsuccessfulTransactions,
        int executionErrors,
        long durationNanos
) {

    public double durationSeconds() {
        return durationNanos / 1_000_000_000.0;
    }

    public double throughput() {
        return durationNanos > 0
                ? totalTransactions / durationSeconds()
                : 0.0;
    }

    public double successRate() {
        return totalTransactions > 0
                ? successfulTransactions * 100.0 / totalTransactions
                : 0.0;
    }
}