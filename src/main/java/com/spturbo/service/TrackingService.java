package com.spturbo.service;

import com.spturbo.api.SptLogger;
import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
import com.spturbo.evaluation.ErrorAttribution;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tracking 服务层：读取 Detection CSV、执行关联，并把轨迹和指标写入单个
 * {@code -tracks.csv}；指标以 {@code #} 注释头形式嵌入。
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

    /** 执行 Tracking；有 Ground Truth 时把评估与误差归因一并写入注释头。 */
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
                ? SimulationOutputPaths.sourceBaseForTrackingInput(detectionCsv)
                : SimulationOutputPaths.sourceBaseForTrackingInput(sourceBase);
        Path dir = detectionCsv.toAbsolutePath().getParent();
        Path truthPath = dir.resolve(SimulationOutputPaths.truthCsvName(base));
        TrackingMetrics metrics = TrackingMetrics.evaluate(result, truthPath);

        EvaluationResult evaluation = null;
        EvaluationResult ablation = null;
        Path effectiveTruth = groundTruthCsv != null
                && Files.isRegularFile(groundTruthCsv)
                ? groundTruthCsv : truthPath;
        if (Files.isRegularFile(effectiveTruth)) {
            GroundTruth truth = GroundTruthCsv.read(effectiveTruth);
            EvaluationResult trackingBase = TrackingEvaluator.evaluate(
                    result, truth, config.maxDisplacement);
            evaluation = TrackingEvaluator.withLegacyMetrics(
                    trackingBase, metrics);
            ablation = ErrorAttribution.evaluate(
                    truth, result, config, config.maxDisplacement);

            for (String line : evaluation.summaryLines) {
                log.log("Tracking evaluation: " + line);
            }
            for (String line : ablation.summaryLines) {
                log.log("Error attribution: " + line);
            }
        }

        Path tracksPath = dir.resolve(
                SimulationOutputPaths.tracksCsvName(base));
        List<String> comments = new ArrayList<String>(Arrays.asList(
                "SPTurbo " + TrackingCsv.VERSION,
                "module=Tracking",
                "source=" + detectionCsv.getFileName().toString(),
                "linker=" + config.method,
                "max_displacement_px=" + config.maxDisplacement,
                "max_gap_frames=" + config.maxGap,
                "min_track_length=" + config.minTrackLength));
        comments.addAll(TrackingReportSupport.buildComments(
                metrics, evaluation, ablation));
        TrackingCsv.writeTracks(tracksPath, result.tracks, comments);

        String summary = "Tracking finished: " + result.tracks.size()
                + " track(s), " + result.filteredTracks
                + " filtered, groundTruth="
                + (metrics.groundTruthAvailable ? "yes" : "no");
        log.log(summary);
        log.log("Tracks → " + tracksPath);
        log.log("Metrics and evaluation embedded in tracks CSV header.");

        List<Track> tracks = result.tracks;
        return new TrackingResult(tracks, metrics, tracksPath, summary,
                evaluation, ablation);
    }
}
