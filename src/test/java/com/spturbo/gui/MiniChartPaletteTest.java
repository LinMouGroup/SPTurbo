package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;

import org.junit.Test;

/** 小图配色必须跟随背景亮度，保证暗背景下图形和文字仍可辨。 */
public class MiniChartPaletteTest {

    @Test
    public void darkLuminanceSelectsDarkPalette() {
        assertEquals(MiniChartPalette.DARK,
                MiniChartPalette.forLuminance(0.39));
        assertEquals(MiniChartPalette.BRIGHT,
                MiniChartPalette.forLuminance(0.4));
        assertEquals(MiniChartPalette.BRIGHT,
                MiniChartPalette.forLuminance(Double.NaN));
    }

    @Test
    public void darkPaletteInvertsTextAndBackground() {
        assertTrue(luminance(MiniChartPalette.DARK.plotBackground)
                < luminance(MiniChartPalette.BRIGHT.plotBackground));
        assertTrue(luminance(MiniChartPalette.DARK.text)
                > luminance(MiniChartPalette.BRIGHT.text));
        assertTrue(luminance(MiniChartPalette.DARK.fixedBar)
                > luminance(MiniChartPalette.BRIGHT.fixedBar));
    }

    private static double luminance(Color color) {
        return (color.getRed() + color.getGreen() + color.getBlue()) / 3.0;
    }
}
