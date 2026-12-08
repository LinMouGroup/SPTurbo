package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.spturbo.model.TrackingProcessor.LinkerMethod;
import com.spturbo.model.TrackingProcessor.Result;

/**
 * Tracking V1 合成数据自验证。
 */
public class TrackingProcessorTest {

    @Test
    public void hungarianLinksTwoParticlesAcrossFrames() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 10.0, 20.0));
        spots.add(spot(1, 30.0, 20.0));
        spots.add(spot(2, 10.2, 20.1));
        spots.add(spot(2, 30.1, 19.9));
        spots.add(spot(3, 10.4, 20.2));
        spots.add(spot(3, 30.2, 19.8));

        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 5.0, 1, 2);

        assertEquals(2, result.tracks.size());
        assertEquals(3, result.tracks.get(0).size());
        assertEquals(3, result.tracks.get(1).size());
        assertClose(10.0, result.tracks.get(0).firstSpot().x, 0.01);
        assertClose(30.0, result.tracks.get(1).firstSpot().x, 0.01);
    }

    @Test
    public void nearestNeighborBaselineLinksTwoParticles() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 5.0, 5.0));
        spots.add(spot(1, 25.0, 5.0));
        spots.add(spot(2, 5.1, 5.0));
        spots.add(spot(2, 25.1, 5.0));

        Result result = TrackingProcessor.track(
                spots, LinkerMethod.NN, 3.0, 1, 2);

        assertEquals(2, result.tracks.size());
        assertEquals(2, result.tracks.get(0).size());
        assertEquals(2, result.tracks.get(1).size());
    }

    @Test
    public void hungarianAvoidsGreedyConflict() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 0.0, 0.0));
        spots.add(spot(1, 10.0, 0.0));
        spots.add(spot(2, 9.0, 0.0));
        spots.add(spot(2, 11.0, 0.0));

        Result hungarian = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 12.0, 1, 1);
        Result nn = TrackingProcessor.track(
                spots, LinkerMethod.NN, 12.0, 1, 1);

        Track h0 = findByFirstX(hungarian.tracks, 0.0);
        Track h1 = findByFirstX(hungarian.tracks, 10.0);
        assertClose(9.0, h0.lastSpot().x, 0.01);
        assertClose(11.0, h1.lastSpot().x, 0.01);

        Track n0 = findByFirstX(nn.tracks, 0.0);
        assertClose(11.0, n0.lastSpot().x, 0.01);
    }

    @Test
    public void hungarianHandlesMoreActiveTracksThanSpots() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 0.0, 0.0));
        spots.add(spot(1, 10.0, 0.0));
        spots.add(spot(1, 20.0, 0.0));
        spots.add(spot(1, 30.0, 0.0));
        spots.add(spot(2, 0.2, 0.0));

        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 5.0, 1, 1);

        assertEquals(4, result.tracks.size());
        Track linked = findByFirstX(result.tracks, 0.0);
        assertEquals(2, linked.size());
        assertClose(0.2, linked.lastSpot().x, 0.01);
    }

    @Test
    public void hungarianHandlesMoreSpotsThanActiveTracks() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 0.0, 0.0));
        spots.add(spot(2, 0.2, 0.0));
        spots.add(spot(2, 10.0, 0.0));
        spots.add(spot(2, 20.0, 0.0));
        spots.add(spot(2, 30.0, 0.0));

        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 5.0, 1, 1);

        assertEquals(4, result.tracks.size());
        Track linked = findByFirstX(result.tracks, 0.0);
        assertEquals(2, linked.size());
        assertClose(0.2, linked.lastSpot().x, 0.01);
    }

    @Test
    public void gapClosingBridgesOneMissingFrame() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 0.0, 0.0));
        spots.add(spot(3, 2.0, 0.0));

        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 3.0, 1, 2);

        assertEquals(1, result.tracks.size());
        assertEquals(2, result.tracks.get(0).size());
        assertEquals(1, result.tracks.get(0).gapLinkCount());
    }

    @Test
    public void maxDisplacementPreventsImplausibleLink() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 0.0, 0.0));
        spots.add(spot(2, 50.0, 0.0));

        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 5.0, 1, 1);

        assertEquals(2, result.tracks.size());
        assertEquals(1, result.tracks.get(0).size());
        assertEquals(1, result.tracks.get(1).size());
    }

    @Test
    public void minTrackLengthFiltersShortTrack() {
        List<TrackingSpot> spots = new ArrayList<>();
        spots.add(spot(1, 0.0, 0.0));
        spots.add(spot(2, 1.0, 0.0));

        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 5.0, 1, 3);

        assertTrue(result.tracks.isEmpty());
        assertEquals(1, result.filteredTracks);
    }

    @Test(expected = IllegalArgumentException.class)
    public void nullSpotsRejected() {
        TrackingProcessor.track(null, LinkerMethod.HUNGARIAN, 5.0, 1, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void nonPositiveDisplacementRejected() {
        TrackingProcessor.track(new ArrayList<>(), LinkerMethod.NN, 0.0, 1, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeGapRejected() {
        TrackingProcessor.track(new ArrayList<>(), LinkerMethod.NN, 5.0, -1, 1);
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.5, 1000.0, 100.0,
                10.0, 0.5, 100.0, "LoG");
    }

    private static Track findByFirstX(List<Track> tracks, double x) {
        for (Track track : tracks) {
            if (Math.abs(track.points().get(0).spot.x - x) < 0.01) {
                return track;
            }
        }
        throw new AssertionError("No track starts at x=" + x);
    }

    private static void assertClose(double expected, double actual,
                                    double tolerance) {
        assertTrue("expected=" + expected + " actual=" + actual,
                Math.abs(expected - actual) <= tolerance);
    }
}
