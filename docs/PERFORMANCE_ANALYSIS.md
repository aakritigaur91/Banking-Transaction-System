# Performance Analysis

## Multi-Threaded Banking Transaction Processing System

### 1. Objective

Evaluate the impact of different worker thread counts on
transaction processing throughput, execution time and
database consistency.

### 2. Testing Environment

| Component | Specification |
|---|---|
| Processor | Intel Core i5-12450H |
| CPU Configuration | 8 cores, 12 threads |
| RAM | 16 GB |
| Operating System | Windows 11 |
| Java | 21.0.8 |
| Database | MySQL 8.0.46 |
| Database Connectivity | JDBC |
| Storage Engine | InnoDB |

### 3. Benchmark Configuration

- Transactions per configuration: 50,000
- Worker configurations: 1, 5, 10 and 20
- Total benchmark transactions: 200,000
- Task queue capacity: 100
- Random seed: 42
- Participating accounts: 1 and 2
- Initial balance per account: 100,000,000.00
- Transaction amounts: 1 to 1,000
- Deposit probability: 40%
- Withdrawal probability: 30%
- Transfer probability: 30%

The benchmark uses an isolated database named
banking_system_benchmark.

Transaction records and participating account balances
are reset before each configuration.

### 4. Benchmark Results

| Workers | Transactions | Successful | Duration (s) | Throughput (tx/s) | Success Rate |
|---:|---:|---:|---:|---:|---:|
| 1 | 50000 | 50000 | 1402.766 | 35.64 | 100% |
| 5 | 50000 | 50000 | 495.070 | 101.00 | 100% |
| 10 | 50000 | 50000 | 543.752 | 91.95 | 100% |
| 20 | 50000 | 50000 | 495.872 | 100.83 | 100% |

All configurations completed with zero unsuccessful
transactions and zero execution errors.

Raw benchmark results are available in
../benchmark_results.csv.

### 5. Performance Metrics

Throughput:

    Throughput = Total Transactions / Execution Time

Speedup:

    Speedup = Single Worker Time / Multi-Worker Time

Execution Time Reduction:

    Reduction = (Baseline Time - New Time)
                / Baseline Time * 100

| Workers | Speedup | Time Reduction |
|---:|---:|---:|
| 1 | 1.00x | 0.00% |
| 5 | 2.83x | 64.71% |
| 10 | 2.58x | 61.24% |
| 20 | 2.83x | 64.65% |

### 6. Database Consistency Verification

| Verification | Result |
|---|---|
| Initial combined balance | 200000000.00 |
| Net deposit minus withdrawal amount | 2467280.00 |
| Expected combined final balance | 202467280.00 |
| Actual combined final balance | 202467280.00 |
| Balance reconciliation | Passed for all configurations |
| Transaction record verification | Passed for all configurations |
| Completion audit verification | Passed for all configurations |

Transfers do not change the combined balance.

The expected combined balance is calculated using
successful deposits and withdrawals.

Aggregate reconciliation does not replace a complete
per-account ledger audit.

### 7. Performance Observations

The single-worker configuration achieved the lowest
throughput because transactions were processed sequentially.

Increasing the worker count to five significantly improved
throughput and reduced total execution time.

Increasing the worker count to ten did not provide further
improvement.

Twenty workers achieved performance close to five workers,
despite using four times as many worker threads.

Five workers produced the highest measured throughput
for this particular workload.

### 8. Potential Performance Bottlenecks

#### Database Lock Contention

All generated transactions operate on two shared accounts.
Concurrent operations may wait for account row locks.

#### JDBC Connection Overhead

Each transaction creates a JDBC connection. Connection
establishment and cleanup introduce additional overhead.

#### Database Commit and Disk I/O

Each successful transaction requires persistent balance,
transaction and audit updates.

#### Thread Scheduling

Increasing worker counts may introduce scheduling and
context-switching overhead.

#### Logging Overhead

Structured file logging introduces additional work during
transaction execution.

These are plausible bottlenecks based on the architecture
and measured scaling behavior. Their individual impact
was not independently measured.

### 9. SQL Query Optimization

EXPLAIN and EXPLAIN ANALYZE were used to inspect query plans.

Observations:

- Transaction ID lookup uses the primary key.
- Source and destination account indexes support
  account-based transaction lookups.
- Queries combining source and destination with OR may
  require full table scans.
- Aggregation and sorting may require temporary tables
  and filesort operations.

An experimental covering index was evaluated:

    (status, created_at, transaction_type, amount)

| Metric | Full Scan | Covering Index |
|---|---:|---:|
| Actual rows retrieved | 51143 | 51139 |
| Retrieval time | 101 ms | 80.2 ms |
| Total query execution time | 400 ms | 402 ms |

The index reduced the measured retrieval-stage time but
did not improve overall query execution time.

The experimental index was therefore removed.

This was a single-run comparison and does not establish
a general performance improvement.

### 10. Limitations

- Each worker configuration was benchmarked once.
- Only two accounts participated in the workload.
- JVM warm-up and database caching effects were not isolated.
- CPU utilization and lock wait times were not independently measured.
- Latency percentiles were not collected.
- Results are specific to the test environment and workload.

### 11. Future Optimization Opportunities

- Introduce JDBC connection pooling.
- Benchmark transactions across more accounts.
- Collect lock wait and database I/O metrics.
- Measure average and percentile transaction latency.
- Repeat benchmark configurations multiple times.
- Evaluate additional reporting indexes.

### 12. Conclusion

The system successfully processed 200,000 benchmark
transactions across four worker configurations.

All configurations achieved a 100% success rate and
passed aggregate balance and record verification.

The five-worker configuration achieved approximately
2.83 times the single-worker performance, with a
64.7% reduction in execution time.

Five workers are recommended as the default configuration
for the measured workload, rather than as a universal
optimal thread count.
