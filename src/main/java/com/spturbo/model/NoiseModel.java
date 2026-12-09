package com.spturbo.model;

/**
 * 背景噪声模型。
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public enum NoiseModel {
    /** 加性高斯噪声，sigma 固定为 200 ADU */
    GAUSSIAN("Gaussian"),
    /** Poisson 光子噪声叠加高斯读出噪声 */
    POISSON_GAUSSIAN("Poisson + Gaussian");

    public final String label;

    NoiseModel(String label) {
        this.label = label;
    }
}
