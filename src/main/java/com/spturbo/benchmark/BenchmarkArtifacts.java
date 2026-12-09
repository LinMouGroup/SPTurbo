package com.spturbo.benchmark;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 生成 Phase 4 黄金数据、回归快照与能力矩阵。
 *
 * <p>只在切换到新的算法基线时手工运行；测试代码只读这些产物。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class BenchmarkArtifacts {

    /** 当前算法基线版本。 */
    public static final String VERSION = "1.7.0-phase4";

    private BenchmarkArtifacts() {
    }

    /**
     * @param args {@code golden} / {@code snapshot} / {@code matrix} / {@code all}
     */
    public static void main(String[] args) throws Exception {
        String mode = args == null || args.length == 0 ? "all" : args[0];
        Path resources = Paths.get("src", "test", "resources");
        Files.createDirectories(resources);

        if ("golden".equals(mode)) {
            writeGolden(resources);
            System.out.println("Golden benchmark data written to " + resources);
            return;
        }
        if ("snapshot".equals(mode) || "matrix".equals(mode)
                || "all".equals(mode)) {
            List<BenchmarkResult> results = runAll();
            if ("snapshot".equals(mode) || "all".equals(mode)) {
                Path path = resources.resolve(RegressionSnapshot.RESOURCE);
                ensureParent(path);
                RegressionSnapshot.write(path, results);
                System.out.println("Regression snapshot written to " + path);
            }
            if ("matrix".equals(mode) || "all".equals(mode)) {
                Path path = resources.resolve(CapabilityMatrix.RESOURCE);
                ensureParent(path);
                CapabilityMatrix.write(path, VERSION, results);
                System.out.println("Capability matrix written to " + path);
            }
            if ("all".equals(mode)) {
                writeGoldenResources(resources, results);
            }
            return;
        }
        throw new IllegalArgumentException("Unknown mode: " + mode);
    }

    /** 运行全部场景。 */
    public static List<BenchmarkResult> runAll() throws Exception {
        List<BenchmarkResult> results = new ArrayList<BenchmarkResult>();
        for (BenchmarkScenario scenario : BenchmarkCatalog.all()) {
            Path work = Files.createTempDirectory("spt-benchmark-");
            try {
                results.add(BenchmarkRunner.run(scenario, work));
            } finally {
                deleteRecursively(work);
            }
        }
        return results;
    }

    /** 单独生成黄金数据（会重新运行流水线）。 */
    public static void writeGolden(Path resources) throws Exception {
        List<BenchmarkResult> results = runAll();
        writeGoldenResources(resources, results);
    }

    private static void writeGoldenResources(Path resources,
            List<BenchmarkResult> results) throws Exception {
        Path goldenDir = resources.resolve("benchmarks").resolve("golden");
        Files.createDirectories(goldenDir);
        for (BenchmarkScenario scenario : BenchmarkCatalog.all()) {
            Path work = Files.createTempDirectory("spt-golden-");
            try {
                BenchmarkRunner.run(scenario, work);
                Path source = work.resolve(scenario.groundTruthFileName());
                Path target = goldenDir.resolve(scenario.id + "-groundtruth.csv");
                Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                deleteRecursively(work);
            }
        }
        Path manifest = resources.resolve("benchmarks").resolve("scenarios.csv");
        ensureParent(manifest);
        Files.write(manifest,
                BenchmarkCatalog.renderManifest().getBytes(StandardCharsets.UTF_8));
        System.out.println("Golden data written to " + goldenDir);
    }

    private static void ensureParent(Path path) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        List<Path> paths = new ArrayList<Path>();
        Files.walk(dir).forEach(paths::add);
        paths.sort(Comparator.reverseOrder());
        for (Path path : paths) {
            Files.deleteIfExists(path);
        }
    }
}
