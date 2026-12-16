package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import com.spturbo.model.GroundTruth;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingSpot;

public class RoiEnablerTest {

    @Test
    public void trackColorsUseEvaluationSemanticsWhenTruthIsPresent() {
        GroundTruth truth = GroundTruth.builder()
                .frames(2).particleCount(4).resolution(1)
                .pixelSizeNm(100.0).locErrorNm(1.0)
                .observation(observation(1, 1, 10, 10))
                .observation(observation(2, 2, 30, 10))
                .observation(observation(3, 1, 50, 10))
                .observation(observation(3, 2, 51, 10))
                .observation(observation(4, 1, 70, 10))
                .observation(observation(4, 2, 71, 10))
                .build();

        List<Track> tracks = Arrays.asList(
                track(1, spot(1, 10, 10), spot(2, 30, 10)),
                track(2, spot(1, 50, 10), spot(2, 51, 10)),
                track(3, spot(1, 70, 10)),
                track(5, spot(2, 71, 10)),
                track(6, spot(1, 90, 90), spot(2, 90, 90)));

        Map<Integer, Color> colors =
                RoiEnabler.trackColors(tracks, truth, 1.0);

        assertEquals(new Color(0xE69F00), colors.get(1));
        assertEquals(new Color(0x009E73), colors.get(2));
        assertEquals(new Color(0xCC79A7), colors.get(3));
        assertEquals(new Color(0xCC79A7), colors.get(5));
        assertEquals(new Color(0x888888), colors.get(6));
    }

    @Test
    public void trackColorsAreEmptyWithoutTruth() {
        List<Track> tracks = Arrays.asList(
                track(1, spot(1, 10, 10), spot(2, 11, 10)));
        assertTrue(RoiEnabler.trackColors(tracks, null, 1.0).isEmpty());
        assertTrue(RoiEnabler.trackColors(tracks, null, 0.0).isEmpty());
    }

    private static GroundTruth.Observation observation(
            int particle, int frame, double x, double y) {
        return GroundTruth.Observation.builder()
                .particleIndex(particle).frame(frame)
                .obsXpx(x).obsYpx(y)
                .build();
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.5, 1000,
                0, 100, 0, 1, "LoG");
    }

    private static Track track(int id, TrackingSpot... spots) {
        Track track = new Track(id);
        for (TrackingSpot spot : spots) {
            track.add(spot, false);
        }
        return track;
    }
}
