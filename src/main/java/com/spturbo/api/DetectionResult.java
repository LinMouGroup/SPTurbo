package com.spturbo.api;

import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.SpotDetector.Spot;

import java.nio.file.Path;
import java.util.List;

/**
 * Detection Service 执行结果。
 *
 * <p>Detection 只写出一个 {@code -detection.csv}；评估以 {@code #} 注释头嵌入。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DetectionResult {

    public final List<Spot> spots;
    public final Path csvPath;
    public final String summary;
    public final EvaluationResult evaluation;

    public DetectionResult(List<Spot> spots, Path csvPath, String summary) {
        this(spots, csvPath, summary, null);
    }

    public DetectionResult(List<Spot> spots, Path csvPath, String summary,
                           EvaluationResult evaluation) {
        this.spots = spots;
        this.csvPath = csvPath;
        this.summary = summary;
        this.evaluation = evaluation;
    }
}
