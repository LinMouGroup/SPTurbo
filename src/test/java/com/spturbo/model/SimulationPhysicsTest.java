package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.Test;

import ij.ImagePlus;

/**
 * Phase 2 成像物理参数的合成数据自验证。
 */
public class SimulationPhysicsTest {

    @Test
    public void brownianDIsUsedByConfinedGenerator() {
        ParticleConfig config = new ParticleConfig();
        config.model = MotionModel.CONFINED;
        config.brownianD = 0.05;
        config.confinedR = 5000;
        config.confinedHardBoundary = false;

        double[][] small = new ConfinedGenerator(config, 60, 0.01).generate();
        config.brownianD = 10.0;
        double[][] large = new ConfinedGenerator(config, 60, 0.01).generate();

        assertTrue(rmse(small, large) > 10.0);
    }

    @Test
    public void stateSwitchRateControlsTransitions() {
        double transitions = countTransitions(0.0, 2000);
        assertEquals(0.0, transitions, 0.0);

        double frequent = countTransitions(0.5, 2000);
        assertTrue(frequent > 500.0);
    }

    @Test
    public void ctrwHoldFlagChangesTrajectory() {
        ParticleConfig config = new ParticleConfig();
        config.model = MotionModel.CTRW;
        config.ctrwAlpha = 0.7;
        config.ctrwD = 1.0;
        config.ctrwHoldDuringWait = false;
        double[][] legacy = new CtrwGenerator(config, 60, 0.01,
                new Random(7)).generate();
        config.ctrwHoldDuringWait = true;
        double[][] hold = new CtrwGenerator(config, 60, 0.01,
                new Random(7)).generate();

        assertTrue(rmse(legacy, hold) > 1.0);
    }

    @Test
    public void blinkRatesControlVisibleFraction() {
        SimulationConfig config = baseConfig(21L);
        config.particleCount = 1;
        config.frames = 4000;
        config.selectedModels = Arrays.asList(MotionModel.BLINKING);
        config.blinkOnRateMin = 10.0;
        config.blinkOnRateMax = 10.0;
        config.blinkOffRateMin = 10.0;
        config.blinkOffRateMax = 10.0;

        SimulationEngine.Result result =
                SimulationEngine.generate(config, null, null);
        int visible = 0;
        for (GroundTruth.Observation o : result.groundTruth.observations) {
            if (o.visible) visible++;
        }
        double observed = (double) visible / result.groundTruth.observations.size();
        // 对称速率 → 稳态可见比例约 0.5
        assertTrue(Math.abs(observed - 0.5) < 0.05);
        assertEquals(10.0,
                result.groundTruth.observations.get(0).blinkOnRate, 1e-6);
        assertEquals(10.0,
                result.groundTruth.observations.get(0).blinkOffRate, 1e-6);
    }

    @Test
    public void blinkVisibilityHasMarkovMemory() {
        SimulationConfig config = baseConfig(33L);
        config.particleCount = 1;
        config.frames = 2000;
        config.selectedModels = Arrays.asList(MotionModel.BLINKING);
        config.blinkOnRateMin = 2.0;
        config.blinkOnRateMax = 2.0;
        config.blinkOffRateMin = 2.0;
        config.blinkOffRateMax = 2.0;

        SimulationEngine.Result result =
                SimulationEngine.generate(config, null, null);
        int transitions = 0;
        boolean prev = result.groundTruth.observations.get(0).visible;
        for (int i = 1; i < result.groundTruth.observations.size(); i++) {
            boolean current = result.groundTruth.observations.get(i).visible;
            if (current != prev) transitions++;
            prev = current;
        }
        // 低速率下转移次数远少于独立伯努利（约 1000 次）
        assertTrue(transitions < 300);
    }

    @Test
    public void anisotropicParametersAreRecordedInGroundTruth() {
        SimulationConfig config = baseConfig(19L);
        config.psfShape = PsfShape.ANISOTROPIC;
        config.anisotropyRatio = 2.0;
        config.anisotropyAngleDeg = 30;
        config.psfSigmaMin = 1.0;
        config.psfSigmaMax = 1.0;
        config.outOfFocusFraction = 1.0;
        config.selectedModels = Arrays.asList(MotionModel.STATIONARY);

        SimulationEngine.Result result =
                SimulationEngine.generate(config, null, null);
        GroundTruth.Observation o = result.groundTruth.observations.get(0);
        assertEquals(1.0 * ImageGenerator.OUT_OF_FOCUS_SIGMA_FACTOR,
                o.sigmaXPx, 1e-6);
        assertEquals(2.0 * ImageGenerator.OUT_OF_FOCUS_SIGMA_FACTOR,
                o.sigmaYPx, 1e-6);
        assertTrue(o.outOfFocus);
    }

    @Test
    public void photobleachingReducesRecordedIntensity() {
        SimulationConfig config = baseConfig(5L);
        config.particleCount = 1;
        config.frames = 10;
        config.photobleaching = 0.1;
        config.selectedModels = Arrays.asList(MotionModel.STATIONARY);

        SimulationEngine.Result result =
                SimulationEngine.generate(config, null, null);
        List<GroundTruth.Observation> obs = result.groundTruth.observations;
        assertTrue(obs.get(9).intensity < obs.get(0).intensity);
    }

    @Test
    public void driftShiftsGroundTruthPositions() {
        SimulationConfig config = baseConfig(8L);
        config.particleCount = 1;
        config.frames = 5;
        config.driftXPxPerFrame = 1.0;
        config.driftYPxPerFrame = 0.5;
        config.locError = 0;
        config.selectedModels = Arrays.asList(MotionModel.STATIONARY);

        SimulationEngine.Result result =
                SimulationEngine.generate(config, null, null);
        GroundTruth.Observation first = result.groundTruth.observations.get(0);
        GroundTruth.Observation last = result.groundTruth.observations.get(4);
        assertEquals(4.0, (last.obsXnm - first.obsXnm) / config.pixelSize, 1e-6);
        assertEquals(2.0, (last.obsYnm - first.obsYnm) / config.pixelSize, 1e-6);
    }

    @Test
    public void noiseModelsProduceDifferentImages() {
        SimulationConfig a = baseConfig(3L);
        SimulationConfig b = baseConfig(3L);
        b.noiseModel = NoiseModel.POISSON_GAUSSIAN;

        ImagePlus ia = SimulationEngine.generate(a, null, null).image;
        ImagePlus ib = SimulationEngine.generate(b, null, null).image;

        short[] pa = (short[]) ia.getStack().getProcessor(1).getPixels();
        short[] pb = (short[]) ib.getStack().getProcessor(1).getPixels();
        assertFalse(Arrays.equals(pa, pb));
    }

    @Test
    public void sweepProducesIndependentDatasetsAndManifest() throws Exception {
        Path dir = Files.createTempDirectory("spt-sweep");
        try {
            SimulationConfig config = baseConfig(11L);
            config.selectedModels = Arrays.asList(MotionModel.STATIONARY);
            SimulationSweeper.Result result = SimulationSweeper.sweep(
                    config, SimulationSweeper.Parameter.SNR,
                    5.0, 15.0, 3, 100L, dir, null);

            assertEquals(3, result.entries.size());
            assertTrue(Files.exists(result.manifest));
            assertEquals(100L, result.entries.get(0).seed);
            assertEquals(102L, result.entries.get(2).seed);
            for (SimulationSweeper.SweepEntry e : result.entries) {
                assertTrue(Files.exists(e.tiff));
                assertTrue(Files.exists(e.groundTruth));
            }
            String manifest = new String(
                    Files.readAllBytes(result.manifest), "UTF-8");
            assertTrue(manifest.contains("# parameter=SNR"));
            assertTrue(manifest.contains("parameter_value"));
        } finally {
            deleteRecursively(dir);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void configRejectsInvalidBlinkRates() {
        SimulationConfig config = baseConfig(1L);
        config.blinkOnRateMax = 0.0;
        config.validate();
    }

    @Test(expected = IllegalArgumentException.class)
    public void sweepRejectsSingleStep() throws Exception {
        SimulationConfig config = baseConfig(1L);
        SimulationSweeper.sweep(config, SimulationSweeper.Parameter.SNR,
                1, 2, 1, 1L,
                java.nio.file.Paths.get(System.getProperty("java.io.tmpdir")),
                null);
    }

    private static SimulationConfig baseConfig(long seed) {
        SimulationConfig config = new SimulationConfig();
        config.resolution = 16;
        config.frames = 4;
        config.particleCount = 3;
        config.pixelSize = 100;
        config.snr = 10;
        config.locError = 10;
        config.setFps(100.0);
        config.seed = Long.valueOf(seed);
        config.selectedModels = Arrays.asList(MotionModel.BROWNIAN);
        return config;
    }

    private static double countTransitions(double rate, int frames) {
        ParticleConfig config = new ParticleConfig();
        config.model = MotionModel.MULTISTATE;
        config.stateSwitchRate = rate;
        config.msDfree = 1.0;
        config.msDdir = 0.5;
        config.msV = 2.0;
        MultiStateGenerator generator = new MultiStateGenerator(
                config, frames, 0.01, new Random(3));
        generator.generate();
        int count = 0;
        String prev = generator.stateAt(1);
        for (int f = 2; f <= frames; f++) {
            String state = generator.stateAt(f);
            if (!state.equals(prev)) count++;
            prev = state;
        }
        return count;
    }

    private static double rmse(double[][] a, double[][] b) {
        double sum = 0.0;
        int count = 0;
        for (int axis = 0; axis < 2; axis++) {
            for (int f = 0; f < a[axis].length; f++) {
                double d = a[axis][f] - b[axis][f];
                sum += d * d;
                count++;
            }
        }
        return Math.sqrt(sum / count);
    }

    private static void deleteRecursively(Path dir) throws Exception {
        if (dir == null || !Files.exists(dir)) return;
        Files.walk(dir).sorted(java.util.Comparator.reverseOrder())
                .forEach(p -> {
                    try { Files.deleteIfExists(p); }
                    catch (Exception ignored) { }
                });
    }
}
