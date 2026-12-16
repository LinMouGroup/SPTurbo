package com.spturbo.gui;

import com.spturbo.evaluation.FrameMatcher;
import com.spturbo.model.GroundTruth;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Detection 结果叠加显示工具。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class RoiEnabler {

    private static final Color CORRECT_COLOR = new Color(0x009E73);
    private static final Color SWITCH_COLOR = new Color(0xE69F00);
    private static final Color FRAGMENTED_COLOR = new Color(0xCC79A7);
    private static final Color UNMATCHED_COLOR = new Color(0x888888);

    private static final Color[] ID_COLORS = {
            new Color(0x0072B2), new Color(0xE69F00),
            new Color(0x009E73), new Color(0xCC79A7),
            new Color(0x56B4E9), new Color(0xD55E00),
            new Color(0xF0E442), new Color(0x000000)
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
        addTrackOverlay(display, tracks, null, 0.0);
    }

    public static void addTrackOverlay(ImagePlus display, List<Track> tracks,
                                       GroundTruth truth, double matchRadiusPx) {
        if (display == null) {
            return;
        }
        Map<Integer, Color> colors = trackColors(tracks, truth, matchRadiusPx);
        Overlay overlay = new Overlay();
        BasicStroke dashed = new BasicStroke(1.0f,
                BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                1.0f, new float[]{3.0f, 3.0f}, 0.0f);
        if (tracks != null) {
            for (Track track : tracks) {
                if (track == null || track.points().isEmpty()) {
                    continue;
                }
                Color color = colors.get(track.id());
                if (color == null) {
                    color = idColor(track.id());
                }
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

    /** Track id -> evaluation status colour; null when no GT is available. */
    static Map<Integer, Color> trackColors(List<Track> tracks, GroundTruth truth,
                                           double matchRadiusPx) {
        Map<Integer, Color> result = new HashMap<Integer, Color>();
        if (truth == null || tracks == null || !(matchRadiusPx > 0.0)) {
            return result;
        }
        Map<Integer, Map<Integer, Integer>> mapping =
                FrameMatcher.particleTrackMap(truth, tracks, matchRadiusPx);
        Map<Integer, Set<Integer>> particlesByTrack = new HashMap<Integer, Set<Integer>>();
        Map<Integer, Set<Integer>> tracksByParticle = new HashMap<Integer, Set<Integer>>();
        for (Map.Entry<Integer, Map<Integer, Integer>> entry
                : mapping.entrySet()) {
            Integer particleId = entry.getKey();
            for (Integer trackId : entry.getValue().values()) {
                add(particlesByTrack, trackId, particleId);
                add(tracksByParticle, particleId, trackId);
            }
        }
        for (Track track : tracks) {
            if (track == null || track.points().isEmpty()) {
                continue;
            }
            Set<Integer> particles = particlesByTrack.get(track.id());
            if (particles == null || particles.isEmpty()) {
                result.put(track.id(), UNMATCHED_COLOR);
            } else if (particles.size() > 1) {
                result.put(track.id(), SWITCH_COLOR);
            } else {
                Integer particleId = particles.iterator().next();
                Set<Integer> tracksForParticle = tracksByParticle.get(particleId);
                result.put(track.id(), tracksForParticle != null
                        && tracksForParticle.size() > 1
                        ? FRAGMENTED_COLOR : CORRECT_COLOR);
            }
        }
        return result;
    }

    private static void add(Map<Integer, Set<Integer>> map,
                            Integer key, Integer value) {
        Set<Integer> values = map.get(key);
        if (values == null) {
            values = new HashSet<Integer>();
            map.put(key, values);
        }
        values.add(value);
    }

    private static Color idColor(int trackId) {
        if (trackId >= 0 && trackId < ID_COLORS.length) {
            return ID_COLORS[trackId];
        }
        double hue = (Math.abs(trackId) * 137.508) % 360.0 / 360.0;
        return Color.getHSBColor((float) hue, 0.75f, 0.85f);
    }
}
