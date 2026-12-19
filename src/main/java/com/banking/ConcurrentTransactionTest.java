package com.banking;

import com.banking.concurrent.TransactionProcessor;
import com.banking.model.TransactionRequest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;

public class ConcurrentTransactionTest {

    public static void main(String[] args) throws Exception {

        TransactionProcessor processor =
                new TransactionProcessor(5, 10);

        List<Future<Boolean>> results = new ArrayList<>();

        try {
            for (int i = 0; i < 20; i++) {

                TransactionRequest request = new TransactionRequest(
                        UUID.randomUUID().toString(),
                        null,
                        1L,
                        "DEPOSIT",
                        new BigDecimal("100.00")
                );

                results.add(processor.submitTransaction(request));
            }

            int successful = 0;
            int unsuccessful = 0;

            for (Future<Boolean> result : results) {
                if (result.get()) {
                    successful++;
                } else {
                    unsuccessful++;
                }
            }

            System.out.println("Total transactions: " + results.size());
            System.out.println("Successful: " + successful);
            System.out.println("Unsuccessful: " + unsuccessful);

        } finally {
            processor.shutdown();
        }
    }
}