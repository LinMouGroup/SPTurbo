package com.spturbo.evaluation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.spturbo.model.GroundTruth;
import com.spturbo.model.SpotDetector.Spot;

/**
 * Detection 分层评估：precision / recall、定位误差、sigma 误差与亮度分层漏检。
 *
 * <p>匹配采用「按帧 + 空间门限」的一对一贪心：同一帧内，每个真值点只匹配
 * 距离最近且不超过门限的检测点，避免跨帧误配。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class DetectionEvaluator {

    private DetectionEvaluator() {
    }

    /**
     * 评估检测结果。
     *
     * @param spots          检测点
     * @param truth          Ground Truth
     * @param matchRadiusPx  匹配半径（像素），必须大于 0
     * @return 评估结果
     */
    public static EvaluationResult evaluate(List<Spot> spots,
            GroundTruth truth, double matchRadiusPx) {
        if (truth == null || spots == null) {
            throw new IllegalArgumentException("Spots and ground truth are required.");
        }
        if (!(matchRadiusPx > 0.0)) {
            throw new IllegalArgumentException("Match radius must be > 0.");
        }

        Map<Integer, List<GroundTruth.Observation>> gtByFrame =
                new HashMap<Integer, List<GroundTruth.Observation>>();
        Map<Integer, List<Spot>> spotByFrame = new HashMap<Integer, List<Spot>>();
        int totalVisible = 0;
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            totalVisible++;
            List<GroundTruth.Observation> frame = gtByFrame.get(o.frame);
            if (frame == null) {
                frame = new ArrayList<GroundTruth.Observation>();
                gtByFrame.put(o.frame, frame);
            }
            frame.add(o);
        }
        for (Spot s : spots) {
            List<Spot> frame = spotByFrame.get(s.frame);
            if (frame == null) {
                frame = new ArrayList<Spot>();
                spotByFrame.put(s.frame, frame);
            }
            frame.add(s);
        }
        List<Double> intensities = new ArrayList<Double>();
        for (GroundTruth.Observation o : truth.observations) {
            if (o.visible) {
                intensities.add(o.intensity);
            }
        }
        double[] brightness = quartiles(intensities);

        List<Match> matches = new ArrayList<Match>();
        boolean[] usedSpotGlobal = new boolean[spots.size()];
        Map<Spot, Integer> spotIndex = new HashMap<Spot, Integer>();
        for (int i = 0; i < spots.size(); i++) {
            spotIndex.put(spots.get(i), Integer.valueOf(i));
        }

        for (Map.Entry<Integer, List<GroundTruth.Observation>> entry
                : gtByFrame.entrySet()) {
            List<Spot> candidates = spotByFrame.get(entry.getKey());
            if (candidates == null || candidates.isEmpty()) {
                continue;
            }
            List<Pair> pairs = new ArrayList<Pair>();
            for (GroundTruth.Observation o : entry.getValue()) {
                for (Spot s : candidates) {
                    int idx = spotIndex.get(s).intValue();
                    if (usedSpotGlobal[idx]) {
                        continue;
                    }
                    double dx = s.x - o.obsXpx;
                    double dy = s.y - o.obsYpx;
                    double distance = Math.sqrt(dx * dx + dy * dy);
                    if (distance <= matchRadiusPx) {
                        pairs.add(new Pair(o, s, distance, idx));
                    }
                }
            }
            pairs.sort(new Comparator<Pair>() {
                @Override
                public int compare(Pair a, Pair b) {
                    return Double.compare(a.distance, b.distance);
                }
            });
            boolean[] usedGt = new boolean[entry.getValue().size()];
            Map<GroundTruth.Observation, Integer> gtIndex =
                    new HashMap<GroundTruth.Observation, Integer>();
            for (int i = 0; i < entry.getValue().size(); i++) {
                gtIndex.put(entry.getValue().get(i), Integer.valueOf(i));
            }
            for (Pair pair : pairs) {
                int gi = gtIndex.get(pair.gt).intValue();
                if (usedGt[gi] || usedSpotGlobal[pair.spotIndex]) {
                    continue;
                }
                usedGt[gi] = true;
                usedSpotGlobal[pair.spotIndex] = true;
                matches.add(new Match(pair.gt, pair.spot, pair.distance));
            }
        }

        int tp = matches.size();
        double fp = spots.size() - tp;
        double fn = totalVisible - tp;
        double precision = spots.isEmpty() ? 0.0 : tp / (double) spots.size();
        double recall = totalVisible == 0 ? 0.0 : tp / (double) totalVisible;
        double f1 = precision + recall == 0.0
                ? 0.0 : 2.0 * precision * recall / (precision + recall);

        double locErrorSum = 0.0;
        double sigmaErrorSum = 0.0;
        for (Match m : matches) {
            locErrorSum += m.distance;
            sigmaErrorSum += Math.abs(m.spot.sigma - m.gt.psfSigmaPx);
        }
        double meanLocError = tp == 0 ? 0.0 : locErrorSum / tp;
        double meanSigmaError = tp == 0 ? 0.0 : sigmaErrorSum / tp;

        Map<String, int[]> brightnessBuckets =
                new java.util.TreeMap<String, int[]>();
        for (GroundTruth.Observation o : truth.observations) {
            if (!o.visible) {
                continue;
            }
            String bucket = bucket(o.intensity, brightness);
            int[] counts = brightnessBuckets.get(bucket);
            if (counts == null) {
                counts = new int[2];
                brightnessBuckets.put(bucket, counts);
            }
            counts[0]++;
        }
        for (Match m : matches) {
            int[] counts = brightnessBuckets.get(
                    bucket(m.gt.intensity, brightness));
            if (counts != null) {
                counts[1]++;
            }
        }

        EvaluationResult.Builder builder = EvaluationResult.builder("Detection")
                .groundTruthAvailable(true)
                .metric("gt_visible_points", totalVisible)
                .metric("detected_points", spots.size())
                .metric("true_positives", tp)
                .metric("false_positives", fp)
                .metric("false_negatives", fn)
                .metric("precision", precision)
                .metric("recall", recall)
                .metric("f1", f1)
                .metric("mean_localization_error_px", meanLocError)
                .metric("mean_sigma_error_px", meanSigmaError)
                .metric("brightness_q1", brightness[0])
                .metric("brightness_q2", brightness[1])
                .metric("brightness_q3", brightness[2])
                .summary(String.format(Locale.US,
                        "Detection: precision=%.3f recall=%.3f F1=%.3f",
                        precision, recall, f1));
        for (Map.Entry<String, int[]> e : brightnessBuckets.entrySet()) {
            int[] counts = e.getValue();
            double missed = counts[0] == 0 ? 0.0
                    : (counts[0] - counts[1]) / (double) counts[0];
            builder.metric("miss_rate_" + e.getKey(), missed);
        }
        return builder.build();
    }

    /** 用 GT 亮度分位点分桶，不使用写死的强度阈值。 */
    private static String bucket(double intensity, double[] quartiles) {
        if (intensity < quartiles[0]) {
            return "q1";
        }
        if (intensity < quartiles[1]) {
            return "q2";
        }
        if (intensity < quartiles[2]) {
            return "q3";
        }
        return "q4";
    }

    /** 线性插值分位数；样本为空时返回全 0。 */
    private static double[] quartiles(List<Double> values) {
        double[] result = new double[3];
        if (values.isEmpty()) {
            return result;
        }
        double[] sorted = new double[values.size()];
        for (int i = 0; i < values.size(); i++) {
            sorted[i] = values.get(i).doubleValue();
        }
        Arrays.sort(sorted);
        result[0] = quantile(sorted, 0.25);
        result[1] = quantile(sorted, 0.50);
        result[2] = quantile(sorted, 0.75);
        return result;
    }

    private static double quantile(double[] sorted, double fraction) {
        if (sorted.length == 1) {
            return sorted[0];
        }
        double position = (sorted.length - 1) * fraction;
        int lower = (int) Math.floor(position);
        int upper = (int) Math.ceil(position);
        double weight = position - lower;
        return sorted[lower] * (1.0 - weight) + sorted[upper] * weight;
    }

    private static final class Pair {
        final GroundTruth.Observation gt;
        final Spot spot;
        final double distance;
        final int spotIndex;

        Pair(GroundTruth.Observation gt, Spot spot, double distance,
                int spotIndex) {
            this.gt = gt;
            this.spot = spot;
            this.distance = distance;
            this.spotIndex = spotIndex;
        }
    }

    private static final class Match {
        final GroundTruth.Observation gt;
        final Spot spot;
        final double distance;

        Match(GroundTruth.Observation gt, Spot spot, double distance) {
            this.gt = gt;
            this.spot = spot;
            this.distance = distance;
        }
    }
}
