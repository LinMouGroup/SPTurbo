package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/**
 * 轨迹 CSV 导出自验证：往返一致性、写失败传播与非法参数拒绝。
 */
public class TrajectoryExporterTest {

    @Test
    public void saveCsvWritesHeaderAndRows() throws Exception {
        Path dir = Files.createTempDirectory("spt-trajectory");
        Path csv = dir.resolve("simulated_groundtruth.csv");
        try {
            TrajectoryExporter.saveCsv(particles(),
                    Collections.singletonList(trajectory()),
                    Collections.singletonList(observations()),
                    100.0, 10.0, csv);

            List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8);

            assertEquals("# === Simulation Parameters ===", lines.get(0));
            assertEquals("# pixel_size_um=0.100000", lines.get(1));
            assertEquals("# pixel_size_nm=100.00", lines.get(2));
            assertEquals("# loc_error_um=0.010000", lines.get(3));
            assertEquals("# loc_error_nm=10.00", lines.get(4));
            assertEquals("# === Particle Model Assignments ===", lines.get(5));
            assertEquals("# total particles: 1", lines.get(6));
            assertTrue(lines.get(7).startsWith("# particle_1:"));
            assertTrue(lines.get(7).contains("um^2/s"));
            assertEquals("# === Trajectory Data ===", lines.get(8));
            assertEquals("particle_index,frame,true_x_nm,true_y_nm,"
                    + "obs_x_nm,obs_y_nm,obs_x_px,obs_y_px", lines.get(9));
            assertEquals(13, lines.size());
            assertEquals("1,1,0.00,0.00,50.00,50.00,0.50,0.50", lines.get(10));
            assertEquals("1,3,200.00,0.00,250.00,50.00,2.50,0.50", lines.get(12));
        } finally {
            Files.deleteIfExists(csv);
            Files.deleteIfExists(dir);
        }
    }

    @Test(expected = IOException.class)
    public void saveCsvPropagatesWriteFailure() throws Exception {
        Path dir = Files.createTempDirectory("spt-trajectory-fail");
        Path missing = dir.resolve("missing-dir")
                .resolve("simulated_groundtruth.csv");
        try {
            TrajectoryExporter.saveCsv(particles(),
                    Collections.singletonList(trajectory()),
                    Collections.singletonList(observations()),
                    100.0, missing);
        } finally {
            Files.deleteIfExists(dir);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void saveCsvRejectsMismatchedListSizes() throws Exception {
        Path temp = Files.createTempFile("spt-invalid", ".csv");
        try {
            TrajectoryExporter.saveCsv(particles(),
                    Collections.singletonList(trajectory()),
                    Collections.<double[][]>emptyList(), 100.0, temp);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void saveCsvRejectsNegativeLocalizationError() throws Exception {
        Path temp = Files.createTempFile("spt-invalid", ".csv");
        try {
            TrajectoryExporter.saveCsv(particles(),
                    Collections.singletonList(trajectory()),
                    Collections.singletonList(observations()),
                    100.0, -1.0, temp);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static List<ParticleConfig> particles() {
        ParticleConfig particle = new ParticleConfig();
        particle.model = MotionModel.BROWNIAN;
        particle.brownianD = 1.23;
        return Collections.singletonList(particle);
    }

    private static double[][] trajectory() {
        return new double[][] {
                { 0.0, 100.0, 200.0 },
                { 0.0, 0.0, 0.0 }
        };
    }

    private static double[][] observations() {
        return new double[][] {
                { 50.0, 150.0, 250.0 },
                { 50.0, 50.0, 50.0 }
        };
    }
}
