package com.spturbo.gui;

import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.model.Track;

import ij.ImagePlus;
import ij.gui.Line;
import ij.gui.OvalRoi;
import ij.gui.Overlay;
import ij.gui.PolygonRoi;
import ij.gui.Roi;

import java.awt.BasicStroke;
import java.awt.Color;
import java.util.List;

/**
 * Detection 结果叠加显示工具。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class RoiEnabler {

    private static final Color[] TRACK_COLORS = {
            Color.CYAN, Color.MAGENTA, Color.ORANGE,
            Color.GREEN, Color.PINK, Color.YELLOW
    };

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

    /** 把已追踪轨迹叠加到图像栈：每帧显示截至该帧的完整尾迹，gap link 用虚线标识。 */
    public static void addTrackOverlay(ImagePlus display, List<Track> tracks) {
        if (display == null) {
            return;
        }
        Overlay overlay = new Overlay();
        BasicStroke dashed = new BasicStroke(1.0f,
                BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                1.0f, new float[]{3.0f, 3.0f}, 0.0f);
        if (tracks != null) {
            for (int i = 0; i < tracks.size(); i++) {
                Track track = tracks.get(i);
                if (track == null || track.points().isEmpty()) {
                    continue;
                }
                Color color = TRACK_COLORS[i % TRACK_COLORS.length];
                List<Track.Point> points = track.points();
                float[] xs = new float[points.size()];
                float[] ys = new float[points.size()];
                int count = 0;
                for (int frame = track.firstFrame();
                     frame <= track.lastFrame(); frame++) {
                    while (count < points.size()
                            && points.get(count).spot.frame <= frame) {
                        xs[count] = (float) points.get(count).spot.x;
                        ys[count] = (float) points.get(count).spot.y;
                        count++;
                    }
                    if (count == 0) {
                        continue;
                    }
                    if (count >= 2) {
                        PolygonRoi trail = new PolygonRoi(
                                xs, ys, count, Roi.POLYLINE);
                        trail.setPosition(frame);
                        trail.setStrokeColor(color);
                        overlay.add(trail);
                    }
                }
                for (int j = 1; j < points.size(); j++) {
                    if (!points.get(j).gapLink) {
                        continue;
                    }
                    Track.Point before = points.get(j - 1);
                    Track.Point after = points.get(j);
                    for (int frame = after.spot.frame;
                         frame <= track.lastFrame(); frame++) {
                        Line gap = new Line(before.spot.x, before.spot.y,
                                after.spot.x, after.spot.y);
                        gap.setPosition(frame);
                        gap.setStrokeColor(color);
                        gap.setStroke(dashed);
                        overlay.add(gap);
                    }
                }
            }
        }
        display.setOverlay(overlay);
    }
}
