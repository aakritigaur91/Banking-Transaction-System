package com.banking.simulator;

import com.banking.database.DBConnection;
import com.banking.model.SimulationResult;

import java.sql.Connection;
import java.sql.Statement;
import java.sql.ResultSet;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class BenchmarkRunner {

    private static final int TRANSACTION_COUNT = 50000;
    private static final int QUEUE_CAPACITY = 100;
    private static final long SEED = 42L;

    private static final int[] WORKER_COUNTS = {
            1, 5, 10, 20
    };

    private static final String BENCHMARK_URL =
            "jdbc:mysql://localhost:3306/banking_system_benchmark";

    private static final Path RESULTS_FILE =
            Path.of("benchmark_results.csv");

    public static void main(String[] args) throws Exception {

        String previousUrl = System.getProperty("db.url");
        System.setProperty("db.url", BENCHMARK_URL);

        try {
            Files.writeString(RESULTS_FILE,
                    "workers,total,successful,unsuccessful,"
                            + "execution_errors,duration_seconds,"
                            + "throughput,success_rate,"
                            + "balance_verified,records_verified\n");

            TransactionSimulator simulator =
                    new TransactionSimulator();

            for (int workers : WORKER_COUNTS) {

                resetBenchmarkData();

                System.out.println(
                        "\nStarting benchmark with "
                                + workers + " worker(s)...");

                SimulationResult result =
                        simulator.runSimulation(
                                workers,
                                TRANSACTION_COUNT,
                                QUEUE_CAPACITY,
                                List.of(1L, 2L),
                                SEED
                        );

                boolean balanceVerified = verifyBalance();
                boolean recordsVerified = verifyRecords();

                printResult(result, balanceVerified,
                        recordsVerified);

                saveResult(result, balanceVerified,
                        recordsVerified);
            }

            System.out.println("\nAll benchmarks completed.");
            System.out.println("Results saved to: "
                    + RESULTS_FILE.toAbsolutePath());

        } finally {
            if (previousUrl == null) {
                System.clearProperty("db.url");
            } else {
                System.setProperty("db.url", previousUrl);
            }
        }
    }

    private static void resetBenchmarkData() throws Exception {

        try (Connection connection = DBConnection.getConnection()) {

            verifyDatabase(connection);
            connection.setAutoCommit(false);

            try (Statement statement = connection.createStatement()) {

                statement.executeUpdate(
                        "DELETE FROM TRANSACTION_AUDIT");

                statement.executeUpdate(
                        "DELETE FROM FAILED_TRANSACTION");

                statement.executeUpdate(
                        "DELETE FROM REJECTED_REQUEST");

                statement.executeUpdate(
                        "DELETE FROM `TRANSACTION`");

                int updated = statement.executeUpdate(
                        "UPDATE ACCOUNT "
                                + "SET balance = 100000000.00, "
                                + "status = 'ACTIVE' "
                                + "WHERE account_id IN (1, 2)");

                if (updated != 2) {
                    throw new IllegalStateException(
                            "Benchmark accounts are missing.");
                }

                connection.commit();

            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private static void verifyDatabase(Connection connection)
            throws Exception {

        if (!"banking_system_benchmark"
                .equalsIgnoreCase(connection.getCatalog())) {

            throw new IllegalStateException(
                    "Unsafe database! Benchmark stopped.");
        }
    }

    private static boolean verifyBalance() throws Exception {

        try (Connection connection = DBConnection.getConnection();
             Statement statement = connection.createStatement()) {

            verifyDatabase(connection);

            BigDecimal actualBalance;

            try (ResultSet rs = statement.executeQuery(
                    "SELECT SUM(balance) FROM ACCOUNT "
                            + "WHERE account_id IN (1, 2)")) {

                rs.next();
                actualBalance = rs.getBigDecimal(1);
            }

            BigDecimal expectedBalance =
                    new BigDecimal("200000000.00");

            String sql = """
                    SELECT COALESCE(SUM(
                        CASE
                            WHEN transaction_type = 'DEPOSIT'
                                THEN amount
                            WHEN transaction_type = 'WITHDRAWAL'
                                THEN -amount
                            ELSE 0
                        END
                    ), 0)
                    FROM `TRANSACTION`
                    WHERE status = 'SUCCESS'
                    """;

            try (ResultSet rs = statement.executeQuery(sql)) {

                rs.next();
                expectedBalance = expectedBalance.add(
                        rs.getBigDecimal(1));
            }

            System.out.println("Expected balance: "
                    + expectedBalance);

            System.out.println("Actual balance: "
                    + actualBalance);

            return expectedBalance.compareTo(actualBalance) == 0;
        }
    }

    private static boolean verifyRecords() throws Exception {

        try (Connection connection = DBConnection.getConnection();
             Statement statement = connection.createStatement()) {

            verifyDatabase(connection);

            String sql = """
                    SELECT
                        (SELECT COUNT(*)
                         FROM `TRANSACTION`) AS transactions,

                        (SELECT COUNT(*)
                         FROM `TRANSACTION`
                         WHERE status = 'SUCCESS') AS successful,

                        (SELECT COUNT(DISTINCT a.transaction_id)
                         FROM TRANSACTION_AUDIT a
                         JOIN `TRANSACTION` t
                           ON a.transaction_id = t.transaction_id
                         WHERE t.status = 'SUCCESS'
                           AND a.event = 'TRANSACTION_COMPLETED')
                         AS audited
                    """;

            try (ResultSet rs = statement.executeQuery(sql)) {

                rs.next();

                return rs.getInt("transactions") == TRANSACTION_COUNT
                        && rs.getInt("successful") == TRANSACTION_COUNT
                        && rs.getInt("audited") == TRANSACTION_COUNT;
            }
        }
    }

    private static void printResult(
            SimulationResult result,
            boolean balanceVerified,
            boolean recordsVerified) {

        System.out.println("\n===== BENCHMARK RESULT =====");

        System.out.println("Workers: " + result.workerCount());
        System.out.println("Total: " + result.totalTransactions());
        System.out.println("Successful: "
                + result.successfulTransactions());
        System.out.println("Unsuccessful: "
                + result.unsuccessfulTransactions());
        System.out.println("Execution errors: "
                + result.executionErrors());

        System.out.printf("Duration: %.3f seconds%n",
                result.durationSeconds());

        System.out.printf("Throughput: %.2f transactions/sec%n",
                result.throughput());

        System.out.printf("Success rate: %.2f%%%n",
                result.successRate());

        System.out.println("Balance verified: " + balanceVerified);
        System.out.println("Records verified: " + recordsVerified);
    }

    private static void saveResult(
            SimulationResult result,
            boolean balanceVerified,
            boolean recordsVerified) throws Exception {

        String row = String.format(
                Locale.US,
                "%d,%d,%d,%d,%d,%.3f,%.2f,%.2f,%b,%b%n",
                result.workerCount(),
                result.totalTransactions(),
                result.successfulTransactions(),
                result.unsuccessfulTransactions(),
                result.executionErrors(),
                result.durationSeconds(),
                result.throughput(),
                result.successRate(),
                balanceVerified,
                recordsVerified
        );

        Files.writeString(
                RESULTS_FILE,
                row,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND
        );
    }
}