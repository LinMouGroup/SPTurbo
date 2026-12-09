package com.spturbo.service;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DenoiseResult;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;
import com.spturbo.evaluation.DenoiseEvaluator;
import com.spturbo.evaluation.EvaluationCsv;
import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.DenoiseProcessor;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.FrameProgressSink;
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
     * 执行去噪，并在提供 Ground Truth 时输出分层评估 CSV。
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

        String base = sourceBase == null || sourceBase.trim().isEmpty()
                ? SimulationOutputPaths.sourceBaseForDenoise(input.getTitle())
                : SimulationOutputPaths.sourceBaseForDenoise(sourceBase);
        Path tiffPath = outputDir.resolve(
                SimulationOutputPaths.denoisedTiffName(base));
        out.publish(0, "Saving denoised TIFF: " + tiffPath);
        if (!new FileSaver(output).saveAsTiff(tiffPath.toString())) {
            throw new IllegalStateException("Failed to save denoised TIFF: " + tiffPath);
        }

        EvaluationResult evaluation = null;
        Path evaluationPath = null;
        if (groundTruthCsv != null
                && java.nio.file.Files.isRegularFile(groundTruthCsv)) {
            GroundTruth truth = GroundTruthCsv.read(groundTruthCsv);
            evaluation = DenoiseEvaluator.evaluate(
                    input, output, truth, truth.pixelSizeNm);
            evaluationPath = outputDir.resolve(
                    SimulationOutputPaths.evaluationCsvName(base));
            EvaluationCsv.write(evaluationPath, evaluation,
                    java.util.Arrays.asList(
                            "module=Denoise",
                            "source=" + input.getTitle()));
            for (String line : evaluation.summaryLines) {
                out.publish(0, line);
            }
            out.publish(0, "Evaluation → " + evaluationPath);
        }

        String summary = "Denoise finished: " + output.getStack().getSize()
                + " frame(s) → " + tiffPath;
        out.publish(0, summary);
        return new DenoiseResult(output, tiffPath, summary,
                evaluation, evaluationPath);
    }
}
