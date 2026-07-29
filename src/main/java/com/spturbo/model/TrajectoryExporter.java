package com.spturbo.model;

import java.io.PrintWriter;
import java.util.List;

/**
 * 轨迹数据 CSV 导出器。
 *
 * <p>将多条粒子的真实轨迹和观测轨迹保存为 CSV 文件，
 * 文件头部注释包含每个粒子的模型分配及随机参数详情。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public class TrajectoryExporter {

    private TrajectoryExporter() {
        // 工具类，禁止实例化
    }

    /**
     * 将多条粒子轨迹导出为 CSV 文件。
     *
     * @param particles  粒子配置列表（含模型类型和随机参数）
     * @param trueTrajs  真实轨迹列表
     * @param obsTrajs   观测轨迹列表
     * @param pixelSize  像素尺寸 (nm/pixel)
     */
    public static void saveCsv(List<ParticleConfig> particles,
            List<double[][]> trueTrajs, List<double[][]> obsTrajs,
            double pixelSize) {
        try {
            String filePath = System.getProperty("user.dir")
                    + "/simulated_trajectory.csv";
            try (PrintWriter pw = new PrintWriter(filePath, "UTF-8")) {
                // === 注释头：每个粒子的模型与参数 ===
                pw.println("# === Particle Model Assignments ===");
                pw.println("# total particles: " + particles.size());
                for (int i = 0; i < particles.size(); i++) {
                    pw.println("# particle_" + (i + 1) + ": "
                            + particles.get(i).toParamString());
                }
                pw.println("# === Trajectory Data ===");

                // === CSV 列头 ===
                pw.println("particle_index,frame,"
                        + "true_x_nm,true_y_nm,obs_x_nm,obs_y_nm,"
                        + "obs_x_px,obs_y_px");

                // === 数据行 ===
                int frames = trueTrajs.get(0)[0].length;
                for (int p = 0; p < trueTrajs.size(); p++) {
                    double[][] trueTraj = trueTrajs.get(p);
                    double[][] obsTraj  = obsTrajs.get(p);
                    for (int f = 0; f < frames; f++) {
                        pw.printf("%d,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f%n",
                                p + 1, f + 1,
                                trueTraj[0][f], trueTraj[1][f],
                                obsTraj[0][f], obsTraj[1][f],
                                obsTraj[0][f] / pixelSize,
                                obsTraj[1][f] / pixelSize);
                    }
                }
            }
        } catch (Exception e) {
            // 轨迹保存失败不阻断主流程
        }
    }
}
