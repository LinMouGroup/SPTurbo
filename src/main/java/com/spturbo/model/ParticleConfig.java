package com.spturbo.model;

import java.util.Random;

/**
 * 单个粒子的运动配置。
 *
 * <p>包含运动模型及其对应的全部参数。
 * 通过 {@link #randomFor(MotionModel, Random, SimulationConfig)} 按全局
 * 成像范围自动生成随机参数。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public class ParticleConfig {

    // ==================== 随机范围常量 ====================

    /** 布朗扩散系数 D 的下界 (&mu;m&sup2;/s) */
    public static final double BROWNIAN_D_MIN = 0.05;
    /** 布朗扩散系数 D 的上界 (&mu;m&sup2;/s) */
    public static final double BROWNIAN_D_MAX = 10.0;
    /** 成像 PSF sigma 的下界 (px) */
    public static final double PSF_SIGMA_MIN = 1.0;
    /** 成像 PSF sigma 的上界 (px) */
    public static final double PSF_SIGMA_MAX = 2.5;
    /** 亮度倍率的下界 */
    public static final double BRIGHTNESS_MIN = 0.3;
    /** 亮度倍率的上界 */
    public static final double BRIGHTNESS_MAX = 2.0;

    /** 运动模型 */
    public MotionModel model = MotionModel.BROWNIAN;

    // ---- 布朗运动 / 闪烁 ----
    /** 扩散系数 D (&mu;m&sup2;/s) */
    public double brownianD = 1.0;
    /** 闪烁 off→on 速率 (1/s) */
    public double blinkOnRate = 10.0;
    /** 闪烁 on→off 速率 (1/s) */
    public double blinkOffRate = 10.0;

    // ---- 定向运动 ----
    /** 扩散系数 D (&mu;m&sup2;/s) */
    public double directedD = 0.5;
    /** 漂移速度 v (&mu;m/s) */
    public double directedV = 2.0;
    /** 运动方向角度 (&deg;) */
    public double directedAngleDeg = 0;

    // ---- 受限扩散 ----
    /** {@code true} 为硬边界反射，{@code false} 为软势阱 */
    public boolean confinedHardBoundary = true;
    /** 约束半径 (nm) */
    public double confinedR = 200;

    // ---- CTRW ----
    /** 反常指数 &alpha; (0 &lt; &alpha; &lt; 1) */
    public double ctrwAlpha = 0.7;
    /** 扩散系数 D (&mu;m&sup2;/s) */
    public double ctrwD = 1.0;
    /** 等待期是否保持位置不变 */
    public boolean ctrwHoldDuringWait = true;

    // ---- 多状态切换 ----
    /** 自由扩散态扩散系数 D (&mu;m&sup2;/s) */
    public double msDfree = 1.0;
    /** 定向运动态扩散系数 D (&mu;m&sup2;/s) */
    public double msDdir = 0.5;
    /** 定向运动态速度 v (&mu;m/s) */
    public double msV = 2.0;
    /** 每帧状态切换概率，旧版硬编码为 5% */
    public double stateSwitchRate = 0.05;

    // ---- 成像属性（每个粒子独立随机） ----
    /** PSF 高斯核宽度 (像素)，典型衍射极限 1.0 ~ 2.5 px */
    public double psfSigma = 1.5;
    /** 亮度倍率（相对基准信号），0.3 ~ 2.0 */
    public double brightness = 1.0;
    /** 该粒子是否失焦 */
    public boolean outOfFocus = false;

    // ==================== 工厂方法 ====================

    /** 使用典型范围生成随机参数。 */
    public static ParticleConfig randomFor(MotionModel model, Random rand) {
        return randomFor(model, rand, true, 1.0);
    }

    /**
     * 根据运动模型生成粒子配置，可指定是否随机化布朗扩散系数。
     *
     * @param model      目标运动模型
     * @param rand       随机数生成器
     * @param randomizeD true 时按典型范围随机 D，false 时所有布朗型 D 使用 fixedD
     * @param fixedD     固定扩散系数 (um^2/s)，仅 randomizeD=false 时生效
     * @return 参数已生成的 ParticleConfig
     */
    public static ParticleConfig randomFor(MotionModel model, Random rand,
            boolean randomizeD, double fixedD) {
        return randomFor(model, rand, randomizeD, fixedD, new SimulationConfig());
    }

    /**
     * 按全局配置生成粒子配置，消费 PSF 范围、亮度范围、受限 D、
     * 状态切换率、CTRW 等待语义与失焦比例。
     *
     * @param model      目标运动模型
     * @param rand       随机数生成器
     * @param randomizeD 是否随机化布朗 D
     * @param fixedD     固定布朗 D
     * @param config     全局配置
     * @return 参数已生成的 ParticleConfig
     */
    public static ParticleConfig randomFor(MotionModel model, Random rand,
            boolean randomizeD, double fixedD, SimulationConfig config) {
        if (model == null || rand == null || config == null) {
            throw new IllegalArgumentException(
                    "Model, random generator and config are required.");
        }
        if (!randomizeD && !(fixedD > 0.0)) {
            throw new IllegalArgumentException("Fixed D must be > 0.");
        }
        ParticleConfig c = new ParticleConfig();
        c.model = model;
        c.stateSwitchRate = config.stateSwitchRate;
        c.ctrwHoldDuringWait = config.ctrwHoldDuringWait;
        c.outOfFocus = rand.nextDouble() < config.outOfFocusFraction;

        switch (model) {
            case BROWNIAN:
                c.brownianD = randomizeD
                        ? round(BROWNIAN_D_MIN
                                + rand.nextDouble() * (BROWNIAN_D_MAX - BROWNIAN_D_MIN), 2)
                        : round(fixedD, 2);
                break;

            case DIRECTED:
                c.directedD = round(0.05 + rand.nextDouble() * 4.95, 2);
                c.directedV = round(0.3 + rand.nextDouble() * 9.7, 2);
                c.directedAngleDeg = round(rand.nextDouble() * 360, 1);
                break;

            case CONFINED:
                c.confinedHardBoundary = rand.nextBoolean();
                c.confinedR = round(30 + rand.nextDouble() * 470, 1);
                c.brownianD = randomizeD
                        ? round(0.1 + rand.nextDouble() * 4.9, 2)
                        : round(fixedD, 2);
                break;

            case CTRW:
                c.ctrwAlpha = round(0.15 + rand.nextDouble() * 0.75, 2);
                c.ctrwD = round(0.05 + rand.nextDouble() * 4.95, 2);
                break;

            case MULTISTATE:
                c.msDfree = round(0.5 + rand.nextDouble() * 9.5, 2);
                c.msDdir = round(0.1 + rand.nextDouble() * 2.9, 2);
                c.msV = round(0.5 + rand.nextDouble() * 9.5, 2);
                break;

            case STATIONARY:
                break;

            case BLINKING:
                c.brownianD = randomizeD
                        ? round(BROWNIAN_D_MIN
                                + rand.nextDouble() * (BROWNIAN_D_MAX - BROWNIAN_D_MIN), 2)
                        : round(fixedD, 2);
                c.blinkOnRate = round(config.blinkOnRateMin
                        + rand.nextDouble() * (config.blinkOnRateMax
                                - config.blinkOnRateMin), 2);
                c.blinkOffRate = round(config.blinkOffRateMin
                        + rand.nextDouble() * (config.blinkOffRateMax
                                - config.blinkOffRateMin), 2);
                break;
        }

        c.psfSigma = round(config.psfSigmaMin
                + rand.nextDouble() * (config.psfSigmaMax - config.psfSigmaMin), 2);
        c.brightness = round(config.brightnessMin
                + rand.nextDouble() * (config.brightnessMax - config.brightnessMin), 2);

        return c;
    }

    /**
     * 校验粒子参数，非法时抛出 {@link IllegalArgumentException}。
     */
    public void validate() {
        if (model == null) {
            throw new IllegalArgumentException("Motion model is required.");
        }
        if (!(psfSigma > 0.0)) {
            throw new IllegalArgumentException("PSF sigma must be > 0.");
        }
        if (!(brightness > 0.0)) {
            throw new IllegalArgumentException("Brightness must be > 0.");
        }
        if (!(stateSwitchRate >= 0.0 && stateSwitchRate <= 1.0)) {
            throw new IllegalArgumentException("State switch rate must be in [0, 1].");
        }
        switch (model) {
            case BROWNIAN:
                if (!(brownianD > 0.0)) {
                    throw new IllegalArgumentException("Brownian D must be > 0.");
                }
                break;
            case BLINKING:
                if (!(brownianD > 0.0)) {
                    throw new IllegalArgumentException("Brownian D must be > 0.");
                }
                if (!(blinkOnRate > 0.0) || !(blinkOffRate > 0.0)) {
                    throw new IllegalArgumentException(
                            "Blink on/off rates must be > 0.");
                }
                break;
            case DIRECTED:
                if (!(directedD >= 0.0)) {
                    throw new IllegalArgumentException("Directed D must be >= 0.");
                }
                break;
            case CONFINED:
                if (!(confinedR > 0.0)) {
                    throw new IllegalArgumentException("Confinement radius must be > 0.");
                }
                if (!(brownianD > 0.0)) {
                    throw new IllegalArgumentException("Brownian D must be > 0.");
                }
                break;
            case CTRW:
                if (!(ctrwAlpha > 0.0 && ctrwAlpha < 1.0)) {
                    throw new IllegalArgumentException("CTRW alpha must be in (0, 1).");
                }
                if (!(ctrwD > 0.0)) {
                    throw new IllegalArgumentException("CTRW D must be > 0.");
                }
                break;
            case MULTISTATE:
                if (!(msDfree > 0.0) || !(msDdir > 0.0)) {
                    throw new IllegalArgumentException("Multi-state D values must be > 0.");
                }
                break;
            case STATIONARY:
                break;
            default:
                break;
        }
    }

    /**
     * 生成描述当前参数的英文字符串，用于 CSV 注释行。
     *
     * @return 参数摘要，例如 "Brownian (Free Diffusion) [D=1.23 um^2/s]"
     */
    public String toParamString() {
        StringBuilder sb = new StringBuilder();
        sb.append(model.label).append(" [");

        switch (model) {
            case BROWNIAN:
                sb.append("D=").append(brownianD).append(" um^2/s");
                break;
            case DIRECTED:
                sb.append("D=").append(directedD).append(" um^2/s")
                  .append(", v=").append(directedV).append(" um/s")
                  .append(", theta=").append(directedAngleDeg).append(" deg");
                break;
            case CONFINED:
                sb.append(confinedHardBoundary ? "Hard Boundary" : "Soft Potential")
                  .append(", R=").append(confinedR).append(" nm")
                  .append(", D=").append(brownianD).append(" um^2/s");
                break;
            case CTRW:
                sb.append("alpha=").append(ctrwAlpha)
                  .append(", D=").append(ctrwD).append(" um^2/s")
                  .append(", hold=").append(ctrwHoldDuringWait);
                break;
            case MULTISTATE:
                sb.append("Dfree=").append(msDfree).append(" um^2/s")
                  .append(", Ddir=").append(msDdir).append(" um^2/s")
                  .append(", v=").append(msV).append(" um/s")
                  .append(", switch=").append(stateSwitchRate);
                break;
            case STATIONARY:
                sb.append("D=0");
                break;
            case BLINKING:
                sb.append("D=").append(brownianD).append(" um^2/s")
                  .append(", kOn=").append(blinkOnRate).append("/s")
                  .append(", kOff=").append(blinkOffRate).append("/s");
                break;
        }

        sb.append("]");
        sb.append(" sigma=").append(psfSigma).append("px")
          .append(" intensity=").append(brightness).append("x");
        if (outOfFocus) {
            sb.append(" out_of_focus=true");
        }
        return sb.toString();
    }

    private static double round(double v, int decimals) {
        double s = Math.pow(10, decimals);
        return Math.round(v * s) / s;
    }
}
