package com.spturbo.gui;

import com.spturbo.model.SpotDetector.Spot;

import ij.ImagePlus;
import ij.gui.OvalRoi;
import ij.gui.Overlay;
import ij.gui.Roi;

import java.awt.Color;
import java.util.List;

/**
 * Detection 结果叠加显示工具。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class RoiEnabler {

    private RoiEnabler() {
    }

    public static void addSpotOverlay(ImagePlus display, List<Spot> spots) {
        Overlay overlay = new Overlay();
        for (Spot spot : spots) {
            double r = Math.max(2.0, spot.sigma * 1.5);
            Roi roi = new OvalRoi(spot.x - r, spot.y - r,
                    2.0 * r, 2.0 * r);
            roi.setPosition(spot.frame);
            roi.setStrokeColor(Color.YELLOW);
            overlay.add(roi);
        }
        display.setOverlay(overlay);
    }
}
