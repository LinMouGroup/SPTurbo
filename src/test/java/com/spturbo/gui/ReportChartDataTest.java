package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.spturbo.gui.ReportChartData.Direction;
import com.spturbo.gui.ReportChartData.Grade;
import com.spturbo.gui.ReportChartData.Metric;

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
    public void trackingReadsHeadlineMetricsAndAblation() throws Exception {
        Path csv = write("tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# section=metrics",
                "# metrics.ground_truth_available=1.000000",
                "# metrics.completeness=0.920000",
                "# metrics.purity=1.000000",
                "# metrics.mean_rmse_px=0.120000",
                "# metrics.matched_tracks=5.000000",
                "# metrics.accepted_tracks=6.000000",
                "# metrics.filtered_tracks=1.000000",
                "# metrics.total_spots=100.000000",
                "# section=evaluation",
                "# evaluation.identity_switch_rate=0.000000",
                "# section=ablation",
                "# ablation.delta_fragmentation_from_tracking=1.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));

        ReportChartData data = ReportChartData.forTracking(csv);
        assertTrue(data.groundTruthAvailable);
        assertEquals("Tracking", data.module);
        assertEquals(0.92, find(data.primary, "completeness").value, 1e-9);
        assertEquals(Grade.GOOD, find(data.primary, "completeness").grade());
        assertEquals(0.12, find(data.primary, "mean_rmse_px").value, 1e-9);
        assertEquals(Grade.INFO, find(data.secondary, "matched_tracks").grade());
        assertEquals(1.0, find(data.ablation,
                "delta_fragmentation_from_tracking").value, 1e-9);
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

    private static Metric metric(double value, Direction direction,
                                 double good, double warn) {
        return new Metric("k", "K", "", value, direction,
                0.0, 1.0, good, warn, true, true);
    }

    private static Metric find(List<Metric> metrics, String key) {
        for (Metric metric : metrics) {
            if (key.equals(metric.key)) {
                return metric;
            }
        }
        throw new AssertionError("Missing metric: " + key);
    }

    private Path write(String name, List<String> lines) throws Exception {
        Path path = folder.newFile(name).toPath();
        Files.write(path, lines, StandardCharsets.UTF_8);
        return path;
    }
}
