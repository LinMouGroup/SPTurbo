package com.spturbo.service;

import com.spturbo.api.SptLogger;
import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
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

        Path dir = detectionCsv.toAbsolutePath().getParent();
        Path truthPath = dir.resolve("simulated_trajectory.csv");
        TrackingMetrics metrics = TrackingMetrics.evaluate(result, truthPath);

        Path tracksPath = dir.resolve("tracked_trajectories.csv");
        Path metricsPath = dir.resolve("tracking_metrics.csv");

        List<String> comments = Arrays.asList(
                "SPTurbo 1.6.0",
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

        List<Track> tracks = result.tracks;
        return new TrackingResult(tracks, metrics, tracksPath, metricsPath, summary);
    }
}
