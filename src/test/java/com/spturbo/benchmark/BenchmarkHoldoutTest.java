package com.spturbo.benchmark;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 留出集最终验收：只用于确认泛化，不得用于调参。
 */
public class BenchmarkHoldoutTest {

    @Test
    public void holdoutScenariosPassMinimumThresholds() throws Exception {
        RegressionSnapshot snapshot = BenchmarkTestSupport.snapshot();
        for (BenchmarkScenario scenario : BenchmarkCatalog.holdout()) {
            assertTrue("holdout scenario must be flagged", scenario.holdout);
            BenchmarkResult result = BenchmarkTestSupport.run(scenario);
            assertTrue(scenario.id + " below thresholds: "
                    + BenchmarkThresholds.failures(result),
                    BenchmarkThresholds.passes(result));
            assertTrue(scenario.id + " drifted from snapshot: "
                    + snapshot.failures(result), snapshot.matches(result));
        }
    }
}
