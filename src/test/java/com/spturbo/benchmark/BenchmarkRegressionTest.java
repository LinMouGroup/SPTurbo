package com.spturbo.benchmark;

import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/**
 * 一键回归：全部固定种子场景必须与快照一致并达到能力矩阵登记的水平。
 */
public class BenchmarkRegressionTest {

    @Test
    public void allScenariosMatchSnapshotThresholdsAndMatrix() throws Exception {
        RegressionSnapshot snapshot = BenchmarkTestSupport.snapshot();
        CapabilityMatrix matrix = BenchmarkTestSupport.matrix();
        List<BenchmarkResult> results = new ArrayList<BenchmarkResult>();

        for (BenchmarkScenario scenario : BenchmarkCatalog.all()) {
            BenchmarkResult result = BenchmarkTestSupport.run(scenario);
            results.add(result);
            assertTrue(scenario.id + " metric regression: "
                    + snapshot.failures(result), snapshot.matches(result));
            assertTrue(scenario.id + " below " + scenario.level + " thresholds: "
                    + BenchmarkThresholds.failures(result),
                    BenchmarkThresholds.passes(result));
        }

        assertTrue("capability matrix mismatch: "
                + BenchmarkTestSupport.matrixFailures(matrix, results),
                BenchmarkTestSupport.matrixFailures(matrix, results).isEmpty());
    }
}
