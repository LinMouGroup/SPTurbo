package com.spturbo.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DenoiseResult;
import com.spturbo.api.DetectionConfig;
import com.spturbo.api.DetectionResult;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;
import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.model.TrackingCsv;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.FloatProcessor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Service 层 CSV 参数头与 TrackingService 集成测试。
 */
public class ServiceCsvTest {

    @Test
    public void spotsCsvWithCommentsCanBeReadBack() throws Exception {
        Path path = Files.createTempFile("spt-detection", ".csv");
        try {
            Spot spot = new Spot(1, 10.0, 20.0, 1.5, 1000.0, 100.0,
                    10.0, 0.5, 100.0, "LoG");
            TrackingCsv.writeSpots(path, Arrays.asList(spot),
                    Arrays.asList("SPTurbo " + TrackingCsv.VERSION, "module=Detection"));

            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            assertEquals("# SPTurbo " + TrackingCsv.VERSION, lines.get(0));
            assertEquals(1, TrackingCsv.readSpots(path).size());
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void trackingServiceWritesParameterHeaders() throws Exception {
        Path dir = Files.createTempDirectory("spt-service");
        Path detectionCsv = dir.resolve("cell_stack-detection.csv");
        try {
            Files.write(detectionCsv, Arrays.asList(
                    SpotDetectorCsvHeader.header(),
                    "1,10.000,20.000,1.500,1000.00,100.00,10.00,0.500,100.000,LoG",
                    "2,10.200,20.100,1.500,1000.00,100.00,10.00,0.500,100.000,LoG"
            ), StandardCharsets.UTF_8);

            TrackingResult result = TrackingService.run(detectionCsv,
                    TrackingConfig.defaults(), null);

            List<String> tracks = Files.readAllLines(
                    result.tracksPath, StandardCharsets.UTF_8);
            List<String> metrics = Files.readAllLines(
                    result.metricsPath, StandardCharsets.UTF_8);

            assertEquals("cell_stack-tracks.csv",
                    result.tracksPath.getFileName().toString());
            assertEquals("cell_stack-metrics.csv",
                    result.metricsPath.getFileName().toString());
            assertEquals("# SPTurbo " + TrackingCsv.VERSION, tracks.get(0));
            assertEquals("# SPTurbo " + TrackingCsv.VERSION, metrics.get(0));
            assertTrue(result.summary.contains("track"));
        } finally {
            Files.deleteIfExists(dir.resolve("cell_stack-tracks.csv"));
            Files.deleteIfExists(dir.resolve("cell_stack-metrics.csv"));
            Files.deleteIfExists(detectionCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void trackingServiceUsesSourceCentricFileNames() throws Exception {
        Path dir = Files.createTempDirectory("spt-service-source");
        String base = "sim_20261203_142017_data";
        Path detectionCsv = dir.resolve(SimulationOutputPaths.detectionCsvName(base));
        Path tracks = dir.resolve(SimulationOutputPaths.tracksCsvName(base));
        Path metrics = dir.resolve(SimulationOutputPaths.metricsCsvName(base));
        try {
            Files.write(detectionCsv, Arrays.asList(
                    SpotDetectorCsvHeader.header(),
                    "1,10.000,20.000,1.500,1000.00,100.00,10.00,0.500,100.000,LoG"
            ), StandardCharsets.UTF_8);

            TrackingResult result = TrackingService.run(
                    detectionCsv, TrackingConfig.defaults(), null, base);

            assertEquals("sim_20261203_142017_data-tracks.csv",
                    result.tracksPath.getFileName().toString());
            assertEquals("sim_20261203_142017_data-metrics.csv",
                    result.metricsPath.getFileName().toString());
        } finally {
            Files.deleteIfExists(tracks);
            Files.deleteIfExists(metrics);
            Files.deleteIfExists(detectionCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void denoiseServiceUsesSourceCentricFileName() throws Exception {
        Path dir = Files.createTempDirectory("spt-denoise-service");
        Path output = dir.resolve("cell_stack-denoised.tif");
        try {
            DenoiseConfig config = DenoiseConfig.builder()
                    .rollingBall(false).gaussian(true).sigma(1.0).build();
            DenoiseResult result = DenoiseService.run(
                    tinyImage("cell_stack.tif"), config, dir, null);

            assertEquals("cell_stack-denoised.tif",
                    result.outputPath.getFileName().toString());
            assertTrue(Files.isRegularFile(output));
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void detectionServiceUsesSourceCentricFileName() throws Exception {
        Path dir = Files.createTempDirectory("spt-detection-service");
        Path output = dir.resolve("cell_stack-detection.csv");
        try {
            DetectionResult result = DetectionService.run(
                    tinyImage("cell_stack-denoised.tif"),
                    DetectionConfig.defaults(), dir, null);

            assertEquals("cell_stack-detection.csv",
                    result.csvPath.getFileName().toString());
            assertTrue(Files.isRegularFile(output));
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void servicesPublishFrameProgressWithoutPercentages() throws Exception {
        Path dir = Files.createTempDirectory("spt-progress");
        List<String> messages = new ArrayList<String>();
        ProgressSink sink = (percent, message) -> messages.add(message);
        try {
            DenoiseService.run(tinyImage("cell_stack.tif"),
                    DenoiseConfig.builder().rollingBall(false).gaussian(true)
                            .sigma(1.0).build(),
                    dir, SptLogger.NO_OP, "cell_stack", sink);
            DetectionService.run(tinyImage("cell_stack-denoised.tif"),
                    DetectionConfig.defaults(), dir, SptLogger.NO_OP,
                    "cell_stack", sink);

            List<String> frameMessages = new ArrayList<String>();
            for (String message : messages) {
                if (message.contains("frame ")) {
                    frameMessages.add(message);
                }
            }
            assertEquals(2, frameMessages.size());
            for (String message : frameMessages) {
                assertTrue(message, message.endsWith("frame 1 of 1"));
                assertFalse(message, message.contains("%"));
            }
        } finally {
            Files.deleteIfExists(dir.resolve("cell_stack-denoised.tif"));
            Files.deleteIfExists(dir.resolve("cell_stack-detection.csv"));
            Files.deleteIfExists(dir);
        }
    }

    private static ImagePlus tinyImage(String title) {
        ImageStack stack = new ImageStack(8, 8);
        stack.addSlice(new FloatProcessor(8, 8));
        return new ImagePlus(title, stack);
    }

    private static final class SpotDetectorCsvHeader {
        static String header() {
            return com.spturbo.model.SpotDetector.Spot.csvHeader();
        }
    }
}
