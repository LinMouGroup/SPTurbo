package com.spturbo.service;

import com.spturbo.api.DetectionConfig;
import com.spturbo.api.DetectionResult;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;
import com.spturbo.evaluation.DetectionEvaluator;
import com.spturbo.evaluation.EvaluationCsv;
import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.FrameProgressSink;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationOutputPaths;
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
        return run(input, config, outputDir, logger, null);
    }

    public static DetectionResult run(ImagePlus input,
                                      DetectionConfig config,
                                      Path outputDir,
                                      SptLogger logger,
                                      String sourceBase) throws Exception {
        return run(input, config, outputDir, logger, sourceBase, null);
    }

    public static DetectionResult run(ImagePlus input,
                                      DetectionConfig config,
                                      Path outputDir,
                                      SptLogger logger,
                                      String sourceBase,
                                      ProgressSink sink) throws Exception {
        return run(input, config, outputDir, logger, sourceBase, sink, null);
    }

    /** 执行检测，并在提供 Ground Truth 时输出分层评估 CSV。 */
    public static DetectionResult run(ImagePlus input,
                                      DetectionConfig config,
                                      Path outputDir,
                                      SptLogger logger,
                                      String sourceBase,
                                      ProgressSink sink,
                                      Path groundTruthCsv) throws Exception {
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
        ProgressSink out = sink == null
                ? (percent, message) -> log.log(message) : sink;

        out.publish(0, "Detection started: method=" + config.method.label()
                + " sigma=" + config.sigmaMin + ".." + config.sigmaMax
                + " steps=" + config.sigmaSteps
                + " snr=" + config.snrThreshold
                + " nms=" + config.nmsRadius);

        FrameProgressSink frameSink = (frame, total) ->
                out.publish(0, "Detecting spots: frame " + frame
                        + " of " + total);
        List<Spot> spots = SpotDetector.detect(
                input,
                config.method,
                config.sigmaMin,
                config.sigmaMax,
                config.sigmaSteps,
                config.snrThreshold,
                config.nmsRadius,
                frameSink);

        String base = sourceBase == null || sourceBase.trim().isEmpty()
                ? SimulationOutputPaths.sourceBaseForDetection(input.getTitle())
                : SimulationOutputPaths.sourceBaseForDetection(sourceBase);
        Path csvPath = outputDir.resolve(
                SimulationOutputPaths.detectionCsvName(base));
        List<String> comments = Arrays.asList(
                "SPTurbo " + TrackingCsv.VERSION,
                "module=Detection",
                "method=" + config.method.label(),
                "sigma_min_px=" + config.sigmaMin,
                "sigma_max_px=" + config.sigmaMax,
                "sigma_steps=" + config.sigmaSteps,
                "snr_threshold=" + config.snrThreshold,
                "nms_radius_px=" + config.nmsRadius);
        out.publish(0, "Writing detection CSV: " + csvPath);
        TrackingCsv.writeSpots(csvPath, spots, comments);

        EvaluationResult evaluation = null;
        Path evaluationPath = null;
        if (groundTruthCsv != null
                && java.nio.file.Files.isRegularFile(groundTruthCsv)) {
            GroundTruth truth = GroundTruthCsv.read(groundTruthCsv);
            evaluation = DetectionEvaluator.evaluate(
                    spots, truth, config.nmsRadius);
            evaluationPath = outputDir.resolve(
                    SimulationOutputPaths.evaluationCsvName(base));
            EvaluationCsv.write(evaluationPath, evaluation,
                    java.util.Arrays.asList(
                            "module=Detection",
                            "source=" + input.getTitle()));
            for (String line : evaluation.summaryLines) {
                out.publish(0, line);
            }
            out.publish(0, "Evaluation → " + evaluationPath);
        }

        String summary = "Detection finished: " + spots.size()
                + " spot(s) → " + csvPath;
        out.publish(0, summary);
        return new DetectionResult(spots, csvPath, summary,
                evaluation, evaluationPath);
    }
}
