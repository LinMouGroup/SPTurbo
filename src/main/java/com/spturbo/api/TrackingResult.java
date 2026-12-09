package com.spturbo.api;

import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingMetrics;

import java.nio.file.Path;
import java.util.List;

/**
 * Tracking Service 执行结果。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class TrackingResult {

    public final List<Track> tracks;
    public final TrackingMetrics metrics;
    public final Path tracksPath;
    public final Path metricsPath;
    public final String summary;
    public final EvaluationResult evaluation;
    public final Path evaluationPath;
    public final EvaluationResult ablation;
    public final Path ablationPath;

    public TrackingResult(List<Track> tracks, TrackingMetrics metrics,
                          Path tracksPath, Path metricsPath, String summary) {
        this(tracks, metrics, tracksPath, metricsPath, summary,
                null, null, null, null);
    }

    public TrackingResult(List<Track> tracks, TrackingMetrics metrics,
                          Path tracksPath, Path metricsPath, String summary,
                          EvaluationResult evaluation, Path evaluationPath) {
        this(tracks, metrics, tracksPath, metricsPath, summary,
                evaluation, evaluationPath, null, null);
    }

    public TrackingResult(List<Track> tracks, TrackingMetrics metrics,
                          Path tracksPath, Path metricsPath, String summary,
                          EvaluationResult evaluation, Path evaluationPath,
                          EvaluationResult ablation, Path ablationPath) {
        this.tracks = tracks;
        this.metrics = metrics;
        this.tracksPath = tracksPath;
        this.metricsPath = metricsPath;
        this.summary = summary;
        this.evaluation = evaluation;
        this.evaluationPath = evaluationPath;
        this.ablation = ablation;
        this.ablationPath = ablationPath;
    }
}
