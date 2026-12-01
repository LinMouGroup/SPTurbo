package com.spturbo.service;

import com.spturbo.api.DetectionConfig;
import com.spturbo.api.DetectionResult;
import com.spturbo.api.SptLogger;
import com.spturbo.model.SpotDetector;
import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.model.TrackingCsv;

import ij.ImagePlus;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Detection 服务层：调度算法、写出带参数头的 CSV。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DetectionService {

    private DetectionService() {
    }

    public static DetectionResult run(ImagePlus input,
                                      DetectionConfig config,
                                      Path outputDir,
                                      SptLogger logger) throws Exception {
        if (input == null) {
            throw new IllegalArgumentException("Input image is null.");
        }
        if (config == null) {
            throw new IllegalArgumentException("Detection config is null.");
        }
        if (outputDir == null) {
            throw new IllegalArgumentException("Output directory is null.");
        }
        SptLogger log = logger == null ? SptLogger.NO_OP : logger;

        log.log("Detection started: method=" + config.method.label()
                + " sigma=" + config.sigmaMin + ".." + config.sigmaMax
                + " steps=" + config.sigmaSteps
                + " snr=" + config.snrThreshold
                + " nms=" + config.nmsRadius);

        List<Spot> spots = SpotDetector.detect(
                input,
                config.method,
                config.sigmaMin,
                config.sigmaMax,
                config.sigmaSteps,
                config.snrThreshold,
                config.nmsRadius);

        Path csvPath = outputDir.resolve("detected_spots.csv");
        List<String> comments = Arrays.asList(
                "SPTurbo 1.6.0",
                "module=Detection",
                "method=" + config.method.label(),
                "sigma_min_px=" + config.sigmaMin,
                "sigma_max_px=" + config.sigmaMax,
                "sigma_steps=" + config.sigmaSteps,
                "snr_threshold=" + config.snrThreshold,
                "nms_radius_px=" + config.nmsRadius);
        TrackingCsv.writeSpots(csvPath, spots, comments);

        String summary = "Detection finished: " + spots.size()
                + " spot(s) → " + csvPath;
        log.log(summary);
        return new DetectionResult(spots, csvPath, summary);
    }
}
