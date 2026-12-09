package com.spturbo.model;

/**
 * 模拟 PSF 形状。
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public enum PsfShape {
    /** 各向同性二维高斯 */
    GAUSSIAN("Gaussian"),
    /** 各向异性二维高斯，支持长宽比与旋转角 */
    ANISOTROPIC("Anisotropic");

    public final String label;

    PsfShape(String label) {
        this.label = label;
    }
}
