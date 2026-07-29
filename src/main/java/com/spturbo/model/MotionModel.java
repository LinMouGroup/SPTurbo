package com.spturbo.model;

/**
 * SPT 运动模型枚举，涵盖单粒子追踪中常见的运动类型。
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public enum MotionModel {

    /** 布朗运动（自由扩散），MSD ∝ τ */
    BROWNIAN("Brownian"),

    /** 定向运动（主动运输），布朗运动叠加恒定漂移速度 */
    DIRECTED("Directed"),

    /** 受限扩散，粒子被限制在有限区域内 */
    CONFINED("Confined Diffusion"),

    /** CTRW 反常亚扩散，等待时间服从幂律分布 */
    CTRW("CTRW (Anomalous Subdiffusion)"),

    /** 多状态切换，粒子在自由扩散和定向运动间随机切换 */
    MULTISTATE("Multi-State Switching"),

    /** 静止粒子，D=0，仅含定位误差 */
    STATIONARY("Stationary"),

    /** 闪烁粒子，布朗运动 + 间歇性消失 */
    BLINKING("Blinking");

    /** 模型的英文显示名 */
    public final String label;

    MotionModel(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
