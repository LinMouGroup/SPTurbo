package com.spturbo.evaluation;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * evaluation CSV 写出：所有模块共用的两列格式 metric,value。
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class EvaluationCsv {

    private EvaluationCsv() {
    }

    /**
     * 写出评估结果。
     *
     * @param path    输出路径
     * @param result  评估结果
     * @param comments 附加注释，可为 null
     * @throws IOException 写失败时抛出
     */
    public static void write(Path path, EvaluationResult result,
            List<String> comments) throws IOException {
        if (path == null || result == null) {
            throw new IllegalArgumentException("Path and result are required.");
        }
        try (PrintWriter pw = new PrintWriter(
                Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            pw.println("# module=Evaluation");
            pw.println("# evaluation_module=" + result.module);
            pw.println("# ground_truth_available=" + result.groundTruthAvailable);
            if (comments != null) {
                for (String comment : comments) {
                    if (comment != null && !comment.trim().isEmpty()) {
                        pw.println("# " + comment);
                    }
                }
            }
            pw.println("metric,value");
            for (Map.Entry<String, Double> e : result.metrics.entrySet()) {
                pw.println(String.format(Locale.US, "%s,%.6f",
                        e.getKey(), e.getValue().doubleValue()));
            }
        }
    }
}
