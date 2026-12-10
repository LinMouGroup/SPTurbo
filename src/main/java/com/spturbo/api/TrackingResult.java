package com.spturbo.api;

import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingMetrics;

import java.nio.file.Path;
import java.util.List;

/**
 * Tracking Service 执行结果。
 *
 * <p>Tracking 只写出一个 {@code -tracks.csv}；metrics / evaluation / ablation
 * 以 {@code #} 注释头嵌入其中，同时保留在结果对象里供 GUI 显示。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class TrackingResult {

    public final List<Track> tracks;
    public final TrackingMetrics metrics;
    public final Path tracksPath;
    public final String summary;
    public final EvaluationResult evaluation;
    public final EvaluationResult ablation;

    public TrackingResult(List<Track> tracks, TrackingMetrics metrics,
                          Path tracksPath, String summary) {
        this(tracks, metrics, tracksPath, summary, null, null);
    }

    public TrackingResult(List<Track> tracks, TrackingMetrics metrics,
                          Path tracksPath, String summary,
                          EvaluationResult evaluation,
                          EvaluationResult ablation) {
        this.tracks = tracks;
        this.metrics = metrics;
        this.tracksPath = tracksPath;
        this.summary = summary;
        this.evaluation = evaluation;
        this.ablation = ablation;
    }
}
