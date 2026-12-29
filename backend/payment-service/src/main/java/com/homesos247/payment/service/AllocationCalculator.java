package com.homesos247.payment.service;

/**
 * Tính phân bổ nguồn tiền thuần (không phụ thuộc DB): tiêu demo trước, thiếu mới dùng real.
 */
public final class AllocationCalculator {

    private AllocationCalculator() {
    }

    public record AllocationPlan(long demoUsed, long realUsed, long missingAmount) {
    }

    public static AllocationPlan plan(long demoBalance, long realBalance, long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be > 0");
        }
        if (demoBalance < 0 || realBalance < 0) {
            throw new IllegalArgumentException("balances must be >= 0");
        }
        long demoUsed = Math.min(demoBalance, amount);
        long remaining = amount - demoUsed;
        long realUsed = Math.min(realBalance, remaining);
        long missing = remaining - realUsed;
        return new AllocationPlan(demoUsed, realUsed, missing);
    }
}
