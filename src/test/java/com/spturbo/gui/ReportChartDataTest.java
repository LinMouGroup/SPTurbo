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
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.service.EvaluationHeaderSupport;

import ij.ImagePlus;
import ij.ImageStack;
import ij.io.FileSaver;
import ij.process.FloatProcessor;

import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import javax.swing.JPanel;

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
        assertEquals("not available", absent.initialJudgment());
    }

    @Test
    public void metricInitialJudgmentUsesFixedPhrases() {
        Metric few = new Metric("track_rejection_rate", "Rejection", "",
                0.10, Direction.LOWER, 0.0, 1.0, 0.15, 0.40, true, true);
        Metric moderate = new Metric("track_rejection_rate", "Rejection", "",
                0.30, Direction.LOWER, 0.0, 1.0, 0.15, 0.40, true, true);
        Metric many = new Metric("track_rejection_rate", "Rejection", "",
                0.60, Direction.LOWER, 0.0, 1.0, 0.15, 0.40, true, true);
        assertEquals("few tracks filtered", few.initialJudgment());
        assertEquals("moderate filtering", moderate.initialJudgment());
        assertEquals("many tracks filtered", many.initialJudgment());

        Metric noSpots = new Metric("total_spots", "Total spots", "",
                0.0, Direction.HIGHER, 0.0, 100.0, 0.0, 0.0, false, true);
        Metric fewSpots = new Metric("total_spots", "Total spots", "",
                5.0, Direction.HIGHER, 0.0, 100.0, 0.0, 0.0, false, true);
        Metric manySpots = new Metric("total_spots", "Total spots", "",
                100.0, Direction.HIGHER, 0.0, 100.0, 0.0, 0.0, false, true);
        assertEquals("none detected", noSpots.initialJudgment());
        assertEquals("few detected", fewSpots.initialJudgment());
        assertEquals("many detected", manySpots.initialJudgment());

        Metric noGaps = fractionMetric("gap_track_fraction", 0.0);
        Metric rareGaps = fractionMetric("gap_track_fraction", 0.1);
        Metric frequentGaps = fractionMetric("gap_track_fraction", 0.5);
        assertTrue(noGaps.percent);
        assertEquals("no gaps", noGaps.initialJudgment());
        assertEquals("rare gaps", rareGaps.initialJudgment());
        assertEquals("frequent gaps", frequentGaps.initialJudgment());

        Metric noNear = fractionMetric("near_threshold_fraction", 0.0);
        Metric fewNear = fractionMetric("near_threshold_fraction", 0.1);
        Metric manyNear = fractionMetric("near_threshold_fraction", 0.5);
        assertEquals("no near-threshold steps", noNear.initialJudgment());
        assertEquals("few near-threshold steps", fewNear.initialJudgment());
        assertEquals("many near-threshold steps", manyNear.initialJudgment());

        assertEquals("no reliable fits", fractionMetric(
                "d_reliable_tracks", 0.0).initialJudgment());
        assertEquals("few reliable fits", fractionMetric(
                "d_reliable_tracks", 0.2).initialJudgment());
        assertEquals("moderate reliable fits", fractionMetric(
                "d_reliable_tracks", 0.6).initialJudgment());
        assertEquals("many reliable fits", fractionMetric(
                "alpha_reliable_tracks", 0.9).initialJudgment());

        Metric noTracks = new Metric("track_count", "Tracks", "", 0.0,
                Direction.HIGHER, 0.0, 100.0, 0.0, 0.0, false, true);
        Metric manyTracks = new Metric("track_count", "Tracks", "", 20.0,
                Direction.HIGHER, 0.0, 100.0, 0.0, 0.0, false, true);
        assertEquals("no tracks", noTracks.initialJudgment());
        assertEquals("many tracks", manyTracks.initialJudgment());

        Metric noThreshold = new Metric("max_displacement_px",
                "Max displacement", "px", 0.0, Direction.HIGHER,
                0.0, 10.0, 0.0, 0.0, false, false);
        Metric threshold = new Metric("max_displacement_px",
                "Max displacement", "px", 3.5, Direction.HIGHER,
                0.0, 10.0, 0.0, 0.0, false, true);
        assertEquals("not available", noThreshold.initialJudgment());
        assertEquals("threshold set", threshold.initialJudgment());
    }

    private static Metric fractionMetric(String key, double value) {
        return new Metric(key, key, "", value, Direction.HIGHER,
                0.0, 1.0, 0.0, 0.0, false, true, true, null);
    }

    private static Metric gradedFractionMetric(String key, double value,
                                               Direction direction,
                                               double good, double warn) {
        return new Metric(key, key, "", value, direction,
                0.0, 1.0, good, warn, true, true, true, null);
    }

    @Test
    public void diagnosticSummaryFractionGradesFollowRiskBands() {
        assertEquals(Grade.GOOD, gradedFractionMetric(
                "gap_track_fraction", 0.10, Direction.LOWER, 0.20, 0.50).grade());
        assertEquals(Grade.WARN, gradedFractionMetric(
                "gap_track_fraction", 0.30, Direction.LOWER, 0.20, 0.50).grade());
        assertEquals(Grade.BAD, gradedFractionMetric(
                "gap_track_fraction", 0.60, Direction.LOWER, 0.20, 0.50).grade());
        assertEquals("frequent gaps", gradedFractionMetric(
                "gap_track_fraction", 0.30, Direction.LOWER, 0.20, 0.50)
                .initialJudgment());

        assertEquals(Grade.GOOD, gradedFractionMetric(
                "near_threshold_fraction", 0.04, Direction.LOWER, 0.05, 0.20)
                .grade());
        assertEquals(Grade.WARN, gradedFractionMetric(
                "near_threshold_fraction", 0.10, Direction.LOWER, 0.05, 0.20)
                .grade());
        assertEquals(Grade.BAD, gradedFractionMetric(
                "near_threshold_fraction", 0.25, Direction.LOWER, 0.05, 0.20)
                .grade());

        assertEquals(Grade.GOOD, gradedFractionMetric(
                "d_reliable_tracks", 0.60, Direction.HIGHER, 0.50, 0.25).grade());
        assertEquals(Grade.WARN, gradedFractionMetric(
                "d_reliable_tracks", 0.30, Direction.HIGHER, 0.50, 0.25).grade());
        assertEquals(Grade.BAD, gradedFractionMetric(
                "alpha_reliable_tracks", 0.10, Direction.HIGHER, 0.50, 0.25)
                .grade());
        assertEquals("moderate reliable fits", gradedFractionMetric(
                "d_reliable_tracks", 0.60, Direction.HIGHER, 0.50, 0.25)
                .initialJudgment());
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
    public void errorEventsAreUnavailableWithoutGroundTruth() throws Exception {
        Path csv = write("ungt-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# max_displacement_px=3.5",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));

        ReportChartData data = ReportChartData.forTracking(csv);
        assertFalse(data.trackingEventsAvailable);
        assertTrue(data.trackingEvents.isEmpty());
    }

    @Test
    public void errorEventsStayAvailableWithGroundTruthButNoEvents() throws Exception {
        Path csv = write("matched-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# max_displacement_px=3.5",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        writeMatchingGroundTruth("matched-groundtruth.csv");

        ReportChartData data = ReportChartData.forTracking(csv);
        assertTrue(data.trackingEventsAvailable);
        assertTrue(data.trackingEvents.isEmpty());
    }

    @Test
    public void errorEventsUnavailableWhenMatchRadiusMissing() throws Exception {
        Path csv = write("noradius-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        writeMatchingGroundTruth("noradius-groundtruth.csv");

        ReportChartData data = ReportChartData.forTracking(csv);
        assertFalse(data.trackingEventsAvailable);
        assertTrue(data.trackingEvents.isEmpty());
    }

    @Test
    public void detectionPointCountFallsBackToGroundTruthVisibleSpots()
            throws Exception {
        Path csv = write("gtpoints-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# max_displacement_px=3.5",
                "# evaluation.ground_truth_available=1.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        writeMatchingGroundTruth("gtpoints-groundtruth.csv");

        ReportChartData data = ReportChartData.forTracking(csv);
        assertFalse(data.detectionSpotsAvailable);
        assertEquals(1, data.detectionPointCount);
        assertEquals("GT visible", data.detectionPointSource);
    }

    @Test
    public void detectionPointCountIsUnavailableWithoutDetectionOrGroundTruth()
            throws Exception {
        Path csv = write("nogtpoints-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        ReportChartData data = ReportChartData.forTracking(csv);
        assertEquals(0, data.detectionPointCount);
        assertEquals("", data.detectionPointSource);
    }

    @Test
    public void reportDashboardAddsEventSectionOnlyWithGroundTruth() throws Exception {
        Path hidden = write("layout-hidden-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        Path shown = write("layout-shown-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# max_displacement_px=3.5",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));
        writeMatchingGroundTruth("layout-shown-groundtruth.csv");

        ReportChartData hiddenData = ReportChartData.forTracking(hidden);
        ReportChartData shownData = ReportChartData.forTracking(shown);
        assertFalse(hiddenData.trackingEventsAvailable);
        assertTrue(shownData.trackingEventsAvailable);
        assertTrue("GT event section should add chart, timeline and table height",
                dashboardHeight(shownData) > dashboardHeight(hiddenData));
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
                "# evaluation.miss_rate_q1=0.100000",
                "# evaluation.true_positives=9.000000",
                "# evaluation.false_positives=1.000000",
                "# evaluation.false_negatives=1.000000",
                "x_px,y_px,frame,sigma,amplitude,snr,method",
                "1,1,1,1,1,1,LoG"));

        ReportChartData data = ReportChartData.forDetection(csv);
        assertTrue(data.groundTruthAvailable);
        assertEquals(Grade.GOOD, find(data.primary, "precision").grade());
        assertEquals(0.95, find(data.primary, "precision").value, 1e-9);
        Metric missRate = find(data.supporting, "miss_rate_q1");
        assertTrue(missRate.percent);
        assertEquals("10.0%", missRate.formattedValue());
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
        Metric retention = find(data.primary, "peak_retention");
        assertEquals(Grade.GOOD, retention.grade());
        assertTrue(retention.percent);
        assertEquals("90.0%", retention.formattedValue());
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
    public void stepDirectionPatternDetectsIsotropicAngles() {
        double[] angles = new double[64];
        for (int i = 0; i < angles.length; i++) {
            angles[i] = -Math.PI
                    + (i + 0.5) * (2.0 * Math.PI / angles.length);
        }
        assertEquals("roughly isotropic",
                ReportChartData.stepDirectionPattern(angles));
    }

    @Test
    public void stepDirectionPatternDetectsDirectionalBias() {
        double[] angles = new double[40];
        for (int i = 0; i < angles.length; i++) {
            angles[i] = 0.1 + 0.02 * Math.sin(i);
        }
        assertEquals("directional bias",
                ReportChartData.stepDirectionPattern(angles));
    }

    @Test
    public void stepDirectionPatternDetectsAxialMotion() {
        double[] angles = new double[40];
        for (int i = 0; i < angles.length; i++) {
            angles[i] = (i % 2 == 0) ? 0.0 : Math.PI;
        }
        assertEquals("axial / back-and-forth",
                ReportChartData.stepDirectionPattern(angles));
    }

    @Test
    public void stepDirectionPatternNeedsEnoughSamples() {
        assertEquals("insufficient data",
                ReportChartData.stepDirectionPattern(
                        new double[]{0.0, 0.1, 0.2, 0.3, 0.4}));
    }

    @Test
    public void trackLengthPatternClassifiesLengthDistribution() {
        List<com.spturbo.model.Track> shortTracks = Arrays.asList(
                trackRange(1, 1, 3), trackRange(2, 1, 4),
                trackRange(3, 1, 3), trackRange(4, 1, 4),
                trackRange(5, 1, 3));
        assertEquals("many short fragments",
                ReportChartData.trackLengthPattern(shortTracks));

        List<com.spturbo.model.Track> longTracks = Arrays.asList(
                trackRange(1, 1, 20), trackRange(2, 1, 22),
                trackRange(3, 1, 19), trackRange(4, 1, 21),
                trackRange(5, 1, 20));
        assertEquals("long-lived tracks dominant",
                ReportChartData.trackLengthPattern(longTracks));

        List<com.spturbo.model.Track> mixedTracks = Arrays.asList(
                trackRange(1, 1, 3), trackRange(2, 1, 4),
                trackRange(3, 1, 5), trackRange(4, 1, 6),
                trackRange(5, 1, 30));
        assertEquals("mixed lengths",
                ReportChartData.trackLengthPattern(mixedTracks));

        assertEquals("insufficient tracks",
                ReportChartData.trackLengthPattern(Arrays.asList(
                        trackRange(1, 1, 3), trackRange(2, 1, 3))));
    }

    @Test
    public void diffusionDPatternClassifiesMobility() {
        assertEquals("uniform mobility",
                ReportChartData.diffusionDPattern(
                        new double[]{0.10, 0.12, 0.11, 0.13, 0.12}));
        assertEquals("distinct mobility groups",
                ReportChartData.diffusionDPattern(
                        new double[]{0.0, 0.1, 0.2, 2.0, 2.1, 2.2}));
        assertEquals("mixed mobility",
                ReportChartData.diffusionDPattern(
                        new double[]{0.0, 0.4, 0.8, 1.2, 1.6, 2.0}));
        assertEquals("insufficient reliable fits",
                ReportChartData.diffusionDPattern(new double[]{0.0, 0.1, 0.2}));
    }

    @Test
    public void alphaPatternClassifiesMotionTypes() {
        assertEquals("mostly confined", ReportChartData.alphaPattern(
                new double[]{0.2, 0.3, 0.4, 0.5, 0.6}));
        assertEquals("mostly Brownian", ReportChartData.alphaPattern(
                new double[]{0.9, 1.0, 1.1, 1.0, 0.95}));
        assertEquals("mostly directed", ReportChartData.alphaPattern(
                new double[]{1.4, 1.5, 1.6, 1.7, 1.8}));
        assertEquals("mixed motion types", ReportChartData.alphaPattern(
                new double[]{0.3, 0.9, 1.5, 0.4, 1.6}));
        assertEquals("insufficient reliable fits",
                ReportChartData.alphaPattern(new double[]{0.5, 1.0, 1.5}));
    }

    @Test
    public void gapPatternClassifiesCoverageAndLength() {
        assertEquals("no gaps", ReportChartData.gapCoveragePattern(
                new int[]{0, 0, 0, 0, 0}));
        assertEquals("rare gaps", ReportChartData.gapCoveragePattern(
                new int[]{0, 0, 0, 0, 1}));
        assertEquals("frequent gaps", ReportChartData.gapCoveragePattern(
                new int[]{0, 0, 1, 1, 2}));
        assertEquals("no gaps", ReportChartData.gapLengthPattern(new double[0]));
        assertEquals("short gaps", ReportChartData.gapLengthPattern(
                new double[]{0.5, 0.8, 1.0}));
        assertEquals("long gaps", ReportChartData.gapLengthPattern(
                new double[]{5.0, 6.0, 8.0}));
        assertEquals("mixed gaps", ReportChartData.gapLengthPattern(
                new double[]{1.0, 1.0, 10.0}));
    }

    @Test
    public void stepSizePatternClassifiesThresholdProximity() {
        assertEquals("well below maxDisp", ReportChartData.stepSizePattern(
                new double[]{1.0, 1.2, 1.1, 1.3, 1.2}, 10.0));
        assertEquals("near threshold", ReportChartData.stepSizePattern(
                new double[]{8.0, 8.5, 9.0, 9.5, 10.0}, 10.0));
        assertEquals("mixed step sizes", ReportChartData.stepSizePattern(
                new double[]{1.0, 1.2, 1.1, 1.3, 10.0}, 100.0));
        assertEquals("no threshold", ReportChartData.stepSizePattern(
                new double[]{1.0, 1.2, 1.1, 1.3, 1.2}, 0.0));
        assertEquals("insufficient steps", ReportChartData.stepSizePattern(
                new double[]{1.0, 1.2}, 10.0));
    }

    @Test
    public void msdPatternClassifiesCurveExponents() {
        assertEquals("subdiffusive curves", ReportChartData.msdPattern(
                new double[]{0.2, 0.3, 0.4, 0.5, 0.6}));
        assertEquals("mostly linear", ReportChartData.msdPattern(
                new double[]{0.9, 1.0, 1.1, 1.0, 0.95}));
        assertEquals("superdiffusive curves", ReportChartData.msdPattern(
                new double[]{1.4, 1.5, 1.6, 1.7, 1.8}));
        assertEquals("mixed curves", ReportChartData.msdPattern(
                new double[]{0.3, 0.9, 1.5, 0.4, 1.6}));
        assertEquals("insufficient curves", ReportChartData.msdPattern(
                new double[]{0.5, 1.0, 1.5}));
    }

    @Test
    public void nearestNeighborPatternClassifiesDensity() {
        assertEquals("dense spots", ReportChartData.nearestNeighborPattern(
                new double[]{1.0, 1.2, 1.1, 0.9, 1.3}, 10.0));
        assertEquals("sparse spots", ReportChartData.nearestNeighborPattern(
                new double[]{20.0, 22.0, 21.0, 23.0, 20.0}, 10.0));
        assertEquals("mixed density", ReportChartData.nearestNeighborPattern(
                new double[]{1.0, 1.0, 1.0, 1.0, 30.0}, Double.NaN));
        assertEquals("uniform density", ReportChartData.nearestNeighborPattern(
                new double[]{5.0, 5.2, 5.1, 4.9, 5.3}, Double.NaN));
        assertEquals("insufficient spots", ReportChartData.nearestNeighborPattern(
                new double[]{1.0, 2.0}, 10.0));
    }

    @Test
    public void coverageAgreementPatternClassifiesDetectionAndTracking() {
        assertEquals("matched coverage",
                ReportChartData.coverageAgreementPattern(
                        new int[]{10, 10, 10, 10, 10},
                        new int[]{10, 10, 10, 10, 10}));
        assertEquals("detection gaps",
                ReportChartData.coverageAgreementPattern(
                        new int[]{0, 0, 10, 10, 10},
                        new int[]{1, 1, 1, 1, 1}));
        assertEquals("link loss",
                ReportChartData.coverageAgreementPattern(
                        new int[]{10, 10, 10, 10, 10},
                        new int[]{0, 0, 0, 0, 0}));
        assertEquals("insufficient frames",
                ReportChartData.coverageAgreementPattern(
                        new int[]{1, 1}, new int[]{1, 1}));
    }

    @Test
    public void eventPatternClassifiesGtEvents() {
        assertEquals("no events", ReportChartData.eventPattern(
                Collections.<TrackingErrorEvents.Event>emptyList()));
        List<TrackingErrorEvents.Event> switches = Arrays.asList(
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.FRAGMENTATION));
        assertEquals("mostly switches", ReportChartData.eventPattern(switches));
        List<TrackingErrorEvents.Event> mixed = Arrays.asList(
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.UNMATCHED),
                event(TrackingErrorEvents.Type.UNMATCHED));
        assertEquals("mixed events", ReportChartData.eventPattern(mixed));
    }

    @Test
    public void gtEventJudgmentExplainsAgreementAndDominantType() {
        assertEquals("good GT agreement", ReportChartData.gtEventJudgment(
                Collections.<TrackingErrorEvents.Event>emptyList()));
        assertEquals("mostly consistent with GT",
                ReportChartData.gtEventJudgment(Arrays.asList(
                        event(TrackingErrorEvents.Type.SWITCH),
                        event(TrackingErrorEvents.Type.FRAGMENTATION))));

        List<TrackingErrorEvents.Event> switches = Arrays.asList(
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.UNMATCHED));
        assertEquals("GT mismatch — mostly switches",
                ReportChartData.gtEventJudgment(switches));

        List<TrackingErrorEvents.Event> fragments = Arrays.asList(
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.SWITCH));
        assertEquals("GT mismatch — mostly fragmentation",
                ReportChartData.gtEventJudgment(fragments));

        List<TrackingErrorEvents.Event> unmatched = Arrays.asList(
                event(TrackingErrorEvents.Type.UNMATCHED),
                event(TrackingErrorEvents.Type.UNMATCHED),
                event(TrackingErrorEvents.Type.UNMATCHED),
                event(TrackingErrorEvents.Type.UNMATCHED),
                event(TrackingErrorEvents.Type.UNMATCHED),
                event(TrackingErrorEvents.Type.SWITCH));
        assertEquals("GT mismatch — mostly unmatched",
                ReportChartData.gtEventJudgment(unmatched));

        List<TrackingErrorEvents.Event> mixed = Arrays.asList(
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.SWITCH),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.FRAGMENTATION),
                event(TrackingErrorEvents.Type.UNMATCHED),
                event(TrackingErrorEvents.Type.UNMATCHED));
        assertEquals("GT mismatch — mixed events",
                ReportChartData.gtEventJudgment(mixed));
    }

    @Test
    public void metricJudgmentOverrideIsUsedForCardStatus() {
        Metric metric = new Metric("event_count", "GT events", "", 6.0,
                Direction.HIGHER, 0.0, 10.0, 0.0, 0.0, false, true,
                false, null, false, "GT mismatch — mostly switches");
        assertEquals("GT mismatch — mostly switches",
                metric.initialJudgment());
    }

    @Test
    public void switchTimelinePatternClassifiesSwitchFrames() {
        assertEquals("no switches", ReportChartData.switchTimelinePattern(
                new int[]{0, 0, 0, 0, 0}));
        assertEquals("isolated switches", ReportChartData.switchTimelinePattern(
                new int[]{0, 1, 1, 0, 1}));
        assertEquals("clustered switches", ReportChartData.switchTimelinePattern(
                new int[]{0, 0, 4, 0, 0}));
        assertEquals("insufficient data", ReportChartData.switchTimelinePattern(
                new int[]{0, 1, 0}));
    }

    private static TrackingErrorEvents.Event event(
            TrackingErrorEvents.Type type) {
        return new TrackingErrorEvents.Event(type, 1, 1, 1, 0.0, 0.0, 0.0);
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

    @Test
    public void activeTrackPatternDetectsStableCoverage() {
        assertEquals("stable coverage", ReportChartData.activeTrackPattern(
                new int[]{10, 10, 11, 10, 9, 10, 10}));
    }

    @Test
    public void activeTrackPatternDetectsTransientDrop() {
        assertEquals("transient drop", ReportChartData.activeTrackPattern(
                new int[]{10, 10, 1, 10, 10, 10, 10}));
    }

    @Test
    public void activeTrackPatternDetectsSustainedDropout() {
        assertEquals("sustained dropout", ReportChartData.activeTrackPattern(
                new int[]{10, 10, 0, 0, 0, 10, 10}));
    }

    @Test
    public void activeTrackPatternHandlesEmptyAndShortSeries() {
        assertEquals("no active tracks", ReportChartData.activeTrackPattern(
                new int[]{0, 0, 0, 0, 0}));
        assertEquals("insufficient data", ReportChartData.activeTrackPattern(
                new int[]{1, 2, 1}));
    }

    @Test
    public void gapStatisticsComeFromTrackFrameGaps() {
        com.spturbo.model.Track continuous = trackRange(1, 1, 3);
        com.spturbo.model.Track gapped = new com.spturbo.model.Track(2);
        gapped.add(spot(1, 0, 0), false);
        gapped.add(spot(4, 3, 0), true);
        gapped.add(spot(5, 4, 0), false);
        List<com.spturbo.model.Track> tracks =
                Arrays.asList(continuous, gapped);

        assertArrayEquals(new int[]{0, 1},
                ReportChartData.gapLinksPerTrack(tracks));
        org.junit.Assert.assertArrayEquals(new double[]{2.0},
                ReportChartData.gapLengths(tracks), 1e-9);
        assertEquals(0.5, ReportChartData.gapTrackFraction(tracks), 1e-9);
        assertEquals(2, ReportChartData.maxGapLength(tracks));
    }

    @Test
    public void nearThresholdStepFractionCountsStepsAboveCutoff() {
        double[] steps = {1.0, 2.0, 4.0, 5.0};
        assertEquals(0.5,
                ReportChartData.nearThresholdStepFraction(steps, 5.0, 0.8),
                1e-9);
        assertTrue(Double.isNaN(
                ReportChartData.nearThresholdStepFraction(steps, 0.0, 0.8)));
    }

    @Test
    public void fitReliabilityCountsLengthThresholds() {
        ReportChartData.FitReliability summary =
                ReportChartData.fitReliability(Arrays.asList(
                        trackRange(1, 1, 4), trackRange(2, 1, 10),
                        trackRange(3, 1, 20)));
        assertEquals(3, summary.fitted);
        assertEquals(2, summary.dReliable);
        assertEquals(1, summary.alphaReliable);
    }

    @Test
    public void switchesPerFrameCountsOnlySwitchEvents() {
        List<TrackingErrorEvents.Event> events = Arrays.asList(
                new TrackingErrorEvents.Event(
                        TrackingErrorEvents.Type.SWITCH, 1, 1, 2, 0, 0, 0),
                new TrackingErrorEvents.Event(
                        TrackingErrorEvents.Type.SWITCH, 2, 2, 3, 0, 0, 0),
                new TrackingErrorEvents.Event(
                        TrackingErrorEvents.Type.FRAGMENTATION,
                        1, 3, 2, 0, 0, 0));
        assertArrayEquals(new int[]{0, 1, 1, 0},
                ReportChartData.switchesPerFrame(events, 1, 4));
    }

    @Test
    public void densityDiagnosticsUseDetectionSpotsPerFrame() {
        List<com.spturbo.model.TrackingSpot> spots = Arrays.asList(
                spot(1, 0, 0), spot(1, 3, 0), spot(2, 10, 10));
        assertArrayEquals(new int[]{2, 1, 0},
                ReportChartData.spotsPerFrame(spots, 1, 3));
        org.junit.Assert.assertArrayEquals(new double[]{3.0, 3.0},
                ReportChartData.nearestNeighborDistances(spots), 1e-9);
    }

    @Test
    public void forTrackingLoadsDetectionCsvForDensityDiagnostics() throws Exception {
        write("density-detection.csv", Arrays.asList(
                "frame,x_px,y_px,sigma_px,amplitude,snr,method",
                "1,0,0,1,1,10,LoG"));
        Path tracks = write("density-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,0,0,0"));

        ReportChartData data = ReportChartData.forTracking(tracks);
        assertTrue(data.detectionSpotsAvailable);
        assertEquals(1, data.detectionSpots.size());
    }

    private static com.spturbo.model.Track trackRange(int id, int first,
                                                      int last) {
        com.spturbo.model.Track track = new com.spturbo.model.Track(id);
        for (int frame = first; frame <= last; frame++) {
            track.add(spot(frame, frame, frame), false);
        }
        return track;
    }

    private void writeMatchingGroundTruth(String name) throws Exception {
        GroundTruth truth = GroundTruth.builder()
                .frames(1)
                .particleCount(1)
                .resolution(64)
                .pixelSizeNm(100.0)
                .locErrorNm(10.0)
                .observation(GroundTruth.Observation.builder()
                        .particleIndex(1)
                        .frame(1)
                        .obsXpx(10.0)
                        .obsYpx(10.0)
                        .build())
                .build();
        GroundTruthCsv.write(folder.getRoot().toPath().resolve(name), truth);
    }

    private int dashboardHeight(ReportChartData data) throws Exception {
        Class<?> dashboard =
                Class.forName("com.spturbo.gui.ReportChartsDialog$Dashboard");
        Constructor<?> constructor =
                dashboard.getDeclaredConstructor(ReportChartData.class);
        constructor.setAccessible(true);
        JPanel panel = (JPanel) constructor.newInstance(data);
        return panel.getPreferredSize().height;
    }

    private Path write(String name, List<String> lines) throws Exception {
        Path path = folder.newFile(name).toPath();
        Files.write(path, lines, StandardCharsets.UTF_8);
        return path;
    }
}
