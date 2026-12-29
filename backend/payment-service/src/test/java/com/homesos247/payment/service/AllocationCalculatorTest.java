package com.homesos247.payment.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AllocationCalculatorTest {

    @Test
    void spendsDemoFirstThenReal() {
        var plan = AllocationCalculator.plan(5_000, 25_000, 20_000);
        assertEquals(5_000, plan.demoUsed());
        assertEquals(15_000, plan.realUsed());
        assertEquals(0, plan.missingAmount());
    }

    @Test
    void usesOnlyDemoWhenEnough() {
        var plan = AllocationCalculator.plan(10_000, 0, 8_000);
        assertEquals(8_000, plan.demoUsed());
        assertEquals(0, plan.realUsed());
        assertEquals(0, plan.missingAmount());
    }

    @Test
    void reportsMissingAmountWhenBothPocketsInsufficient() {
        var plan = AllocationCalculator.plan(2_000, 3_000, 10_000);
        assertEquals(2_000, plan.demoUsed());
        assertEquals(3_000, plan.realUsed());
        assertEquals(5_000, plan.missingAmount());
    }

    @Test
    void exactTotalBalanceLeavesZeroMissing() {
        var plan = AllocationCalculator.plan(1_000, 9_000, 10_000);
        assertEquals(1_000, plan.demoUsed());
        assertEquals(9_000, plan.realUsed());
        assertEquals(0, plan.missingAmount());
    }

    @Test
    void rejectsNonPositiveAmountAndNegativeBalance() {
        assertThrows(IllegalArgumentException.class, () -> AllocationCalculator.plan(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> AllocationCalculator.plan(-1, 0, 100));
    }
}
