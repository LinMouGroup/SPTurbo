package com.spturbo.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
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
                    Arrays.asList("SPTurbo 1.6.0", "module=Detection"));

            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            assertTrue(lines.get(0).startsWith("# SPTurbo"));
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

            assertTrue(tracks.get(0).startsWith("# SPTurbo"));
            assertTrue(metrics.get(0).startsWith("# SPTurbo"));
            assertTrue(result.summary.contains("track"));
        } finally {
            Files.deleteIfExists(dir.resolve("tracked_trajectories.csv"));
            Files.deleteIfExists(dir.resolve("tracking_metrics.csv"));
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
