package com.spturbo.evaluation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.spturbo.api.TrackingConfig;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.MotionModel;
import com.spturbo.model.SimulationConfig;
import com.spturbo.model.SimulationEngine;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.model.TrackingMetrics;
import com.spturbo.model.TrackingProcessor;
import com.spturbo.model.TrackingProcessor.LinkerMethod;
import com.spturbo.model.TrackingProcessor.Result;
import com.spturbo.model.TrackingSpot;

import ij.ImagePlus;
import ij.process.ShortProcessor;

/**
 * Phase 3 分层评估与误差归因的合成数据自验证。
 */
public class EvaluationTest {

    @Test
    public void detectionEvaluatorReportsPerfectMatch() {
        GroundTruth truth = buildingBlocks(3, 1.5, 1000);
        List<Spot> spots = new ArrayList<>();
        for (GroundTruth.Observation o : truth.observations) {
            spots.add(new Spot(o.frame, o.obsXpx, o.obsYpx,
                    o.psfSigmaPx, o.intensity, 0, 100, 0, 1.0, "LoG"));
        }
        EvaluationResult result = DetectionEvaluator.evaluate(spots, truth, 1.0);

        assertEquals(1.0, result.metric("precision"), 1e-9);
        assertEquals(1.0, result.metric("recall"), 1e-9);
        assertEquals(0.0, result.metric("mean_localization_error_px"), 1e-9);
        assertEquals(0.0, result.metric("mean_sigma_error_px"), 1e-9);
        assertTrue(result.metric("true_positives") == 3.0);
    }

    @Test
    public void detectionEvaluatorPenalizesMissedAndSpuriousSpots() {
        GroundTruth truth = buildingBlocks(3, 1.5, 1000);
        List<Spot> spots = new ArrayList<>();
        GroundTruth.Observation first = truth.observations.get(0);
        spots.add(new Spot(first.frame, first.obsXpx, first.obsYpx,
                first.psfSigmaPx, first.intensity, 0, 100, 0, 1.0, "LoG"));
        spots.add(new Spot(1, 900, 900, 1.5, 1000, 0, 100, 0, 1.0, "LoG"));

        EvaluationResult result = DetectionEvaluator.evaluate(spots, truth, 1.0);

        assertEquals(0.5, result.metric("precision"), 1e-9);
        assertEquals(1.0 / 3.0, result.metric("recall"), 1e-9);
        assertEquals(2.0, result.metric("false_negatives"), 1e-9);
        assertTrue(result.metric("miss_rate_q4") >= 0.0);
    }

    @Test
    public void denoiseEvaluatorKeepsPeaksAndReducesNoise() {
        GroundTruth truth = buildingBlocks(1, 1.5, 1000);
        ImagePlus before = gaussianImage(16, 1, 0, 0, 100, 20);
        ImagePlus after = gaussianImage(16, 1, 0, 0, 100, 5);

        EvaluationResult result = DenoiseEvaluator.evaluate(
                before, after, truth, 100.0);

        assertEquals(1.0, result.metric("peak_retention"), 0.30);
        assertTrue(result.metric("noise_reduction_factor") > 1.0);
        assertTrue(result.metric("background_noise_after")
                < result.metric("background_noise_before"));
        assertTrue(result.metric("estimated_snr_after")
                > result.metric("estimated_snr_before"));
    }

    @Test
    public void trackingEvaluatorDetectsIdentitySwitch() {
        GroundTruth truth = switchTruth();
        List<TrackingSpot> spots = Arrays.asList(
                new TrackingSpot(1, 10, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(1, 30, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 10, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 30, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"));
        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 50.0, 0, 1);

        EvaluationResult evaluation = TrackingEvaluator.evaluate(
                result, truth, 1.0);

        assertEquals(2, result.tracks.size());
        assertTrue(evaluation.metric("identity_switches") >= 2.0);
        assertTrue(evaluation.metric("track_fragmentations") >= 2.0);
        assertEquals(2.0, evaluation.metric("gt_particles_fragmented"), 1e-9);
    }

    @Test
    public void trackingEvaluatorDetectsFragmentationWithoutSwitch() {
        GroundTruth truth = buildingBlocks(3, 1.5, 1000);
        List<TrackingSpot> spots = Arrays.asList(
                new TrackingSpot(1, 1, 1, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 1.2, 1.8, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(3, 3.5, 3, 1.5, 1000, 0, 100, 0, 1, "LoG"));
        Result result = TrackingProcessor.track(
                spots, LinkerMethod.NN, 1.0, 0, 1);

        EvaluationResult evaluation = TrackingEvaluator.evaluate(
                result, truth, 1.0);

        assertEquals(2, result.tracks.size());
        assertTrue(evaluation.metric("track_fragmentations") >= 1.0);
        assertEquals(0.0, evaluation.metric("identity_switches"), 1e-9);
    }

    @Test
    public void trackingEvaluatorUnifiesMetricsWithoutAliases() {
        GroundTruth truth = switchTruth();
        List<TrackingSpot> spots = Arrays.asList(
                new TrackingSpot(1, 10, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(1, 30, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 10, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 30, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"));
        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 50.0, 0, 1);
        TrackingMetrics metrics = TrackingMetrics.basic(result);
        EvaluationResult identity = TrackingEvaluator.evaluate(
                result, truth, 1.0);
        EvaluationResult unified = TrackingEvaluator.unify(metrics, identity);

        assertTrue(unified.groundTruthAvailable);
        assertTrue(unified.metrics.containsKey("total_spots"));
        assertTrue(unified.metrics.containsKey("accepted_tracks"));
        assertTrue(unified.metrics.containsKey("mean_track_length"));
        assertTrue(unified.metrics.containsKey("gt_particles_visible"));
        assertTrue(unified.metrics.containsKey("gt_particles_matched"));
        assertTrue(unified.metrics.containsKey("identity_switch_rate"));
        assertFalse(identity.metrics.containsKey("gt_particles"));
        assertFalse(identity.metrics.containsKey("tracks"));
        assertFalse(unified.metrics.containsKey("gt_particles"));
        assertFalse(unified.metrics.containsKey("tracks"));
        assertEquals(Arrays.asList(
                "gt_particles_visible",
                "gt_particles_matched",
                "gt_particles_fragmented",
                "gt_frames_covered",
                "gt_frames_visible",
                "completeness",
                "purity",
                "mean_rmse_px",
                "identity_switch_rate",
                "identity_switches",
                "track_fragmentations",
                "matched_tracks",
                "matched_track_points",
                "unmatched_tracks",
                "total_spots",
                "accepted_tracks",
                "filtered_tracks",
                "mean_track_length"),
                new ArrayList<String>(unified.metrics.keySet()));
        assertEquals(identity.metric("gt_particles_matched"),
                unified.metric("gt_particles_matched"), 1e-9);
        assertEquals(2.0, unified.metric("accepted_tracks"), 0.0);
        assertEquals(2.0, unified.metric("mean_track_length"), 0.0);
        assertEquals(identity.metric("identity_switches"),
                unified.metric("identity_switches"), 1e-9);
    }

    @Test
    public void trackingEvaluatorSeparatesVisibleAndMatchedParticles() throws Exception {
        GroundTruth truth = switchTruth();
        List<TrackingSpot> spots = Arrays.asList(
                new TrackingSpot(1, 10, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 30, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"));
        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 50.0, 0, 1);
        EvaluationResult identity = TrackingEvaluator.evaluate(
                result, truth, 1.0);

        assertEquals(1.0, identity.metric("gt_particles_matched"), 1e-9);

        Path dir = Files.createTempDirectory("spt-eval");
        Path csv = dir.resolve("truth.csv");
        try {
            GroundTruthCsv.write(csv, truth);
            TrackingMetrics metrics = TrackingMetrics.evaluate(result, csv);
            EvaluationResult unified = TrackingEvaluator.unify(metrics, identity);

            assertEquals(2.0, unified.metric("gt_particles_visible"), 1e-9);
            assertEquals(1.0, unified.metric("gt_particles_matched"), 1e-9);
            assertEquals(0.0, unified.metric("gt_particles_fragmented"), 1e-9);
            assertEquals(2.0, unified.metric("gt_frames_covered"), 1e-9);
            assertEquals(4.0, unified.metric("gt_frames_visible"), 1e-9);
            assertEquals(2.0, unified.metric("matched_track_points"), 1e-9);
            assertEquals(0.5, unified.metric("completeness"), 1e-9);
        } finally {
            Files.deleteIfExists(csv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void ablationPerfectUpstreamProducesNoDetectionError() {
        SimulationConfig config = new SimulationConfig();
        config.resolution = 32;
        config.frames = 5;
        config.particleCount = 2;
        config.pixelSize = 100;
        config.snr = 10;
        config.locError = 0;
        config.setFps(100);
        config.seed = 7L;
        config.selectedModels = Arrays.asList(MotionModel.STATIONARY);
        GroundTruth truth = SimulationEngine.generate(config, null, null).groundTruth;

        TrackingConfig configured = TrackingConfig.builder()
                .method(LinkerMethod.HUNGARIAN)
                .maxDisplacement(100.0)
                .maxGap(0)
                .minTrackLength(1)
                .build();

        EvaluationResult result = ErrorAttribution.evaluatePerfectUpstream(
                truth, configured, 1.0);

        assertEquals(truth.observations.size(),
                (int) result.metric("perfect_detection_points"));
        assertEquals(0.0, result.metric("l0_identity_switches"), 1e-9);
        assertEquals(0.0, result.metric("l0_fragmentations"), 1e-9);
        assertEquals(0.0, result.metric("l1_identity_switches"), 1e-9);
        assertEquals(0.0, result.metric("l1_fragmentations"), 1e-9);
        assertEquals(0.0, result.metric("delta_switch_from_tracking"), 1e-9);
    }

    @Test
    public void ablationSeparatesFullPipelineLayers() {
        GroundTruth truth = switchTruth();
        List<TrackingSpot> spots = Arrays.asList(
                new TrackingSpot(1, 10, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(1, 30, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 10, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"),
                new TrackingSpot(2, 30, 10, 1.5, 1000, 0, 100, 0, 1, "LoG"));
        Result full = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 50.0, 0, 1);
        TrackingConfig config = TrackingConfig.builder()
                .method(LinkerMethod.HUNGARIAN)
                .maxDisplacement(50.0)
                .maxGap(0)
                .minTrackLength(1)
                .build();

        EvaluationResult result = ErrorAttribution.evaluate(
                truth, full, config, 1.0);

        assertEquals(full.tracks.size(), (int) result.metric("l2_tracks"));
        assertEquals(0.0, result.metric("l0_identity_switches"), 1e-9);
        assertTrue(result.metric("l1_identity_switches") >= 2.0);
        assertTrue(result.metric("l2_identity_switches") >= 2.0);
        assertEquals(result.metric("l1_identity_switches"),
                result.metric("l2_identity_switches"), 1e-9);
        assertEquals(0.0, result.metric("delta_switch_from_detection"), 1e-9);
        assertTrue(result.metric("delta_switch_from_tracking") >= 2.0);
    }

    @Test
    public void evaluationCsvWritesReadableMetrics() throws Exception {
        Path dir = Files.createTempDirectory("spt-eval");
        Path csv = dir.resolve("base-evaluation.csv");
        try {
            EvaluationResult result = EvaluationResult.builder("Detection")
                    .groundTruthAvailable(true)
                    .metric("precision", 0.95)
                    .summary("Detection: precision=0.950")
                    .build();
            EvaluationCsv.write(csv, result,
                    Arrays.asList("module=Detection"));

            String content = new String(Files.readAllBytes(csv), "UTF-8");
            assertTrue(content.contains("# evaluation_module=Detection"));
            assertTrue(content.contains("metric,value"));
            assertTrue(content.contains("precision,0.950000"));

            String generated = SimulationOutputPaths.evaluationCsvName("base");
            assertEquals("base-evaluation.csv", generated);
            assertEquals("base-ablation.csv",
                    SimulationOutputPaths.ablationCsvName("base"));
        } finally {
            Files.deleteIfExists(csv);
            Files.deleteIfExists(dir);
        }
    }

    private static GroundTruth buildingBlocks(int frames, double sigma,
            double intensity) {
        GroundTruth.Builder builder = GroundTruth.builder()
                .frames(frames).particleCount(1).resolution(16)
                .pixelSizeNm(100).locErrorNm(5).snr(10).fps(100).dt(0.01)
                .noiseSigma(20).seed(1L)
                .selectedModels(Arrays.asList("BROWNIAN"));
        for (int f = 1; f <= frames; f++) {
            builder.observation(GroundTruth.Observation.builder()
                    .particleIndex(1).frame(f).motionModel("BROWNIAN")
                    .state(GroundTruth.STATE_DEFAULT).visible(true)
                    .trueXnm(f * 100).trueYnm(f * 100)
                    .obsXnm(f * 100).obsYnm(f * 100)
                    .obsXpx(f).obsYpx(f)
                    .psfSigmaPx(sigma).sigmaXPx(sigma).sigmaYPx(sigma)
                    .intensity(intensity)
                    .build());
        }
        return builder.build();
    }

    private static GroundTruth switchTruth() {
        GroundTruth.Builder builder = GroundTruth.builder()
                .frames(2).particleCount(2).resolution(64)
                .pixelSizeNm(100).locErrorNm(5).snr(10).fps(100).dt(0.01)
                .noiseSigma(20).seed(1L)
                .selectedModels(Arrays.asList("BROWNIAN"));
        double[] xs = {10, 30};
        for (int p = 1; p <= 2; p++) {
            for (int f = 1; f <= 2; f++) {
                double x = p == 1 ? xs[f - 1] : xs[2 - f];
                builder.observation(GroundTruth.Observation.builder()
                        .particleIndex(p).frame(f).motionModel("BROWNIAN")
                        .state(GroundTruth.STATE_DEFAULT).visible(true)
                        .obsXpx(x).obsYpx(10)
                        .psfSigmaPx(1.5).intensity(1000)
                        .build());
            }
        }
        return builder.build();
    }

    private static ImagePlus gaussianImage(int size, int frames,
            double centerX, double centerY, double peak, double noise) {
        ij.ImageStack stack = new ij.ImageStack(size, size);
        java.util.Random rand = new java.util.Random(11);
        for (int f = 1; f <= frames; f++) {
            short[] pixels = new short[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    double dx = x - centerX;
                    double dy = y - centerY;
                    double value = peak * Math.exp(
                            -(dx * dx + dy * dy) / (2 * 1.5 * 1.5))
                            + noise * rand.nextGaussian() + 100;
                    pixels[y * size + x] = (short) Math.max(0, Math.min(65535, value));
                }
            }
            stack.addSlice("frame_" + f,
                    new ShortProcessor(size, size, pixels, null));
        }
        return new ImagePlus("test", stack);
    }
}
