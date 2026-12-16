package com.spturbo.gui;

import java.awt.Color;

/**
 * 轨迹概览小图的背景感知配色。
 *
 * <p>与 {@code ReportChartsDialog} 的长度配色共用同一条亮度分界线（0.4）：
 * 亮背景用浅底深字，暗背景用深底浅字，避免黄/白图形画在浅灰底上看不清。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class MiniChartPalette {

    public static final MiniChartPalette BRIGHT = new MiniChartPalette(
            new Color(250, 250, 250), new Color(245, 245, 245),
            new Color(225, 225, 225), new Color(45, 45, 45),
            new Color(70, 130, 180), new Color(120, 120, 120),
            new Color(0x08519C), new Color(0xD55E00));

    public static final MiniChartPalette DARK = new MiniChartPalette(
            new Color(32, 32, 32), new Color(18, 18, 18),
            new Color(90, 90, 90), new Color(235, 235, 235),
            new Color(0x9ECAE1), new Color(170, 170, 170),
            new Color(0x56B4E9), new Color(0xF0E442));

    public final Color frameBackground;
    public final Color plotBackground;
    public final Color border;
    public final Color text;
    public final Color fixedBar;
    public final Color unavailable;
    public final Color seriesX;
    public final Color seriesY;

    private MiniChartPalette(Color frameBackground, Color plotBackground,
                             Color border, Color text, Color fixedBar,
                             Color unavailable, Color seriesX, Color seriesY) {
        this.frameBackground = frameBackground;
        this.plotBackground = plotBackground;
        this.border = border;
        this.text = text;
        this.fixedBar = fixedBar;
        this.unavailable = unavailable;
        this.seriesX = seriesX;
        this.seriesY = seriesY;
    }

    /** 按背景亮度选择配色；NaN 与非暗背景均回退到亮色配色。 */
    public static MiniChartPalette forLuminance(double backgroundLuminance) {
        return backgroundLuminance < 0.4 ? DARK : BRIGHT;
    }
}
