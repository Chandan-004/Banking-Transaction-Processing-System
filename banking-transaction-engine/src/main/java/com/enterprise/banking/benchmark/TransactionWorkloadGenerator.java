package com.enterprise.banking.benchmark;

import com.enterprise.banking.dto.TransactionRequest;
import com.enterprise.banking.model.TransactionType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Deterministic workload generator producing 50,000+ realistic banking transactions
 * (Deposit, Withdrawal, Transfer) across a configurable pool of accounts.
 */
public class TransactionWorkloadGenerator {

    public static final int DEFAULT_WORKLOAD_SIZE = 50_000;

    private final List<String> accountIds;
    private final long seed;

    public TransactionWorkloadGenerator(List<String> accountIds) {
        this(accountIds, 42L);
    }

    public TransactionWorkloadGenerator(List<String> accountIds, long seed) {
        if (accountIds == null || accountIds.size() < 2) {
            throw new IllegalArgumentException("At least 2 accounts are required to generate mixed workloads");
        }
        this.accountIds = List.copyOf(accountIds);
        this.seed = seed;
    }

    /**
     * Generates the default 50,000 transaction workload with a deterministic ID prefix.
     */
    public List<TransactionRequest> generateDefault50k(String runPrefix) {
        return generate(DEFAULT_WORKLOAD_SIZE, runPrefix);
    }

    /**
     * Generates {@code count} mixed banking requests:
     * 50% TRANSFER, 25% DEPOSIT, 25% WITHDRAWAL.
     */
    public List<TransactionRequest> generate(int count, String runPrefix) {
        if (count <= 0) {
            throw new IllegalArgumentException("count must be positive");
        }
        Objects.requireNonNull(runPrefix, "runPrefix cannot be null");

        Random random = new Random(seed);
        List<TransactionRequest> requests = new ArrayList<>(count);
        int numAccounts = accountIds.size();

        for (int i = 0; i < count; i++) {
            String txId = runPrefix + "-" + i;
            int roll = random.nextInt(100);
            BigDecimal amount = BigDecimal.valueOf(10.00 + random.nextInt(490))
                    .setScale(2, RoundingMode.HALF_UP);

            if (roll < 50) {
                int srcIdx = random.nextInt(numAccounts);
                int dstIdx = random.nextInt(numAccounts);
                if (dstIdx == srcIdx) {
                    dstIdx = (srcIdx + 1) % numAccounts;
                }
                requests.add(new TransactionRequest(
                        txId, accountIds.get(srcIdx), accountIds.get(dstIdx), amount, TransactionType.TRANSFER
                ));
            } else if (roll < 75) {
                int dstIdx = random.nextInt(numAccounts);
                requests.add(new TransactionRequest(
                        txId, null, accountIds.get(dstIdx), amount, TransactionType.DEPOSIT
                ));
            } else {
                int srcIdx = random.nextInt(numAccounts);
                requests.add(new TransactionRequest(
                        txId, accountIds.get(srcIdx), null, amount, TransactionType.WITHDRAWAL
                ));
            }
        }
        return requests;
    }
}
