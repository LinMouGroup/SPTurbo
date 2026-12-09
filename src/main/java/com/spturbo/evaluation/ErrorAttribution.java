package com.spturbo.evaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.spturbo.api.TrackingConfig;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.TrackingProcessor;
import com.spturbo.model.TrackingProcessor.Result;
import com.spturbo.model.TrackingSpot;

/**
 * 误差归因（ablation）：用完美上游输入测量 Tracking 层自身的误差。
 *
 * <p>把 Ground Truth 的可见观测点直接转成 detection spots（零检测误差），
 * 再喂给 Tracking，得到「完美检测」下的指标。与完整链路指标对比，
 * 可分离 Detection 引入的误差与 Tracking 关联引入的误差。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class ErrorAttribution {

    private ErrorAttribution() {
    }

    /**
     * 从 GT 构造完美检测点。
     *
     * @param truth Ground Truth
     * @return 完美检测点列表
     */
    public static List<TrackingSpot> perfectDetections(GroundTruth truth) {
        if (truth == null) {
            throw new IllegalArgumentException("Ground truth is required.");
        }
        List<TrackingSpot> spots = new ArrayList<>();
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            spots.add(new TrackingSpot(o.frame, o.obsXpx, o.obsYpx,
                    o.psfSigmaPx, o.intensity, 0.0, 100.0, 0.0, 0.0,
                    "GroundTruth"));
        }
        return spots;
    }

    /**
     * 对完美检测点执行 Tracking 并评估。
     *
     * @param truth           Ground Truth
     * @param config          Tracking 配置
     * @param matchRadiusPx   评估匹配半径
     * @return ablation 评估结果
     */
    public static EvaluationResult evaluatePerfectUpstream(GroundTruth truth,
            TrackingConfig config, double matchRadiusPx) {
        if (config == null) {
            throw new IllegalArgumentException("Tracking config is required.");
        }
        List<TrackingSpot> spots = perfectDetections(truth);
        Result result = TrackingProcessor.track(
                spots, config.method, config.maxDisplacement,
                config.maxGap, config.minTrackLength);
        EvaluationResult trackingEvaluation =
                TrackingEvaluator.evaluate(result, truth, matchRadiusPx);
        EvaluationResult.Builder builder =
                EvaluationResult.builder("Ablation")
                        .groundTruthAvailable(true);
        for (java.util.Map.Entry<String, Double> e
                : trackingEvaluation.metrics.entrySet()) {
            builder.metric("perfect_upstream_" + e.getKey(),
                    e.getValue().doubleValue());
        }
        builder.metric("perfect_detection_points", spots.size());
        builder.summary(String.format(Locale.US,
                "Ablation: %d perfect detection points → %d tracks, "
                + "%d identity switches",
                spots.size(), result.tracks.size(),
                (long) trackingEvaluation.metric("identity_switches")));
        return builder.build();
    }
}
