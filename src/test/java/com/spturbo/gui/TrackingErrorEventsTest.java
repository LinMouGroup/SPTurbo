package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.spturbo.gui.TrackingErrorEvents.Event;
import com.spturbo.gui.TrackingErrorEvents.Type;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingSpot;

/** 误差事件重建的纯逻辑测试。 */
public class TrackingErrorEventsTest {

    @Test
    public void unmatchedVisibleParticleIsReported() {
        GroundTruth truth = truth(Arrays.asList(obs(1, 1, 10, 10)));
        List<Event> events = TrackingErrorEvents.compute(
                truth, new ArrayList<Track>(), 5.0);
        assertEquals(1, events.size());
        assertEquals(Type.UNMATCHED, events.get(0).type);
        assertEquals(1, events.get(0).frame);
        assertEquals(10.0, events.get(0).x, 1e-9);
    }

    @Test
    public void unmatchedEventReportsNearestTrackDistance() {
        GroundTruth truth = truth(Arrays.asList(obs(1, 1, 10, 10)));
        Track track = new Track(1);
        track.add(spot(1, 12, 10), false);
        List<Event> events = TrackingErrorEvents.compute(
                truth, Arrays.asList(track), 1.0);
        assertEquals(1, events.size());
        assertEquals(Type.UNMATCHED, events.get(0).type);
        assertEquals(2.0, events.get(0).distancePx, 1e-9);
    }

    @Test
    public void invisibleParticleIsIgnored() {
        GroundTruth truth = truth(Arrays.asList(
                GroundTruth.Observation.builder()
                        .particleIndex(1).frame(1).obsXpx(10).obsYpx(10)
                        .visible(false).build()));
        assertTrue(TrackingErrorEvents.compute(
                truth, new ArrayList<Track>(), 5.0).isEmpty());
    }

    @Test
    public void switchIsReportedWhenTrackChangesParticle() {
        GroundTruth truth = truth(Arrays.asList(
                obs(1, 1, 0, 0), obs(1, 2, 1, 0),
                obs(2, 1, 50, 50), obs(2, 2, 49, 50)));
        Track track = new Track(1);
        track.add(spot(1, 0, 0), false);
        track.add(spot(2, 49, 50), false);
        List<Event> events = TrackingErrorEvents.compute(
                truth, Arrays.asList(track), 3.0);
        long switches = count(events, Type.SWITCH);
        assertTrue("expected a switch event", switches >= 1);
        for (Event event : events) {
            if (event.type == Type.SWITCH) {
                assertEquals(0.0, event.distancePx, 1e-9);
            }
        }
    }

    @Test
    public void nullInputsReturnEmpty() {
        assertTrue(TrackingErrorEvents.compute(null, null, 5.0).isEmpty());
        assertTrue(TrackingErrorEvents.compute(
                truth(Arrays.asList(obs(1, 1, 0, 0))), null, 0.0).isEmpty());
    }

    private static long count(List<Event> events, Type type) {
        long n = 0;
        for (Event event : events) {
            if (event.type == type) {
                n++;
            }
        }
        return n;
    }

    private static GroundTruth truth(List<GroundTruth.Observation> observations) {
        return GroundTruth.builder()
                .frames(10).particleCount(2).resolution(64)
                .pixelSizeNm(100.0).locErrorNm(0.0)
                .observations(observations).build();
    }

    private static GroundTruth.Observation obs(int particle, int frame,
                                               double x, double y) {
        return GroundTruth.Observation.builder()
                .particleIndex(particle).frame(frame)
                .obsXpx(x).obsYpx(y).visible(true).build();
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.0, 1.0, 0.0, 1.0, 0.0, 1.0,
                "test");
    }
}
