package com.spturbo.service;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DenoiseResult;
import com.spturbo.api.SptLogger;
import com.spturbo.model.DenoiseProcessor;
import com.spturbo.model.SimulationOutputPaths;

import ij.ImagePlus;
import ij.io.FileSaver;

import java.nio.file.Path;

/**
 * Denoise 服务层：调度算法、保存结果、输出日志。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DenoiseService {

    private DenoiseService() {
    }

    public static DenoiseResult run(ImagePlus input,
                                    DenoiseConfig config,
                                    Path outputDir,
                                    SptLogger logger) throws Exception {
        return run(input, config, outputDir, logger, null);
    }

    public static DenoiseResult run(ImagePlus input,
                                    DenoiseConfig config,
                                    Path outputDir,
                                    SptLogger logger,
                                    String runId) throws Exception {
        if (input == null) {
            throw new IllegalArgumentException("Input image is null.");
        }
        if (config == null) {
            throw new IllegalArgumentException("Denoise config is null.");
        }
        if (outputDir == null) {
            throw new IllegalArgumentException("Output directory is null.");
        }
        SptLogger log = logger == null ? SptLogger.NO_OP : logger;

        log.log("Denoise started: rollingBall=" + config.rollingBall
                + " radius=" + config.radius
                + " gaussian=" + config.gaussian
                + " sigma=" + config.sigma);

        ImagePlus output = DenoiseProcessor.denoise(
                input,
                config.rollingBall,
                config.radius,
                config.lightBackground,
                config.useParaboloid,
                config.gaussian,
                config.sigma);

        String fileName = runId == null || runId.trim().isEmpty()
                ? "denoised_" + stripExtension(input.getTitle()) + ".tif"
                : SimulationOutputPaths.denoisedTiffName(runId);
        Path tiffPath = outputDir.resolve(fileName);
        if (!new FileSaver(output).saveAsTiff(tiffPath.toString())) {
            throw new IllegalStateException("Failed to save denoised TIFF: " + tiffPath);
        }

        String summary = "Denoise finished: " + output.getStack().getSize()
                + " frame(s) → " + tiffPath;
        log.log(summary);
        return new DenoiseResult(output, tiffPath, summary);
    }

    private static String stripExtension(String title) {
        int dot = title.lastIndexOf('.');
        if (dot > 0) {
            return title.substring(0, dot);
        }
        return title;
    }
}
