package com.spturbo.api;

import com.spturbo.evaluation.EvaluationResult;

import ij.ImagePlus;

import java.nio.file.Path;

/**
 * Denoise Service 执行结果。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DenoiseResult {

    public final ImagePlus image;
    public final Path outputPath;
    public final String summary;
    public final EvaluationResult evaluation;
    public final Path evaluationPath;

    public DenoiseResult(ImagePlus image, Path outputPath, String summary) {
        this(image, outputPath, summary, null, null);
    }

    public DenoiseResult(ImagePlus image, Path outputPath, String summary,
            EvaluationResult evaluation, Path evaluationPath) {
        this.image = image;
        this.outputPath = outputPath;
        this.summary = summary;
        this.evaluation = evaluation;
        this.evaluationPath = evaluationPath;
    }
}
