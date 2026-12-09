package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Ground Truth CSV 导出与往返自验证。
 */
public class TrajectoryExporterTest {

    @Test
    public void saveCsvWritesFullSchemaAndRoundTrips() throws Exception {
        Path dir = Files.createTempDirectory("spt-gt");
        Path csv = dir.resolve("simulated_groundtruth.csv");
        try {
            GroundTruth truth = truth();
            TrajectoryExporter.saveCsv(truth, csv);

            List<String> lines = Files.readAllLines(csv);
            assertTrue(lines.get(0).startsWith("# module=Simulation"));
            assertTrue(lines.contains("# seed=20261209"));
            assertTrue(lines.contains("# models=BROWNIAN,BLINKING"));
            assertTrue(lines.contains(GroundTruthCsv.HEADER));

            GroundTruth read = GroundTruthCsv.read(csv);
            assertEquals(20261209L, read.seed.longValue());
            assertEquals(2, read.particleCount);
            assertEquals(3, read.frames);
            assertEquals(6, read.observations.size());
            assertEquals(1.5, read.observations.get(0).psfSigmaPx, 1e-9);
            assertEquals(0.0, read.observations.get(0).trueXnm, 1e-9);
            assertTrue(read.observations.get(0).visible);
            assertEquals(GroundTruth.STATE_DEFAULT,
                    read.observations.get(0).state);
        } finally {
            Files.deleteIfExists(csv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void readHonorsVisibilityAndState() throws Exception {
        Path dir = Files.createTempDirectory("spt-gt-visibility");
        Path csv = dir.resolve("gt.csv");
        try {
            GroundTruth.Builder builder = GroundTruth.builder()
                    .frames(1).particleCount(1).resolution(16)
                    .pixelSizeNm(100).locErrorNm(10).snr(10).fps(100).dt(0.01)
                    .noiseSigma(200).seed(1L)
                    .selectedModels(Arrays.asList("MULTISTATE"));
            builder.observation(GroundTruth.Observation.builder()
                    .particleIndex(1).frame(1).motionModel("MULTISTATE")
                    .state(GroundTruth.STATE_DIRECTED).visible(false)
                    .trueXnm(0).trueYnm(0).obsXnm(100).obsYnm(200)
                    .obsXpx(1).obsYpx(2).psfSigmaPx(1.5).intensity(2000)
                    .build());
            TrajectoryExporter.saveCsv(builder.build(), csv);

            GroundTruth read = GroundTruthCsv.read(csv);
            assertEquals(false, read.observations.get(0).visible);
            assertEquals(GroundTruth.STATE_DIRECTED,
                    read.observations.get(0).state);
        } finally {
            Files.deleteIfExists(csv);
            Files.deleteIfExists(dir);
        }
    }

    @Test(expected = IOException.class)
    public void saveCsvPropagatesWriteFailure() throws Exception {
        Path dir = Files.createTempDirectory("spt-gt-fail");
        Path missing = dir.resolve("missing-dir").resolve("gt.csv");
        try {
            TrajectoryExporter.saveCsv(truth(), missing);
        } finally {
            Files.deleteIfExists(dir);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void readRejectsMissingHeader() throws Exception {
        Path temp = Files.createTempFile("spt-empty-gt", ".csv");
        try {
            GroundTruthCsv.read(temp);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static GroundTruth truth() {
        GroundTruth.Builder builder = GroundTruth.builder()
                .frames(3).particleCount(2).resolution(16)
                .pixelSizeNm(100).locErrorNm(10).snr(10).fps(100).dt(0.01)
                .noiseSigma(200).seed(20261209L)
                .selectedModels(Arrays.asList("BROWNIAN", "BLINKING"));
        for (int p = 1; p <= 2; p++) {
            for (int f = 1; f <= 3; f++) {
                builder.observation(GroundTruth.Observation.builder()
                        .particleIndex(p).frame(f)
                        .motionModel(p == 1 ? "BROWNIAN" : "BLINKING")
                        .state(GroundTruth.STATE_DEFAULT)
                        .visible(true)
                        .trueXnm(0).trueYnm(0)
                        .obsXnm(50).obsYnm(50)
                        .obsXpx(0.5).obsYpx(0.5)
                        .psfSigmaPx(1.5).intensity(2000)
                        .build());
            }
        }
        return builder.build();
    }
}
