package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.spturbo.model.TrackingProcessor.LinkerMethod;
import com.spturbo.model.TrackingProcessor.Result;

/**
 * 基于多层 Ground Truth 的 Tracking 指标自验证。
 */
public class TrackingMetricsTest {

    @Test
    public void evaluateMatchesTrackToGroundTruth() throws Exception {
        Path truth = Files.createTempFile("spt-truth", ".csv");
        try {
            writeTruth(truth, false);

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
            assertTrue(metrics.meanRmsePx < 1e-3);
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
            writeTruth(truth, false);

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
    public void evaluateIgnoresInvisibleFrames() throws Exception {
        Path truth = Files.createTempFile("spt-truth-blink", ".csv");
        try {
            writeTruth(truth, true);

            Result result = TrackingProcessor.track(
                    Arrays.asList(spot(1, 10.0, 20.0),
                            spot(2, 10.5, 20.2),
                            spot(3, 11.0, 20.4)),
                    LinkerMethod.HUNGARIAN, 5.0, 1, 2);

            TrackingMetrics metrics = TrackingMetrics.evaluate(result, truth);

            assertTrue(metrics.groundTruthAvailable);
            assertEquals(1, metrics.gtParticles);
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

    private static void writeTruth(Path path, boolean secondInvisible)
            throws Exception {
        GroundTruth.Builder builder = GroundTruth.builder()
                .frames(3).particleCount(1).resolution(16)
                .pixelSizeNm(100).locErrorNm(10).snr(10).fps(100).dt(0.01)
                .noiseSigma(200).seed(42L)
                .selectedModels(Arrays.asList("BROWNIAN"));
        double[][] positions = {{10.0, 10.5, 11.0}, {20.0, 20.2, 20.4}};
        for (int f = 1; f <= 3; f++) {
            builder.observation(GroundTruth.Observation.builder()
                    .particleIndex(1).frame(f).motionModel("BROWNIAN")
                    .state(GroundTruth.STATE_DEFAULT).visible(true)
                    .trueXnm(positions[0][f - 1] * 100)
                    .trueYnm(positions[1][f - 1] * 100)
                    .obsXnm(positions[0][f - 1] * 100)
                    .obsYnm(positions[1][f - 1] * 100)
                    .obsXpx(positions[0][f - 1])
                    .obsYpx(positions[1][f - 1])
                    .psfSigmaPx(1.5).intensity(2000)
                    .build());
        }
        if (secondInvisible) {
            builder.observation(GroundTruth.Observation.builder()
                    .particleIndex(2).frame(1).motionModel("BLINKING")
                    .state(GroundTruth.STATE_DEFAULT).visible(false)
                    .obsXpx(999).obsYpx(999).psfSigmaPx(1.5)
                    .build());
            builder.particleCount(2);
        }
        GroundTruthCsv.write(path, builder.build());
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.5, 1000.0, 100.0,
                10.0, 0.5, 100.0, "LoG");
    }
}
