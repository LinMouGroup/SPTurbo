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
    public int frames = 50;

    /** 像素尺寸 (nm/pixel) */
    public double pixelSize = 100;

    /** 信噪比 SNR */
    public double snr = 10;

    /** 定位误差 (nm) */
    public double locError = 10;

    /** 帧率 (fps)，由 UI 设置并换算 dt */
    public double fps = 100.0;

    /** 时间步长 (s)，由 setFps 换算，默认 10 ms */
    public double dt = 0.01;

    /** 是否逐粒子随机化扩散系数 D */
    public boolean randomizeD = true;

    /** 固定扩散系数 D (μm²/s)，仅在 randomizeD=false 时生效 */
    public double brownianD = 1.0;

    /** 粒子总数 */
    public int particleCount = 50;

    // ==================== 模型选择 ====================

    /**
     * 用户通过复选框选中的运动模型列表。
     * 粒子会从中随机分配。
     */
    public List<MotionModel> selectedModels = new ArrayList<>();

    // ==================== 粒子配置（运行时生成） ====================

    /** 由随机分配生成的粒子配置列表 */
    public final List<ParticleConfig> particles = new ArrayList<>();

    /** 设置帧率并同步换算时间步长。 */
    public void setFps(double value) {
        if (!(value > 0.0)) {
            throw new IllegalArgumentException("Frame rate must be > 0.");
        }
        this.fps = value;
        this.dt = 1.0 / value;
    }

    /**
     * 清除已生成的粒子配置。
     */
    public void clearParticles() {
        particles.clear();
    }
}
