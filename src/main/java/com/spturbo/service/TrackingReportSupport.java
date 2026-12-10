package com.spturbo.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.TrackingMetrics;

/**
 * Tracking 单文件报告头：把 metrics / evaluation / ablation 写成
 * {@code -tracks.csv} 顶部的 {@code #} 注释，并提供回读能力。
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class TrackingReportSupport {

    public static final String METRICS = "metrics";
    public static final String EVALUATION = "evaluation";
    public static final String ABLATION = "ablation";

    private TrackingReportSupport() {
    }

    /** 生成可追加到 tracks CSV 的注释头。 */
    public static List<String> buildComments(TrackingMetrics metrics,
                                             EvaluationResult evaluation,
                                             EvaluationResult ablation) {
        List<String> comments = new ArrayList<String>();
        if (metrics == null) {
            return comments;
        }
        comments.add("section=" + METRICS);
        addValue(comments, METRICS + ".ground_truth_available",
                metrics.groundTruthAvailable ? 1 : 0);
        addValue(comments, METRICS + ".total_spots", metrics.totalSpots);
        addValue(comments, METRICS + ".accepted_tracks", metrics.acceptedTracks);
        addValue(comments, METRICS + ".filtered_tracks", metrics.filteredTracks);
        addValue(comments, METRICS + ".mean_track_length",
                metrics.meanTrackLength);
        addValue(comments, METRICS + ".gt_particles", metrics.gtParticles);
        addValue(comments, METRICS + ".matched_tracks", metrics.matchedTracks);
        addValue(comments, METRICS + ".unmatched_tracks",
                metrics.unmatchedTracks);
        addValue(comments, METRICS + ".mean_rmse_px", metrics.meanRmsePx);
        addValue(comments, METRICS + ".completeness", metrics.completeness);
        addValue(comments, METRICS + ".purity", metrics.purity);
        addEvaluation(comments, EVALUATION, evaluation);
        addEvaluation(comments, ABLATION, ablation);
        return comments;
    }

    /** 读取 tracks CSV 注释头中的模块参数。 */
    public static Map<String, String> readParameters(Path tracksCsv)
            throws IOException {
        Map<String, String> values = new LinkedHashMap<String, String>();
        readCommentLines(tracksCsv, comment -> {
            if (comment.startsWith("section=") || isMetricComment(comment)) {
                return;
            }
            int eq = comment.indexOf('=');
            if (eq > 0) {
                values.put(comment.substring(0, eq).trim(),
                        comment.substring(eq + 1).trim());
            }
        });
        return Collections.unmodifiableMap(values);
    }

    public static Map<String, Double> readMetrics(Path tracksCsv)
            throws IOException {
        return readSection(tracksCsv, METRICS);
    }

    public static Map<String, Double> readEvaluation(Path tracksCsv)
            throws IOException {
        return readSection(tracksCsv, EVALUATION);
    }

    public static Map<String, Double> readAblation(Path tracksCsv)
            throws IOException {
        return readSection(tracksCsv, ABLATION);
    }

    /** 读取指定 section 的 metric=value 注释。 */
    public static Map<String, Double> readSection(Path tracksCsv, String section)
            throws IOException {
        if (section == null || section.trim().isEmpty()) {
            throw new IllegalArgumentException("Section is required.");
        }
        final String prefix = section.trim() + ".";
        Map<String, Double> values = new LinkedHashMap<String, Double>();
        readCommentLines(tracksCsv, comment -> {
            if (!comment.startsWith(prefix)) {
                return;
            }
            int eq = comment.indexOf('=');
            if (eq <= prefix.length()) {
                return;
            }
            String key = comment.substring(prefix.length(), eq).trim();
            String raw = comment.substring(eq + 1).trim();
            try {
                values.put(key, Double.valueOf(raw));
            } catch (NumberFormatException ignored) {
                // Malformed metrics are ignored so the track table stays readable.
            }
        });
        return Collections.unmodifiableMap(values);
    }

    private static void addEvaluation(List<String> comments, String section,
                                      EvaluationResult result) {
        if (result == null) {
            return;
        }
        comments.add("section=" + section);
        for (Map.Entry<String, Double> entry : result.metrics.entrySet()) {
            addValue(comments, section + "." + entry.getKey(),
                    entry.getValue().doubleValue());
        }
    }

    private static void addValue(List<String> comments, String key,
                                 double value) {
        comments.add(key + "=" + String.format(Locale.US, "%.6f", value));
    }

    private static boolean isMetricComment(String comment) {
        return comment.startsWith(METRICS + ".")
                || comment.startsWith(EVALUATION + ".")
                || comment.startsWith(ABLATION + ".");
    }

    private interface CommentConsumer {
        void accept(String comment);
    }

    private static void readCommentLines(Path tracksCsv,
                                         CommentConsumer consumer)
            throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(
                tracksCsv, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("#")) {
                    break;
                }
                consumer.accept(line.substring(1).trim());
            }
        }
    }
}
