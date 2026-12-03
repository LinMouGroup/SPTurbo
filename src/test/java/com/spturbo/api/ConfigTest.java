package com.spturbo.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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
        assertFalse(ws.describe().contains("spots.csv"));
        java.nio.file.Path path = java.nio.file.Paths.get("spots.csv");
        ws.setDetectedSpots(path);
        assertTrue(ws.describe().contains("spots.csv"));
        assertEquals(path, ws.detectedSpots());
    }

    @Test
    public void workingSetTracksRunId() {
        WorkingSet ws = new WorkingSet();
        ws.setRunId("20261203_142017");

        assertEquals("20261203_142017", ws.runId());
        assertTrue(ws.describe().contains("Run: 20261203_142017"));
    }
}
