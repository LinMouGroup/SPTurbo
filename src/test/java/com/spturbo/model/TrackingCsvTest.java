package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.spturbo.model.TrackingProcessor.LinkerMethod;
import com.spturbo.model.TrackingProcessor.Result;

/**
 * Tracking CSV 读写自验证。
 */
public class TrackingCsvTest {

    @Test
    public void readSpotsParsesDetectionCsv() throws Exception {
        Path path = Files.createTempFile("spt-detection", ".csv");
        try {
            Files.write(path, Arrays.asList(
                    SpotDetector.Spot.csvHeader(),
                    "1,10.000,20.000,1.500,1000.00,100.00,10.00,0.500,100.000,LoG",
                    "2,10.500,20.200,1.500,1000.00,100.00,10.00,0.500,100.000,LoG"
            ), StandardCharsets.UTF_8);

            List<TrackingSpot> spots = TrackingCsv.readSpots(path);

            assertEquals(2, spots.size());
            assertEquals(1, spots.get(0).frame);
            assertEquals(10.0, spots.get(0).x, 1e-6);
            assertEquals(20.2, spots.get(1).y, 1e-6);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void readSpotsMapsGroundTruthCsvToPerfectDetections() throws Exception {
        Path path = Files.createTempFile("spt-gt-tracking", ".csv");
        try {
            Files.write(path, Arrays.asList(
                    "# module=Simulation",
                    "# seed=41001",
                    GroundTruthCsv.HEADER,
                    "1,1,STATIONARY,default,1,10.00,20.00,10.00,20.00,"
                            + "10.0000,20.0000,1.43,1.43,1.43,0,"
                            + "10.00,10.00,4000.00",
                    "1,2,STATIONARY,default,0,10.00,20.00,10.00,20.00,"
                            + "10.0000,20.0000,1.43,1.43,1.43,0,"
                            + "10.00,10.00,4000.00",
                    "2,1,STATIONARY,default,1,50.00,60.00,50.00,60.00,"
                            + "50.0000,60.0000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,3000.00"
            ), StandardCharsets.UTF_8);

            List<TrackingSpot> spots = TrackingCsv.readSpots(path);

            assertEquals(2, spots.size());
            assertEquals(1, spots.get(0).frame);
            assertEquals(10.0, spots.get(0).x, 1e-6);
            assertEquals(20.0, spots.get(0).y, 1e-6);
            assertEquals(1.43, spots.get(0).sigma, 1e-6);
            assertEquals(4000.0, spots.get(0).amplitude, 1e-6);
            assertEquals(100.0, spots.get(0).snr, 1e-6);
            assertEquals("GroundTruth", spots.get(0).method);
            assertEquals(50.0, spots.get(1).x, 1e-6);
            assertEquals(60.0, spots.get(1).y, 1e-6);
            assertEquals(3000.0, spots.get(1).amplitude, 1e-6);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void readDetectionSpotsRestoresOverlayFields() throws Exception {
        Path path = Files.createTempFile("spt-overlay", ".csv");
        try {
            SpotDetector.Spot spot = new SpotDetector.Spot(3, 11.25, 22.75,
                    2.0, 900.0, 50.0, 8.0, 0.25, 75.0, "DoG");
            TrackingCsv.writeSpots(path, Arrays.asList(spot),
                    Arrays.asList("module=Detection"));

            List<SpotDetector.Spot> restored =
                    TrackingCsv.readDetectionSpots(path);

            assertEquals(1, restored.size());
            assertEquals(3, restored.get(0).frame);
            assertEquals(11.25, restored.get(0).x, 1e-3);
            assertEquals(22.75, restored.get(0).y, 1e-3);
            assertEquals(2.0, restored.get(0).sigma, 1e-3);
            assertEquals("DoG", restored.get(0).method);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void writeTracksOutputsHeaderAndRows() throws Exception {
        List<TrackingSpot> spots = Arrays.asList(
                spot(1, 10.0, 20.0), spot(2, 10.5, 20.2));
        Result result = TrackingProcessor.track(
                spots, LinkerMethod.HUNGARIAN, 5.0, 1, 2);
        Path path = Files.createTempFile("spt-tracks", ".csv");

        try {
            TrackingCsv.writeTracks(path, result.tracks);
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            assertEquals(Track.csvHeader(), lines.get(0));
            assertEquals(3, lines.size());
            assertTrue(lines.get(1).startsWith("1,1,10.000,20.000"));
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void readTracksRestoresIdsCoordinatesAndGapLinks() throws Exception {
        Track first = new Track(1);
        first.add(spot(1, 10.0, 20.0), false);
        first.add(spot(3, 10.5, 20.2), true);
        Track second = new Track(2);
        second.add(spot(1, 50.0, 60.0), false);
        Path path = Files.createTempFile("spt-tracks-read", ".csv");

        try {
            TrackingCsv.writeTracks(path, Arrays.asList(first, second),
                    Arrays.asList("module=Tracking"));

            List<Track> restored = TrackingCsv.readTracks(path);

            assertEquals(2, restored.size());
            assertEquals(1, restored.get(0).id());
            assertEquals(2, restored.get(0).size());
            assertEquals(10.5, restored.get(0).points().get(1).spot.x, 1e-3);
            assertTrue(restored.get(0).points().get(1).gapLink);
            assertEquals(2, restored.get(1).id());
            assertEquals(1, restored.get(1).size());
            assertFalse(restored.get(1).points().get(0).gapLink);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void writeMetricsOutputsHeaderAndValues() throws Exception {
        Result result = TrackingProcessor.track(
                Arrays.asList(spot(1, 10.0, 20.0), spot(2, 10.5, 20.2)),
                LinkerMethod.HUNGARIAN, 5.0, 1, 2);
        TrackingMetrics metrics = TrackingMetrics.basic(result);
        Path path = Files.createTempFile("spt-metrics", ".csv");

        try {
            TrackingCsv.writeMetrics(path, metrics);
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            assertTrue(lines.get(0).startsWith("ground_truth_available,total_spots"));
            assertEquals(2, lines.size());
            assertTrue(lines.get(1).startsWith("0,2,1,0"));
        } finally {
            Files.deleteIfExists(path);
        }
    }

    private static TrackingSpot spot(int frame, double x, double y) {
        return new TrackingSpot(frame, x, y, 1.5, 1000.0, 100.0,
                10.0, 0.5, 100.0, "LoG");
    }
}
