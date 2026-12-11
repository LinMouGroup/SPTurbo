package com.spturbo.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

import com.spturbo.model.SpotDetector.Method;
import com.spturbo.model.TrackingProcessor.LinkerMethod;

/**
 * Config 对象校验与默认值测试。
 */
public class ConfigTest {

    @Test
    public void defaultsAreValid() {
        assertTrue(DenoiseConfig.defaults().rollingBall);
        assertTrue(DenoiseConfig.defaults().gaussian);
        assertEquals(Method.LOG, DetectionConfig.defaults().method);
        assertEquals(LinkerMethod.HUNGARIAN, TrackingConfig.defaults().method);
    }

    @Test(expected = IllegalArgumentException.class)
    public void denoiseRejectsNoMethods() {
        DenoiseConfig.builder().rollingBall(false).gaussian(false).build();
    }

    @Test(expected = IllegalArgumentException.class)
    public void detectionRejectsInvalidSigmaRange() {
        DetectionConfig.builder().sigmaRange(3.0, 0.8, 6).build();
    }

    @Test(expected = IllegalArgumentException.class)
    public void trackingRejectsNegativeGap() {
        TrackingConfig.builder().maxGap(-1).build();
    }

    @Test
    public void workingSetTracksPaths() throws Exception {
        WorkingSet ws = new WorkingSet();
        assertFalse(ws.describe().contains("detection.csv"));
        java.nio.file.Path path = java.nio.file.Paths.get("detection.csv");
        ws.setDetectedSpots(path);
        assertTrue(ws.describe().contains("detection.csv"));
        assertEquals(path, ws.detectedSpots());
    }

    @Test
    public void workingSetTracksRunIdAndSource() {
        WorkingSet ws = new WorkingSet();
        ws.setRunId("20261203_142017");
        ws.setSource("sim_20261203_142017_data");

        assertEquals("20261203_142017", ws.runId());
        assertEquals("sim_20261203_142017_data", ws.source());
        assertTrue(ws.describe().contains("Source: sim_20261203_142017_data"));
        assertFalse(ws.describe().contains("Run:"));
    }

    @Test
    public void workingSetNotifiesListenersOnlyWhenStateChanges() {
        WorkingSet ws = new WorkingSet();
        AtomicInteger notifications = new AtomicInteger();
        Runnable listener = () -> notifications.incrementAndGet();
        ws.addChangeListener(listener);

        ws.setRunId("20261203_142017");
        ws.setRunId("20261203_142017");
        ws.setSource(" cell_stack ");
        ws.setSource("cell_stack");
        ws.setSimulatedTiff(Paths.get("cell_stack.tif"));

        assertEquals(3, notifications.get());

        ws.removeChangeListener(listener);
        ws.setTracksCsv(Paths.get("cell_stack-tracks.csv"));

        assertEquals(3, notifications.get());
    }

    @Test
    public void workingSetDescribeLinesAreOneStatusPerLine() {
        WorkingSet ws = new WorkingSet();
        ws.setRunId("20261203_142017");
        ws.setSource("sim_20261203_142017_data");
        ws.setSimulatedTiff(Paths.get("sim_20261203_142017_data.tif"));
        ws.setGroundTruth(Paths.get("sim_20261203_142017_groundtruth.csv"));
        ws.setDenoisedTiff(Paths.get(
                "sim_20261203_142017_data-denoised.tif"));
        ws.setDetectedSpots(Paths.get(
                "sim_20261203_142017_data-detection.csv"));
        ws.setTracksCsv(Paths.get("sim_20261203_142017_data-tracks.csv"));

        List<String> lines = ws.describeLines();

        assertEquals(6, lines.size());
        assertTrue(lines.get(0).startsWith("Source:"));
        assertTrue(lines.get(0).contains("sim_20261203_142017_data"));
        assertFalse(lines.get(0).contains("mixed"));
        assertTrue(lines.get(1).startsWith("Simulated:"));
        assertTrue(lines.get(1).contains("sim_20261203_142017_data.tif"));
        assertTrue(lines.get(2).startsWith("Ground Truth:"));
        assertTrue(lines.get(2).contains("_groundtruth.csv"));
        assertTrue(lines.get(3).startsWith("Denoised:"));
        assertTrue(lines.get(3).contains("-denoised.tif"));
        assertTrue(lines.get(4).startsWith("Detection:"));
        assertTrue(lines.get(4).contains("-detection.csv"));
        assertTrue(lines.get(5).startsWith("Tracks:"));
        assertTrue(lines.get(5).contains("-tracks.csv"));
        for (String line : lines) {
            assertFalse(line.contains("|"));
        }
    }

    @Test
    public void workingSetShowsRealDataSourceWithoutRunId() {
        WorkingSet ws = new WorkingSet();
        ws.setSource("cell_stack");
        ws.setDenoisedTiff(Paths.get("cell_stack-denoised.tif"));
        ws.setDetectedSpots(Paths.get("cell_stack-detection.csv"));
        ws.setTracksCsv(Paths.get("cell_stack-tracks.csv"));

        List<String> lines = ws.describeLines();

        assertEquals("cell_stack", ws.source());
        assertTrue(lines.get(0).contains("cell_stack"));
        assertFalse(lines.get(0).contains("mixed"));
    }

    @Test
    public void workingSetFallsBackToRegisteredResultSource() {
        WorkingSet ws = new WorkingSet();
        ws.setDenoisedTiff(Paths.get("cell_stack-denoised.tif"));
        ws.setDetectedSpots(Paths.get("cell_stack-detection.csv"));

        assertTrue(ws.describeLines().get(0).contains("cell_stack"));
    }

    @Test
    public void workingSetShowsMixedWhenSourcesDiffer() {
        WorkingSet ws = new WorkingSet();
        ws.setSource("B");
        ws.setSimulatedTiff(Paths.get("sim_20261203_142017_data.tif"));
        ws.setDenoisedTiff(Paths.get("A-denoised.tif"));
        ws.setDetectedSpots(Paths.get("B-detection.csv"));

        List<String> lines = ws.describeLines();

        assertEquals("B", ws.source());
        assertTrue(lines.get(0).contains("mixed"));
        assertTrue(lines.get(0).contains("check input selections"));
        assertTrue(ws.describe().contains("mixed"));
    }
}
