package com.spturbo.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Paths;
import java.util.List;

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
    public void workingSetTracksRunId() {
        WorkingSet ws = new WorkingSet();
        ws.setRunId("20261203_142017");

        assertEquals("20261203_142017", ws.runId());
        assertTrue(ws.describe().contains("Run: 20261203_142017"));
    }

    @Test
    public void workingSetDescribeLinesAreOneStatusPerLine() {
        WorkingSet ws = new WorkingSet();
        ws.setRunId("20261203_142017");
        ws.setSimulatedTiff(Paths.get("sim_20261203_142017_data.tif"));
        ws.setDenoisedTiff(Paths.get(
                "sim_20261203_142017_data-denoised.tif"));
        ws.setDetectedSpots(Paths.get(
                "sim_20261203_142017_data-detection.csv"));
        ws.setTracksCsv(Paths.get("sim_20261203_142017_data-tracks.csv"));

        List<String> lines = ws.describeLines();

        assertEquals(5, lines.size());
        assertTrue(lines.get(0).startsWith("Run:"));
        assertTrue(lines.get(0).contains("20261203_142017"));
        assertTrue(lines.get(1).startsWith("Simulated:"));
        assertTrue(lines.get(1).contains("sim_20261203_142017_data.tif"));
        assertTrue(lines.get(2).startsWith("Denoised:"));
        assertTrue(lines.get(2).contains("-denoised.tif"));
        assertTrue(lines.get(3).startsWith("Spots:"));
        assertTrue(lines.get(3).contains("-detection.csv"));
        assertTrue(lines.get(4).startsWith("Tracks:"));
        assertTrue(lines.get(4).contains("-tracks.csv"));
        for (String line : lines) {
            assertFalse(line.contains("|"));
        }
    }
}
