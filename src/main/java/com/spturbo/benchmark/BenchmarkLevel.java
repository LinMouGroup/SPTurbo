package com.spturbo.benchmark;

/**
 * Phase 4 基准集的数据集难度分级。
 *
 * <p>注意：这里的 L0-L3 表示测试数据的难度，与
 * {@link com.spturbo.evaluation.ErrorAttribution} 的误差归因层不是同一概念。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public enum BenchmarkLevel {
    /** 单粒子、理想 SNR、静止。 */
    L0("single particle, ideal SNR"),
    /** 少粒子、中等噪声。 */
    L1("few particles, moderate noise"),
    /** 高密度、闪烁、亮度不均。 */
    L2("high density, blinking, uneven brightness"),
    /** 低 SNR、背景梯度、漂移。 */
    L3("low SNR, background gradient, drift");

    /** 英文难度说明。 */
    public final String description;

    BenchmarkLevel(String description) {
        this.description = description;
    }
}
