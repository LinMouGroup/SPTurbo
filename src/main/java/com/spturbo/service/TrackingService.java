package com.spturbo.service;

import com.spturbo.api.SptLogger;
import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
import com.spturbo.evaluation.ErrorAttribution;
import com.spturbo.evaluation.EvaluationCsv;
import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.evaluation.TrackingEvaluator;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingCsv;
import com.spturbo.model.TrackingMetrics;
import com.spturbo.model.TrackingProcessor;
import com.spturbo.model.TrackingProcessor.Result;
import com.spturbo.model.TrackingSpot;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Tracking 服务层：读取 Detection CSV、执行关联、写出轨迹和指标。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class TrackingService {

    private TrackingService() {
    }

    public static TrackingResult run(Path detectionCsv,
                                     TrackingConfig config,
                                     SptLogger logger) throws Exception {
        return run(detectionCsv, config, logger, null);
    }

    public static TrackingResult run(Path detectionCsv,
                                     TrackingConfig config,
                                     SptLogger logger,
                                     String sourceBase) throws Exception {
        return run(detectionCsv, config, logger, sourceBase, null);
    }

    /** 执行 Tracking，并在提供 Ground Truth 时输出分层评估与误差归因。 */
    public static TrackingResult run(Path detectionCsv,
                                     TrackingConfig config,
                                     SptLogger logger,
                                     String sourceBase,
                                     Path groundTruthCsv) throws Exception {
        if (detectionCsv == null) {
            throw new IllegalArgumentException("Detection CSV is null.");
        }
        if (config == null) {
            throw new IllegalArgumentException("Tracking config is null.");
        }
        SptLogger log = logger == null ? SptLogger.NO_OP : logger;

        log.log("Tracking started: source=" + detectionCsv
                + " linker=" + config.method
                + " maxDisplacement=" + config.maxDisplacement
                + " maxGap=" + config.maxGap
                + " minTrackLength=" + config.minTrackLength);

        List<TrackingSpot> spots = TrackingCsv.readSpots(detectionCsv);
        Result result = TrackingProcessor.track(
                spots, config.method, config.maxDisplacement,
                config.maxGap, config.minTrackLength);

        String base = sourceBase == null || sourceBase.trim().isEmpty()
                ? SimulationOutputPaths.sourceBaseForTracking(
                        detectionCsv.getFileName().toString())
                : SimulationOutputPaths.sourceBaseForTracking(sourceBase);
        Path dir = detectionCsv.toAbsolutePath().getParent();
        Path truthPath = dir.resolve(SimulationOutputPaths.truthCsvName(base));
        TrackingMetrics metrics = TrackingMetrics.evaluate(result, truthPath);

        Path tracksPath = dir.resolve(
                SimulationOutputPaths.tracksCsvName(base));
        Path metricsPath = dir.resolve(
                SimulationOutputPaths.metricsCsvName(base));

        List<String> comments = Arrays.asList(
                "SPTurbo " + TrackingCsv.VERSION,
                "module=Tracking",
                "source=" + detectionCsv.getFileName().toString(),
                "linker=" + config.method,
                "max_displacement_px=" + config.maxDisplacement,
                "max_gap_frames=" + config.maxGap,
                "min_track_length=" + config.minTrackLength);
        TrackingCsv.writeTracks(tracksPath, result.tracks, comments);
        TrackingCsv.writeMetrics(metricsPath, metrics, comments);

        String summary = "Tracking finished: " + result.tracks.size()
                + " track(s), " + result.filteredTracks
                + " filtered, groundTruth="
                + (metrics.groundTruthAvailable ? "yes" : "no");
        log.log(summary);
        log.log("Tracks → " + tracksPath);
        log.log("Metrics → " + metricsPath);

        EvaluationResult evaluation = null;
        Path evaluationPath = null;
        Path effectiveTruth = groundTruthCsv != null
                && java.nio.file.Files.isRegularFile(groundTruthCsv)
                ? groundTruthCsv : truthPath;
        if (java.nio.file.Files.isRegularFile(effectiveTruth)) {
            GroundTruth truth = GroundTruthCsv.read(effectiveTruth);
            EvaluationResult trackingBase = TrackingEvaluator.evaluate(
                    result, truth, config.maxDisplacement);
            evaluation = TrackingEvaluator.withLegacyMetrics(
                    trackingBase, metrics);
            EvaluationResult ablation = ErrorAttribution.evaluatePerfectUpstream(
                    truth, config, config.maxDisplacement);
            for (java.util.Map.Entry<String, Double> e
                    : ablation.metrics.entrySet()) {
                evaluation = appendMetric(evaluation,
                        e.getKey(), e.getValue().doubleValue());
            }
            evaluationPath = dir.resolve(
                    SimulationOutputPaths.evaluationCsvName(base));
            EvaluationCsv.write(evaluationPath, evaluation,
                    java.util.Arrays.asList(
                            "module=Tracking",
                            "source=" + detectionCsv.getFileName().toString()));
            for (String line : evaluation.summaryLines) {
                log.log(line);
            }
            for (String line : ablation.summaryLines) {
                log.log(line);
            }
            log.log("Evaluation → " + evaluationPath);
        }

        List<Track> tracks = result.tracks;
        return new TrackingResult(tracks, metrics, tracksPath, metricsPath,
                summary, evaluation, evaluationPath);
    }

    private static EvaluationResult appendMetric(EvaluationResult source,
            String name, double value) {
        EvaluationResult.Builder builder =
                EvaluationResult.builder(source.module)
                        .groundTruthAvailable(source.groundTruthAvailable);
        for (java.util.Map.Entry<String, Double> e : source.metrics.entrySet()) {
            builder.metric(e.getKey(), e.getValue().doubleValue());
        }
        builder.metric(name, value);
        for (String line : source.summaryLines) {
            builder.summary(line);
        }
        return builder.build();
    }
}
