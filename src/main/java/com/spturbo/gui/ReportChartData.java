package com.spturbo.gui;

import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingCsv;
import com.spturbo.model.TrackingSpot;
import com.spturbo.service.EvaluationHeaderSupport;
import com.spturbo.service.TrackingReportSupport;

import ij.ImagePlus;
import ij.ImageStack;
import ij.io.Opener;
import ij.process.ImageProcessor;

import java.awt.Image;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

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
        public final boolean percent;
        public final String detail;
        public final boolean signed;
        public final String judgmentOverride;

        public Metric(String key, String label, String unit, double value,
                      Direction direction, double min, double max,
                      double goodBoundary, double warnBoundary,
                      boolean graded, boolean available) {
            this(key, label, unit, value, direction, min, max,
                    goodBoundary, warnBoundary, graded, available,
                    false, null, false);
        }

        public Metric(String key, String label, String unit, double value,
                      Direction direction, double min, double max,
                      double goodBoundary, double warnBoundary,
                      boolean graded, boolean available,
                      boolean percent, String detail) {
            this(key, label, unit, value, direction, min, max,
                    goodBoundary, warnBoundary, graded, available,
                    percent, detail, false);
        }

        public Metric(String key, String label, String unit, double value,
                      Direction direction, double min, double max,
                      double goodBoundary, double warnBoundary,
                      boolean graded, boolean available,
                      boolean percent, String detail, boolean signed) {
            this(key, label, unit, value, direction, min, max,
                    goodBoundary, warnBoundary, graded, available,
                    percent, detail, signed, null);
        }

        public Metric(String key, String label, String unit, double value,
                      Direction direction, double min, double max,
                      double goodBoundary, double warnBoundary,
                      boolean graded, boolean available,
                      boolean percent, String detail, boolean signed,
                      String judgmentOverride) {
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
            this.percent = percent;
            this.detail = detail;
            this.signed = signed;
            this.judgmentOverride = judgmentOverride;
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

        public String initialJudgment() {
            if (!available) {
                return "not available";
            }
            if (judgmentOverride != null && !judgmentOverride.isEmpty()) {
                return judgmentOverride;
            }
            Grade grade = grade();
            if (key.contains("gap_track_fraction")) {
                return gapJudgment();
            }
            if (key.contains("near_threshold_fraction")) {
                return nearThresholdJudgment();
            }
            if (key.contains("reliable_tracks")) {
                return reliableFitJudgment();
            }
            if (!graded) {
                return informationalJudgment();
            }
            if (key.contains("rejection")) {
                return byGrade(grade, "few tracks filtered",
                        "moderate filtering", "many tracks filtered");
            }
            if (key.contains("integrity")) {
                return byGrade(grade, "mostly continuous",
                        "some fragmentation", "frequent fragmentation");
            }
            if (key.contains("switch")) {
                return byGrade(grade, "few switches",
                        "moderate switches", "frequent switches");
            }
            if (key.contains("completeness")) {
                return byGrade(grade, "high coverage",
                        "partial coverage", "low coverage");
            }
            if (key.contains("rmse") || key.contains("error")
                    || key.contains("shift")) {
                return byGrade(grade, "low error",
                        "moderate error", "high error");
            }
            if (key.contains("miss")) {
                return byGrade(grade, "few misses",
                        "some misses", "many misses");
            }
            if (key.contains("match") || key.contains("purity")
                    || key.contains("retention")) {
                return byGrade(grade, "high match",
                        "partial match", "low match");
            }
            if (key.contains("snr_gain")) {
                return byGrade(grade, "strong SNR gain",
                        "moderate SNR gain", "little SNR gain");
            }
            if (key.contains("length")) {
                return byGrade(grade, "long tracks",
                        "moderate tracks", "short tracks");
            }
            return byGrade(grade, "within expected range",
                    "review recommended", "outside expected range");
        }

        private String byGrade(Grade grade, String good, String warn,
                               String bad) {
            if (grade == Grade.GOOD) {
                return good;
            }
            return grade == Grade.WARN ? warn : bad;
        }

        private String gapJudgment() {
            if (value <= 0.0) {
                return "no gaps";
            }
            return value < 0.2 ? "rare gaps" : "frequent gaps";
        }

        private String nearThresholdJudgment() {
            if (value <= 0.0) {
                return "no near-threshold steps";
            }
            return value < 0.2
                    ? "few near-threshold steps"
                    : "many near-threshold steps";
        }

        private String reliableFitJudgment() {
            if (value <= 0.0) {
                return "no reliable fits";
            }
            if (value < 0.5) {
                return "few reliable fits";
            }
            return value < 0.8 ? "moderate reliable fits"
                    : "many reliable fits";
        }

        private String informationalJudgment() {
            if (key.contains("track_count")) {
                if (value <= 0.0) {
                    return "no tracks";
                }
                return value < 5.0 ? "few tracks" : "many tracks";
            }
            if (key.contains("max_displacement")) {
                return value > 0.0 ? "threshold set" : "no threshold";
            }
            if (key.contains("spots") || key.contains("points")
                    || key.contains("peaks")) {
                if (value <= 0.0) {
                    return "none detected";
                }
                return value < 10.0 ? "few detected" : "many detected";
            }
            if (key.contains("length")) {
                if (value < 5.0) {
                    return "short tracks";
                }
                return value < 15.0 ? "moderate tracks" : "long tracks";
            }
            if (key.contains("snr")) {
                if (value < 2.0) {
                    return "low SNR";
                }
                return value < 10.0 ? "moderate SNR" : "high SNR";
            }
            return "reference only";
        }

        public String formattedValue() {
            if (!available) {
                return "n/a";
            }
            if (percent) {
                return String.format(Locale.US, "%.1f%%",
                        Double.valueOf(value * 100.0));
            }
            if (signed) {
                return String.format(Locale.US, value > 0.0 ? "+%.0f" : "%.0f",
                        Double.valueOf(value));
            }
            String format = isCount() ? "%.0f" : "%.3f";
            return String.format(Locale.US, format, Double.valueOf(value));
        }

        private boolean isCount() {
            return unit.isEmpty()
                    && (key.contains("spots") || key.contains("tracks")
                    || key.contains("points") || key.contains("peaks")
                    || key.contains("particles") || key.contains("switches")
                    || key.contains("fragment"));
        }
    }

    /** A titled row group of key metrics with a fixed column count. */
    public static final class MetricGroup {
        public final String title;
        public final List<Metric> metrics;
        public final int columns;

        public MetricGroup(String title, List<Metric> metrics, int columns) {
            if (title == null || metrics == null || columns < 1) {
                throw new IllegalArgumentException("Group title, metrics and columns are required.");
            }
            this.title = title;
            this.metrics = Collections.unmodifiableList(new ArrayList<Metric>(metrics));
            this.columns = columns;
        }
    }

    public final String module;
    public final String source;
    public final boolean groundTruthAvailable;
    public final List<Metric> primary;
    public final List<MetricGroup> primaryGroups;
    public final List<Metric> groundTruth;
    public final List<Metric> supporting;
    public final List<Metric> ablation;
    public final List<MetricGroup> ablationGroups;
    public final List<Track> tracks;
    public final Image trajectoryBackground;
    public final double trajectoryBackgroundLuminance;
    /** max_displacement_px from the tracks CSV header; NaN when absent. */
    public final double maxDisplacementPx;
    /** 是否找到可解析 GT 且可重建误差事件；为 false 时不绘制误差事件图。 */
    public final boolean trackingEventsAvailable;
    /** 重建的误差事件；不可重建时为空列表。 */
    public final List<TrackingErrorEvents.Event> trackingEvents;
    /** 与 tracks 同目录的 detection CSV 观测点；缺失时为空列表。 */
    public final List<TrackingSpot> detectionSpots;
    /** 是否找到可解析的 detection CSV。 */
    public final boolean detectionSpotsAvailable;
    /** Parameter snapshot 用的检测点数量；可来自 detection CSV 或 GT visible 点。 */
    public final int detectionPointCount;
    /** detectionPointCount 的数据来源，例如 detection CSV / GT visible。 */
    public final String detectionPointSource;
    public final String thresholdNote =
            "* Color bands are regression guides; final judgment requires human review.";

    private ReportChartData(String module, Path source,
                            boolean groundTruthAvailable,
                            List<MetricGroup> primaryGroups,
                            List<Metric> groundTruth,
                            List<Metric> supporting,
                            List<Metric> ablation,
                            List<Track> tracks,
                            Image trajectoryBackground,
                            double trajectoryBackgroundLuminance,
                            double maxDisplacementPx,
                            boolean trackingEventsAvailable,
                            List<TrackingErrorEvents.Event> trackingEvents,
                            List<TrackingSpot> detectionSpots,
                            boolean detectionSpotsAvailable,
                            int detectionPointCount,
                            String detectionPointSource) {
        this.module = module;
        this.source = source == null ? "" : source.getFileName().toString();
        this.groundTruthAvailable = groundTruthAvailable;
        List<Metric> flat = new ArrayList<Metric>();
        for (MetricGroup group : primaryGroups) {
            flat.addAll(group.metrics);
        }
        this.primary = Collections.unmodifiableList(flat);
        this.primaryGroups = Collections.unmodifiableList(
                new ArrayList<MetricGroup>(primaryGroups));
        this.groundTruth = Collections.unmodifiableList(groundTruth);
        this.supporting = Collections.unmodifiableList(supporting);
        this.ablation = Collections.unmodifiableList(ablation);
        this.tracks = Collections.unmodifiableList(tracks);
        this.trajectoryBackground = trajectoryBackground;
        this.trajectoryBackgroundLuminance = trajectoryBackgroundLuminance;
        this.maxDisplacementPx = maxDisplacementPx;
        this.trackingEventsAvailable = trackingEventsAvailable;
        this.trackingEvents = Collections.unmodifiableList(trackingEvents);
        this.detectionSpots = Collections.unmodifiableList(detectionSpots);
        this.detectionSpotsAvailable = detectionSpotsAvailable;
        this.detectionPointCount = detectionPointCount;
        this.detectionPointSource = detectionPointSource == null
                ? "" : detectionPointSource;
        List<MetricGroup> ablationGroups = new ArrayList<MetricGroup>();
        if (!ablation.isEmpty()) {
            ablationGroups.add(new MetricGroup("Ablation: error attribution",
                    ablation, 4));
        }
        this.ablationGroups = Collections.unmodifiableList(ablationGroups);
    }

    public static ReportChartData forTracking(Path tracksCsv) throws IOException {
        requireFile(tracksCsv, "Tracks CSV");
        List<Track> tracks = TrackingCsv.readTracks(tracksCsv);
        LoadedBackground loaded = loadTrajectoryBackground(tracksCsv);
        Image background = loaded == null ? null : loaded.image;
        double backgroundLuminance =
                loaded == null ? 0.5 : loaded.luminance;
        Map<String, Double> evaluation =
                EvaluationHeaderSupport.readEvaluation(tracksCsv);
        Map<String, String> parameters =
                EvaluationHeaderSupport.readParameters(tracksCsv);
        Map<String, Double> ablation =
                TrackingReportSupport.readAblation(tracksCsv);
        boolean gt = flag(evaluation, "ground_truth_available");
        double maxDisplacement = Double.NaN;
        try {
            String raw = parameters.get("max_displacement_px");
            if (raw != null) {
                maxDisplacement = Double.parseDouble(raw);
            }
        } catch (NumberFormatException ignored) {
            // 参数缺失或格式错误时，阈值线不显示
        }

        boolean trackingEventsAvailable = false;
        List<TrackingErrorEvents.Event> trackingEvents =
                new ArrayList<TrackingErrorEvents.Event>();
        try {
            String base = SimulationOutputPaths.sourceBaseForTracks(tracksCsv);
            Path truthCsv = tracksCsv.toAbsolutePath().getParent().resolve(
                    SimulationOutputPaths.truthCsvName(base));
            if (Files.isRegularFile(truthCsv)) {
                GroundTruth truth = GroundTruthCsv.read(truthCsv);
                if (maxDisplacement > 0.0) {
                    trackingEvents = TrackingErrorEvents.compute(
                            truth, tracks, maxDisplacement);
                    trackingEventsAvailable = true;
                }
            }
        } catch (Exception ignored) {
            // GT 缺失或格式不匹配时，误差事件图不绘制，不影响其他指标
        }

        List<TrackingSpot> detectionSpots = new ArrayList<TrackingSpot>();
        boolean detectionSpotsAvailable = false;
        try {
            String base = SimulationOutputPaths.sourceBaseForTracks(tracksCsv);
            Path detectionCsv = tracksCsv.toAbsolutePath().getParent().resolve(
                    SimulationOutputPaths.detectionCsvName(base));
            if (Files.isRegularFile(detectionCsv)) {
                detectionSpots = TrackingCsv.readSpots(detectionCsv);
                detectionSpotsAvailable = true;
            }
        } catch (Exception ignored) {
            // detection CSV 缺失或格式不匹配时，密度诊断不可用
        }

        int detectionPointCount = detectionSpotsAvailable
                ? detectionSpots.size() : 0;
        String detectionPointSource = detectionSpotsAvailable
                ? "detection CSV" : "";
        if (!detectionSpotsAvailable && gt) {
            try {
                String base = SimulationOutputPaths.sourceBaseForTracks(tracksCsv);
                Path truthCsv = tracksCsv.toAbsolutePath().getParent().resolve(
                        SimulationOutputPaths.truthCsvName(base));
                if (Files.isRegularFile(truthCsv)) {
                    List<TrackingSpot> gtSpots = TrackingCsv.readSpots(truthCsv);
                    detectionPointCount = gtSpots.size();
                    detectionPointSource = "GT visible";
                }
            } catch (Exception ignored) {
                // GT 不可解析时，Detection points 保持不可用
            }
        }

        Metric particleMatch = ratio(evaluation, "gt_particle_match_rate",
                "GT particle match rate\n(matched/visible GT particles)",
                "gt_particles_matched", "gt_particles_visible");
        Metric completeness = rate(evaluation, "completeness",
                "Completeness\n(covered/visible GT frames)", gt,
                ratioDetail(evaluation,
                        "gt_frames_covered", "gt_frames_visible"));
        Metric switches = lower(evaluation, "identity_switch_rate",
                "Identity switch rate\n(switches/matched GT particles)", "",
                0.0, 1.0, 0.05, 0.85, gt, true,
                ratioDetail(evaluation,
                        "identity_switches", "gt_particles_matched"));
        Metric purity = rate(evaluation, "purity",
                "Purity\n(covered frames/track points)", gt,
                ratioDetail(evaluation,
                        "gt_frames_covered", "matched_track_points"));
        Metric trackMatch = ratio(evaluation, "matched_track_rate",
                "Matched track rate\n(matched/accepted tracks)",
                "matched_tracks", "accepted_tracks", gt);
        Metric rmse = lower(evaluation, "mean_rmse_px", "RMSE", "px",
                0.0, 20.0, 0.5, 2.0, gt);
        Metric integrity = complementRatio(evaluation, "track_integrity_rate",
                "Track integrity rate\n(unfragmented/matched GT particles)",
                "gt_particles_matched", "gt_particles_fragmented");
        Metric rejection = partToWholeRatio(evaluation, "track_rejection_rate",
                "Track rejection rate\n(filtered/candidate tracks)",
                "filtered_tracks", "accepted_tracks");
        Metric meanLength = raw(evaluation, "mean_track_length",
                "Mean track length (pts)");
        Metric spots = count(evaluation, "total_spots", "Total spots");

        List<MetricGroup> primaryGroups = new ArrayList<MetricGroup>();
        if (gt) {
            primaryGroups.add(group("GT Comparison", 4,
                    particleMatch, completeness, switches, purity,
                    integrity, rmse, trackMatch));
        }
        primaryGroups.add(group("Track behaviour", 3,
                rejection, meanLength, spots));

        List<Metric> groundTruth = new ArrayList<Metric>();

        List<Metric> ablationRows = new ArrayList<Metric>();
        if (gt && !ablation.isEmpty()) {
            ablationRows.add(delta(ablation,
                    "delta_fragmentation_from_tracking",
                    "Tracking-induced fragmentation", gt));
            ablationRows.add(delta(ablation,
                    "delta_switch_from_tracking",
                    "Tracking-induced switches", gt));
            ablationRows.add(delta(ablation,
                    "delta_fragmentation_from_detection",
                    "Detection-induced fragmentation", gt));
            ablationRows.add(delta(ablation,
                    "delta_switch_from_detection",
                    "Detection-induced switches", gt));
            ablationRows.add(delta(ablation,
                    "delta_fragmentation_total",
                    "Total fragmentation delta", gt));
            ablationRows.add(delta(ablation,
                    "delta_switch_total",
                    "Total switch delta", gt));
        }

        return new ReportChartData("Tracking", tracksCsv, gt,
                primaryGroups, groundTruth,
                Collections.<Metric>emptyList(), ablationRows,
                tracks, background, backgroundLuminance, maxDisplacement,
                trackingEventsAvailable, trackingEvents,
                detectionSpots, detectionSpotsAvailable,
                detectionPointCount, detectionPointSource);
    }

    public static ReportChartData forDetection(Path detectionCsv) throws IOException {
        requireFile(detectionCsv, "Detection CSV");
        Map<String, Double> evaluation =
                EvaluationHeaderSupport.readEvaluation(detectionCsv);
        boolean gt = flag(evaluation, "ground_truth_available");

        List<Metric> primary = new ArrayList<Metric>();
        primary.add(rate(evaluation, "precision", "Precision", gt));
        primary.add(rate(evaluation, "recall", "Recall", gt));
        primary.add(rate(evaluation, "f1", "F1", gt));
        primary.add(lower(evaluation, "mean_localization_error_px",
                "Localization error", "px", 0.0, 8.0, 1.0, 3.0, gt));

        List<Metric> supporting = new ArrayList<Metric>();
        supporting.add(count(evaluation, "true_positives", "True positives"));
        supporting.add(count(evaluation, "false_positives", "False positives"));
        supporting.add(count(evaluation, "false_negatives", "False negatives"));
        supporting.add(lower(evaluation, "mean_sigma_error_px", "Sigma error", "px",
                0.0, 1.0, 0.25, 0.5, gt));
        for (String quartile : new String[]{"q1", "q2", "q3", "q4"}) {
            supporting.add(lower(evaluation, "miss_rate_" + quartile,
                    "Miss rate " + quartile.toUpperCase(Locale.US), "",
                    0.0, 1.0, 0.05, 0.25, gt, true, null));
        }

        return new ReportChartData("Detection", detectionCsv, gt,
                Arrays.asList(new MetricGroup("Key evaluation metrics",
                        primary, 4)),
                Collections.<Metric>emptyList(), supporting,
                Collections.<Metric>emptyList(),
                Collections.<Track>emptyList(), null, 0.5, Double.NaN,
                false, Collections.<TrackingErrorEvents.Event>emptyList(),
                Collections.<TrackingSpot>emptyList(), false, 0, "");
    }

    public static ReportChartData forDenoise(Path denoisedTiff) throws IOException {
        requireFile(denoisedTiff, "Denoised TIFF");
        ImagePlus image = new Opener().openImage(denoisedTiff.toString());
        if (image == null) {
            throw new IOException("Could not open denoised TIFF: " + denoisedTiff);
        }
        Map<String, Double> evaluation =
                EvaluationHeaderSupport.readEvaluation(image.getInfoProperty());
        boolean gt = flag(evaluation, "ground_truth_available");

        List<Metric> primary = new ArrayList<Metric>();
        primary.add(higher(evaluation, "peak_retention", "Peak retention", "",
                0.0, 1.0, 0.8, 0.5, gt, true, null));
        primary.add(higher(evaluation, "noise_reduction_factor",
                "Noise reduction", "x", 0.8, 4.0, 1.05, 1.02, gt));
        primary.add(higher(evaluation, "snr_gain", "SNR gain", "x",
                0.5, 4.0, 1.5, 1.1, gt));
        primary.add(lower(evaluation, "mean_peak_shift_px", "Peak shift", "px",
                0.0, 2.0, 0.5, 1.0, gt));

        List<Metric> supporting = new ArrayList<Metric>();
        supporting.add(count(evaluation, "frames_evaluated", "Frames evaluated"));
        supporting.add(count(evaluation, "gt_visible_points", "GT visible points"));
        supporting.add(count(evaluation, "matched_peaks", "Matched peaks"));
        supporting.add(raw(evaluation, "signal_before", "Signal before"));
        supporting.add(raw(evaluation, "signal_after", "Signal after"));
        supporting.add(raw(evaluation, "background_noise_before", "Noise before"));
        supporting.add(raw(evaluation, "background_noise_after", "Noise after"));
        supporting.add(raw(evaluation, "estimated_snr_before", "SNR before"));
        supporting.add(raw(evaluation, "estimated_snr_after", "SNR after"));

        return new ReportChartData("Denoise", denoisedTiff, gt,
                Arrays.asList(new MetricGroup("Key evaluation metrics",
                        primary, 4)),
                Collections.<Metric>emptyList(), supporting,
                Collections.<Metric>emptyList(),
                Collections.<Track>emptyList(), null, 0.5, Double.NaN,
                false, Collections.<TrackingErrorEvents.Event>emptyList(),
                Collections.<TrackingSpot>emptyList(), false, 0, "");
    }

    private static Metric rate(Map<String, Double> values, String key,
                               String label, boolean available) {
        return rate(values, key, label, available, null);
    }

    private static Metric rate(Map<String, Double> values, String key,
                               String label, boolean available, String detail) {
        return metric(values, key, label, "", Direction.HIGHER,
                0.0, 1.0, 0.8, 0.5, true, available, true, detail);
    }

    private static Metric higher(Map<String, Double> values, String key,
                                 String label, String unit, double min, double max,
                                 double good, double warn, boolean available) {
        return higher(values, key, label, unit, min, max,
                good, warn, available, false, null);
    }

    private static Metric higher(Map<String, Double> values, String key,
                                 String label, String unit, double min, double max,
                                 double good, double warn, boolean available,
                                 boolean percent, String detail) {
        return metric(values, key, label, unit, Direction.HIGHER,
                min, max, good, warn, true, available, percent, detail);
    }

    private static Metric lower(Map<String, Double> values, String key,
                                String label, String unit, double min, double max,
                                double good, double warn, boolean available) {
        return lower(values, key, label, unit, min, max,
                good, warn, available, false, null);
    }

    private static Metric lower(Map<String, Double> values, String key,
                                String label, String unit, double min, double max,
                                double good, double warn, boolean available,
                                boolean percent, String detail) {
        return metric(values, key, label, unit, Direction.LOWER,
                min, max, good, warn, true, available, percent, detail);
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
        Double raw = values.get(key);
        double value = raw == null || !Double.isFinite(raw.doubleValue())
                ? 0.0 : raw.doubleValue();
        double min = Math.min(-2.0, Math.floor(value - 1.0));
        double max = Math.max(10.0, Math.ceil(value + 1.0));
        return new Metric(key, label, "", value, Direction.LOWER,
                min, max, 0.0, 2.0, true, available, false, null, true);
    }

    private static Metric metric(Map<String, Double> values, String key,
                                 String label, String unit, Direction direction,
                                 double min, double max, double good,
                                 double warn, boolean graded, boolean available) {
        return metric(values, key, label, unit, direction, min, max,
                good, warn, graded, available, false, null);
    }

    private static Metric metric(Map<String, Double> values, String key,
                                 String label, String unit, Direction direction,
                                 double min, double max, double good,
                                 double warn, boolean graded, boolean available,
                                 boolean percent, String detail) {
        Double raw = values.get(key);
        boolean has = available && raw != null && Double.isFinite(raw.doubleValue());
        return new Metric(key, label, unit, has ? raw.doubleValue() : 0.0,
                direction, min, max, good, warn, graded, has, percent, detail);
    }

    private static final class LoadedBackground {
        final Image image;
        final double luminance;

        LoadedBackground(Image image, double luminance) {
            this.image = image;
            this.luminance = luminance;
        }
    }

    private static LoadedBackground loadTrajectoryBackground(Path tracksCsv) {
        String base = SimulationOutputPaths.sourceBaseForTracks(tracksCsv);
        Path dir = tracksCsv.toAbsolutePath().getParent();
        for (String name : Arrays.asList(
                SimulationOutputPaths.denoisedTiffName(base), base + ".tif")) {
            Path tiff = dir.resolve(name);
            if (!Files.isRegularFile(tiff)) {
                continue;
            }
            ImagePlus image = new Opener().openImage(tiff.toString());
            if (image == null) {
                continue;
            }
            ImageStack stack = image.getStack();
            int slice = stack == null ? 1 : stack.getSize();
            ImageProcessor processor = stack == null
                    ? image.getProcessor() : stack.getProcessor(slice);
            return new LoadedBackground(
                    processor.getBufferedImage(), sampleLuminance(processor));
        }
        return null;
    }

    private static double sampleLuminance(ImageProcessor processor) {
        int width = processor.getWidth();
        int height = processor.getHeight();
        int step = Math.max(1, Math.max(width, height) / 128);
        List<Double> samples = new ArrayList<Double>();
        for (int y = 0; y < height; y += step) {
            for (int x = 0; x < width; x += step) {
                samples.add((double) processor.getf(x, y));
            }
        }
        if (samples.isEmpty()) {
            return 0.5;
        }
        Collections.sort(samples);
        double min = samples.get(0).doubleValue();
        double max = samples.get(samples.size() - 1).doubleValue();
        if (!(max > min)) {
            return 0.5;
        }
        double median = samples.get(samples.size() / 2).doubleValue();
        return Math.max(0.0, Math.min(1.0, (median - min) / (max - min)));
    }

    /** Time-averaged mean squared displacement of one track. */
    public static final class MsdCurve {
        public final int id;
        public final int length;
        /** msd[lag] for lag = 0..maxLag, where maxLag = length/2. */
        public final double[] msd;

        MsdCurve(int id, int length, double[] msd) {
            this.id = id;
            this.length = length;
            this.msd = msd;
        }
    }

    /**
     * 时间平均 MSD：对 lag=0..N/2，MSD(lag)=mean(|r(t+lag)-r(t)|²)。
     * lag=0 恒为 0；点数不足 2 的轨迹返回 null。
     */
    public static MsdCurve msdCurve(Track track) {
        if (track == null || track.points().size() < 2) {
            return null;
        }
        List<Track.Point> points = track.points();
        int maxLag = points.size() / 2;
        double[] msd = new double[maxLag + 1];
        for (int lag = 1; lag <= maxLag; lag++) {
            double sum = 0.0;
            int count = 0;
            for (int t = 0; t + lag < points.size(); t++) {
                double dx = points.get(t + lag).spot.x - points.get(t).spot.x;
                double dy = points.get(t + lag).spot.y - points.get(t).spot.y;
                sum += dx * dx + dy * dy;
                count++;
            }
            msd[lag] = count == 0 ? 0.0 : sum / count;
        }
        return new MsdCurve(track.id(), points.size(), msd);
    }

    /** Diffusion coefficient D (px²/frame) and anomalous exponent α from MSD. */
    public static final class DiffusionFit {
        public final int id;
        public final int length;
        public final double d;
        public final double alpha;
        public final boolean dReliable;
        public final boolean alphaReliable;

        DiffusionFit(int id, int length, double d, double alpha,
                     boolean dReliable, boolean alphaReliable) {
            this.id = id;
            this.length = length;
            this.d = d;
            this.alpha = alpha;
            this.dReliable = dReliable;
            this.alphaReliable = alphaReliable;
        }
    }

    /** Fit D and α for one track; null when the track has fewer than 2 points. */
    public static DiffusionFit fitDiffusion(Track track) {
        MsdCurve curve = msdCurve(track);
        if (curve == null) {
            return null;
        }
        return fitDiffusionFromMsd(curve.id, curve.length, curve.msd);
    }

    /**
     * 线性拟合 MSD = 4·D·τ + c 得 D；log-log 拟合 MSD ∝ τ^α 得 α。
     * D 在 N≥8 时可靠，α 在 N≥16 时可靠；静止轨迹 D=α=0。
     */
    public static DiffusionFit fitDiffusionFromMsd(int id, int length,
                                                   double[] msd) {
        if (msd == null || msd.length < 2) {
            return new DiffusionFit(id, length, 0.0, 0.0, false, false);
        }
        double sx = 0.0;
        double sy = 0.0;
        double sxy = 0.0;
        double sxx = 0.0;
        int n = 0;
        for (int lag = 1; lag < msd.length; lag++) {
            double x = lag;
            double value = msd[lag];
            sx += x;
            sy += value;
            sxy += x * value;
            sxx += x * x;
            n++;
        }
        double slope = n > 1 && n * sxx - sx * sx > 0.0
                ? (n * sxy - sx * sy) / (n * sxx - sx * sx) : 0.0;
        double d = Math.max(0.0, slope / 4.0);

        double lx = 0.0;
        double ly = 0.0;
        double lxy = 0.0;
        double lxx = 0.0;
        int ln = 0;
        for (int lag = 1; lag < msd.length; lag++) {
            if (!(msd[lag] > 0.0)) {
                continue;
            }
            double x = Math.log(lag);
            double value = Math.log(msd[lag]);
            lx += x;
            ly += value;
            lxy += x * value;
            lxx += x * x;
            ln++;
        }
        double alpha = ln >= 2 && ln * lxx - lx * lx > 0.0
                ? (ln * lxy - lx * ly) / (ln * lxx - lx * lx) : 0.0;
        return new DiffusionFit(id, length, d, alpha,
                length >= 8, length >= 16);
    }

    /** Histogram of track point counts, using {@code bins} equal-width buckets. */
    public static int[] lengthHistogram(List<Track> tracks, int bins) {
        if (bins < 1) {
            throw new IllegalArgumentException("bins must be positive.");
        }
        int[] counts = new int[bins];
        if (tracks == null || tracks.isEmpty()) {
            return counts;
        }
        int minLen = Integer.MAX_VALUE;
        int maxLen = 0;
        for (Track track : tracks) {
            if (track == null || track.points().isEmpty()) {
                continue;
            }
            minLen = Math.min(minLen, track.size());
            maxLen = Math.max(maxLen, track.size());
        }
        if (maxLen < minLen) {
            return counts;
        }
        int span = maxLen - minLen;
        for (Track track : tracks) {
            if (track == null || track.points().isEmpty()) {
                continue;
            }
            int index = span == 0 ? 0
                    : (int) ((long) (track.size() - minLen) * bins / span);
            if (index >= bins) {
                index = bins - 1;
            }
            counts[index]++;
        }
        return counts;
    }

    /** Distances (px) between consecutive points of every track. */
    public static double[] stepDistances(List<Track> tracks) {
        List<Double> steps = new ArrayList<Double>();
        if (tracks != null) {
            for (Track track : tracks) {
                if (track == null) {
                    continue;
                }
                List<Track.Point> points = track.points();
                for (int i = 1; i < points.size(); i++) {
                    double dx = points.get(i).spot.x - points.get(i - 1).spot.x;
                    double dy = points.get(i).spot.y - points.get(i - 1).spot.y;
                    steps.add(Double.valueOf(Math.sqrt(dx * dx + dy * dy)));
                }
            }
        }
        double[] values = new double[steps.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = steps.get(i).doubleValue();
        }
        return values;
    }

    /** 相邻帧位移方向角（弧度，-π..π）。 */
    public static double[] stepDirections(List<Track> tracks) {
        List<Double> angles = new ArrayList<Double>();
        if (tracks != null) {
            for (Track track : tracks) {
                if (track == null) {
                    continue;
                }
                List<Track.Point> points = track.points();
                for (int i = 1; i < points.size(); i++) {
                    double dx = points.get(i).spot.x - points.get(i - 1).spot.x;
                    double dy = points.get(i).spot.y - points.get(i - 1).spot.y;
                    if (dx != 0.0 || dy != 0.0) {
                        angles.add(Double.valueOf(Math.atan2(dy, dx)));
                    }
                }
            }
        }
        double[] out = new double[angles.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = angles.get(i).doubleValue();
        }
        return out;
    }

    /** Short human-readable classification for the 16-sector step direction rose. */
    public static String stepDirectionPattern(double[] angles) {
        if (angles == null || angles.length < 20) {
            return "insufficient data";
        }
        int n = 0;
        double cosSum = 0.0;
        double sinSum = 0.0;
        double cos2Sum = 0.0;
        double sin2Sum = 0.0;
        int[] counts = new int[16];
        for (double angle : angles) {
            if (!Double.isFinite(angle)) {
                continue;
            }
            n++;
            cosSum += Math.cos(angle);
            sinSum += Math.sin(angle);
            cos2Sum += Math.cos(2.0 * angle);
            sin2Sum += Math.sin(2.0 * angle);
            int index = (int) Math.floor(
                    ((angle + Math.PI) / (2.0 * Math.PI)) * counts.length);
            if (index < 0) {
                index = 0;
            } else if (index >= counts.length) {
                index = counts.length - 1;
            }
            counts[index]++;
        }
        if (n < 20) {
            return "insufficient data";
        }
        double r = Math.hypot(cosSum, sinSum) / n;
        double r2 = Math.hypot(cos2Sum, sin2Sum) / n;
        int maxCount = 0;
        for (int count : counts) {
            maxCount = Math.max(maxCount, count);
        }
        double maxShare = maxCount / (double) n;
        if (r >= 0.35 && maxShare >= 0.15) {
            return "directional bias";
        }
        if (r2 >= 0.35 && r < 0.25) {
            return "axial / back-and-forth";
        }
        if (r < 0.20 && r2 < 0.20 && maxShare <= 0.15) {
            return "roughly isotropic";
        }
        return "inconclusive";
    }

    /** 每帧的活跃轨迹数；帧号从 first 到 last，索引 = frame - first。 */
    public static int[] activeTracksPerFrame(List<Track> tracks,
                                             int first, int last) {
        if (last < first) {
            return new int[0];
        }
        int[] counts = new int[last - first + 1];
        if (tracks == null) {
            return counts;
        }
        for (Track track : tracks) {
            if (track == null) {
                continue;
            }
            int start = Math.max(first, track.firstFrame());
            int end = Math.min(last, track.lastFrame());
            for (int frame = start; frame <= end; frame++) {
                counts[frame - first]++;
            }
        }
        return counts;
    }

    /** Short human-readable classification for active-track coverage over time. */
    public static String activeTrackPattern(int[] counts) {
        if (counts == null || counts.length < 5) {
            return "insufficient data";
        }
        int first = -1;
        int last = -1;
        int max = 0;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > 0) {
                if (first < 0) {
                    first = i;
                }
                last = i;
            }
            max = Math.max(max, counts[i]);
        }
        if (max <= 0) {
            return "no active tracks";
        }
        if (first < 0 || last - first + 1 < 5) {
            return "insufficient data";
        }

        List<Integer> positive = new ArrayList<Integer>();
        for (int i = first; i <= last; i++) {
            if (counts[i] > 0) {
                positive.add(Integer.valueOf(counts[i]));
            }
        }
        int baseline = median(positive);
        if (baseline < 3) {
            return "inconclusive";
        }
        int low = Math.max(1, (int) Math.floor(baseline * 0.5));
        int severe = (int) Math.floor(baseline * 0.25);
        int run = 0;
        boolean hasTransientDrop = false;
        for (int i = first + 1; i < last; i++) {
            if (counts[i] <= severe) {
                run++;
                if (run >= 3) {
                    return "sustained dropout";
                }
            } else {
                run = 0;
            }
            if (counts[i] <= low) {
                hasTransientDrop = true;
            }
        }
        return hasTransientDrop ? "transient drop" : "stable coverage";
    }

    private static int median(List<Integer> values) {
        int[] sorted = new int[values.size()];
        for (int i = 0; i < sorted.length; i++) {
            sorted[i] = values.get(i).intValue();
        }
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    /** Evenly spaced tick values from {@code lo} to {@code hi} inclusive. */
    public static double[] linearTicks(double lo, double hi, int count) {
        if (count < 2) {
            throw new IllegalArgumentException("count must be at least 2.");
        }
        double[] ticks = new double[count];
        double span = hi - lo;
        for (int i = 0; i < count; i++) {
            ticks[i] = lo + span * i / (count - 1);
        }
        return ticks;
    }

    /** Y-axis tick values for a count axis: {0, max} or {0, half, max}. */
    public static int[] countAxisTicks(int maxCount) {
        int max = Math.max(1, maxCount);
        int half = max / 2;
        if (half <= 0 || half == max) {
            return new int[]{0, max};
        }
        return new int[]{0, half, max};
    }

    /** Histogram of numeric values over [lo, hi]; hi falls into the last bin. */
    public static int[] valueHistogram(double[] values, double lo, double hi,
                                       int bins) {
        if (bins < 1) {
            throw new IllegalArgumentException("bins must be positive.");
        }
        int[] counts = new int[bins];
        if (values == null || values.length == 0 || !(hi > lo)) {
            return counts;
        }
        double span = hi - lo;
        for (double value : values) {
            if (!Double.isFinite(value)) {
                continue;
            }
            double scaled = (value - lo) / span;
            int index = (int) Math.floor(scaled * bins);
            if (index < 0) {
                index = 0;
            } else if (index >= bins) {
                index = bins - 1;
            }
            counts[index]++;
        }
        return counts;
    }

    /** Gap-link count for each non-empty track. */
    public static int[] gapLinksPerTrack(List<Track> tracks) {
        if (tracks == null) {
            return new int[0];
        }
        int[] counts = new int[tracks.size()];
        int n = 0;
        for (Track track : tracks) {
            if (track == null || track.points().isEmpty()) {
                continue;
            }
            counts[n++] = track.gapLinkCount();
        }
        return Arrays.copyOf(counts, n);
    }

    /** Frame gaps bridged by gap links: current.frame - previous.frame - 1. */
    public static double[] gapLengths(List<Track> tracks) {
        List<Double> gaps = new ArrayList<Double>();
        if (tracks != null) {
            for (Track track : tracks) {
                if (track == null) {
                    continue;
                }
                List<Track.Point> points = track.points();
                for (int i = 1; i < points.size(); i++) {
                    if (!points.get(i).gapLink) {
                        continue;
                    }
                    int gap = points.get(i).spot.frame
                            - points.get(i - 1).spot.frame - 1;
                    if (gap > 0) {
                        gaps.add(Double.valueOf(gap));
                    }
                }
            }
        }
        double[] out = new double[gaps.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = gaps.get(i).doubleValue();
        }
        return out;
    }

    /** Fraction of tracks containing at least one gap link. */
    public static double gapTrackFraction(List<Track> tracks) {
        int[] counts = gapLinksPerTrack(tracks);
        if (counts.length == 0) {
            return 0.0;
        }
        int withGap = 0;
        for (int count : counts) {
            if (count > 0) {
                withGap++;
            }
        }
        return withGap / (double) counts.length;
    }

    /** Largest bridged frame gap, or 0 when no gap links exist. */
    public static int maxGapLength(List<Track> tracks) {
        double[] gaps = gapLengths(tracks);
        int max = 0;
        for (double gap : gaps) {
            max = Math.max(max, (int) Math.round(gap));
        }
        return max;
    }

    /** Fraction of steps at or above {@code ratio * threshold}; NaN when unavailable. */
    public static double nearThresholdStepFraction(double[] steps,
                                                   double threshold,
                                                   double ratio) {
        if (!(threshold > 0.0) || !(ratio > 0.0) || ratio > 1.0
                || steps == null || steps.length == 0) {
            return Double.NaN;
        }
        double cutoff = threshold * ratio;
        int near = 0;
        for (double step : steps) {
            if (Double.isFinite(step) && step >= cutoff) {
                near++;
            }
        }
        return near / (double) steps.length;
    }

    /** Counts of D/α fits meeting the length-based reliability thresholds. */
    public static final class FitReliability {
        public final int fitted;
        public final int dReliable;
        public final int alphaReliable;

        FitReliability(int fitted, int dReliable, int alphaReliable) {
            this.fitted = fitted;
            this.dReliable = dReliable;
            this.alphaReliable = alphaReliable;
        }
    }

    public static FitReliability fitReliability(List<Track> tracks) {
        int fitted = 0;
        int dReliable = 0;
        int alphaReliable = 0;
        if (tracks != null) {
            for (Track track : tracks) {
                DiffusionFit fit = fitDiffusion(track);
                if (fit == null) {
                    continue;
                }
                fitted++;
                if (fit.dReliable) {
                    dReliable++;
                }
                if (fit.alphaReliable) {
                    alphaReliable++;
                }
            }
        }
        return new FitReliability(fitted, dReliable, alphaReliable);
    }

    /** Short human-readable classification for trajectory lengths. */
    public static String trackLengthPattern(List<Track> tracks) {
        List<Integer> lengths = new ArrayList<Integer>();
        if (tracks != null) {
            for (Track track : tracks) {
                if (track != null && !track.points().isEmpty()) {
                    lengths.add(Integer.valueOf(track.size()));
                }
            }
        }
        if (lengths.size() < 5) {
            return "insufficient tracks";
        }
        int median = median(lengths);
        int max = Collections.max(lengths).intValue();
        if (median < 5) {
            return "many short fragments";
        }
        if (max >= 2.5 * median) {
            return "mixed lengths";
        }
        if (median >= 10) {
            return "long-lived tracks dominant";
        }
        return "inconclusive";
    }

    /** Short human-readable classification for log(D) values. */
    public static String diffusionDPattern(double[] logD) {
        List<Double> values = finiteValues(logD);
        if (values.size() < 5) {
            return "insufficient reliable fits";
        }
        double[] sorted = sortedDoubles(values);
        int n = sorted.length;
        double q1 = sorted[n / 4];
        double q3 = sorted[(3 * n) / 4];
        double spread = q3 - q1;
        if (spread < 0.5) {
            return "uniform mobility";
        }
        double maxGap = 0.0;
        int gapIndex = -1;
        for (int i = 1; i < n; i++) {
            double gap = sorted[i] - sorted[i - 1];
            if (gap > maxGap) {
                maxGap = gap;
                gapIndex = i;
            }
        }
        if (maxGap >= 1.0 && gapIndex > 0) {
            double smaller = Math.min(gapIndex, n - gapIndex) / (double) n;
            if (smaller >= 0.2) {
                return "distinct mobility groups";
            }
        }
        if (spread >= 1.0) {
            return "mixed mobility";
        }
        return "inconclusive";
    }

    /** Short human-readable classification for anomalous-exponent values. */
    public static String alphaPattern(double[] alphas) {
        List<Double> values = finiteValues(alphas);
        if (values.size() < 5) {
            return "insufficient reliable fits";
        }
        int confined = 0;
        int brownian = 0;
        int directed = 0;
        for (double alpha : values) {
            if (alpha < 0.8) {
                confined++;
            } else if (alpha <= 1.2) {
                brownian++;
            } else {
                directed++;
            }
        }
        int majority = (int) Math.ceil(values.size() * 0.7);
        if (confined >= majority) {
            return "mostly confined";
        }
        if (brownian >= majority) {
            return "mostly Brownian";
        }
        if (directed >= majority) {
            return "mostly directed";
        }
        return "mixed motion types";
    }

    /** Short human-readable classification for gap-link counts per track. */
    public static String gapCoveragePattern(int[] gapsPerTrack) {
        if (gapsPerTrack == null || gapsPerTrack.length < 5) {
            return "insufficient tracks";
        }
        int withGaps = 0;
        int max = 0;
        for (int gaps : gapsPerTrack) {
            if (gaps > 0) {
                withGaps++;
            }
            max = Math.max(max, gaps);
        }
        if (withGaps == 0) {
            return "no gaps";
        }
        if (withGaps * 2 >= gapsPerTrack.length || max >= 3) {
            return "frequent gaps";
        }
        return "rare gaps";
    }

    /** Short human-readable classification for bridged gap lengths. */
    public static String gapLengthPattern(double[] gaps) {
        List<Double> values = finiteValues(gaps);
        if (values.isEmpty()) {
            return "no gaps";
        }
        if (values.size() < 3) {
            return "insufficient gaps";
        }
        double[] sorted = sortedDoubles(values);
        double median = sorted[sorted.length / 2];
        double max = sorted[sorted.length - 1];
        if (max <= 1.0) {
            return "short gaps";
        }
        if (median >= 5.0) {
            return "long gaps";
        }
        if (max >= 3.0 * median) {
            return "mixed gaps";
        }
        return "intermediate gaps";
    }

    /** Short human-readable classification for step sizes against maxDisp. */
    public static String stepSizePattern(double[] steps, double threshold) {
        List<Double> values = finiteValues(steps);
        if (values.size() < 5) {
            return "insufficient steps";
        }
        if (!(threshold > 0.0)) {
            return "no threshold";
        }
        double[] raw = new double[values.size()];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = values.get(i).doubleValue();
        }
        double near = nearThresholdStepFraction(raw, threshold, 0.8);
        if (near >= 0.2) {
            return "near threshold";
        }
        double[] sorted = sortedDoubles(values);
        double median = sorted[sorted.length / 2];
        double max = sorted[sorted.length - 1];
        if (max >= 2.5 * median) {
            return "mixed step sizes";
        }
        return "well below maxDisp";
    }

    /** Short human-readable classification for MSD curve fit exponents. */
    public static String msdPattern(double[] alphas) {
        List<Double> values = finiteValues(alphas);
        if (values.size() < 5) {
            return "insufficient curves";
        }
        int confined = 0;
        int linear = 0;
        int directed = 0;
        for (double alpha : values) {
            if (alpha < 0.8) {
                confined++;
            } else if (alpha <= 1.2) {
                linear++;
            } else {
                directed++;
            }
        }
        int majority = (int) Math.ceil(values.size() * 0.7);
        if (confined >= majority) {
            return "subdiffusive curves";
        }
        if (linear >= majority) {
            return "mostly linear";
        }
        if (directed >= majority) {
            return "superdiffusive curves";
        }
        return "mixed curves";
    }

    /** Short human-readable classification for nearest-neighbour spacing. */
    public static String nearestNeighborPattern(double[] distances,
                                                double referencePx) {
        List<Double> values = finiteValues(distances);
        if (values.size() < 5) {
            return "insufficient spots";
        }
        double[] sorted = sortedDoubles(values);
        double median = sorted[sorted.length / 2];
        double max = sorted[sorted.length - 1];
        if (Double.isFinite(referencePx) && referencePx > 0.0) {
            if (median <= referencePx * 0.25) {
                return "dense spots";
            }
            if (median >= referencePx * 1.5) {
                return "sparse spots";
            }
        }
        if (max >= 3.0 * median) {
            return "mixed density";
        }
        return "uniform density";
    }

    /** Short human-readable classification for detection/track coverage agreement. */
    public static String coverageAgreementPattern(int[] detections,
                                                  int[] active) {
        if (detections == null || active == null
                || Math.min(detections.length, active.length) < 5) {
            return "insufficient frames";
        }
        int n = Math.min(detections.length, active.length);
        int detectionGaps = 0;
        int linkLoss = 0;
        for (int i = 0; i < n; i++) {
            if (detections[i] == 0 && active[i] > 0) {
                detectionGaps++;
            }
            if (detections[i] > 0 && active[i] == 0) {
                linkLoss++;
            }
        }
        if (linkLoss * 5 >= n) {
            return "link loss";
        }
        if (detectionGaps * 5 >= n) {
            return "detection gaps";
        }
        if (linkLoss + detectionGaps == 0) {
            return "matched coverage";
        }
        return "mixed coverage";
    }

    /** Short human-readable classification for reconstructed GT events. */
    public static String eventPattern(List<TrackingErrorEvents.Event> events) {
        if (events == null || events.isEmpty()) {
            return "no events";
        }
        int switches = 0;
        int fragments = 0;
        int unmatched = 0;
        for (TrackingErrorEvents.Event event : events) {
            if (event == null) {
                continue;
            }
            if (event.type == TrackingErrorEvents.Type.SWITCH) {
                switches++;
            } else if (event.type == TrackingErrorEvents.Type.FRAGMENTATION) {
                fragments++;
            } else if (event.type == TrackingErrorEvents.Type.UNMATCHED) {
                unmatched++;
            }
        }
        int total = switches + fragments + unmatched;
        if (total == 0) {
            return "no events";
        }
        int majority = (int) Math.ceil(total * 0.7);
        if (switches >= majority) {
            return "mostly switches";
        }
        if (fragments >= majority) {
            return "mostly fragmentation";
        }
        if (unmatched >= majority) {
            return "mostly unmatched";
        }
        return "mixed events";
    }

    /** Card-level judgment for reconstructed GT events. */
    public static String gtEventJudgment(List<TrackingErrorEvents.Event> events) {
        int switches = 0;
        int fragments = 0;
        int unmatched = 0;
        if (events != null) {
            for (TrackingErrorEvents.Event event : events) {
                if (event == null) {
                    continue;
                }
                if (event.type == TrackingErrorEvents.Type.SWITCH) {
                    switches++;
                } else if (event.type == TrackingErrorEvents.Type.FRAGMENTATION) {
                    fragments++;
                } else if (event.type == TrackingErrorEvents.Type.UNMATCHED) {
                    unmatched++;
                }
            }
        }
        int total = switches + fragments + unmatched;
        if (total == 0) {
            return "good GT agreement";
        }
        if (total < 5) {
            return "mostly consistent with GT";
        }
        int majority = (int) Math.ceil(total * 0.5);
        if (switches >= majority) {
            return "GT mismatch — mostly switches";
        }
        if (fragments >= majority) {
            return "GT mismatch — mostly fragmentation";
        }
        if (unmatched >= majority) {
            return "GT mismatch — mostly unmatched";
        }
        return "GT mismatch — mixed events";
    }

    /** Short human-readable classification for per-frame identity switches. */
    public static String switchTimelinePattern(int[] switches) {
        if (switches == null || switches.length < 5) {
            return "insufficient data";
        }
        int total = 0;
        int max = 0;
        for (int count : switches) {
            total += count;
            max = Math.max(max, count);
        }
        if (total == 0) {
            return "no switches";
        }
        return max >= 3 ? "clustered switches" : "isolated switches";
    }

    private static List<Double> finiteValues(double[] values) {
        List<Double> out = new ArrayList<Double>();
        if (values != null) {
            for (double value : values) {
                if (Double.isFinite(value)) {
                    out.add(Double.valueOf(value));
                }
            }
        }
        return out;
    }

    private static double[] sortedDoubles(List<Double> values) {
        double[] out = new double[values.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = values.get(i).doubleValue();
        }
        Arrays.sort(out);
        return out;
    }

    /** SWITCH event count per frame; index = frame - first. */
    public static int[] switchesPerFrame(
            List<TrackingErrorEvents.Event> events, int first, int last) {
        if (last < first) {
            return new int[0];
        }
        int[] counts = new int[last - first + 1];
        if (events == null) {
            return counts;
        }
        for (TrackingErrorEvents.Event event : events) {
            if (event == null
                    || event.type != TrackingErrorEvents.Type.SWITCH
                    || event.frame < first || event.frame > last) {
                continue;
            }
            counts[event.frame - first]++;
        }
        return counts;
    }

    /** Detected spot count per frame; index = frame - first. */
    public static int[] spotsPerFrame(List<TrackingSpot> spots,
                                      int first, int last) {
        if (last < first) {
            return new int[0];
        }
        int[] counts = new int[last - first + 1];
        if (spots == null) {
            return counts;
        }
        for (TrackingSpot spot : spots) {
            if (spot == null || spot.frame < first || spot.frame > last) {
                continue;
            }
            counts[spot.frame - first]++;
        }
        return counts;
    }

    /** Nearest-neighbour distance of every spot that has a peer in the same frame. */
    public static double[] nearestNeighborDistances(List<TrackingSpot> spots) {
        Map<Integer, List<TrackingSpot>> byFrame =
                new TreeMap<Integer, List<TrackingSpot>>();
        if (spots != null) {
            for (TrackingSpot spot : spots) {
                if (spot == null) {
                    continue;
                }
                List<TrackingSpot> frameSpots = byFrame.get(Integer.valueOf(spot.frame));
                if (frameSpots == null) {
                    frameSpots = new ArrayList<TrackingSpot>();
                    byFrame.put(Integer.valueOf(spot.frame), frameSpots);
                }
                frameSpots.add(spot);
            }
        }
        List<Double> distances = new ArrayList<Double>();
        for (List<TrackingSpot> frameSpots : byFrame.values()) {
            for (int i = 0; i < frameSpots.size(); i++) {
                TrackingSpot spot = frameSpots.get(i);
                double best = Double.POSITIVE_INFINITY;
                for (int j = 0; j < frameSpots.size(); j++) {
                    if (i == j) {
                        continue;
                    }
                    TrackingSpot other = frameSpots.get(j);
                    double dx = spot.x - other.x;
                    double dy = spot.y - other.y;
                    best = Math.min(best, Math.sqrt(dx * dx + dy * dy));
                }
                if (Double.isFinite(best)) {
                    distances.add(Double.valueOf(best));
                }
            }
        }
        double[] out = new double[distances.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = distances.get(i).doubleValue();
        }
        return out;
    }

    private static MetricGroup group(String title, int columns,
                                     Metric... metrics) {
        return new MetricGroup(title, Arrays.asList(metrics), columns);
    }

    private static Metric ratio(Map<String, Double> values, String key,
                                String label, String numeratorKey,
                                String denominatorKey) {
        return ratio(values, key, label, numeratorKey, denominatorKey, true);
    }

    private static Metric ratio(Map<String, Double> values, String key,
                                String label, String numeratorKey,
                                String denominatorKey, boolean available) {
        Double numerator = values.get(numeratorKey);
        Double denominator = values.get(denominatorKey);
        boolean has = available && numerator != null && denominator != null
                && Double.isFinite(numerator.doubleValue())
                && Double.isFinite(denominator.doubleValue())
                && denominator.doubleValue() > 0.0;
        return percentMetric(key, label,
                has ? numerator.doubleValue() : 0.0,
                has ? denominator.doubleValue() : 0.0, has);
    }

    private static Metric complementRatio(Map<String, Double> values, String key,
                                          String label, String totalKey,
                                          String excludedKey) {
        Double total = values.get(totalKey);
        Double excluded = values.get(excludedKey);
        boolean has = total != null && excluded != null
                && Double.isFinite(total.doubleValue())
                && Double.isFinite(excluded.doubleValue())
                && total.doubleValue() > 0.0;
        double numerator = has ? total.doubleValue() - excluded.doubleValue() : 0.0;
        return percentMetric(key, label, numerator,
                has ? total.doubleValue() : 0.0, has);
    }

    private static Metric partToWholeRatio(Map<String, Double> values, String key,
                                           String label, String partKey,
                                           String otherKey) {
        Double part = values.get(partKey);
        Double other = values.get(otherKey);
        boolean has = part != null && other != null
                && Double.isFinite(part.doubleValue())
                && Double.isFinite(other.doubleValue())
                && part.doubleValue() + other.doubleValue() > 0.0;
        double total = has ? part.doubleValue() + other.doubleValue() : 0.0;
        return percentMetric(key, label,
                has ? part.doubleValue() : 0.0, total, has,
                Direction.LOWER, 0.15, 0.40);
    }

    private static Metric percentMetric(String key, String label,
                                        double numerator, double denominator,
                                        boolean has) {
        return percentMetric(key, label, numerator, denominator, has,
                Direction.HIGHER, 0.8, 0.5);
    }

    private static Metric percentMetric(String key, String label,
                                        double numerator, double denominator,
                                        boolean has, Direction direction,
                                        double good, double warn) {
        double value = has ? numerator / denominator : 0.0;
        String detail = has ? String.format(Locale.US, "(%.0f/%.0f)",
                Double.valueOf(numerator), Double.valueOf(denominator)) : null;
        return new Metric(key, label, "", value, direction,
                0.0, 1.0, good, warn, true, has, true, detail);
    }

    private static String ratioDetail(Map<String, Double> values,
                                      String numeratorKey, String denominatorKey) {
        Double numerator = values.get(numeratorKey);
        Double denominator = values.get(denominatorKey);
        if (numerator == null || denominator == null
                || !Double.isFinite(numerator.doubleValue())
                || !Double.isFinite(denominator.doubleValue())
                || denominator.doubleValue() <= 0.0) {
            return null;
        }
        return String.format(Locale.US, "(%.0f/%.0f)",
                numerator, denominator);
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
