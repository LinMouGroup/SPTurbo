package com.spturbo.service;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DenoiseResult;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;
import com.spturbo.evaluation.DenoiseEvaluator;
import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.DenoiseProcessor;
import com.spturbo.model.FrameProgressSink;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationOutputPaths;

import ij.ImagePlus;
import ij.io.FileSaver;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Denoise 服务层：调度算法、保存结果，并把评估写入 TIFF metadata。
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
                                    String sourceBase) throws Exception {
        return run(input, config, outputDir, logger, sourceBase, null);
    }

    public static DenoiseResult run(ImagePlus input,
                                    DenoiseConfig config,
                                    Path outputDir,
                                    SptLogger logger,
                                    String sourceBase,
                                    ProgressSink sink) throws Exception {
        return run(input, config, outputDir, logger, sourceBase, sink, null);
    }

    /**
     * 执行去噪；有 Ground Truth 时把评估写入结果 TIFF 的 Info metadata。
     *
     * @param groundTruthCsv Ground Truth CSV，可为 null
     */
    public static DenoiseResult run(ImagePlus input,
                                    DenoiseConfig config,
                                    Path outputDir,
                                    SptLogger logger,
                                    String sourceBase,
                                    ProgressSink sink,
                                    Path groundTruthCsv) throws Exception {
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
        ProgressSink out = sink == null
                ? (percent, message) -> log.log(message) : sink;

        out.publish(0, "Denoise started: rollingBall=" + config.rollingBall
                + " radius=" + config.radius
                + " gaussian=" + config.gaussian
                + " sigma=" + config.sigma);

        FrameProgressSink frameSink = (frame, total) ->
                out.publish(0, "Denoising image stack: frame " + frame
                        + " of " + total);
        ImagePlus output = DenoiseProcessor.denoise(
                input,
                config.rollingBall,
                config.radius,
                config.gaussian,
                config.sigma,
                frameSink);

        EvaluationResult evaluation = null;
        if (groundTruthCsv != null && Files.isRegularFile(groundTruthCsv)) {
            GroundTruth truth = GroundTruthCsv.read(groundTruthCsv);
            evaluation = DenoiseEvaluator.evaluate(
                    input, output, truth, truth.pixelSizeNm);
            for (String line : evaluation.summaryLines) {
                out.publish(0, "Denoise evaluation: " + line);
            }
        }

        if (evaluation != null) {
            output.setProperty(EvaluationHeaderSupport.TIFF_METADATA_KEY,
                    EvaluationHeaderSupport.metadata(
                            "Denoise", input.getTitle(), evaluation));
        }

        String base = sourceBase == null || sourceBase.trim().isEmpty()
                ? SimulationOutputPaths.sourceBaseForDenoise(input.getTitle())
                : SimulationOutputPaths.sourceBaseForDenoise(sourceBase);
        Path tiffPath = outputDir.resolve(
                SimulationOutputPaths.denoisedTiffName(base));
        out.publish(0, "Saving denoised TIFF: " + tiffPath);
        if (!new FileSaver(output).saveAsTiff(tiffPath.toString())) {
            throw new IllegalStateException(
                    "Failed to save denoised TIFF: " + tiffPath);
        }
        out.publish(0, "Evaluation embedded in denoised TIFF metadata.");

        String summary = "Denoise finished: " + output.getStack().getSize()
                + " frame(s) → " + tiffPath;
        out.publish(0, summary);
        return new DenoiseResult(output, tiffPath, summary, evaluation);
    }
}
