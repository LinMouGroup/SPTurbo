package com.spturbo.benchmark;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Phase 4 测试共用的资源加载与临时目录工具。 */
final class BenchmarkTestSupport {

    private BenchmarkTestSupport() {
    }

    static RegressionSnapshot snapshot() throws IOException {
        try (InputStream in = resource(RegressionSnapshot.RESOURCE.toString())) {
            return RegressionSnapshot.load(in);
        }
    }

    static CapabilityMatrix matrix() throws IOException {
        try (InputStream in = resource(CapabilityMatrix.RESOURCE.toString())) {
            return CapabilityMatrix.load(in);
        }
    }

    static byte[] golden(String scenarioId) throws IOException {
        try (InputStream in = resource("benchmarks/golden/"
                + scenarioId + "-groundtruth.csv")) {
            if (in == null) {
                throw new IOException("Missing golden data for " + scenarioId);
            }
            byte[] buffer = new byte[8192];
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int count;
            while ((count = in.read(buffer)) > 0) {
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        }
    }

    static BenchmarkResult run(BenchmarkScenario scenario) throws Exception {
        Path work = Files.createTempDirectory("spt-bench-test-");
        try {
            return BenchmarkRunner.run(scenario, work);
        } finally {
            deleteRecursively(work);
        }
    }

    static void deleteRecursively(Path dir) throws IOException {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        List<Path> paths = new ArrayList<Path>();
        try (java.util.stream.Stream<Path> stream = Files.walk(dir)) {
            stream.forEach(paths::add);
        }
        paths.sort(Comparator.reverseOrder());
        for (Path path : paths) {
            Files.deleteIfExists(path);
        }
    }

    static String matrixFailures(CapabilityMatrix matrix,
            List<BenchmarkResult> results) {
        StringBuilder sb = new StringBuilder();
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
            if (!matrix.matches(level, passed, total)) {
                if (sb.length() > 0) {
                    sb.append("; ");
                }
                sb.append(level).append(" got ").append(passed).append('/')
                        .append(total);
            }
        }
        return sb.toString();
    }

    private static InputStream resource(String path) {
        InputStream in = BenchmarkTestSupport.class.getClassLoader()
                .getResourceAsStream(path);
        if (in == null) {
            throw new IllegalStateException("Missing benchmark resource: " + path);
        }
        return in;
    }
}
