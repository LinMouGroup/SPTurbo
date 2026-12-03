package com.spturbo.model;

import java.util.Random;

/**
 * 单个粒子的运动配置。
 *
 * <p>包含运动模型及其对应的全部参数。
 * 通过 {@link #randomFor(MotionModel)} 可根据模型类型自动生成随机参数。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public class ParticleConfig {

    /** 运动模型 */
    public MotionModel model = MotionModel.BROWNIAN;

    // ---- 布朗运动 / 闪烁 ----
    /** 扩散系数 D (&mu;m&sup2;/s) */
    public double brownianD = 1.0;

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

    // ---- 多状态切换 ----
    /** 自由扩散态扩散系数 D (&mu;m&sup2;/s) */
    public double msDfree = 1.0;
    /** 定向运动态扩散系数 D (&mu;m&sup2;/s) */
    public double msDdir = 0.5;
    /** 定向运动态速度 v (&mu;m/s) */
    public double msV = 2.0;

    // ---- 成像属性（每个粒子独立随机） ----
    /** PSF 高斯核宽度 (像素)，典型衍射极限 1.0 ~ 2.5 px */
    public double psfSigma = 1.5;
    /** 亮度倍率（相对基准信号），0.3 ~ 2.0 */
    public double brightness = 1.0;

    // ==================== 工厂方法 ====================

    /**
     * 根据运动模型生成一份随机参数配置。
     * 各参数范围基于典型 SPT 实验经验设定。
     *
     * @param model 目标运动模型
     * @param rand  随机数生成器
     * @return 参数已随机化的 ParticleConfig
     */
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
        if (model == null || rand == null) {
            throw new IllegalArgumentException("Model and random generator are required.");
        }
        if (!randomizeD && !(fixedD > 0.0)) {
            throw new IllegalArgumentException("Fixed D must be > 0.");
        }
        ParticleConfig c = new ParticleConfig();
        c.model = model;

        switch (model) {
            case BROWNIAN:
                c.brownianD = randomizeD
                        ? round(0.05 + rand.nextDouble() * 9.95, 2)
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
                // 无额外参数，仅含定位误差
                break;

            case BLINKING:
                c.brownianD = randomizeD
                        ? round(0.05 + rand.nextDouble() * 9.95, 2)
                        : round(fixedD, 2);
                break;
        }

        // 成像属性：每个粒子独立随机
        c.psfSigma   = round(1.0 + rand.nextDouble() * 1.5, 2);   // 1.0 ~ 2.5 px
        c.brightness = round(0.3 + rand.nextDouble() * 1.7, 2);   // 0.3 ~ 2.0

        return c;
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
                  .append(", D=").append(ctrwD).append(" um^2/s");
                break;
            case MULTISTATE:
                sb.append("Dfree=").append(msDfree).append(" um^2/s")
                  .append(", Ddir=").append(msDdir).append(" um^2/s")
                  .append(", v=").append(msV).append(" um/s");
                break;
            case STATIONARY:
                sb.append("D=0");
                break;
            case BLINKING:
                sb.append("D=").append(brownianD).append(" um^2/s, 10% blink");
                break;
        }

        sb.append("]");
        sb.append(" sigma=").append(psfSigma).append("px")
          .append(" intensity=").append(brightness).append("x");
        return sb.toString();
    }

    private static double round(double v, int decimals) {
        double s = Math.pow(10, decimals);
        return Math.round(v * s) / s;
    }
}
