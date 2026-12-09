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
import com.spturbo.model.Track;
import com.spturbo.model.TrackingMetrics;
import com.spturbo.model.TrackingProcessor.Result;

/**
 * Tracking 分层评估：承接 RMSE / completeness / purity，
 * 并补充 identity switch 与 track fragmentation。
 *
 * <p>新指标基于「每个真值粒子在哪条 track 上出现」的对应关系：
 * identity switch 为同一粒子在不同帧归属 track 发生变化的次数；
 * fragmentation 为真值轨道被拆成多段 tracks 的额外段数。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class TrackingEvaluator {

    private TrackingEvaluator() {
    }

    /**
     * 基于 GT 对象评估 Tracking 结果。
     *
     * @param result         Tracking 结果
     * @param truth          Ground Truth
     * @param matchRadiusPx  真值点与检测点匹配半径（像素）
     * @return 评估结果
     */
    public static EvaluationResult evaluate(Result result, GroundTruth truth,
            double matchRadiusPx) {
        if (result == null || truth == null) {
            throw new IllegalArgumentException("Result and truth are required.");
        }
        if (!(matchRadiusPx > 0.0)) {
            throw new IllegalArgumentException("Match radius must be > 0.");
        }

        Map<Integer, Map<Integer, double[]>> truthByParticle =
                new HashMap<Integer, Map<Integer, double[]>>();
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            Map<Integer, double[]> frames = truthByParticle.get(o.particleIndex);
            if (frames == null) {
                frames = new HashMap<Integer, double[]>();
                truthByParticle.put(o.particleIndex, frames);
            }
            frames.put(o.frame, new double[]{o.obsXpx, o.obsYpx});
        }

        int identitySwitches = 0;
        int fragmentations = 0;
        Map<Integer, List<Integer>> sequences = new HashMap<>();

        for (Map.Entry<Integer, Map<Integer, double[]>> particle
                : truthByParticle.entrySet()) {
            List<Integer> trackIds = new ArrayList<Integer>();
            for (Map.Entry<Integer, double[]> gtFrame : particle.getValue().entrySet()) {
                int bestTrack = -1;
                double bestDistance = matchRadiusPx;
                for (Track track : result.tracks) {
                    for (Track.Point point : track.points()) {
                        if (point.spot.frame != gtFrame.getKey().intValue()) {
                            continue;
                        }
                        double dx = point.spot.x - gtFrame.getValue()[0];
                        double dy = point.spot.y - gtFrame.getValue()[1];
                        double distance = Math.sqrt(dx * dx + dy * dy);
                        if (distance <= bestDistance) {
                            bestDistance = distance;
                            bestTrack = track.id();
                        }
                    }
                }
                if (bestTrack >= 0) {
                    trackIds.add(bestTrack);
                }
            }
            sequences.put(particle.getKey(), trackIds);
            for (int i = 1; i < trackIds.size(); i++) {
                if (!trackIds.get(i).equals(trackIds.get(i - 1))) {
                    identitySwitches++;
                }
            }
            if (!trackIds.isEmpty()) {
                int segments = 1;
                for (int i = 1; i < trackIds.size(); i++) {
                    if (!trackIds.get(i).equals(trackIds.get(i - 1))) {
                        segments++;
                    }
                }
                fragmentations += segments - 1;
            }
        }

        int particleCount = truthByParticle.size();
        double switchRate = particleCount == 0
                ? 0.0 : identitySwitches / (double) particleCount;

        return EvaluationResult.builder("Tracking")
                .groundTruthAvailable(true)
                .metric("gt_particles", particleCount)
                .metric("identity_switches", identitySwitches)
                .metric("identity_switch_rate", switchRate)
                .metric("track_fragmentations", fragmentations)
                .metric("tracks", result.tracks.size())
                .metric("total_spots", result.totalSpots)
                .metric("filtered_tracks", result.filteredTracks)
                .summary(String.format(Locale.US,
                        "Tracking: %d tracks, %d identity switches, "
                        + "%d fragmentations",
                        result.tracks.size(), identitySwitches, fragmentations))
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
