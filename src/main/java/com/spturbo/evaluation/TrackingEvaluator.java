package com.spturbo.evaluation;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.TrackingMetrics;
import com.spturbo.model.TrackingProcessor.Result;

/**
 * Tracking 分层评估：承接 RMSE / completeness / purity，
 * 并用逐帧一对一匹配区分 identity switch 与 track fragmentation。
 *
 * <p>fragmentation = 同一真值粒子被拆成的不同 track 数 − 1；
 * identity switch = 同一 track 先后跟过的不同真值粒子数 − 1。
 * 两者基于同一个 particle→frame→track 映射，但统计方向相反。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class TrackingEvaluator {

    private TrackingEvaluator() {
    }

    /** 评估所需的核心指标对，供 ablation 复用。 */
    public static final class IdentityMetrics {
        public final int fragmentations;
        public final int identitySwitches;
        public final int gtParticles;
        public final double switchRate;

        private IdentityMetrics(int fragmentations, int identitySwitches,
                int gtParticles) {
            this.fragmentations = fragmentations;
            this.identitySwitches = identitySwitches;
            this.gtParticles = gtParticles;
            this.switchRate = gtParticles == 0
                    ? 0.0 : identitySwitches / (double) gtParticles;
        }
    }

    /** 计算 identity / fragmentation 指标。 */
    public static IdentityMetrics identityMetrics(Result result,
            GroundTruth truth, double matchRadiusPx) {
        Map<Integer, Map<Integer, Integer>> mapping =
                FrameMatcher.particleTrackMap(truth, result.tracks, matchRadiusPx);

        int fragmentations = 0;
        for (Map<Integer, Integer> frames : mapping.values()) {
            List<Integer> uniqueTracks = new ArrayList<Integer>();
            for (Integer trackId : frames.values()) {
                if (!uniqueTracks.contains(trackId)) {
                    uniqueTracks.add(trackId);
                }
            }
            if (!uniqueTracks.isEmpty()) {
                fragmentations += uniqueTracks.size() - 1;
            }
        }

        Map<Integer, List<Integer>> particlesPerTrack =
                new HashMap<Integer, List<Integer>>();
        for (Map.Entry<Integer, Map<Integer, Integer>> particle
                : mapping.entrySet()) {
            for (Integer trackId : particle.getValue().values()) {
                List<Integer> particles = particlesPerTrack.get(trackId);
                if (particles == null) {
                    particles = new ArrayList<Integer>();
                    particlesPerTrack.put(trackId, particles);
                }
                if (!particles.contains(particle.getKey())) {
                    particles.add(particle.getKey());
                }
            }
        }
        int identitySwitches = 0;
        for (List<Integer> particles : particlesPerTrack.values()) {
            if (!particles.isEmpty()) {
                identitySwitches += particles.size() - 1;
            }
        }

        return new IdentityMetrics(fragmentations, identitySwitches,
                mapping.size());
    }

    /** 基于 GT 对象评估 Tracking 结果。 */
    public static EvaluationResult evaluate(Result result, GroundTruth truth,
            double matchRadiusPx) {
        if (result == null || truth == null) {
            throw new IllegalArgumentException("Result and truth are required.");
        }
        if (!(matchRadiusPx > 0.0)) {
            throw new IllegalArgumentException("Match radius must be > 0.");
        }

        IdentityMetrics identity = identityMetrics(result, truth, matchRadiusPx);

        return EvaluationResult.builder("Tracking")
                .groundTruthAvailable(true)
                .metric("gt_particles", identity.gtParticles)
                .metric("identity_switches", identity.identitySwitches)
                .metric("identity_switch_rate", identity.switchRate)
                .metric("track_fragmentations", identity.fragmentations)
                .metric("tracks", result.tracks.size())
                .metric("total_spots", result.totalSpots)
                .metric("filtered_tracks", result.filteredTracks)
                .summary(String.format(Locale.US,
                        "Tracking: %d tracks, %d identity switches, "
                        + "%d fragmentations",
                        result.tracks.size(), identity.identitySwitches,
                        identity.fragmentations))
                .build();
    }

    /** 基于 GT CSV 路径评估。 */
    public static EvaluationResult evaluate(Result result, Path groundTruthCsv,
            double matchRadiusPx) throws IOException {
        if (groundTruthCsv == null) {
            return EvaluationResult.builder("Tracking")
                    .groundTruthAvailable(false)
                    .summary("Tracking: no ground truth provided.")
                    .build();
        }
        return evaluate(result, GroundTruthCsv.read(groundTruthCsv),
                matchRadiusPx);
    }

    /** 把 V1 基础指标合并进 Tracking 评估结果。 */
    public static EvaluationResult withLegacyMetrics(
            EvaluationResult evaluation, TrackingMetrics legacyMetrics) {
        EvaluationResult.Builder builder = EvaluationResult.builder("Tracking")
                .groundTruthAvailable(evaluation.groundTruthAvailable
                        || legacyMetrics.groundTruthAvailable);
        for (Map.Entry<String, Double> e : evaluation.metrics.entrySet()) {
            builder.metric(e.getKey(), e.getValue().doubleValue());
        }
        builder.metric("matched_tracks", legacyMetrics.matchedTracks)
                .metric("unmatched_tracks", legacyMetrics.unmatchedTracks)
                .metric("mean_rmse_px", legacyMetrics.meanRmsePx)
                .metric("completeness", legacyMetrics.completeness)
                .metric("purity", legacyMetrics.purity);
        for (String line : evaluation.summaryLines) {
            builder.summary(line);
        }
        builder.summary(String.format(Locale.US,
                "Tracking V1: matched=%d RMSE=%.4f px completeness=%.3f "
                + "purity=%.3f",
                legacyMetrics.matchedTracks, legacyMetrics.meanRmsePx,
                legacyMetrics.completeness, legacyMetrics.purity));
        return builder.build();
    }
}
