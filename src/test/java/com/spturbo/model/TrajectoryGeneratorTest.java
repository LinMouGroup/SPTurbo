package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Random;

import org.junit.Test;

/**
 * 轨迹生成核心的合成数据自验证。
 */
public class TrajectoryGeneratorTest {

    @Test
    public void stationaryTrajectoryStaysAtOrigin() {
        ParticleConfig config = new ParticleConfig();
        config.model = MotionModel.STATIONARY;

        TrajectoryGenerator generator = TrajectoryGenerator.create(config, 20, 0.1);
        assertTrue(generator instanceof StationaryGenerator);

        double[][] trajectory = generator.generate();
        assertEquals(2, trajectory.length);
        assertEquals(20, trajectory[0].length);

        for (int frame = 0; frame < 20; frame++) {
            assertEquals(0.0, trajectory[0][frame], 0.0);
            assertEquals(0.0, trajectory[1][frame], 0.0);
        }
    }

    @Test
    public void directedDriftMatchesClosedForm() {
        ParticleConfig config = new ParticleConfig();
        config.model = MotionModel.DIRECTED;
        config.directedD = 0.0;
        config.directedV = 1.0;
        config.directedAngleDeg = 0.0;

        double dt = 0.1;
        int frames = 11;
        double[][] trajectory = TrajectoryGenerator.create(config, frames, dt).generate();

        assertEquals(2, trajectory.length);
        assertEquals(frames, trajectory[0].length);

        for (int frame = 0; frame < frames; frame++) {
            double expectedX = frame * 100.0;
            assertEquals(expectedX, trajectory[0][frame], 1e-9);
            assertEquals(0.0, trajectory[1][frame], 1e-9);
        }
    }

    @Test
    public void allModelsProduceFiniteTrajectories() {
        int frames = 50;
        double dt = 0.05;

        for (MotionModel model : MotionModel.values()) {
            ParticleConfig config = ParticleConfig.randomFor(model, new Random(42));
            double[][] trajectory = TrajectoryGenerator.create(config, frames, dt).generate();

            assertEquals("model=" + model, 2, trajectory.length);
            assertEquals("model=" + model, frames, trajectory[0].length);
            assertEquals("model=" + model, frames, trajectory[1].length);
            assertEquals("model=" + model, 0.0, trajectory[0][0], 0.0);
            assertEquals("model=" + model, 0.0, trajectory[1][0], 0.0);

            for (int frame = 0; frame < frames; frame++) {
                assertTrue("model=" + model + " x is not finite",
                        Double.isFinite(trajectory[0][frame]));
                assertTrue("model=" + model + " y is not finite",
                        Double.isFinite(trajectory[1][frame]));
            }
        }
    }

    @Test
    public void brownianIncrementsMatchClosedFormVariance() {
        double D = 2.0;
        double dt = 0.01;
        int frames = 5000;
        ParticleConfig config = new ParticleConfig();
        config.model = MotionModel.BROWNIAN;
        config.brownianD = D;

        double[][] trajectory = TrajectoryGenerator.create(
                config, frames, dt).generate();

        int count = frames - 1;
        double sumX = 0.0;
        double sumY = 0.0;
        double sumX2 = 0.0;
        double sumY2 = 0.0;
        for (int frame = 1; frame < frames; frame++) {
            double dx = trajectory[0][frame] - trajectory[0][frame - 1];
            double dy = trajectory[1][frame] - trajectory[1][frame - 1];
            sumX += dx;
            sumY += dy;
            sumX2 += dx * dx;
            sumY2 += dy * dy;
        }

        double expectedVariance = 2.0 * D * dt * 1_000_000.0;
        double meanX = sumX / count;
        double meanY = sumY / count;
        double varianceX = sumX2 / count - meanX * meanX;
        double varianceY = sumY2 / count - meanY * meanY;

        assertEquals(0.0, meanX, Math.sqrt(expectedVariance / count) * 4.0);
        assertEquals(0.0, meanY, Math.sqrt(expectedVariance / count) * 4.0);
        assertEquals(expectedVariance, varianceX, expectedVariance * 0.15);
        assertEquals(expectedVariance, varianceY, expectedVariance * 0.15);
    }

    @Test
    public void frameRateConvertsToTimeStep() {
        SimulationConfig config = new SimulationConfig();

        config.setFps(50.0);

        assertEquals(50.0, config.fps, 0.0);
        assertEquals(0.02, config.dt, 1e-12);
    }

    @Test(expected = IllegalArgumentException.class)
    public void frameRateRejectsNonPositiveValue() {
        new SimulationConfig().setFps(0.0);
    }

    @Test
    public void fixedBrownianDIsUsedByParticleFactory() {
        ParticleConfig config = ParticleConfig.randomFor(
                MotionModel.BROWNIAN, new Random(7), false, 2.5);

        assertEquals(2.5, config.brownianD, 0.0);
    }
}
