package com.spturbo.benchmark;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 算法版本的能力矩阵：记录每个难度级别通过到哪一级。
 *
 * <p>资源格式为带 {@code #} 注释头的 CSV：
 * {@code algorithm_version,level,passed,total,all_passed}。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class CapabilityMatrix {

    /** 相对 classpath 的资源路径。 */
    public static final Path RESOURCE = Paths("benchmarks/capability-matrix.csv");

    private final String version;
    private final Map<BenchmarkLevel, Entry> entries;

    private CapabilityMatrix(String version, Map<BenchmarkLevel, Entry> entries) {
        this.version = version;
        this.entries = Collections.unmodifiableMap(entries);
    }

    /** 从资源流读取能力矩阵。 */
    public static CapabilityMatrix load(InputStream in) throws IOException {
        if (in == null) {
            throw new IllegalArgumentException("Matrix stream is required.");
        }
        Map<BenchmarkLevel, Entry> entries =
                new LinkedHashMap<BenchmarkLevel, Entry>();
        String version = null;
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("#")) {
                if (trimmed.startsWith("# version=")) {
                    version = trimmed.substring("# version=".length()).trim();
                }
                continue;
            }
            if (trimmed.startsWith("algorithm_version,")) {
                continue;
            }
            String[] parts = trimmed.split(",", -1);
            if (parts.length != 5) {
                throw new IOException("Invalid capability matrix row: " + line);
            }
            if (version == null) {
                version = parts[0];
            }
            BenchmarkLevel level = BenchmarkLevel.valueOf(parts[1]);
            Entry entry = new Entry(parseInt(parts[2], line),
                    parseInt(parts[3], line), Boolean.parseBoolean(parts[4]));
            entries.put(level, entry);
        }
        if (entries.isEmpty()) {
            throw new IOException("Capability matrix is empty.");
        }
        return new CapabilityMatrix(version, entries);
    }

    /** 矩阵登记的算法版本。 */
    public String version() {
        return version;
    }

    /** 判断当前运行中该级别的通过情况是否与矩阵一致。 */
    public boolean matches(BenchmarkLevel level, int passed, int total) {
        Entry entry = entries.get(level);
        return entry != null && entry.passed == passed && entry.total == total
                && entry.allPassed == (passed == total);
    }

    /** 生成矩阵文本。 */
    public static String render(String version, List<BenchmarkResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Phase 4 capability matrix\n");
        sb.append("# version=").append(version).append('\n');
        sb.append('#').append(BenchmarkThresholds.describe()
                .replace('\n', ' ')).append('\n');
        sb.append("algorithm_version,level,passed,total,all_passed\n");
        for (BenchmarkLevel level : BenchmarkLevel.values()) {
            int total = 0;
            int passed = 0;
            for (BenchmarkResult result : results) {
                if (result.level == level) {
                    total++;
                    if (BenchmarkThresholds.passes(result)) {
                        passed++;
                    }
                }
            }
            sb.append(String.format(Locale.US, "%s,%s,%d,%d,%b%n",
                    version, level.name(), Integer.valueOf(passed),
                    Integer.valueOf(total), Boolean.valueOf(passed == total)));
        }
        return sb.toString();
    }

    /** 写出矩阵文件。 */
    public static void write(Path path, String version,
            List<BenchmarkResult> results) throws IOException {
        Files.write(path, render(version, results).getBytes(StandardCharsets.UTF_8));
    }

    private static int parseInt(String value, String line) throws IOException {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IOException("Invalid integer in row: " + line, e);
        }
    }

    private static Path Paths(String name) {
        return java.nio.file.Paths.get(name);
    }

    private static final class Entry {
        final int passed;
        final int total;
        final boolean allPassed;

        Entry(int passed, int total, boolean allPassed) {
            this.passed = passed;
            this.total = total;
            this.allPassed = allPassed;
        }
    }
}
