package com.spturbo.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 模拟数据生成的全局配置容器。
 *
 * <p>聚合所有 UI 解析出的公共参数、选中的运动模型列表，
 * 以及由后台随机分配生成的粒子配置列表。成像物理参数全部可配置，
 * 默认值与旧版硬编码行为一致。</p>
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

    /**
     * 随机种子。为 null 时使用系统熵初始化，非 null 时同一 seed 产生完全相同的模拟结果。
     */
    public Long seed = null;

    // ==================== 成像物理参数 ====================

    /** PSF 形状，默认各向同性高斯 */
    public PsfShape psfShape = PsfShape.GAUSSIAN;
    /** 各向异性长轴/短轴比，1 表示各向同性 */
    public double anisotropyRatio = 1.0;
    /** 各向异性旋转角 (deg) */
    public double anisotropyAngleDeg = 0.0;

    /** 每粒子 PSF sigma 下界 (px) */
    public double psfSigmaMin = ParticleConfig.PSF_SIGMA_MIN;
    /** 每粒子 PSF sigma 上界 (px) */
    public double psfSigmaMax = ParticleConfig.PSF_SIGMA_MAX;

    /** 每粒子亮度倍率下界 */
    public double brightnessMin = ParticleConfig.BRIGHTNESS_MIN;
    /** 每粒子亮度倍率上界 */
    public double brightnessMax = ParticleConfig.BRIGHTNESS_MAX;

    /** 闪烁粒子 off→on 速率下界 (1/s) */
    public double blinkOnRateMin = 5.0;
    /** 闪烁粒子 off→on 速率上界 (1/s) */
    public double blinkOnRateMax = 50.0;
    /** 闪烁粒子 on→off 速率下界 (1/s) */
    public double blinkOffRateMin = 5.0;
    /** 闪烁粒子 on→off 速率上界 (1/s) */
    public double blinkOffRateMax = 50.0;

    /** 背景噪声模型 */
    public NoiseModel noiseModel = NoiseModel.GAUSSIAN;
    /** 常量背景电平 (ADU)，默认 0 */
    public double backgroundLevel = 0.0;

    /** 全局漂移 x 分量 (px/frame) */
    public double driftXPxPerFrame = 0.0;
    /** 全局漂移 y 分量 (px/frame) */
    public double driftYPxPerFrame = 0.0;

    /** 每帧光漂白比例，0 表示不漂白 */
    public double photobleaching = 0.0;
    /** 失焦粒子比例，0 表示全部在焦 */
    public double outOfFocusFraction = 0.0;

    // ==================== 运动模型参数 ====================

    /** 多状态模型每帧切换概率，旧版硬编码为 5% */
    public double stateSwitchRate = 0.05;
    /**
     * CTRW 等待期是否保持位置不变。
     * <p>false 为旧版行为：等待期内每帧累加同一位移；true 为文档语义：
     * 等待期内位置不变，等待结束后跳一次。</p>
     */
    public boolean ctrwHoldDuringWait = true;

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

    /**
     * 按 seed 构造本次模拟专用的随机源。
     *
     * <p>seed 为 null 时用系统熵初始化，行为与旧版一致；非 null 时
     * 同一 seed 产生完全相同的随机序列。</p>
     *
     * @return 本次模拟使用的随机源
     */
    public Random newRandom() {
        return seed == null ? new Random() : new Random(seed.longValue());
    }

    /** 集中校验全局参数，非法时抛出 {@link IllegalArgumentException}。 */
    public void validate() {
        if (!(resolution > 0)) {
            throw new IllegalArgumentException("Resolution must be > 0.");
        }
        if (!(frames > 0)) {
            throw new IllegalArgumentException("Frames must be > 0.");
        }
        if (!(pixelSize > 0.0)) {
            throw new IllegalArgumentException("Pixel size must be > 0 nm/pixel.");
        }
        if (!(snr > 0.0)) {
            throw new IllegalArgumentException("SNR must be > 0.");
        }
        if (!(locError >= 0.0)) {
            throw new IllegalArgumentException("Localization error must be >= 0 nm.");
        }
        if (!(fps > 0.0)) {
            throw new IllegalArgumentException("Frame rate must be > 0.");
        }
        if (!(particleCount > 0)) {
            throw new IllegalArgumentException("Particle count must be > 0.");
        }
        if (!randomizeD && !(brownianD > 0.0)) {
            throw new IllegalArgumentException("Brownian D must be > 0.");
        }
        if (selectedModels == null || selectedModels.isEmpty()) {
            throw new IllegalArgumentException("At least one motion model is required.");
        }
        validateRange(psfSigmaMin, psfSigmaMax, "PSF sigma");
        validateRange(brightnessMin, brightnessMax, "Brightness");
        if (psfShape == null) {
            throw new IllegalArgumentException("PSF shape is required.");
        }
        if (!(anisotropyRatio >= 1.0)) {
            throw new IllegalArgumentException("Anisotropy ratio must be >= 1.");
        }
        validateRange(blinkOnRateMin, blinkOnRateMax, "Blink on rate");
        validateRange(blinkOffRateMin, blinkOffRateMax, "Blink off rate");
        if (noiseModel == null) {
            throw new IllegalArgumentException("Noise model is required.");
        }
        if (!(backgroundLevel >= 0.0)) {
            throw new IllegalArgumentException("Background level must be >= 0.");
        }
        if (!(photobleaching >= 0.0 && photobleaching < 1.0)) {
            throw new IllegalArgumentException("Photobleaching must be in [0, 1).");
        }
        if (!(outOfFocusFraction >= 0.0 && outOfFocusFraction <= 1.0)) {
            throw new IllegalArgumentException(
                    "Out-of-focus fraction must be in [0, 1].");
        }
        if (!(stateSwitchRate >= 0.0 && stateSwitchRate <= 1.0)) {
            throw new IllegalArgumentException("State switch rate must be in [0, 1].");
        }
    }

    private static void validateRange(double min, double max, String name) {
        if (!(min > 0.0) || !(max >= min)) {
            throw new IllegalArgumentException(
                    name + " range must satisfy 0 < min <= max.");
        }
    }
}
