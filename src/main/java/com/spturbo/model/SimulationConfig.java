package com.spturbo.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 模拟数据生成的全局配置容器。
 *
 * <p>聚合所有 UI 解析出的公共参数、选中的运动模型列表，
 * 以及由后台随机分配生成的粒子配置列表。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public class SimulationConfig {

    // ==================== 公共参数 ====================

    /** 图像分辨率（像素） */
    public int resolution = 256;

    /** 总帧数 */
    public int frames = 100;

    /** 像素尺寸 (nm/pixel) */
    public double pixelSize = 100;

    /** 信噪比 SNR */
    public double snr = 10;

    /** 定位误差 (nm) */
    public double locError = 10;

    /** 时间步长 (s)，默认 10 ms */
    public double dt = 0.01;

    /** 粒子总数 */
    public int particleCount = 1;

    // ==================== 模型选择 ====================

    /**
     * 用户通过复选框选中的运动模型列表。
     * 粒子会从中随机分配。
     */
    public List<MotionModel> selectedModels = new ArrayList<>();

    // ==================== 粒子配置（运行时生成） ====================

    /** 由随机分配生成的粒子配置列表 */
    public final List<ParticleConfig> particles = new ArrayList<>();

    /**
     * 清除已生成的粒子配置。
     */
    public void clearParticles() {
        particles.clear();
    }
}
