package com.spturbo.evaluation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 分层评估的通用结果载体。
 *
 * <p>指标以有序 Map 保存，key 为英文列名；摘要行为人类可读的英文日志。
 * 所有评估器共享此结构，便于统一写 evaluation CSV。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class EvaluationResult {

    /** 评估模块名，如 Denoise / Detection / Tracking / Ablation */
    public final String module;
    /** 是否基于 Ground Truth 评估 */
    public final boolean groundTruthAvailable;
    /** 有序指标表 */
    public final Map<String, Double> metrics;
    /** 英文摘要行 */
    public final List<String> summaryLines;

    private EvaluationResult(String module, boolean groundTruthAvailable,
            Map<String, Double> metrics, List<String> summaryLines) {
        this.module = module;
        this.groundTruthAvailable = groundTruthAvailable;
        this.metrics = Collections.unmodifiableMap(
                new LinkedHashMap<String, Double>(metrics));
        this.summaryLines = Collections.unmodifiableList(summaryLines);
    }

    /** 创建构造器。 */
    public static Builder builder(String module) {
        return new Builder(module);
    }

    /** 结果构造器。 */
    public static final class Builder {
        private final String module;
        private final Map<String, Double> metrics =
                new LinkedHashMap<String, Double>();
        private final List<String> summaryLines =
                new java.util.ArrayList<String>();
        private boolean groundTruthAvailable;

        private Builder(String module) {
            this.module = module;
        }

        public Builder metric(String name, double value) {
            metrics.put(name, Double.valueOf(value));
            return this;
        }

        public Builder summary(String line) {
            summaryLines.add(line);
            return this;
        }

        public Builder groundTruthAvailable(boolean value) {
            this.groundTruthAvailable = value;
            return this;
        }

        public EvaluationResult build() {
            if (module == null || module.trim().isEmpty()) {
                throw new IllegalArgumentException("Module is required.");
            }
            return new EvaluationResult(module, groundTruthAvailable,
                    metrics, summaryLines);
        }
    }

    /** 返回某指标值，缺失时返回 0。 */
    public double metric(String name) {
        Double value = metrics.get(name);
        return value == null ? 0.0 : value.doubleValue();
    }
}
