package com.spturbo.model;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 模拟真值导出器，委托 {@link GroundTruthCsv} 写出多层 Ground Truth。
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public final class TrajectoryExporter {

    private TrajectoryExporter() {
        // 工具类，禁止实例化
    }

    /** 导出到当前工作目录。 */
    public static void saveCsv(GroundTruth truth) throws IOException {
        saveCsv(truth, Paths.get(System.getProperty("user.dir"),
                "simulated_groundtruth.csv"));
    }

    /**
     * 导出到指定路径。
     *
     * @param truth      多层真值
     * @param outputPath 输出 CSV 路径
     * @throws IOException 写失败时抛出
     */
    public static void saveCsv(GroundTruth truth, Path outputPath)
            throws IOException {
        GroundTruthCsv.write(outputPath, truth);
    }
}
