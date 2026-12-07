package com.enterprise.banking.benchmark;

import java.math.BigDecimal;

/**
 * Immutable throughput and latency metrics captured for a single benchmark run.
 */
public record BenchmarkMetrics(
        int threadCount,
        int totalTransactions,
        int successCount,
        int failedCount,
        int rejectedCount,
        long totalDurationMs,
        double throughputTps,
        double avgLatencyMs,
        double p50LatencyMs,
        double p95LatencyMs,
        double p99LatencyMs,
        BigDecimal initialTotalBalance,
        BigDecimal expectedFinalBalance,
        BigDecimal actualFinalBalance,
        boolean balanceInvariantVerified
) {
    public String toFormattedRow() {
        return String.format(
                "| %-7d | %-10d | %-8d | %-7d | %-8d | %-10d | %-10.2f | %-8.3f | %-8.3f | %-8.3f | %-8.3f | %-9s |",
                threadCount, totalTransactions, successCount, failedCount, rejectedCount,
                totalDurationMs, throughputTps, avgLatencyMs, p50LatencyMs, p95LatencyMs, p99LatencyMs,
                balanceInvariantVerified ? "PASS" : "FAIL"
        );
    }
}
