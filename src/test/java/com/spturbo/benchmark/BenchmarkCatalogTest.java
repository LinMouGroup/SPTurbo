package com.spturbo.benchmark;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

import com.spturbo.model.SimulationConfig;

/** 基准目录与场景定义的结构自检。 */
public class BenchmarkCatalogTest {

    @Test
    public void catalogCoversAllLevelsWithTuningAndHoldoutScenarios() {
        List<BenchmarkScenario> all = BenchmarkCatalog.all();
        assertEquals(8, all.size());
        Set<String> ids = new HashSet<String>();
        for (BenchmarkScenario scenario : all) {
            assertTrue("duplicate id: " + scenario.id, ids.add(scenario.id));
            assertTrue("seed must be fixed", scenario.seed > 0);
            scenario.newSimulationConfig();
        }
        for (BenchmarkLevel level : BenchmarkLevel.values()) {
            assertTrue(level + " needs tuning", hasLevel(BenchmarkCatalog.tuning(), level));
            assertTrue(level + " needs holdout", hasLevel(BenchmarkCatalog.holdout(), level));
        }
        assertEquals(4, BenchmarkCatalog.tuning().size());
        assertEquals(4, BenchmarkCatalog.holdout().size());
    }

    @Test
    public void scenarioConfigsAreValidAndIndependent() {
        BenchmarkScenario scenario = BenchmarkCatalog.byId("L2_crowded");
        SimulationConfig first = scenario.newSimulationConfig();
        SimulationConfig second = scenario.newSimulationConfig();
        assertFalse(first == second);
        assertEquals(Long.valueOf(43001L), first.seed);
        assertEquals(20, first.particleCount);
        assertEquals(3, first.selectedModels.size());
        first.particles.add(null);
        assertTrue(second.particles.isEmpty());
    }

    @Test
    public void manifestRecordsScenarioSeedsAndHoldoutFlags() {
        String manifest = BenchmarkCatalog.renderManifest();
        assertTrue(manifest.contains("scenario_id,level,seed,holdout"));
        assertTrue(manifest.contains("L0_ideal,L0,41001,false"));
        assertTrue(manifest.contains("L3_holdout,L3,44002,true"));
        assertTrue(manifest.contains("BROWNIAN+BLINKING"));
    }

    @Test
    public void snapshotAndMatrixResourcesAreReadable() throws Exception {
        assertTrue(BenchmarkTestSupport.snapshot().rowsFor("L0_ideal").size() > 20);
        CapabilityMatrix matrix = BenchmarkTestSupport.matrix();
        assertEquals(BenchmarkArtifacts.VERSION, matrix.version());
        assertTrue(Arrays.asList(BenchmarkLevel.values()).contains(BenchmarkLevel.L0));
    }

    private static boolean hasLevel(List<BenchmarkScenario> scenarios,
            BenchmarkLevel level) {
        for (BenchmarkScenario scenario : scenarios) {
            if (scenario.level == level) {
                return true;
            }
        }
        return false;
    }
}
