package com.spturbo.model;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * 模拟生成可复现性的合成数据自验证。
 */
public class SimulationEngineTest {

    @Test
    public void sameSeedProducesIdenticalTrajectoriesAndPixels() {
        SimulationEngine.Result a = SimulationEngine.generate(config(17L), null, null);
        SimulationEngine.Result b = SimulationEngine.generate(config(17L), null, null);

        assertEquals(a.particles.size(), b.particles.size());
        for (int p = 0; p < a.particles.size(); p++) {
            assertEquals(a.particles.get(p).model, b.particles.get(p).model);
            assertEquals(a.particles.get(p).brownianD,
                    b.particles.get(p).brownianD, 0.0);
            assertEquals(a.particles.get(p).psfSigma,
                    b.particles.get(p).psfSigma, 0.0);
            assertEquals(a.particles.get(p).brightness,
                    b.particles.get(p).brightness, 0.0);
            assertArrayEquals(a.trueTrajs.get(p), b.trueTrajs.get(p));
            assertArrayEquals(a.obsTrajs.get(p), b.obsTrajs.get(p));
        }
        assertPixelsEqual(a.image, b.image);
    }

    @Test
    public void differentSeedsProduceDifferentData() {
        SimulationEngine.Result a = SimulationEngine.generate(config(17L), null, null);
        SimulationEngine.Result b = SimulationEngine.generate(config(18L), null, null);

        assertFalse(Arrays.equals(a.obsTrajs.get(0), b.obsTrajs.get(0)));
        assertFalse(Arrays.equals(
                (short[]) a.image.getStack().getProcessor(1).getPixels(),
                (short[]) b.image.getStack().getProcessor(1).getPixels()));
    }

    @Test
    public void sameSeedProducesByteIdenticalGroundTruthCsv() throws Exception {
        Path dir = Files.createTempDirectory("spt-repro");
        Path csvA = dir.resolve("a.csv");
        Path csvB = dir.resolve("b.csv");
        try {
            SimulationEngine.Result a = SimulationEngine.generate(config(2026L), null, null);
            SimulationEngine.Result b = SimulationEngine.generate(config(2026L), null, null);

            TrajectoryExporter.saveCsv(a.groundTruth, csvA);
            TrajectoryExporter.saveCsv(b.groundTruth, csvB);

            assertArrayEquals(Files.readAllBytes(csvA), Files.readAllBytes(csvB));
        } finally {
            Files.deleteIfExists(csvA);
            Files.deleteIfExists(csvB);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void nullSeedUsesFreshRandomAndStillWorks() {
        SimulationConfig config = config(null);
        SimulationEngine.Result result = SimulationEngine.generate(config, null, null);
        assertNotNull(result.image);
        assertEquals(4, result.image.getStack().getSize());
    }

    @Test(expected = IllegalArgumentException.class)
    public void configRejectsNonPositiveParticleCount() {
        SimulationConfig config = config(1L);
        config.particleCount = 0;
        SimulationEngine.generate(config, null, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void configRejectsEmptyModelSelection() {
        SimulationConfig config = config(1L);
        config.selectedModels.clear();
        SimulationEngine.generate(config, null, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void configRejectsNonPositiveBrownianDWhenRandomizeDisabled() {
        SimulationConfig config = config(1L);
        config.randomizeD = false;
        config.brownianD = 0.0;
        SimulationEngine.generate(config, null, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void trajectoryGeneratorRejectsNullRandom() {
        ParticleConfig particle = new ParticleConfig();
        TrajectoryGenerator.create(particle, 4, 0.01, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void imageGeneratorRejectsNullRandom() {
        SimulationConfig config = config(1L);
        double[][] trajectory = new double[2][config.frames];
        List<double[][]> trajectories = Arrays.<double[][]>asList(trajectory);
        List<ParticleConfig> particles = Arrays.asList(new ParticleConfig());
        ImageGenerator.generate(trajectories, particles, config, null, null);
    }

    private static SimulationConfig config(Long seed) {
        SimulationConfig config = new SimulationConfig();
        config.resolution = 16;
        config.frames = 4;
        config.particleCount = 3;
        config.pixelSize = 100;
        config.snr = 10;
        config.locError = 10;
        config.setFps(100.0);
        config.seed = seed;
        config.selectedModels = new java.util.ArrayList<>(Arrays.asList(
                MotionModel.BROWNIAN, MotionModel.STATIONARY));
        return config;
    }

    private static void assertPixelsEqual(ij.ImagePlus a, ij.ImagePlus b) {
        assertEquals(a.getStack().getSize(), b.getStack().getSize());
        for (int slice = 1; slice <= a.getStack().getSize(); slice++) {
            short[] pa = (short[]) a.getStack().getProcessor(slice).getPixels();
            short[] pb = (short[]) b.getStack().getProcessor(slice).getPixels();
            assertArrayEquals(pa, pb);
        }
    }
}
