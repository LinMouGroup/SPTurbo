package com.spturbo.gui;

import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingCsv;
import com.spturbo.service.EvaluationHeaderSupport;
import com.spturbo.service.TrackingReportSupport;

import ij.ImagePlus;
import ij.ImageStack;
import ij.io.Opener;
import ij.process.ImageProcessor;

import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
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
        public final boolean percent;
        public final String detail;
        public final boolean signed;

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
    /** 重建的误差事件；无 GT 时为空列表。 */
    public final List<TrackingErrorEvents.Event> trackingEvents;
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
                            List<TrackingErrorEvents.Event> trackingEvents) {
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
        this.trackingEvents = Collections.unmodifiableList(trackingEvents);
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

        List<TrackingErrorEvents.Event> trackingEvents =
                new ArrayList<TrackingErrorEvents.Event>();
        try {
            String base = SimulationOutputPaths.sourceBaseForTracks(tracksCsv);
            Path truthCsv = tracksCsv.toAbsolutePath().getParent().resolve(
                    SimulationOutputPaths.truthCsvName(base));
            if (Files.isRegularFile(truthCsv)) {
                GroundTruth truth = GroundTruthCsv.read(truthCsv);
                trackingEvents = TrackingErrorEvents.compute(
                        truth, tracks, maxDisplacement);
            }
        } catch (Exception ignored) {
            // GT 缺失或格式不匹配时，误差事件图留空，不影响其他指标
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
                trackingEvents);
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
                    0.0, 1.0, 0.05, 0.25, gt));
        }

        return new ReportChartData("Detection", detectionCsv, gt,
                Arrays.asList(new MetricGroup("Key evaluation metrics",
                        primary, 4)),
                Collections.<Metric>emptyList(), supporting,
                Collections.<Metric>emptyList(),
                Collections.<Track>emptyList(), null, 0.5, Double.NaN,
                Collections.<TrackingErrorEvents.Event>emptyList());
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
                0.0, 1.0, 0.8, 0.5, gt));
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
                Collections.<TrackingErrorEvents.Event>emptyList());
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
        return metric(values, key, label, unit, Direction.HIGHER,
                min, max, good, warn, true, available);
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
