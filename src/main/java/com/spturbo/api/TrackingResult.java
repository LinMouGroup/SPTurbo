package com.spturbo.api;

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

    public TrackingResult(List<Track> tracks, TrackingMetrics metrics,
                          Path tracksPath, Path metricsPath, String summary) {
        this.tracks = tracks;
        this.metrics = metrics;
        this.tracksPath = tracksPath;
        this.metricsPath = metricsPath;
        this.summary = summary;
    }
}
