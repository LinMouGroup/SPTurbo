package com.spturbo.evaluation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.spturbo.api.DetectionConfig;
import com.spturbo.api.TrackingConfig;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.SpotDetector;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingProcessor;
import com.spturbo.model.TrackingProcessor.Result;
import com.spturbo.model.TrackingSpot;

import ij.ImagePlus;

/**
 * 误差归因（ablation）：三层对比分离 Tracking 与 Detection 引入的误差。
 *
 * <ul>
 *   <li>L0 Perfect Association：直接用 GT 构造 tracks → 误差下限，应为 0；</li>
 *   <li>L1 Perfect Detection：GT 观测点喂真实 Tracking → Tracking 自身误差；</li>
 *   <li>L2 Full Pipeline：真实 Detection + 真实 Tracking → 全链路误差。</li>
 * </ul>
 * 误差增量 = L(n) − L(n−1)，分别对应 Tracking 阶段与 Detection 阶段贡献。
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class ErrorAttribution {

    private ErrorAttribution() {
    }

    /** 从 GT 构造完美检测点。 */
    public static List<TrackingSpot> perfectDetections(GroundTruth truth) {
        if (truth == null) {
            throw new IllegalArgumentException("Ground truth is required.");
        }
        List<TrackingSpot> spots = new ArrayList<>();
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            spots.add(spotOf(o));
        }
        return spots;
    }

    /** 用 GT 直接生成完美 tracks（每粒子一条），不经过关联算法。 */
    public static Result perfectTracks(GroundTruth truth) {
        if (truth == null) {
            throw new IllegalArgumentException("Ground truth is required.");
        }
        Map<Integer, List<TrackingSpot>> grouped =
                new HashMap<Integer, List<TrackingSpot>>();
        int totalSpots = 0;
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            List<TrackingSpot> list = grouped.get(o.particleIndex);
            if (list == null) {
                list = new ArrayList<TrackingSpot>();
                grouped.put(o.particleIndex, list);
            }
            list.add(spotOf(o));
            totalSpots++;
        }
        Comparator<TrackingSpot> byFrame = new Comparator<TrackingSpot>() {
            @Override
            public int compare(TrackingSpot a, TrackingSpot b) {
                return Integer.compare(a.frame, b.frame);
            }
        };
        List<Track> tracks = new ArrayList<>();
        int id = 1;
        for (List<TrackingSpot> list : grouped.values()) {
            list.sort(byFrame);
            Track track = new Track(id++);
            for (TrackingSpot spot : list) {
                track.add(spot, false);
            }
            tracks.add(track);
        }
        return Result.of(tracks, totalSpots);
    }

    /**
     * 执行三层 ablation，L2 由真实图像与 Detection 配置生成。
     *
     * @param truth          Ground Truth
     * @param image          原始图像，用于 L2 真实检测；为 null 时跳过 L2
     * @param config         Tracking 配置
     * @param detection      Detection 配置，用于 L2；为 null 时跳过 L2
     * @param matchRadiusPx  评估匹配半径
     * @return ablation 评估结果
     */
    public static EvaluationResult evaluate(GroundTruth truth, ImagePlus image,
            TrackingConfig config, DetectionConfig detection,
            double matchRadiusPx) {
        if (truth == null || config == null) {
            throw new IllegalArgumentException("Truth and config are required.");
        }
        Result l0 = perfectTracks(truth);
        List<TrackingSpot> perfectSpots = perfectDetections(truth);
        Result l1 = runTracking(perfectSpots, config);

        Result l2 = null;
        if (image != null && detection != null) {
            List<TrackingSpot> spots = new ArrayList<>();
            for (SpotDetector.Spot s : SpotDetector.detect(
                    image, detection.method, detection.sigmaMin,
                    detection.sigmaMax, detection.sigmaSteps,
                    detection.snrThreshold, detection.nmsRadius)) {
                spots.add(new TrackingSpot(s.frame, s.x, s.y, s.sigma,
                        s.amplitude, s.background, s.snr, s.chi2,
                        s.response, s.method));
            }
            l2 = runTracking(spots, config);
        }
        return assemble(truth, l0, l1, l2, perfectSpots.size(), matchRadiusPx);
    }

    /**
     * 执行三层 ablation，L2 直接复用已经跑完的真实 Tracking 结果。
     *
     * @param truth        Ground Truth
     * @param fullPipeline L2 全链路结果
     * @param config       Tracking 配置，用于重跑 L1
     * @param matchRadiusPx 评估匹配半径
     * @return ablation 评估结果
     */
    public static EvaluationResult evaluate(GroundTruth truth,
            Result fullPipeline, TrackingConfig config, double matchRadiusPx) {
        if (truth == null || config == null || fullPipeline == null) {
            throw new IllegalArgumentException(
                    "Truth, config and full pipeline result are required.");
        }
        Result l0 = perfectTracks(truth);
        List<TrackingSpot> perfectSpots = perfectDetections(truth);
        Result l1 = runTracking(perfectSpots, config);
        return assemble(truth, l0, l1, fullPipeline,
                perfectSpots.size(), matchRadiusPx);
    }

    /** 仅 L0/L1：用于没有真实检测结果时的上游误差下界。 */
    public static EvaluationResult evaluatePerfectUpstream(GroundTruth truth,
            TrackingConfig config, double matchRadiusPx) {
        if (truth == null || config == null) {
            throw new IllegalArgumentException("Truth and config are required.");
        }
        Result l0 = perfectTracks(truth);
        List<TrackingSpot> perfectSpots = perfectDetections(truth);
        Result l1 = runTracking(perfectSpots, config);
        return assemble(truth, l0, l1, null,
                perfectSpots.size(), matchRadiusPx);
    }

    /** 三层 ablation 的统一汇总。 */
    private static EvaluationResult assemble(GroundTruth truth, Result l0,
            Result l1, Result l2, int perfectSpotCount, double matchRadiusPx) {
        TrackingEvaluator.IdentityMetrics l0m =
                TrackingEvaluator.identityMetrics(l0, truth, matchRadiusPx);
        TrackingEvaluator.IdentityMetrics l1m =
                TrackingEvaluator.identityMetrics(l1, truth, matchRadiusPx);
        TrackingEvaluator.IdentityMetrics l2m = l2 == null ? null
                : TrackingEvaluator.identityMetrics(l2, truth, matchRadiusPx);

        int fragFromTracking = l1m.fragmentations - l0m.fragmentations;
        int switchFromTracking = l1m.identitySwitches - l0m.identitySwitches;
        int fragFromDetection = l2m == null ? 0
                : l2m.fragmentations - l1m.fragmentations;
        int switchFromDetection = l2m == null ? 0
                : l2m.identitySwitches - l1m.identitySwitches;

        EvaluationResult.Builder builder =
                EvaluationResult.builder("Ablation")
                        .groundTruthAvailable(true)
                        .metric("gt_particles_l0", l0m.gtParticles)
                        .metric("perfect_detection_points", perfectSpotCount)
                        .metric("l0_fragmentations", l0m.fragmentations)
                        .metric("l0_identity_switches", l0m.identitySwitches)
                        .metric("l1_fragmentations", l1m.fragmentations)
                        .metric("l1_identity_switches", l1m.identitySwitches)
                        .metric("l1_tracks", l1.tracks.size())
                        .metric("delta_fragmentation_from_tracking",
                                fragFromTracking)
                        .metric("delta_switch_from_tracking",
                                switchFromTracking);
        builder.summary(String.format(Locale.US,
                "L0 perfect association: %d switches, %d fragmentations",
                l0m.identitySwitches, l0m.fragmentations));
        builder.summary(String.format(Locale.US,
                "L1 perfect detection: %d tracks, %d switches, "
                + "%d fragmentations (tracking delta: %+d frag / %+d switch)",
                l1.tracks.size(), l1m.identitySwitches,
                l1m.fragmentations, fragFromTracking, switchFromTracking));

        if (l2m != null) {
            builder.metric("l2_fragmentations", l2m.fragmentations)
                    .metric("l2_identity_switches", l2m.identitySwitches)
                    .metric("l2_tracks", l2.tracks.size())
                    .metric("delta_fragmentation_from_detection",
                            fragFromDetection)
                    .metric("delta_switch_from_detection",
                            switchFromDetection)
                    .metric("delta_fragmentation_total",
                            l2m.fragmentations - l0m.fragmentations)
                    .metric("delta_switch_total",
                            l2m.identitySwitches - l0m.identitySwitches);
            builder.summary(String.format(Locale.US,
                    "L2 full pipeline: %d tracks, %d switches, "
                    + "%d fragmentations (detection delta: %+d frag / "
                    + "%+d switch)",
                    l2.tracks.size(), l2m.identitySwitches,
                    l2m.fragmentations, fragFromDetection,
                    switchFromDetection));
        } else {
            builder.summary("L2 full pipeline: skipped (no detection input).");
        }
        return builder.build();
    }

    private static Result runTracking(List<TrackingSpot> spots,
            TrackingConfig config) {
        return TrackingProcessor.track(
                spots, config.method, config.maxDisplacement,
                config.maxGap, config.minTrackLength);
    }

    private static TrackingSpot spotOf(GroundTruth.Observation o) {
        return new TrackingSpot(o.frame, o.obsXpx, o.obsYpx,
                o.psfSigmaPx, o.intensity, 0.0, 100.0, 0.0, 0.0,
                "GroundTruth");
    }
}
