package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.FloatProcessor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.Test;

/**
 * {@link DetectionAutoEstimator} 的合成数据自验证。
 */
public class DetectionAutoEstimatorTest {

    @Test
    public void estimatesParametersFromSyntheticSpots() {
        ImagePlus input = spotGrid(60, 60, 1.5, 2000.0, 100.0, 0.0);

        DetectionAutoEstimator.Result result =
                DetectionAutoEstimator.estimate(input);

        assertNotNull(result);
        assertTrue(result.candidateCount >= 6);
        assertTrue(result.sigmaMin <= 1.5);
        assertTrue(result.sigmaMax >= 1.5);
        assertTrue(result.sigmaSteps >= 4 && result.sigmaSteps <= 8);
        assertTrue(result.snrThreshold >= 5.0 && result.snrThreshold <= 10.0);
        assertTrue(result.nmsRadius >= 2.0 && result.nmsRadius <= 4.0);
        assertTrue(result.summary.contains("Suggest Parameters"));
    }

    @Test
    public void estimatesConservativeParametersWithNoise() {
        ImagePlus input = spotGrid(60, 60, 1.5, 2000.0, 100.0, 20.0);

        DetectionAutoEstimator.Result result =
                DetectionAutoEstimator.estimate(input);

        assertNotNull(result);
        assertTrue(result.sigmaMin <= 1.5);
        assertTrue(result.sigmaMax >= 1.5);
        assertTrue(result.snrThreshold >= 5.0 && result.snrThreshold <= 10.0);
        assertTrue(result.nmsRadius >= 2.0 && result.nmsRadius <= 4.0);
    }

    @Test
    public void noisyBackgroundReturnsNoEstimateOrHighThreshold() {
        ImagePlus input = noisyBackground(60, 60, 100.0, 25.0);

        DetectionAutoEstimator.Result result =
                DetectionAutoEstimator.estimate(input);

        if (result != null) {
            assertTrue(result.snrThreshold >= 5.0);
        }
    }

    @Test
    public void uniformImageReturnsNoEstimate() {
        FloatProcessor fp = new FloatProcessor(40, 40);
        float[] pixels = (float[]) fp.getPixels();
        Arrays.fill(pixels, 100.0f);
        ImageStack stack = new ImageStack(40, 40);
        stack.addSlice(fp);

        assertNull(DetectionAutoEstimator.estimate(
                new ImagePlus("uniform", stack)));
    }

    @Test
    public void insufficientSpotsReturnNoEstimate() {
        FloatProcessor fp = new FloatProcessor(40, 40);
        float[] pixels = (float[]) fp.getPixels();
        Arrays.fill(pixels, 100.0f);
        addSpot(pixels, 40, 40, 16.0, 16.0, 1.5, 2000.0);
        ImageStack stack = new ImageStack(40, 40);
        stack.addSlice(fp);

        assertNull(DetectionAutoEstimator.estimate(
                new ImagePlus("single-spot", stack)));
    }

    @Test
    public void sigmaStepsFollowTargetScaleRatio() {
        assertEquals(4,
                DetectionAutoEstimator.suggestSigmaSteps(1.0, 2.0));
        assertEquals(8,
                DetectionAutoEstimator.suggestSigmaSteps(0.5, 6.0));
    }

    @Test
    public void nmsRadiusFollowsMedianSigma() {
        assertEquals(2.3,
                DetectionAutoEstimator.suggestNmsRadius(1.5), 1e-3);
    }

    @Test
    public void nullTailThresholdHasSafeFloor() {
        List<Double> scores = new ArrayList<Double>();
        for (int i = 0; i < 100; i++) {
            scores.add(-1.0);
            scores.add(0.0);
            scores.add(1.0);
        }
        double threshold =
                DetectionAutoEstimator.suggestSnrThresholdFromNull(scores);
        assertTrue(threshold >= 5.0);
        assertEquals(8.9, threshold, 1e-3);
    }

    private static ImagePlus noisyBackground(int w, int h,
                                             double background, double noise) {
        FloatProcessor fp = new FloatProcessor(w, h);
        float[] pixels = (float[]) fp.getPixels();
        Arrays.fill(pixels, (float) background);
        addNoise(pixels, noise, 42L);
        ImageStack stack = new ImageStack(w, h);
        stack.addSlice(fp);
        return new ImagePlus("noise-only", stack);
    }

    private static ImagePlus spotGrid(int w, int h, double sigma,
                                      double amplitude, double background,
                                      double noise) {
        FloatProcessor fp = new FloatProcessor(w, h);
        float[] pixels = (float[]) fp.getPixels();
        Arrays.fill(pixels, (float) background);

        int[][] centers = {
                {10, 10}, {25, 10}, {40, 10},
                {10, 30}, {25, 30}, {40, 30},
                {10, 50}, {25, 50}, {40, 50}
        };
        for (int[] center : centers) {
            addSpot(pixels, w, h, center[0], center[1],
                    sigma, amplitude);
        }
        if (noise > 0.0) {
            addNoise(pixels, noise, 7L);
        }

        ImageStack stack = new ImageStack(w, h);
        stack.addSlice(fp);
        return new ImagePlus("spot-grid", stack);
    }

    private static void addSpot(float[] pixels, int w, int h,
                                double cx, double cy,
                                double sigma, double amplitude) {
        int radius = (int) Math.ceil(5.0 * sigma);
        double inv2Sigma2 = 1.0 / (2.0 * sigma * sigma);
        for (int y = (int) cy - radius; y <= (int) cy + radius; y++) {
            for (int x = (int) cx - radius; x <= (int) cx + radius; x++) {
                if (x < 0 || x >= w || y < 0 || y >= h) {
                    continue;
                }
                double dx = x - cx;
                double dy = y - cy;
                pixels[y * w + x] += (float) (amplitude
                        * Math.exp(-(dx * dx + dy * dy) * inv2Sigma2));
            }
        }
    }

    private static void addNoise(float[] pixels, double sigma, long seed) {
        Random random = new Random(seed);
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] += (float) (random.nextGaussian() * sigma);
        }
    }
}
