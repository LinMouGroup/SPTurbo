package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.gui.ReportChartData.Direction;
import com.spturbo.gui.ReportChartData.Grade;
import com.spturbo.gui.ReportChartData.Metric;
import com.spturbo.service.EvaluationHeaderSupport;

import ij.ImagePlus;
import ij.ImageStack;
import ij.io.FileSaver;
import ij.process.FloatProcessor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Synthetic tests for report chart grading and source parsing. */
public class ReportChartDataTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void higherIsBetterGradesFollowBoundaries() {
        assertEquals(Grade.GOOD, metric(0.8, Direction.HIGHER, 0.8, 0.5).grade());
        assertEquals(Grade.WARN, metric(0.6, Direction.HIGHER, 0.8, 0.5).grade());
        assertEquals(Grade.BAD, metric(0.4, Direction.HIGHER, 0.8, 0.5).grade());
    }

    @Test
    public void lowerIsBetterGradesFollowBoundaries() {
        assertEquals(Grade.GOOD, metric(0.05, Direction.LOWER, 0.05, 0.85).grade());
        assertEquals(Grade.WARN, metric(0.5, Direction.LOWER, 0.05, 0.85).grade());
        assertEquals(Grade.BAD, metric(0.9, Direction.LOWER, 0.05, 0.85).grade());
    }

    @Test
    public void unavailableMetricIsNeverGraded() {
        Metric absent = new Metric("k", "K", "", 0.0, Direction.HIGHER,
                0.0, 1.0, 0.8, 0.5, true, false);
        assertEquals(Grade.UNAVAILABLE, absent.grade());
        assertEquals("n/a", absent.formattedValue());
    }

    @Test
    public void ungradedButPresentMetricIsInfoNotUnavailable() {
        Metric info = new Metric("matched_tracks", "Matched tracks", "",
                5.0, Direction.HIGHER, 0.0, 10.0, 0.0, 0.0,
                false, true);
        assertEquals(Grade.INFO, info.grade());
        assertEquals("5", info.formattedValue());
    }

    @Test
    public void trackingReadsUnifiedEvaluationAndAblation() throws Exception {
        Path csv = write("tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# section=evaluation",
                "# evaluation.ground_truth_available=1.000000",
                "# evaluation.completeness=0.920000",
                "# evaluation.purity=1.000000",
                "# evaluation.mean_rmse_px=0.120000",
                "# evaluation.gt_particles_visible=5.000000",
                "# evaluation.gt_particles_matched=5.000000",
                "# evaluation.gt_particles_fragmented=0.000000",
                "# evaluation.gt_frames_covered=46.000000",
                "# evaluation.gt_frames_visible=50.000000",
                "# evaluation.matched_track_points=50.000000",
                "# evaluation.identity_switches=2.000000",
                "# evaluation.track_fragmentations=1.000000",
                "# evaluation.mean_track_length=2.500000",
                "# evaluation.matched_tracks=5.000000",
                "# evaluation.unmatched_tracks=1.000000",
                "# evaluation.accepted_tracks=6.000000",
                "# evaluation.filtered_tracks=1.000000",
                "# evaluation.total_spots=100.000000",
                "# evaluation.identity_switch_rate=0.400000",
                "# section=ablation",
                "# ablation.delta_fragmentation_from_tracking=1.000000",
                "# ablation.delta_switch_from_tracking=0.000000",
                "# ablation.delta_fragmentation_from_detection=2.000000",
                "# ablation.delta_switch_from_detection=1.000000",
                "# ablation.delta_fragmentation_total=3.000000",
                "# ablation.delta_switch_total=1.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));

        ReportChartData data = ReportChartData.forTracking(csv);
        assertTrue(data.groundTruthAvailable);
        assertEquals("Tracking", data.module);
        assertEquals(1, data.tracks.size());
        assertNull(data.trajectoryBackground);
        assertEquals(0.5, data.trajectoryBackgroundLuminance, 1e-9);
        assertTrue(data.groundTruth.isEmpty());
        assertEquals(Arrays.asList(
                "gt_particle_match_rate", "completeness", "identity_switch_rate",
                "purity", "track_integrity_rate", "mean_rmse_px",
                "matched_track_rate", "track_rejection_rate",
                "mean_track_length", "total_spots"),
                keys(data.primary));
        assertEquals(2, data.primaryGroups.size());
        assertEquals("GT Comparison", data.primaryGroups.get(0).title);
        assertEquals("Track behaviour", data.primaryGroups.get(1).title);
        assertEquals(4, data.primaryGroups.get(0).columns);
        assertEquals(3, data.primaryGroups.get(1).columns);
        assertEquals(Arrays.asList(
                "gt_particle_match_rate", "completeness", "identity_switch_rate",
                "purity", "track_integrity_rate", "mean_rmse_px",
                "matched_track_rate"),
                keys(data.primaryGroups.get(0).metrics));
        assertEquals(Arrays.asList(
                "track_rejection_rate", "mean_track_length", "total_spots"),
                keys(data.primaryGroups.get(1).metrics));
        assertTrue(data.supporting.isEmpty());
        Metric completeness = find(data.primary, "completeness");
        assertEquals(0.92, completeness.value, 1e-9);
        assertEquals(Grade.GOOD, completeness.grade());
        assertTrue(completeness.label.startsWith("Completeness\n"));
        assertTrue(completeness.label.contains("(covered/visible GT frames)"));
        assertTrue(completeness.percent);
        assertEquals("92.0%", completeness.formattedValue());
        assertEquals("(46/50)", completeness.detail);

        Metric purity = find(data.primary, "purity");
        assertTrue(purity.label.startsWith("Purity\n"));
        assertTrue(purity.percent);
        assertEquals("100.0%", purity.formattedValue());
        assertEquals("(46/50)", purity.detail);

        Metric switches = find(data.primary, "identity_switch_rate");
        assertTrue(switches.label.startsWith("Identity switch rate\n"));
        assertEquals(Direction.LOWER, switches.direction);
        assertTrue(switches.percent);
        assertEquals("40.0%", switches.formattedValue());
        assertEquals("(2/5)", switches.detail);

        assertEquals(0.12, find(data.primary, "mean_rmse_px").value, 1e-9);

        Metric particleRate = find(data.primary, "gt_particle_match_rate");
        assertEquals(1.0, particleRate.value, 1e-9);
        assertTrue(particleRate.percent);
        assertEquals("100.0%", particleRate.formattedValue());
        assertEquals("(5/5)", particleRate.detail);

        Metric trackRate = find(data.primary, "matched_track_rate");
        assertEquals(5.0 / 6.0, trackRate.value, 1e-9);
        assertTrue(trackRate.percent);
        assertEquals("83.3%", trackRate.formattedValue());
        assertEquals("(5/6)", trackRate.detail);

        Metric integrity = find(data.primary, "track_integrity_rate");
        assertEquals(1.0, integrity.value, 1e-9);
        assertTrue(integrity.percent);
        assertEquals("100.0%", integrity.formattedValue());
        assertEquals("(5/5)", integrity.detail);

        Metric rejection = find(data.primary, "track_rejection_rate");
        assertEquals(1.0 / 7.0, rejection.value, 1e-9);
        assertTrue(rejection.percent);
        assertEquals("14.3%", rejection.formattedValue());
        assertEquals("(1/7)", rejection.detail);
        assertEquals("Rejection must grade LOWER (low filtered = good)",
                Grade.GOOD, rejection.grade());

        assertEquals("2.500",
                find(data.primary, "mean_track_length").formattedValue());
        assertEquals(Grade.INFO,
                find(data.primary, "total_spots").grade());
        assertEquals("100", find(data.primary, "total_spots").formattedValue());
        assertEquals(1.0, find(data.ablation,
                "delta_fragmentation_from_tracking").value, 1e-9);
        assertEquals("Tracking-induced fragmentation", find(data.ablation,
                "delta_fragmentation_from_tracking").label);
        assertEquals("Tracking-induced switches", find(data.ablation,
                "delta_switch_from_tracking").label);
        assertEquals("Detection-induced fragmentation", find(data.ablation,
                "delta_fragmentation_from_detection").label);
        assertEquals("Detection-induced switches", find(data.ablation,
                "delta_switch_from_detection").label);
        assertEquals("Total fragmentation delta", find(data.ablation,
                "delta_fragmentation_total").label);
        assertEquals("Total switch delta", find(data.ablation,
                "delta_switch_total").label);
        assertEquals(3.0, find(data.ablation,
                "delta_fragmentation_total").value, 1e-9);
        assertEquals(1.0, find(data.ablation,
                "delta_switch_total").value, 1e-9);

        assertEquals(1, data.ablationGroups.size());
        assertEquals("Ablation: error attribution",
                data.ablationGroups.get(0).title);
        assertEquals(4, data.ablationGroups.get(0).columns);
        assertEquals(Arrays.asList(
                "delta_fragmentation_from_tracking", "delta_switch_from_tracking",
                "delta_fragmentation_from_detection", "delta_switch_from_detection",
                "delta_fragmentation_total", "delta_switch_total"),
                keys(data.ablationGroups.get(0).metrics));
        assertEquals("+1", find(data.ablation,
                "delta_fragmentation_from_tracking").formattedValue());
        assertEquals("0", find(data.ablation,
                "delta_switch_from_tracking").formattedValue());
        assertEquals("+2", find(data.ablation,
                "delta_fragmentation_from_detection").formattedValue());
        assertEquals("+3", find(data.ablation,
                "delta_fragmentation_total").formattedValue());
    }

    @Test
    public void highTrackRejectionGradesBad() throws Exception {
        Path csv = write("high-rejection.csv", Arrays.asList(
                "# module=Tracking",
                "# section=evaluation",
                "# evaluation.ground_truth_available=0.000000",
                "# evaluation.accepted_tracks=6.000000",
                "# evaluation.filtered_tracks=74.000000",
                "# evaluation.mean_track_length=2.500000",
                "# evaluation.total_spots=100.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        ReportChartData data = ReportChartData.forTracking(csv);
        Metric rejection = find(data.primary, "track_rejection_rate");
        assertEquals(74.0 / 80.0, rejection.value, 1e-9);
        assertEquals("Rejection must grade BAD when most tracks are filtered",
                Grade.BAD, rejection.grade());
    }

    @Test
    public void trackBehaviourStaysAvailableWithoutGroundTruth() throws Exception {
        Path csv = write("real-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# section=evaluation",
                "# evaluation.ground_truth_available=0.000000",
                "# evaluation.accepted_tracks=6.000000",
                "# evaluation.filtered_tracks=1.000000",
                "# evaluation.mean_track_length=2.500000",
                "# evaluation.total_spots=100.000000",
                "# evaluation.matched_tracks=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));

        ReportChartData data = ReportChartData.forTracking(csv);
        assertFalse(data.groundTruthAvailable);
        assertEquals(1, data.primaryGroups.size());
        assertEquals("Track behaviour", data.primaryGroups.get(0).title);
        assertEquals(3, data.primaryGroups.get(0).columns);
        assertEquals(Arrays.asList(
                "track_rejection_rate", "mean_track_length", "total_spots"),
                keys(data.primaryGroups.get(0).metrics));
        assertEquals(keys(data.primaryGroups.get(0).metrics),
                keys(data.primary));
        assertFalse(keys(data.primary).contains("completeness"));
        assertTrue(data.ablation.isEmpty());
        assertTrue(data.ablationGroups.isEmpty());
        assertNotEquals(Grade.UNAVAILABLE,
                find(data.primary, "track_rejection_rate").grade());
        assertEquals(Grade.INFO,
                find(data.primary, "mean_track_length").grade());
        assertEquals(Grade.INFO,
                find(data.primary, "total_spots").grade());
    }

    @Test
    public void completenessWithoutFrameCountsOmitsDetail() throws Exception {
        Path csv = write("legacy-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# section=evaluation",
                "# evaluation.ground_truth_available=1.000000",
                "# evaluation.completeness=0.500000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));

        ReportChartData data = ReportChartData.forTracking(csv);
        Metric completeness = find(data.primary, "completeness");
        assertNull(completeness.detail);
        assertEquals("50.0%", completeness.formattedValue());
        assertNull(find(data.primary, "purity").detail);
        assertNull(find(data.primary, "identity_switch_rate").detail);
    }

    @Test
    public void ablationDeltaRangeExpandsForOutliers() throws Exception {
        Path csv = write("outlier-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# section=evaluation",
                "# evaluation.ground_truth_available=1.000000",
                "# section=ablation",
                "# ablation.delta_fragmentation_from_tracking=15.000000",
                "# ablation.delta_switch_from_tracking=-5.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));

        ReportChartData data = ReportChartData.forTracking(csv);
        Metric high = find(data.ablation,
                "delta_fragmentation_from_tracking");
        Metric low = find(data.ablation,
                "delta_switch_from_tracking");
        assertTrue(high.max > 15.0);
        assertTrue(low.min < -5.0);
        assertEquals(Grade.BAD, high.grade());
        assertEquals(Grade.GOOD, low.grade());
    }

    @Test
    public void detectionReadsUnifiedEvaluationHeader() throws Exception {
        Path csv = write("detection.csv", Arrays.asList(
                "# module=Detection",
                "# section=evaluation",
                "# evaluation.ground_truth_available=1.000000",
                "# evaluation.precision=0.950000",
                "# evaluation.recall=0.900000",
                "# evaluation.f1=0.924658",
                "# evaluation.mean_localization_error_px=0.100000",
                "# evaluation.true_positives=9.000000",
                "# evaluation.false_positives=1.000000",
                "# evaluation.false_negatives=1.000000",
                "x_px,y_px,frame,sigma,amplitude,snr,method",
                "1,1,1,1,1,1,LoG"));

        ReportChartData data = ReportChartData.forDetection(csv);
        assertTrue(data.groundTruthAvailable);
        assertEquals(Grade.GOOD, find(data.primary, "precision").grade());
        assertEquals(0.95, find(data.primary, "precision").value, 1e-9);
    }

    @Test
    public void denoiseReadsUnifiedEvaluationMetadata() throws Exception {
        EvaluationResult evaluation = EvaluationResult.builder("Denoise")
                .groundTruthAvailable(true)
                .metric("peak_retention", 0.900000)
                .metric("noise_reduction_factor", 2.000000)
                .metric("snr_gain", 2.000000)
                .metric("mean_peak_shift_px", 0.100000)
                .build();
        ImageStack stack = new ImageStack(8, 8);
        stack.addSlice(new FloatProcessor(8, 8));
        ImagePlus image = new ImagePlus("denoised.tif", stack);
        image.setProperty(EvaluationHeaderSupport.TIFF_METADATA_KEY,
                EvaluationHeaderSupport.metadata(
                        "Denoise", "cell_stack.tif", evaluation));
        Path tiff = folder.getRoot().toPath().resolve("denoised.tif");
        assertTrue(new FileSaver(image).saveAsTiff(tiff.toString()));

        ReportChartData data = ReportChartData.forDenoise(tiff);
        assertTrue(data.groundTruthAvailable);
        assertEquals("Denoise", data.module);
        assertEquals(Grade.GOOD, find(data.primary, "peak_retention").grade());
    }

    @Test
    public void detectionWithoutEvaluationMarksMetricsUnavailable() throws Exception {
        Path csv = write("detection.csv", Arrays.asList(
                "# module=Detection",
                "x_px,y_px,frame,sigma,amplitude,snr,method",
                "1,1,1,1,1,1,LoG"));
        ReportChartData data = ReportChartData.forDetection(csv);
        assertFalse(data.groundTruthAvailable);
        assertEquals(Grade.UNAVAILABLE, find(data.primary, "precision").grade());
    }

    @Test
    public void diffusionFitRecoversKnownDAndAlpha() {
        int n = 20;
        double[] msd = new double[n / 2 + 1];
        double d = 2.0;
        for (int lag = 1; lag < msd.length; lag++) {
            msd[lag] = 4.0 * d * lag; // α=1 布朗：MSD=4Dτ
        }
        ReportChartData.DiffusionFit fit =
                ReportChartData.fitDiffusionFromMsd(1, n, msd);
        assertEquals(d, fit.d, 1e-6);
        assertEquals(1.0, fit.alpha, 1e-6);
        assertTrue(fit.dReliable);
        assertTrue(fit.alphaReliable);
    }

    @Test
    public void diffusionFitDetectsDirectedAndConfined() {
        int n = 20;
        double[] directed = new double[n / 2 + 1];
        for (int lag = 1; lag < directed.length; lag++) {
            directed[lag] = 3.0 * lag * lag; // α=2 定向
        }
        ReportChartData.DiffusionFit directedFit =
                ReportChartData.fitDiffusionFromMsd(2, n, directed);
        assertEquals(2.0, directedFit.alpha, 1e-6);

        double[] confined = new double[n / 2 + 1];
        ReportChartData.DiffusionFit confinedFit =
                ReportChartData.fitDiffusionFromMsd(3, n, confined);
        assertEquals(0.0, confinedFit.d, 1e-9);
        assertEquals(0.0, confinedFit.alpha, 1e-9);
    }

    @Test
    public void diffusionFitFlagsShortTracksUnreliable() {
        double[] msd = {0.0, 4.0, 8.0};
        ReportChartData.DiffusionFit fit =
                ReportChartData.fitDiffusionFromMsd(4, 6, msd);
        assertTrue(!fit.dReliable);
        assertTrue(!fit.alphaReliable);
        assertNull(ReportChartData.fitDiffusion(null));
    }

    @Test
    public void msdCurveOfStationaryTrackIsZero() {
        com.spturbo.model.Track track = new com.spturbo.model.Track(1);
        for (int i = 0; i < 6; i++) {
            track.add(spot(i + 1, 4.0, 7.0), false);
        }
        ReportChartData.MsdCurve curve = ReportChartData.msdCurve(track);
        assertEquals(6, curve.length);
        assertEquals(3, curve.msd.length - 1);
        for (double value : curve.msd) {
            assertEquals(0.0, value, 1e-9);
        }
    }

    @Test
    public void msdCurveOfUniformMotionIsQuadratic() {
        com.spturbo.model.Track track = new com.spturbo.model.Track(2);
        for (int i = 0; i < 8; i++) {
            track.add(spot(i + 1, 2.0 * i, 3.0 * i), false);
        }
        ReportChartData.MsdCurve curve = ReportChartData.msdCurve(track);
        int maxLag = curve.msd.length - 1;
        assertEquals(4, maxLag);
        for (int lag = 1; lag <= maxLag; lag++) {
            double vSquared = 2.0 * 2.0 + 3.0 * 3.0;
            assertEquals(vSquared * lag * lag, curve.msd[lag], 1e-9);
        }
    }

    @Test
    public void msdCurveRejectsShortTracks() {
        com.spturbo.model.Track track = new com.spturbo.model.Track(3);
        track.add(spot(1, 0.0, 0.0), false);
        assertNull(ReportChartData.msdCurve(track));
        assertNull(ReportChartData.msdCurve(null));
    }

    @Test
    public void lengthHistogramBinsTrackSizes() {
        List<com.spturbo.model.Track> tracks = Arrays.asList(
                track(1, 2), track(2, 4), track(3, 6));
        assertArrayEquals(new int[]{1, 1, 1},
                ReportChartData.lengthHistogram(tracks, 3));
        assertArrayEquals(new int[]{2},
                ReportChartData.lengthHistogram(
                        Arrays.asList(track(1, 4), track(2, 4)), 1));
        assertArrayEquals(new int[]{0, 0},
                ReportChartData.lengthHistogram(
                        java.util.Collections.<com.spturbo.model.Track>emptyList(), 2));
    }

    @Test
    public void stepDistancesMeasureConsecutivePoints() {
        com.spturbo.model.Track track = new com.spturbo.model.Track(1);
        track.add(spot(1, 0.0, 0.0), false);
        track.add(spot(2, 3.0, 4.0), false);
        track.add(spot(3, 3.0, 9.0), true);
        double[] steps = ReportChartData.stepDistances(
                Arrays.asList(track));
        assertEquals(2, steps.length);
        assertEquals(5.0, steps[0], 1e-9);
        assertEquals(5.0, steps[1], 1e-9);
        assertEquals(0, ReportChartData.stepDistances(
                java.util.Collections.<com.spturbo.model.Track>emptyList()).length);
    }

    @Test
    public void linearTicksAreEvenlySpacedAndInclusive() {
        org.junit.Assert.assertArrayEquals(
                new double[]{0.0, 1.0, 2.0, 3.0, 4.0},
                ReportChartData.linearTicks(0.0, 4.0, 5), 1e-9);
        org.junit.Assert.assertArrayEquals(
                new double[]{10.0, 13.0, 16.0},
                ReportChartData.linearTicks(10.0, 16.0, 3), 1e-9);
        org.junit.Assert.assertArrayEquals(
                new double[]{5.0, 5.0},
                ReportChartData.linearTicks(5.0, 5.0, 2), 1e-9);
    }

    @Test
    public void countAxisTicksAvoidDuplicateLabels() {
        org.junit.Assert.assertArrayEquals(new int[]{0, 1},
                ReportChartData.countAxisTicks(0));
        org.junit.Assert.assertArrayEquals(new int[]{0, 1},
                ReportChartData.countAxisTicks(1));
        org.junit.Assert.assertArrayEquals(new int[]{0, 1, 2},
                ReportChartData.countAxisTicks(2));
        org.junit.Assert.assertArrayEquals(new int[]{0, 2, 4},
                ReportChartData.countAxisTicks(4));
    }

    @Test
    public void valueHistogramClampsToRange() {
        double[] values = {0.0, 1.0, 2.0, 3.0, 4.0};
        assertArrayEquals(new int[]{2, 3},
                ReportChartData.valueHistogram(values, 0.0, 4.0, 2));
        assertArrayEquals(new int[]{1, 0},
                ReportChartData.valueHistogram(new double[]{-3.0}, 0.0, 4.0, 2));
        assertArrayEquals(new int[]{0, 0},
                ReportChartData.valueHistogram(values, 4.0, 4.0, 2));
    }

    private static com.spturbo.model.Track track(int id, int points) {
        com.spturbo.model.Track track = new com.spturbo.model.Track(id);
        for (int i = 0; i < points; i++) {
            track.add(spot(i + 1, i, i), false);
        }
        return track;
    }

    private static com.spturbo.model.TrackingSpot spot(
            int frame, double x, double y) {
        return new com.spturbo.model.TrackingSpot(
                frame, x, y, 1.0, 1.0, 0.0, 1.0, 0.0, 1.0, "test");
    }

    private static void assertArrayEquals(int[] expected, int[] actual) {
        org.junit.Assert.assertArrayEquals(expected, actual);
    }

    private static Metric metric(double value, Direction direction,
                                 double good, double warn) {
        return new Metric("k", "K", "", value, direction,
                0.0, 1.0, good, warn, true, true);
    }

    private static List<String> keys(List<Metric> metrics) {
        java.util.List<String> keys = new java.util.ArrayList<String>();
        for (Metric metric : metrics) {
            keys.add(metric.key);
        }
        return keys;
    }

    private static Metric find(List<Metric> metrics, String key) {
        for (Metric metric : metrics) {
            if (key.equals(metric.key)) {
                return metric;
            }
        }
        throw new AssertionError("Missing metric: " + key);
    }

    @Test
    public void tracksDataReadsMaxDisplacementParameter() throws Exception {
        Path csv = write("params.csv", Arrays.asList(
                "# module=Tracking",
                "# max_displacement_px=3.5",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        ReportChartData data = ReportChartData.forTracking(csv);
        assertEquals(3.5, data.maxDisplacementPx, 1e-9);
    }

    @Test
    public void stepDirectionsSkipZeroDisplacement() {
        com.spturbo.model.Track track = new com.spturbo.model.Track(1);
        track.add(spot(1, 0.0, 0.0), false);
        track.add(spot(2, 0.0, 0.0), false);
        track.add(spot(3, 1.0, 0.0), false);
        track.add(spot(4, 1.0, 1.0), false);
        double[] angles = ReportChartData.stepDirections(Arrays.asList(track));
        assertEquals(2, angles.length);
        assertEquals(0.0, angles[0], 1e-9);
        assertEquals(Math.PI / 2.0, angles[1], 1e-9);
    }

    @Test
    public void activeTracksPerFrameCountsOverlap() {
        List<com.spturbo.model.Track> tracks = Arrays.asList(
                trackRange(1, 1, 3), trackRange(2, 2, 4));
        org.junit.Assert.assertArrayEquals(new int[]{1, 2, 2, 1},
                ReportChartData.activeTracksPerFrame(tracks, 1, 4));
        org.junit.Assert.assertArrayEquals(new int[]{0},
                ReportChartData.activeTracksPerFrame(tracks, 9, 9));
    }

    private static com.spturbo.model.Track trackRange(int id, int first,
                                                      int last) {
        com.spturbo.model.Track track = new com.spturbo.model.Track(id);
        for (int frame = first; frame <= last; frame++) {
            track.add(spot(frame, frame, frame), false);
        }
        return track;
    }

    private Path write(String name, List<String> lines) throws Exception {
        Path path = folder.newFile(name).toPath();
        Files.write(path, lines, StandardCharsets.UTF_8);
        return path;
    }
}
