package com.banking.controller;

import com.banking.model.SimulationResult;
import com.banking.simulator.TransactionSimulator;
import jakarta.annotation.PreDestroy;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/simulation")
public class SimulationController {

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private volatile Map<String, Object> status =
            Map.of("status", "IDLE");

    @PostMapping("/start")
    public synchronized Map<String, Object> startSimulation(
            @RequestParam int workers,
            @RequestParam int transactions) {

        if (!List.of(1, 5, 10, 20).contains(workers)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Workers must be 1, 5, 10 or 20");
        }

        if (transactions < 1 || transactions > 50000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Transactions must be between 1 and 50000");
        }

        if ("RUNNING".equals(status.get("status"))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A simulation is already running");
        }

        status = Map.of(
                "status", "RUNNING",
                "workers", workers,
                "transactions", transactions
        );

        executor.submit(() -> {
            try {
                TransactionSimulator simulator =
                        new TransactionSimulator();

                SimulationResult result =
                        simulator.runSimulation(
                                workers,
                                transactions,
                                100,
                                List.of(1L, 2L),
                                42L
                        );

                status = Map.of(
                        "status", "COMPLETED",
                        "workers", result.workerCount(),
                        "totalTransactions", result.totalTransactions(),
                        "successfulTransactions",
                        result.successfulTransactions(),
                        "unsuccessfulTransactions",
                        result.unsuccessfulTransactions(),
                        "executionErrors", result.executionErrors(),
                        "durationSeconds", result.durationSeconds(),
                        "throughput", result.throughput(),
                        "successRate", result.successRate()
                );

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();

                status = Map.of(
                        "status", "FAILED",
                        "message", "Simulation interrupted"
                );

            } catch (Exception e) {
                status = Map.of(
                        "status", "FAILED",
                        "message", "Simulation execution failed"
                );
            }
        });

        return Map.of(
                "status", "ACCEPTED",
                "message", "Simulation started"
        );
    }

    @GetMapping("/status")
    public Map<String, Object> getStatus() {
        return status;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}