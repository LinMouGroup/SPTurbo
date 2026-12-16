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

    /**
     * 评估所需的核心指标对，供 ablation 复用。
     *
     * <p>{@code gtParticles} 只统计至少有一帧在匹配半径内匹配到 track 的
     * GT 粒子数（即 {@code gt_particles_matched}），未匹配的可见粒子不计入；
     * 同时作为 {@code identity_switch_rate} 的分母。</p>
     */
    public static final class IdentityMetrics {
        public final int fragmentations;
        public final int fragmentedParticles;
        public final int identitySwitches;
        public final int gtParticles;
        public final double switchRate;

        private IdentityMetrics(int fragmentations, int fragmentedParticles,
                int identitySwitches, int gtParticles) {
            this.fragmentations = fragmentations;
            this.fragmentedParticles = fragmentedParticles;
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
        int fragmentedParticles = 0;
        for (Map<Integer, Integer> frames : mapping.values()) {
            List<Integer> uniqueTracks = new ArrayList<Integer>();
            for (Integer trackId : frames.values()) {
                if (!uniqueTracks.contains(trackId)) {
                    uniqueTracks.add(trackId);
                }
            }
            if (!uniqueTracks.isEmpty()) {
                fragmentations += uniqueTracks.size() - 1;
                if (uniqueTracks.size() > 1) {
                    fragmentedParticles++;
                }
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

        int matchedParticles = 0;
        for (Map<Integer, Integer> frames : mapping.values()) {
            if (!frames.isEmpty()) {
                matchedParticles++;
            }
        }

        return new IdentityMetrics(fragmentations, fragmentedParticles,
                identitySwitches, matchedParticles);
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
                .metric("gt_particles_matched", identity.gtParticles)
                .metric("gt_particles_fragmented", identity.fragmentedParticles)
                .metric("identity_switches", identity.identitySwitches)
                .metric("identity_switch_rate", identity.switchRate)
                .metric("track_fragmentations", identity.fragmentations)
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

    /**
     * 把 Tracking V1 匹配指标与 identity 连续性指标合并为统一的
     * Evaluation 指标集合；每个指标只保留一个 canonical key。
     */
    public static EvaluationResult unify(TrackingMetrics metrics,
                                         EvaluationResult identity) {
        if (metrics == null) {
            throw new IllegalArgumentException("Tracking metrics are required.");
        }
        EvaluationResult.Builder builder = EvaluationResult.builder("Tracking")
                .groundTruthAvailable(metrics.groundTruthAvailable
                        || (identity != null && identity.groundTruthAvailable));
        builder.metric("gt_particles_visible", metrics.gtParticles);
        if (identity != null) {
            builder.metric("gt_particles_matched",
                    identity.metric("gt_particles_matched"))
                    .metric("gt_particles_fragmented",
                            identity.metric("gt_particles_fragmented"));
        }
        builder.metric("gt_frames_covered", metrics.coveredFrames)
                .metric("gt_frames_visible", metrics.totalGtFrames);
        builder.metric("completeness", metrics.completeness)
                .metric("purity", metrics.purity)
                .metric("mean_rmse_px", metrics.meanRmsePx);
        if (identity != null) {
            builder.metric("identity_switch_rate",
                            identity.metric("identity_switch_rate"))
                    .metric("identity_switches",
                            identity.metric("identity_switches"))
                    .metric("track_fragmentations",
                            identity.metric("track_fragmentations"));
            for (String line : identity.summaryLines) {
                builder.summary(line);
            }
        }
        builder.metric("matched_tracks", metrics.matchedTracks)
                .metric("matched_track_points", metrics.matchedTrackPoints)
                .metric("unmatched_tracks", metrics.unmatchedTracks)
                .metric("total_spots", metrics.totalSpots)
                .metric("accepted_tracks", metrics.acceptedTracks)
                .metric("filtered_tracks", metrics.filteredTracks)
                .metric("mean_track_length", metrics.meanTrackLength);
        builder.summary(String.format(Locale.US,
                "Tracking V1: matched=%d RMSE=%.4f px completeness=%.3f "
                + "purity=%.3f",
                metrics.matchedTracks, metrics.meanRmsePx,
                metrics.completeness, metrics.purity));
        return builder.build();
    }
}
