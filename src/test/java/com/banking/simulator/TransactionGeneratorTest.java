package com.banking.simulator;

import com.banking.model.TransactionRequest;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TransactionGeneratorTest {

    @Test
    void shouldGenerateUniqueTransactionIds() {

        TransactionGenerator generator =
                new TransactionGenerator(List.of(1L, 2L), 42L);

        Set<String> transactionIds = new HashSet<>();

        for (int i = 0; i < 1000; i++) {

            TransactionRequest request =
                    generator.generateTransaction();

            assertNotNull(request.transactionId());

            assertTrue(
                    transactionIds.add(request.transactionId()),
                    "Duplicate transaction ID generated"
            );
        }

        assertEquals(1000, transactionIds.size());
    }

    @Test
    void shouldGenerateValidTransactionAmounts() {

        TransactionGenerator generator =
                new TransactionGenerator(List.of(1L, 2L), 42L);

        for (int i = 0; i < 1000; i++) {

            TransactionRequest request =
                    generator.generateTransaction();

            BigDecimal amount = request.amount();

            assertNotNull(amount);

            assertTrue(amount.compareTo(BigDecimal.ONE) >= 0);

            assertTrue(
                    amount.compareTo(BigDecimal.valueOf(1000)) <= 0
            );
        }
    }

    @Test
    void shouldGenerateValidAccountConfigurations() {

        List<Long> accountIds = List.of(1L, 2L);

        TransactionGenerator generator =
                new TransactionGenerator(accountIds, 42L);

        for (int i = 0; i < 1000; i++) {

            TransactionRequest request =
                    generator.generateTransaction();

            switch (request.transactionType()) {

                case "DEPOSIT" -> {
                    assertNull(request.sourceAccountId());
                    assertNotNull(request.destinationAccountId());
                    assertTrue(accountIds.contains(
                            request.destinationAccountId()));
                }

                case "WITHDRAWAL" -> {
                    assertNotNull(request.sourceAccountId());
                    assertNull(request.destinationAccountId());
                    assertTrue(accountIds.contains(
                            request.sourceAccountId()));
                }

                case "TRANSFER" -> {
                    assertNotNull(request.sourceAccountId());
                    assertNotNull(request.destinationAccountId());

                    assertNotEquals(
                            request.sourceAccountId(),
                            request.destinationAccountId()
                    );

                    assertTrue(accountIds.contains(
                            request.sourceAccountId()));

                    assertTrue(accountIds.contains(
                            request.destinationAccountId()));
                }

                default -> fail("Invalid transaction type");
            }
        }
    }

    @Test
    void shouldGenerateReproducibleWorkload() {

        TransactionGenerator generator1 =
                new TransactionGenerator(List.of(1L, 2L), 42L);

        TransactionGenerator generator2 =
                new TransactionGenerator(List.of(1L, 2L), 42L);

        for (int i = 0; i < 1000; i++) {

            TransactionRequest request1 =
                    generator1.generateTransaction();

            TransactionRequest request2 =
                    generator2.generateTransaction();

            assertEquals(request1.transactionType(),
                    request2.transactionType());

            assertEquals(request1.amount(),
                    request2.amount());

            assertEquals(request1.sourceAccountId(),
                    request2.sourceAccountId());

            assertEquals(request1.destinationAccountId(),
                    request2.destinationAccountId());
        }
    }
}