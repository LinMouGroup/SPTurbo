package com.spturbo.api;

import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.SpotDetector.Spot;

import java.nio.file.Path;
import java.util.List;

/**
 * Detection Service 执行结果。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DetectionResult {

    public final List<Spot> spots;
    public final Path csvPath;
    public final String summary;
    public final EvaluationResult evaluation;
    public final Path evaluationPath;

    public DetectionResult(List<Spot> spots, Path csvPath, String summary) {
        this(spots, csvPath, summary, null, null);
    }

    public DetectionResult(List<Spot> spots, Path csvPath, String summary,
            EvaluationResult evaluation, Path evaluationPath) {
        this.spots = spots;
        this.csvPath = csvPath;
        this.summary = summary;
        this.evaluation = evaluation;
        this.evaluationPath = evaluationPath;
    }
}
