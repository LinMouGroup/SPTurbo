package com.spturbo.benchmark;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Test;

/** 固定种子黄金数据与流水线产物的自验证。 */
public class BenchmarkRunnerTest {

    @Test
    public void goldenGroundTruthIsByteIdentical() throws Exception {
        BenchmarkScenario scenario = BenchmarkCatalog.byId("L1_moderate");
        Path work = Files.createTempDirectory("spt-golden-test-");
        try {
            BenchmarkRunner.run(scenario, work);
            Path actual = work.resolve(scenario.groundTruthFileName());
            assertTrue(Files.isRegularFile(actual));
            assertArrayEquals(BenchmarkTestSupport.golden(scenario.id),
                    Files.readAllBytes(actual));
            assertTrue(Files.isRegularFile(work.resolve(
                    scenario.sourceBase() + "-denoise-evaluation.csv")));
            assertTrue(Files.isRegularFile(work.resolve(
                    scenario.sourceBase() + "-detection-evaluation.csv")));
            assertTrue(Files.isRegularFile(work.resolve(
                    scenario.sourceBase() + "-tracking-evaluation.csv")));
        } finally {
            BenchmarkTestSupport.deleteRecursively(work);
        }
    }

    @Test
    public void repeatedRunProducesIdenticalGroundTruth() throws Exception {
        BenchmarkScenario scenario = BenchmarkCatalog.byId("L0_ideal");
        byte[] first = groundTruthBytes(scenario);
        byte[] second = groundTruthBytes(scenario);
        assertArrayEquals(first, second);
    }

    @Test
    public void invalidArgumentsAreRejected() throws Exception {
        try {
            BenchmarkRunner.run(null, Files.createTempDirectory("spt-bench-"));
            assertTrue("null scenario must fail", false);
        } catch (IllegalArgumentException expected) {
            assertEquals("Scenario and work directory are required.",
                    expected.getMessage());
        }
        try {
            BenchmarkCatalog.byId("does_not_exist");
            assertTrue("unknown id must fail", false);
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("does_not_exist"));
        }
    }

    private static byte[] groundTruthBytes(BenchmarkScenario scenario)
            throws Exception {
        Path work = Files.createTempDirectory("spt-repeat-test-");
        try {
            BenchmarkRunner.run(scenario, work);
            return Files.readAllBytes(work.resolve(scenario.groundTruthFileName()));
        } finally {
            BenchmarkTestSupport.deleteRecursively(work);
        }
    }
}
