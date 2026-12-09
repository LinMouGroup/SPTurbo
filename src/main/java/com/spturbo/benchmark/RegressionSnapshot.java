package com.spturbo.benchmark;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 固定种子基准的指标回归快照。
 *
 * <p>资源格式为带 {@code #} 注释头的 CSV：{@code scenario_id,metric,expected,tolerance}。
 * 快照由 {@link BenchmarkArtifacts} 生成，测试只读不写。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class RegressionSnapshot {

    /** 相对 classpath 的资源路径。 */
    public static final Path RESOURCE = Paths("benchmarks/regression-snapshot.csv");

    /** 绝对容差；模拟与算法均固定 seed，超出即视为回归。 */
    public static final double TOLERANCE = 1e-4;

    private final List<Row> rows;

    private RegressionSnapshot(List<Row> rows) {
        this.rows = Collections.unmodifiableList(rows);
    }

    /** 从资源流读取快照。 */
    public static RegressionSnapshot load(InputStream in) throws IOException {
        if (in == null) {
            throw new IllegalArgumentException("Snapshot stream is required.");
        }
        List<Row> rows = new ArrayList<Row>();
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")
                    || trimmed.startsWith("scenario_id,")) {
                continue;
            }
            String[] parts = trimmed.split(",", -1);
            if (parts.length != 4) {
                throw new IOException("Invalid regression snapshot row: " + line);
            }
            rows.add(new Row(parts[0], parts[1],
                    parse(parts[2], line), parse(parts[3], line)));
        }
        if (rows.isEmpty()) {
            throw new IOException("Regression snapshot is empty.");
        }
        return new RegressionSnapshot(rows);
    }

    /** 该场景的所有快照行。 */
    public List<Row> rowsFor(String scenarioId) {
        List<Row> found = new ArrayList<Row>();
        for (Row row : rows) {
            if (row.scenarioId.equals(scenarioId)) {
                found.add(row);
            }
        }
        return found;
    }

    /** 当前结果是否与快照一致。 */
    public boolean matches(BenchmarkResult result) {
        return failures(result).length() == 0;
    }

    /** 返回相对快照的偏差说明，空串表示一致。 */
    public String failures(BenchmarkResult result) {
        StringBuilder sb = new StringBuilder();
        for (Row row : rowsFor(result.scenarioId)) {
            double actual = result.metric(row.metric);
            if (Math.abs(actual - row.expected) > row.tolerance) {
                if (sb.length() > 0) {
                    sb.append("; ");
                }
                sb.append(String.format(Locale.US,
                        "%s expected %.6f got %.6f (tol %.6f)",
                        row.metric, Double.valueOf(row.expected),
                        Double.valueOf(actual), Double.valueOf(row.tolerance)));
            }
        }
        return sb.toString();
    }

    /** 生成快照文本。 */
    public static String render(List<BenchmarkResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Phase 4 regression snapshot: fixed-seed metrics\n");
        sb.append("# Regenerate with BenchmarkArtifacts after an intentional algorithm change.\n");
        sb.append("# Absolute tolerance=").append(TOLERANCE).append('\n');
        sb.append("scenario_id,metric,expected,tolerance\n");
        for (BenchmarkResult result : results) {
            for (java.util.Map.Entry<String, Double> e : result.metrics().entrySet()) {
                sb.append(String.format(Locale.US, "%s,%s,%.9f,%.9f%n",
                        result.scenarioId, e.getKey(), e.getValue(),
                        Double.valueOf(TOLERANCE)));
            }
        }
        return sb.toString();
    }

    /** 写出快照文件。 */
    public static void write(Path path, List<BenchmarkResult> results)
            throws IOException {
        Files.write(path, render(results).getBytes(StandardCharsets.UTF_8));
    }

    private static double parse(String value, String line) throws IOException {
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            throw new IOException("Invalid number in row: " + line, e);
        }
    }

    private static Path Paths(String name) {
        return java.nio.file.Paths.get(name);
    }

    /** 快照单行。 */
    public static final class Row {
        public final String scenarioId;
        public final String metric;
        public final double expected;
        public final double tolerance;

        Row(String scenarioId, String metric, double expected, double tolerance) {
            this.scenarioId = scenarioId;
            this.metric = metric;
            this.expected = expected;
            this.tolerance = tolerance;
        }
    }
}
