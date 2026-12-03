package com.spturbo.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.model.TrackingCsv;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * Service 层 CSV 参数头与 TrackingService 集成测试。
 */
public class ServiceCsvTest {

    @Test
    public void spotsCsvWithCommentsCanBeReadBack() throws Exception {
        Path path = Files.createTempFile("spt-spots", ".csv");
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
        Path detectionCsv = dir.resolve("detected_spots.csv");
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

            assertEquals("# SPTurbo " + TrackingCsv.VERSION, tracks.get(0));
            assertEquals("# SPTurbo " + TrackingCsv.VERSION, metrics.get(0));
            assertTrue(result.summary.contains("track"));
        } finally {
            Files.deleteIfExists(dir.resolve("tracked_trajectories.csv"));
            Files.deleteIfExists(dir.resolve("tracking_metrics.csv"));
            Files.deleteIfExists(detectionCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void trackingServiceUsesFlatRunFileNames() throws Exception {
        Path dir = Files.createTempDirectory("spt-flat-service");
        String runId = "20261203_142017";
        Path detectionCsv = dir.resolve(SimulationOutputPaths.spotsCsvName(runId));
        Path tracks = dir.resolve(SimulationOutputPaths.tracksCsvName(runId));
        Path metrics = dir.resolve(SimulationOutputPaths.metricsCsvName(runId));
        try {
            Files.write(detectionCsv, Arrays.asList(
                    SpotDetectorCsvHeader.header(),
                    "1,10.000,20.000,1.500,1000.00,100.00,10.00,0.500,100.000,LoG"
            ), StandardCharsets.UTF_8);

            TrackingResult result = TrackingService.run(
                    detectionCsv, TrackingConfig.defaults(), null, runId);

            assertEquals(SimulationOutputPaths.tracksCsvName(runId),
                    result.tracksPath.getFileName().toString());
            assertEquals(SimulationOutputPaths.metricsCsvName(runId),
                    result.metricsPath.getFileName().toString());
        } finally {
            Files.deleteIfExists(tracks);
            Files.deleteIfExists(metrics);
            Files.deleteIfExists(detectionCsv);
            Files.deleteIfExists(dir);
        }
    }

    private static final class SpotDetectorCsvHeader {
        static String header() {
            return com.spturbo.model.SpotDetector.Spot.csvHeader();
        }
    }
}
