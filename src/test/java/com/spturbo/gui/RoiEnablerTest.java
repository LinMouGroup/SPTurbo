package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

import com.spturbo.model.Track;
import com.spturbo.model.TrackingSpot;

import ij.ImagePlus;
import ij.ImageStack;
import ij.gui.Line;
import ij.gui.Overlay;
import ij.gui.PointRoi;
import ij.gui.PolygonRoi;
import ij.gui.Roi;
import ij.process.ByteProcessor;

/**
 * 轨迹叠加的结构自检：验证尾迹按帧累积、不提前显示未来点且不绘制十字点标记。
 */
public class RoiEnablerTest {

    @Test
    public void overlayGrowsCumulativelyAndMarksGapLinks() {
        Track track = new Track(1);
        track.add(spot(1, 10.0, 20.0), false);
        track.add(spot(3, 11.0, 21.0), true);
        track.add(spot(5, 12.0, 22.0), false);

        ImageStack stack = new ImageStack(40, 40);
        for (int i = 0; i < 5; i++) {
            stack.addSlice(new ByteProcessor(40, 40));
        }
        ImagePlus image = new ImagePlus("tracks", stack);

        RoiEnabler.addTrackOverlay(image, Arrays.asList(track));
        Overlay overlay = image.getOverlay();

        assertNotNull(overlay);
        assertEquals(0, countTrails(overlay, 2, 1));
        assertEquals(0, countPoints(overlay, 2, 1));
        assertEquals(1, countTrails(overlay, 4, 2));
        assertEquals(0, countPoints(overlay, 4, 2));
        assertEquals(1, countTrails(overlay, 5, 3));
        assertEquals(0, countPoints(overlay, 5, 3));
        assertTrue(countDashedGaps(overlay, 5) >= 1);
        assertEquals(0, countAny(overlay, 6));
    }

    private static int countTrails(Overlay overlay, int frame, int npoints) {
        int count = 0;
        for (int i = 0; i < overlay.size(); i++) {
            Roi roi = overlay.get(i);
            if (roi.getPosition() == frame && roi.getClass() == PolygonRoi.class
                    && ((PolygonRoi) roi).getFloatPolygon().npoints == npoints) {
                count++;
            }
        }
        return count;
    }

    private static int countPoints(Overlay overlay, int frame, int npoints) {
        int count = 0;
        for (int i = 0; i < overlay.size(); i++) {
            Roi roi = overlay.get(i);
            if (roi.getPosition() == frame && roi.getClass() == PointRoi.class
                    && ((PointRoi) roi).getFloatPolygon().npoints == npoints) {
                count++;
            }
        }
        return count;
    }

    private static int countDashedGaps(Overlay overlay, int frame) {
        int count = 0;
        for (int i = 0; i < overlay.size(); i++) {
            Roi roi = overlay.get(i);
            if (roi.getPosition() == frame && roi instanceof Line
                    && roi.getStroke() != null
                    && roi.getStroke().getDashArray() != null) {
                count++;
            }
        }
        return count;
    }

    private static int countAny(Overlay overlay, int frame) {
        int count = 0;
        for (int i = 0; i < overlay.size(); i++) {
            if (overlay.get(i).getPosition() == frame) {
                count++;
            }
        }
        return count;
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.5, 1000.0, 10.0,
                20.0, 0.5, 100.0, "LoG");
    }
}
