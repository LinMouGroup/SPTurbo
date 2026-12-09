package com.spturbo.benchmark;

import java.util.LinkedHashMap;
import java.util.Map;

import com.spturbo.evaluation.EvaluationResult;

/**
 * 单个基准场景的三段流水线评估结果。
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class BenchmarkResult {

    public final String scenarioId;
    public final BenchmarkLevel level;
    public final boolean holdout;
    public final long seed;
    public final EvaluationResult denoise;
    public final EvaluationResult detection;
    public final EvaluationResult tracking;
    public final EvaluationResult ablation;

    BenchmarkResult(BenchmarkScenario scenario, EvaluationResult denoise,
            EvaluationResult detection, EvaluationResult tracking,
            EvaluationResult ablation) {
        if (scenario == null || denoise == null || detection == null
                || tracking == null || ablation == null) {
            throw new IllegalArgumentException("All evaluation results are required.");
        }
        this.scenarioId = scenario.id;
        this.level = scenario.level;
        this.holdout = scenario.holdout;
        this.seed = scenario.seed;
        this.denoise = denoise;
        this.detection = detection;
        this.tracking = tracking;
        this.ablation = ablation;
    }

    /** 以模块名前缀拍平指标，供快照与能力矩阵共用。 */
    public Map<String, Double> metrics() {
        Map<String, Double> flat = new LinkedHashMap<String, Double>();
        addAll(flat, "denoise", denoise);
        addAll(flat, "detection", detection);
        addAll(flat, "tracking", tracking);
        addAll(flat, "ablation", ablation);
        return flat;
    }

    /** 读取带模块前缀的指标，缺失返回 0。 */
    public double metric(String prefixedName) {
        Double value = metrics().get(prefixedName);
        return value == null ? 0.0 : value.doubleValue();
    }

    private static void addAll(Map<String, Double> target, String prefix,
            EvaluationResult result) {
        for (Map.Entry<String, Double> e : result.metrics.entrySet()) {
            target.put(prefix + "." + e.getKey(), e.getValue());
        }
    }
}
