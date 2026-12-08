package com.spturbo.model;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;

/**
 * 轨迹数据 CSV 导出器。
 *
 * <p>将多条粒子的真实轨迹和观测轨迹保存为 CSV 文件，文件头注释包含模拟参数，
 * 以及每个粒子的模型分配和随机参数详情。内部轨迹坐标仍以 nm 保存。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public final class TrajectoryExporter {

    private TrajectoryExporter() {
        // 工具类，禁止实例化
    }

    /** 导出到当前工作目录，定位误差记为 0。 */
    public static void saveCsv(List<ParticleConfig> particles,
            List<double[][]> trueTrajs, List<double[][]> obsTrajs,
            double pixelSize) throws IOException {
        Path outputPath = Paths.get(System.getProperty("user.dir"),
                "simulated_groundtruth.csv");
        saveCsv(particles, trueTrajs, obsTrajs, pixelSize, 0.0, outputPath);
    }

    /** 导出到指定路径，定位误差记为 0。 */
    public static void saveCsv(List<ParticleConfig> particles,
            List<double[][]> trueTrajs, List<double[][]> obsTrajs,
            double pixelSize, Path outputPath) throws IOException {
        saveCsv(particles, trueTrajs, obsTrajs, pixelSize, 0.0, outputPath);
    }

    /**
     * 将轨迹导出到指定路径，并写入 µm/nm 参数注释。
     *
     * @param particles  粒子配置列表
     * @param trueTrajs  真实轨迹列表（nm）
     * @param obsTrajs   观测轨迹列表（nm）
     * @param pixelSize  像素尺寸 (nm/pixel)
     * @param locError   定位误差 (nm)
     * @param outputPath 输出 CSV 路径
     * @throws IOException CSV 写入失败时抛出
     */
    public static void saveCsv(List<ParticleConfig> particles,
            List<double[][]> trueTrajs, List<double[][]> obsTrajs,
            double pixelSize, double locError, Path outputPath)
            throws IOException {
        if (particles == null || trueTrajs == null
                || obsTrajs == null || outputPath == null) {
            throw new IllegalArgumentException("CSV inputs must not be null.");
        }
        if (trueTrajs.isEmpty() || trueTrajs.size() != obsTrajs.size()
                || trueTrajs.size() != particles.size()) {
            throw new IllegalArgumentException(
                    "Particles and trajectory lists must have the same non-zero size.");
        }
        if (!(pixelSize > 0.0)) {
            throw new IllegalArgumentException("Pixel size must be > 0.");
        }
        if (!(locError >= 0.0)) {
            throw new IllegalArgumentException("Localization error must be >= 0.");
        }

        int frames = trueTrajs.get(0)[0].length;
        try (BufferedWriter writer = Files.newBufferedWriter(
                outputPath, StandardCharsets.UTF_8)) {
            writer.write("# === Simulation Parameters ===");
            writer.newLine();
            writer.write(String.format(Locale.US,
                    "# pixel_size_um=%.6f", pixelSize / 1000.0));
            writer.newLine();
            writer.write(String.format(Locale.US,
                    "# pixel_size_nm=%.2f", pixelSize));
            writer.newLine();
            writer.write(String.format(Locale.US,
                    "# loc_error_um=%.6f", locError / 1000.0));
            writer.newLine();
            writer.write(String.format(Locale.US,
                    "# loc_error_nm=%.2f", locError));
            writer.newLine();

            writer.write("# === Particle Model Assignments ===");
            writer.newLine();
            writer.write("# total particles: " + particles.size());
            writer.newLine();
            for (int i = 0; i < particles.size(); i++) {
                writer.write("# particle_" + (i + 1) + ": "
                        + particles.get(i).toParamString());
                writer.newLine();
            }
            writer.write("# === Trajectory Data ===");
            writer.newLine();
            writer.write("particle_index,frame,"
                    + "true_x_nm,true_y_nm,obs_x_nm,obs_y_nm,"
                    + "obs_x_px,obs_y_px");
            writer.newLine();

            for (int p = 0; p < trueTrajs.size(); p++) {
                double[][] trueTraj = trueTrajs.get(p);
                double[][] obsTraj = obsTrajs.get(p);
                for (int f = 0; f < frames; f++) {
                    writer.write(String.format(Locale.US,
                            "%d,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f%n",
                            p + 1, f + 1,
                            trueTraj[0][f], trueTraj[1][f],
                            obsTraj[0][f], obsTraj[1][f],
                            obsTraj[0][f] / pixelSize,
                            obsTraj[1][f] / pixelSize));
                }
            }
        }
    }
}
