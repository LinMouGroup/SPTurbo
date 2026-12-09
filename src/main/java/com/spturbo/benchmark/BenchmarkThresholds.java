package com.spturbo.benchmark;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 各难度级别的通过门槛。
 *
 * <p>这些数值是工程回归门槛，不是物理领域结论；按 VERIFICATION.md §3，
 * 真实实验的 SNR / 密度 / 运动速度判据必须由人确认后再修改。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class BenchmarkThresholds {

    private static final Map<BenchmarkLevel, Map<String, Double>> MINIMUMS;
    private static final Map<BenchmarkLevel, Map<String, Double>> MAXIMUMS;

    static {
        Map<BenchmarkLevel, Map<String, Double>> mins =
                new LinkedHashMap<BenchmarkLevel, Map<String, Double>>();
        Map<BenchmarkLevel, Map<String, Double>> maxs =
                new LinkedHashMap<BenchmarkLevel, Map<String, Double>>();

        mins.put(BenchmarkLevel.L0, mins(
                "denoise.peak_retention", 0.80,
                "denoise.noise_reduction_factor", 1.05,
                "detection.precision", 0.90,
                "detection.recall", 0.90,
                "tracking.completeness", 0.80,
                "tracking.purity", 0.80));
        maxs.put(BenchmarkLevel.L0, maxes(
                "detection.mean_localization_error_px", 1.0,
                "tracking.identity_switch_rate", 0.05));

        mins.put(BenchmarkLevel.L1, mins(
                "denoise.peak_retention", 0.60,
                "denoise.noise_reduction_factor", 1.02,
                "detection.precision", 0.50,
                "detection.recall", 0.50,
                "tracking.completeness", 0.30,
                "tracking.purity", 0.50));
        maxs.put(BenchmarkLevel.L1, maxes(
                "detection.mean_localization_error_px", 3.0,
                "tracking.identity_switch_rate", 0.85));

        mins.put(BenchmarkLevel.L2, mins(
                "denoise.peak_retention", 0.40,
                "detection.precision", 0.20,
                "detection.recall", 0.20,
                "tracking.completeness", 0.10,
                "tracking.purity", 0.20));
        maxs.put(BenchmarkLevel.L2, maxes(
                "detection.mean_localization_error_px", 5.0,
                "tracking.identity_switch_rate", 0.75));

        mins.put(BenchmarkLevel.L3, mins(
                "detection.precision", 0.05,
                "detection.recall", 0.05,
                "tracking.completeness", 0.02,
                "tracking.purity", 0.05));
        maxs.put(BenchmarkLevel.L3, maxes(
                "detection.mean_localization_error_px", 8.0,
                "tracking.identity_switch_rate", 0.80));

        MINIMUMS = Collections.unmodifiableMap(mins);
        MAXIMUMS = Collections.unmodifiableMap(maxs);
    }

    private BenchmarkThresholds() {
    }

    /** 判断结果是否达到其难度级别的门槛。 */
    public static boolean passes(BenchmarkResult result) {
        if (result == null) {
            return false;
        }
        for (Map.Entry<String, Double> e : minimums(result.level).entrySet()) {
            if (result.metric(e.getKey()) < e.getValue().doubleValue()) {
                return false;
            }
        }
        for (Map.Entry<String, Double> e : maximums(result.level).entrySet()) {
            if (result.metric(e.getKey()) > e.getValue().doubleValue()) {
                return false;
            }
        }
        return true;
    }

    /** 输出未通过的原因，全部通过时返回空字符串。 */
    public static String failures(BenchmarkResult result) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Double> e : minimums(result.level).entrySet()) {
            double actual = result.metric(e.getKey());
            if (actual < e.getValue().doubleValue()) {
                append(sb, e.getKey(), actual, e.getValue().doubleValue(), "<");
            }
        }
        for (Map.Entry<String, Double> e : maximums(result.level).entrySet()) {
            double actual = result.metric(e.getKey());
            if (actual > e.getValue().doubleValue()) {
                append(sb, e.getKey(), actual, e.getValue().doubleValue(), ">");
            }
        }
        return sb.toString();
    }

    public static Map<String, Double> minimums(BenchmarkLevel level) {
        return MINIMUMS.get(level);
    }

    public static Map<String, Double> maximums(BenchmarkLevel level) {
        return MAXIMUMS.get(level);
    }

    /** 门槛的人类可读描述，供报告注释使用。 */
    public static String describe() {
        StringBuilder sb = new StringBuilder();
        for (BenchmarkLevel level : BenchmarkLevel.values()) {
            sb.append(level.name()).append(" minimums=")
                    .append(minimums(level)).append(" maximums=")
                    .append(maximums(level)).append('\n');
        }
        return sb.toString();
    }

    private static void append(StringBuilder sb, String key, double actual,
            double limit, String operator) {
        if (sb.length() > 0) {
            sb.append("; ");
        }
        sb.append(String.format(java.util.Locale.US,
                "%s %.6f %s %.6f", key, Double.valueOf(actual),
                operator, Double.valueOf(limit)));
    }

    private static Map<String, Double> mins(Object... pairs) {
        Map<String, Double> map = new LinkedHashMap<String, Double>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (Double) pairs[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<String, Double> maxes(Object... pairs) {
        return mins(pairs);
    }
}
