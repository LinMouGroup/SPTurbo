package com.spturbo.gui;

import com.spturbo.service.EvaluationHeaderSupport;
import com.spturbo.service.TrackingReportSupport;

import ij.ImagePlus;
import ij.io.Opener;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Chart-ready view of a module report. Values are read from the same
 * authoritative source used by the XLSX exporter, so charts never disagree
 * with the saved report.
 *
 * <p>Colour bands use L0/L1 engineering baselines from BenchmarkThresholds
 * where available. They are guides, not domain verdicts.</p>
 */
public final class ReportChartData {

    public enum Direction {
        HIGHER, LOWER
    }

    public enum Grade {
        GOOD, WARN, BAD, INFO, UNAVAILABLE
    }

    /** One plotted metric with its display scale and colour boundaries. */
    public static final class Metric {
        public final String key;
        public final String label;
        public final String unit;
        public final double value;
        public final Direction direction;
        public final double min;
        public final double max;
        public final double goodBoundary;
        public final double warnBoundary;
        public final boolean graded;
        public final boolean available;

        public Metric(String key, String label, String unit, double value,
                      Direction direction, double min, double max,
                      double goodBoundary, double warnBoundary,
                      boolean graded, boolean available) {
            if (key == null || label == null || direction == null) {
                throw new IllegalArgumentException("Metric identity is required.");
            }
            this.key = key;
            this.label = label;
            this.unit = unit == null ? "" : unit;
            this.value = value;
            this.direction = direction;
            this.min = min;
            this.max = max;
            this.goodBoundary = goodBoundary;
            this.warnBoundary = warnBoundary;
            this.graded = graded;
            this.available = available;
        }

        public Grade grade() {
            if (!available) {
                return Grade.UNAVAILABLE;
            }
            if (!graded) {
                return Grade.INFO;
            }
            if (direction == Direction.HIGHER) {
                if (value >= goodBoundary) {
                    return Grade.GOOD;
                }
                return value >= warnBoundary ? Grade.WARN : Grade.BAD;
            }
            if (value <= goodBoundary) {
                return Grade.GOOD;
            }
            return value <= warnBoundary ? Grade.WARN : Grade.BAD;
        }

        public String formattedValue() {
            if (!available) {
                return "n/a";
            }
            String format = isCount() ? "%.0f" : "%.3f";
            return String.format(Locale.US, format, Double.valueOf(value));
        }

        private boolean isCount() {
            return unit.isEmpty()
                    && (key.contains("spots") || key.contains("tracks")
                    || key.contains("points") || key.contains("peaks")
                    || key.contains("switches") || key.contains("fragment"));
        }
    }

    public final String module;
    public final String source;
    public final boolean groundTruthAvailable;
    public final List<Metric> primary;
    public final List<Metric> secondary;
    public final List<Metric> ablation;
    public final String thresholdNote =
            "* Color bands are regression guides; final judgment requires human review.";

    private ReportChartData(String module, Path source,
                            boolean groundTruthAvailable,
                            List<Metric> primary, List<Metric> secondary,
                            List<Metric> ablation) {
        this.module = module;
        this.source = source == null ? "" : source.getFileName().toString();
        this.groundTruthAvailable = groundTruthAvailable;
        this.primary = Collections.unmodifiableList(primary);
        this.secondary = Collections.unmodifiableList(secondary);
        this.ablation = Collections.unmodifiableList(ablation);
    }

    public static ReportChartData forTracking(Path tracksCsv) throws IOException {
        requireFile(tracksCsv, "Tracks CSV");
        Map<String, Double> metrics = TrackingReportSupport.readMetrics(tracksCsv);
        Map<String, Double> evaluation =
                TrackingReportSupport.readEvaluation(tracksCsv);
        Map<String, Double> ablation =
                TrackingReportSupport.readAblation(tracksCsv);
        boolean gt = flag(metrics, "ground_truth_available");

        List<Metric> primary = new ArrayList<Metric>();
        primary.add(rate(metrics, "completeness", "Completeness", gt));
        primary.add(rate(metrics, "purity", "Purity", gt));
        primary.add(lower(metrics, "mean_rmse_px", "RMSE", "px",
                0.0, 20.0, 0.5, 2.0, gt));
        primary.add(lower(evaluation, "identity_switch_rate",
                "Identity switch rate", "", 0.0, 1.0,
                0.05, 0.85, gt));

        List<Metric> secondary = new ArrayList<Metric>();
        secondary.add(count(metrics, "matched_tracks", "Matched tracks"));
        secondary.add(count(metrics, "unmatched_tracks", "Unmatched tracks"));
        secondary.add(count(metrics, "accepted_tracks", "Accepted tracks"));
        secondary.add(count(metrics, "filtered_tracks", "Filtered tracks"));
        secondary.add(count(metrics, "total_spots", "Total spots"));

        List<Metric> ablationRows = new ArrayList<Metric>();
        ablationRows.add(delta(ablation,
                "delta_fragmentation_from_tracking", "Fragmentation from tracking", gt));
        ablationRows.add(delta(ablation,
                "delta_switch_from_tracking", "Switches from tracking", gt));
        ablationRows.add(delta(ablation,
                "delta_fragmentation_from_detection", "Fragmentation from detection", gt));
        ablationRows.add(delta(ablation,
                "delta_switch_from_detection", "Switches from detection", gt));

        return new ReportChartData("Tracking", tracksCsv, gt,
                primary, secondary, ablationRows);
    }

    public static ReportChartData forDetection(Path detectionCsv) throws IOException {
        requireFile(detectionCsv, "Detection CSV");
        Map<String, Double> evaluation =
                EvaluationHeaderSupport.readEvaluation(detectionCsv);
        boolean gt = evaluation.containsKey("precision");

        List<Metric> primary = new ArrayList<Metric>();
        primary.add(rate(evaluation, "precision", "Precision", gt));
        primary.add(rate(evaluation, "recall", "Recall", gt));
        primary.add(rate(evaluation, "f1", "F1", gt));
        primary.add(lower(evaluation, "mean_localization_error_px",
                "Localization error", "px", 0.0, 8.0, 1.0, 3.0, gt));

        List<Metric> secondary = new ArrayList<Metric>();
        secondary.add(count(evaluation, "true_positives", "True positives"));
        secondary.add(count(evaluation, "false_positives", "False positives"));
        secondary.add(count(evaluation, "false_negatives", "False negatives"));
        secondary.add(lower(evaluation, "mean_sigma_error_px", "Sigma error", "px",
                0.0, 1.0, 0.25, 0.5, gt));
        for (String quartile : new String[]{"q1", "q2", "q3", "q4"}) {
            secondary.add(lower(evaluation, "miss_rate_" + quartile,
                    "Miss rate " + quartile.toUpperCase(Locale.US), "",
                    0.0, 1.0, 0.05, 0.25, gt));
        }

        return new ReportChartData("Detection", detectionCsv, gt,
                primary, secondary, Collections.<Metric>emptyList());
    }

    public static ReportChartData forDenoise(Path denoisedTiff) throws IOException {
        requireFile(denoisedTiff, "Denoised TIFF");
        ImagePlus image = new Opener().openImage(denoisedTiff.toString());
        if (image == null) {
            throw new IOException("Could not open denoised TIFF: " + denoisedTiff);
        }
        Map<String, Double> evaluation =
                EvaluationHeaderSupport.readEvaluation(image.getInfoProperty());
        boolean gt = evaluation.containsKey("peak_retention");

        List<Metric> primary = new ArrayList<Metric>();
        primary.add(higher(evaluation, "peak_retention", "Peak retention", "",
                0.0, 1.0, 0.8, 0.5, gt));
        primary.add(higher(evaluation, "noise_reduction_factor",
                "Noise reduction", "x", 0.8, 4.0, 1.05, 1.02, gt));
        primary.add(higher(evaluation, "snr_gain", "SNR gain", "x",
                0.5, 4.0, 1.5, 1.1, gt));
        primary.add(lower(evaluation, "mean_peak_shift_px", "Peak shift", "px",
                0.0, 2.0, 0.5, 1.0, gt));

        List<Metric> secondary = new ArrayList<Metric>();
        secondary.add(count(evaluation, "frames_evaluated", "Frames evaluated"));
        secondary.add(count(evaluation, "gt_visible_points", "GT visible points"));
        secondary.add(count(evaluation, "matched_peaks", "Matched peaks"));
        secondary.add(raw(evaluation, "signal_before", "Signal before"));
        secondary.add(raw(evaluation, "signal_after", "Signal after"));
        secondary.add(raw(evaluation, "background_noise_before", "Noise before"));
        secondary.add(raw(evaluation, "background_noise_after", "Noise after"));
        secondary.add(raw(evaluation, "estimated_snr_before", "SNR before"));
        secondary.add(raw(evaluation, "estimated_snr_after", "SNR after"));

        return new ReportChartData("Denoise", denoisedTiff, gt,
                primary, secondary, Collections.<Metric>emptyList());
    }

    private static Metric rate(Map<String, Double> values, String key,
                               String label, boolean available) {
        return higher(values, key, label, "", 0.0, 1.0,
                0.8, 0.5, available);
    }

    private static Metric higher(Map<String, Double> values, String key,
                                 String label, String unit, double min, double max,
                                 double good, double warn, boolean available) {
        return metric(values, key, label, unit, Direction.HIGHER,
                min, max, good, warn, true, available);
    }

    private static Metric lower(Map<String, Double> values, String key,
                                String label, String unit, double min, double max,
                                double good, double warn, boolean available) {
        return metric(values, key, label, unit, Direction.LOWER,
                min, max, good, warn, true, available);
    }

    private static Metric count(Map<String, Double> values, String key,
                                String label) {
        return metric(values, key, label, "", Direction.HIGHER,
                0.0, Math.max(10.0, valueOrZero(values, key) * 1.25),
                0.0, 0.0, false, values.containsKey(key));
    }

    private static Metric raw(Map<String, Double> values, String key,
                              String label) {
        double value = valueOrZero(values, key);
        return metric(values, key, label, "", Direction.HIGHER,
                0.0, Math.max(1.0, value * 1.25),
                0.0, 0.0, false, values.containsKey(key));
    }

    private static Metric delta(Map<String, Double> values, String key,
                                String label, boolean available) {
        return lower(values, key, label, "", -2.0, 10.0,
                0.0, 2.0, available);
    }

    private static Metric metric(Map<String, Double> values, String key,
                                 String label, String unit, Direction direction,
                                 double min, double max, double good,
                                 double warn, boolean graded, boolean available) {
        Double raw = values.get(key);
        boolean has = available && raw != null && Double.isFinite(raw.doubleValue());
        return new Metric(key, label, unit, has ? raw.doubleValue() : 0.0,
                direction, min, max, good, warn, graded, has);
    }

    private static double valueOrZero(Map<String, Double> values, String key) {
        Double value = values.get(key);
        return value == null || !Double.isFinite(value.doubleValue())
                ? 0.0 : value.doubleValue();
    }

    private static boolean flag(Map<String, Double> values, String key) {
        return valueOrZero(values, key) > 0.5;
    }

    private static void requireFile(Path path, String label) throws IOException {
        if (path == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        if (!Files.isRegularFile(path)) {
            throw new IOException(label + " not found: " + path);
        }
    }
}
