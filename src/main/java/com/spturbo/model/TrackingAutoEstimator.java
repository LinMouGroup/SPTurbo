package com.spturbo.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 从 Detection CSV 的静态点集给出保守的 Tracking 起始参数与诊断信息。
 *
 * <p>这里只输出相邻帧近邻位移的分位数、点间距和缺帧重现阶段，不推断真实
 * 运动模型。结果必须由用户结合真实运动速度人工确认，且不修改 linker 与
 * min track length。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class TrackingAutoEstimator {

    private static final int MIN_FRAMES = 3;
    private static final int MIN_SPOTS = 12;
    private static final int MIN_PAIRS = 20;
    private static final int MAX_GAP_WINDOW = 2;
    private static final double MAX_DISPLACEMENT_FLOOR = 1.0;
    private static final double SPACING_CAP_FACTOR = 0.5;
    private static final int MIN_GAP_CANDIDATES = 3;

    /** 诊断与保守建议；maxDisplacement 为 NaN 表示不建议填值。 */
    public static final class Result {
        public final double maxDisplacement;
        public final Integer maxGap;
        public final int frames;
        public final int spotCount;
        public final int pairCount;
        public final int gapCandidates;
        public final double p50;
        public final double p90;
        public final double p99;
        public final double meanSpacing;
        public final String summary;

        Result(double maxDisplacement, Integer maxGap, int frames,
               int spotCount, int pairCount, int gapCandidates,
               double p50, double p90, double p99, double meanSpacing,
               String summary) {
            this.maxDisplacement = maxDisplacement;
            this.maxGap = maxGap;
            this.frames = frames;
            this.spotCount = spotCount;
            this.pairCount = pairCount;
            this.gapCandidates = gapCandidates;
            this.p50 = p50;
            this.p90 = p90;
            this.p99 = p99;
            this.meanSpacing = meanSpacing;
            this.summary = summary;
        }

        public boolean hasSuggestion() {
            return Double.isFinite(maxDisplacement);
        }
    }

    private TrackingAutoEstimator() {
    }

    /**
     * 从检测点估计保守起始值。数据不足以计算诊断时返回 null；
     * 位移与点间距重叠时返回只有诊断、没有建议的 Result。
     *
     * @param spots 检测点列表，不能为 null
     * @return 诊断结果，或 null
     */
    public static Result estimate(List<TrackingSpot> spots) {
        if (spots == null || spots.size() < MIN_SPOTS) {
            return null;
        }
        List<TrackingSpot> valid = new ArrayList<TrackingSpot>();
        for (TrackingSpot spot : spots) {
            if (spot != null) {
                valid.add(spot);
            }
        }
        if (valid.size() < MIN_SPOTS) {
            return null;
        }

        Map<Integer, List<TrackingSpot>> byFrame =
                new TreeMap<Integer, List<TrackingSpot>>();
        for (TrackingSpot spot : valid) {
            List<TrackingSpot> frameSpots = byFrame.get(spot.frame);
            if (frameSpots == null) {
                frameSpots = new ArrayList<TrackingSpot>();
                byFrame.put(spot.frame, frameSpots);
            }
            frameSpots.add(spot);
        }
        if (byFrame.size() < MIN_FRAMES) {
            return null;
        }

        List<Integer> frameNumbers = new ArrayList<Integer>(byFrame.keySet());
        List<Double> displacements = new ArrayList<Double>();
        int gapCandidates = 0;
        for (int i = 0; i < frameNumbers.size(); i++) {
            int gap = nextAvailableGap(byFrame, frameNumbers, i);
            if (gap < 1) {
                continue;
            }
            List<TrackingSpot> next =
                    byFrame.get(frameNumbers.get(i) + gap);
            for (TrackingSpot spot : byFrame.get(frameNumbers.get(i))) {
                double nearest = nearestDistance(spot, next);
                if (nearest >= 0.0) {
                    displacements.add(nearest / gap);
                    if (gap > 1) {
                        gapCandidates++;
                    }
                }
            }
        }
        if (displacements.size() < MIN_PAIRS) {
            return null;
        }

        List<Double> spacingSamples = new ArrayList<Double>();
        for (List<TrackingSpot> frameSpots : byFrame.values()) {
            for (int i = 0; i < frameSpots.size(); i++) {
                double nearest = nearestDistanceExcept(
                        frameSpots.get(i), frameSpots, i);
                if (nearest >= 0.0) {
                    spacingSamples.add(nearest);
                }
            }
        }
        if (spacingSamples.isEmpty()) {
            return null;
        }

        Collections.sort(displacements);
        double p50 = percentile(displacements, 0.50);
        double p90 = percentile(displacements, 0.90);
        double p99 = percentile(displacements, 0.99);
        double meanSpacing = mean(spacingSamples);
        double cap = SPACING_CAP_FACTOR * meanSpacing;

        double suggestion = Double.NaN;
        String verdict;
        if (!(cap > MAX_DISPLACEMENT_FLOOR)) {
            verdict = "too dense to separate motion from spacing";
        } else if (p90 > cap) {
            verdict = "displacement overlaps spot spacing";
        } else {
            suggestion = Math.max(MAX_DISPLACEMENT_FLOOR, p90);
            verdict = "suggestion ready";
        }
        Integer gapSuggestion = gapCandidates >= MIN_GAP_CANDIDATES
                ? Integer.valueOf(1) : null;

        String summary = String.format(Locale.US,
                "Tracking Suggest Parameters: frames=%d, spots=%d, pairs=%d, "
                        + "NN p50=%.2f px, p90=%.2f px, p99=%.2f px, "
                        + "spacing=%.2f px, gap reappearances=%d; %s"
                        + "%s (starting values; confirm against real motion speed).",
                byFrame.size(), valid.size(), displacements.size(),
                p50, p90, p99, meanSpacing, gapCandidates, verdict,
                gapSuggestion == null ? "" : " maxGap=" + gapSuggestion);
        return new Result(suggestion, gapSuggestion, byFrame.size(),
                valid.size(), displacements.size(), gapCandidates,
                p50, p90, p99, meanSpacing, summary);
    }

    private static int nextAvailableGap(
            Map<Integer, List<TrackingSpot>> byFrame,
            List<Integer> frameNumbers, int index) {
        int from = frameNumbers.get(index);
        for (int gap = 1; gap <= MAX_GAP_WINDOW; gap++) {
            if (byFrame.containsKey(from + gap)) {
                return gap;
            }
        }
        return -1;
    }

    private static double nearestDistance(TrackingSpot source,
                                          List<TrackingSpot> candidates) {
        double best = -1.0;
        for (TrackingSpot candidate : candidates) {
            double distance = distance(source, candidate);
            if (best < 0.0 || distance < best) {
                best = distance;
            }
        }
        return best;
    }

    private static double nearestDistanceExcept(TrackingSpot source,
                                                List<TrackingSpot> candidates,
                                                int exclude) {
        double best = -1.0;
        for (int i = 0; i < candidates.size(); i++) {
            if (i == exclude) {
                continue;
            }
            double distance = distance(source, candidates.get(i));
            if (best < 0.0 || distance < best) {
                best = distance;
            }
        }
        return best;
    }

    private static double distance(TrackingSpot a, TrackingSpot b) {
        double dx = a.x - b.x;
        double dy = a.y - b.y;
        return Math.sqrt(dx * dx + dy * dy);
    }

    private static double percentile(List<Double> sorted, double fraction) {
        int index = (int) Math.ceil(fraction * sorted.size()) - 1;
        index = Math.max(0, Math.min(sorted.size() - 1, index));
        return sorted.get(index);
    }

    private static double mean(List<Double> values) {
        double sum = 0.0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.size();
    }
}
