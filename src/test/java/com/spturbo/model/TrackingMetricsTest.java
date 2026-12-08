package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.spturbo.model.TrackingProcessor.LinkerMethod;
import com.spturbo.model.TrackingProcessor.Result;

/**
 * 基于模拟真值的 Tracking 指标自验证。
 */
public class TrackingMetricsTest {

    @Test
    public void evaluateMatchesTrackToGroundTruth() throws Exception {
        Path truth = Files.createTempFile("spt-truth", ".csv");
        try {
            Files.write(truth, Arrays.asList(
                    "particle_index,frame,true_x_nm,true_y_nm,obs_x_nm,obs_y_nm,obs_x_px,obs_y_px",
                    "1,1,0,0,1000,2000,10.000,20.000",
                    "1,2,0,0,1050,2020,10.500,20.200",
                    "1,3,0,0,1100,2040,11.000,20.400"
            ), StandardCharsets.UTF_8);

            List<TrackingSpot> spots = Arrays.asList(
                    spot(1, 10.0, 20.0),
                    spot(2, 10.5, 20.2),
                    spot(3, 11.0, 20.4));
            Result result = TrackingProcessor.track(
                    spots, LinkerMethod.HUNGARIAN, 5.0, 1, 2);

            TrackingMetrics metrics = TrackingMetrics.evaluate(result, truth);

            assertTrue(metrics.groundTruthAvailable);
            assertEquals(1, metrics.gtParticles);
            assertEquals(1, metrics.matchedTracks);
            assertEquals(0, metrics.unmatchedTracks);
            assertTrue(metrics.meanRmsePx < 1e-6);
            assertTrue(metrics.completeness > 0.999);
            assertTrue(metrics.purity > 0.999);
        } finally {
            Files.deleteIfExists(truth);
        }
    }

    @Test
    public void evaluateSkipsCommentHeaderInTruthCsv() throws Exception {
        Path truth = Files.createTempFile("spt-truth-comments", ".csv");
        try {
            Files.write(truth, Arrays.asList(
                    "# === Simulation Parameters ===",
                    "# pixel_size_um=0.100000",
                    "particle_index,frame,true_x_nm,true_y_nm,obs_x_nm,obs_y_nm,obs_x_px,obs_y_px",
                    "1,1,0,0,1000,2000,10.000,20.000",
                    "1,2,0,0,1050,2020,10.500,20.200",
                    "1,3,0,0,1100,2040,11.000,20.400"
            ), StandardCharsets.UTF_8);

            Result result = TrackingProcessor.track(
                    Arrays.asList(spot(1, 10.0, 20.0),
                            spot(2, 10.5, 20.2),
                            spot(3, 11.0, 20.4)),
                    LinkerMethod.HUNGARIAN, 5.0, 1, 2);

            TrackingMetrics metrics = TrackingMetrics.evaluate(result, truth);

            assertTrue(metrics.groundTruthAvailable);
            assertEquals(1, metrics.matchedTracks);
        } finally {
            Files.deleteIfExists(truth);
        }
    }

    @Test
    public void evaluateWithoutTruthReturnsBasicMetrics() throws Exception {
        Result result = TrackingProcessor.track(
                Arrays.asList(spot(1, 1.0, 1.0), spot(2, 2.0, 2.0)),
                LinkerMethod.NN, 5.0, 1, 2);

        TrackingMetrics metrics = TrackingMetrics.evaluate(result, null);

        assertEquals(false, metrics.groundTruthAvailable);
        assertEquals(2, metrics.totalSpots);
        assertEquals(1, metrics.acceptedTracks);
        assertEquals(0, metrics.gtParticles);
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.5, 1000.0, 100.0,
                10.0, 0.5, 100.0, "LoG");
    }
}
