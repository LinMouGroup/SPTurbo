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

/**
 * 通用评估头：把 {@link EvaluationResult} 写成 {@code #} 注释，供 CSV 注释头
 * 或 TIFF metadata 复用，并提供回读能力。
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class EvaluationHeaderSupport {

    public static final String SECTION = "evaluation";
    public static final String TIFF_METADATA_KEY = "Info";
    private static final String PREFIX = SECTION + ".";

    private EvaluationHeaderSupport() {
    }

    /** 生成可追加到 CSV 的评估注释行。 */
    public static List<String> comments(EvaluationResult evaluation) {
        List<String> lines = new ArrayList<String>();
        if (evaluation == null) {
            return lines;
        }
        lines.add("section=" + SECTION);
        lines.add(PREFIX + "ground_truth_available="
                + String.format(Locale.US, "%.6f",
                        evaluation.groundTruthAvailable ? 1.0 : 0.0));
        for (Map.Entry<String, Double> entry : evaluation.metrics.entrySet()) {
            if ("ground_truth_available".equals(entry.getKey())) {
                continue;
            }
            lines.add(PREFIX + entry.getKey() + "="
                    + String.format(Locale.US, "%.6f",
                            entry.getValue().doubleValue()));
        }
        return lines;
    }

    /** 生成写入 TIFF Info 字段的评估文本。 */
    public static String metadata(String module, String source,
                                  EvaluationResult evaluation) {
        StringBuilder text = new StringBuilder();
        appendLine(text, "module=Evaluation");
        appendLine(text, "evaluation_module=" + module);
        appendLine(text, "ground_truth_available="
                + (evaluation != null && evaluation.groundTruthAvailable));
        appendLine(text, "source=" + (source == null ? "" : source));
        for (String line : comments(evaluation)) {
            appendLine(text, line);
        }
        return text.toString();
    }

    /** 从 CSV 的开头注释读取评估指标。 */
    public static Map<String, Double> readEvaluation(Path csv) throws IOException {
        return parseEvaluation(readLeadingComments(csv));
    }

    /** 从 TIFF metadata 文本读取评估指标。 */
    public static Map<String, Double> readEvaluation(String text) {
        return parseEvaluation(splitLines(text));
    }

    /** 从 CSV 的开头注释读取顶层参数（非 evaluation. 前缀）。 */
    public static Map<String, String> readParameters(Path csv) throws IOException {
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (String raw : readLeadingComments(csv)) {
            String comment = stripComment(raw);
            if (comment.isEmpty() || comment.startsWith("section=")
                    || comment.startsWith(PREFIX)) {
                continue;
            }
            int eq = comment.indexOf('=');
            if (eq > 0) {
                values.put(comment.substring(0, eq).trim(),
                        comment.substring(eq + 1).trim());
            }
        }
        return Collections.unmodifiableMap(values);
    }

    /** 从 TIFF metadata 文本读取参数。 */
    public static Map<String, String> readParameters(String text) {
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (String raw : splitLines(text)) {
            String comment = stripComment(raw);
            if (comment.isEmpty() || comment.startsWith("section=")
                    || comment.startsWith(PREFIX)) {
                continue;
            }
            int eq = comment.indexOf('=');
            if (eq > 0) {
                values.put(comment.substring(0, eq).trim(),
                        comment.substring(eq + 1).trim());
            }
        }
        return Collections.unmodifiableMap(values);
    }

    private static Map<String, Double> parseEvaluation(List<String> lines) {
        Map<String, Double> values = new LinkedHashMap<String, Double>();
        for (String raw : lines) {
            String comment = stripComment(raw);
            if (!comment.startsWith(PREFIX)) {
                continue;
            }
            int eq = comment.indexOf('=');
            if (eq <= PREFIX.length()) {
                continue;
            }
            String key = comment.substring(PREFIX.length(), eq).trim();
            try {
                values.put(key, Double.valueOf(comment.substring(eq + 1).trim()));
            } catch (NumberFormatException ignored) {
                // Keep the result readable when one metric is malformed.
            }
        }
        return Collections.unmodifiableMap(values);
    }

    private static List<String> readLeadingComments(Path path) throws IOException {
        List<String> lines = new ArrayList<String>();
        try (BufferedReader reader = Files.newBufferedReader(
                path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null
                    && (line.trim().isEmpty() || line.startsWith("#"))) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static List<String> splitLines(String text) {
        List<String> lines = new ArrayList<String>();
        if (text == null || text.isEmpty()) {
            return lines;
        }
        for (String line : text.split("\\r?\\n", -1)) {
            lines.add(line);
        }
        return lines;
    }

    private static String stripComment(String line) {
        if (line == null) {
            return "";
        }
        String text = line.trim();
        return text.startsWith("#") ? text.substring(1).trim() : text;
    }

    private static void appendLine(StringBuilder text, String line) {
        if (line != null && !line.trim().isEmpty()) {
            text.append(line).append('\n');
        }
    }
}
