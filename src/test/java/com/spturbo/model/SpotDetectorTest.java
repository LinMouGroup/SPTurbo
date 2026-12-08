package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.ShortProcessor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * {@link SpotDetector} 的合成数据自验证。
 */
public class SpotDetectorTest {

    @Test
    public void logDetectsSubpixelGaussianSpot() {
        ImagePlus input = singleSpotStack(40, 40, 18.4, 22.7, 1.6, 2000.0, 200.0);

        List<SpotDetector.Spot> spots = SpotDetector.detect(
                input, SpotDetector.Method.LOG, 0.8, 3.0, 6, 5.0, 3.0);

        assertEquals(1, spots.size());
        assertClose(18.4, spots.get(0).x, 0.4, "x");
        assertClose(22.7, spots.get(0).y, 0.4, "y");
        assertClose(1.6, spots.get(0).sigma, 0.4, "sigma");
        assertTrue(spots.get(0).snr > 5.0);
    }

    @Test
    public void dogDetectsSubpixelGaussianSpot() {
        ImagePlus input = singleSpotStack(40, 40, 14.6, 25.3, 1.8, 1800.0, 150.0);

        List<SpotDetector.Spot> spots = SpotDetector.detect(
                input, SpotDetector.Method.DOG, 0.8, 3.0, 6, 5.0, 3.0);

        assertEquals(1, spots.size());
        assertClose(14.6, spots.get(0).x, 0.5, "x");
        assertClose(25.3, spots.get(0).y, 0.5, "y");
        assertClose(1.8, spots.get(0).sigma, 0.5, "sigma");
    }

    @Test
    public void nmsKeepsTwoWellSeparatedSpots() {
        ImagePlus input = twoSpotStack(40, 40,
                10.2, 10.7, 1.5, 1500.0,
                28.8, 29.3, 1.5, 1500.0, 150.0);

        List<SpotDetector.Spot> spots = SpotDetector.detect(
                input, SpotDetector.Method.LOG, 0.8, 3.0, 6, 5.0, 3.0);

        assertEquals(2, spots.size());
    }

    @Test
    public void uniformImageProducesNoSpots() {
        ImagePlus input = uniformStack(32, 32, 100.0);

        List<SpotDetector.Spot> spots = SpotDetector.detect(
                input, SpotDetector.Method.LOG, 0.8, 3.0, 6, 5.0, 3.0);

        assertTrue(spots.isEmpty());
    }

    @Test
    public void frameIndexIsOneBased() {
        ImagePlus input = spotInSecondFrame(32, 32, 16.0, 16.0, 1.5, 1500.0, 100.0);

        List<SpotDetector.Spot> spots = SpotDetector.detect(
                input, SpotDetector.Method.DOG, 0.8, 3.0, 6, 5.0, 3.0);

        assertEquals(1, spots.size());
        assertEquals(2, spots.get(0).frame);
    }

    @Test
    public void frameProgressReportsEveryFrame() {
        ImagePlus input = spotInSecondFrame(
                32, 32, 16.0, 16.0, 1.5, 1500.0, 100.0);
        List<String> events = new ArrayList<String>();
        FrameProgressSink sink = (frame, total) ->
                events.add(frame + " of " + total);

        SpotDetector.detect(input, SpotDetector.Method.LOG,
                0.8, 3.0, 6, 5.0, 3.0, sink);

        assertEquals(Arrays.asList("1 of 2", "2 of 2"), events);
    }

    @Test(expected = IllegalArgumentException.class)
    public void nullInputIsRejected() {
        SpotDetector.detect(null, SpotDetector.Method.LOG,
                0.8, 3.0, 6, 5.0, 3.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidSigmaRangeIsRejected() {
        SpotDetector.detect(uniformStack(16, 16, 100.0),
                SpotDetector.Method.LOG, 3.0, 0.8, 6, 5.0, 3.0);
    }

    private static void assertClose(double expected, double actual,
                                    double tolerance, String name) {
        assertTrue(name + " expected=" + expected + " actual=" + actual,
                Math.abs(expected - actual) <= tolerance);
    }

    private static ImagePlus singleSpotStack(int w, int h,
                                             double cx, double cy,
                                             double sigma, double amplitude,
                                             double background) {
        return twoSpotStack(w, h, cx, cy, sigma, amplitude,
                Double.NaN, Double.NaN, 0.0, 0.0, background);
    }

    private static ImagePlus twoSpotStack(int w, int h,
                                          double x1, double y1,
                                          double sigma1, double amp1,
                                          double x2, double y2,
                                          double sigma2, double amp2,
                                          double background) {
        short[] pixels = new short[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double value = background;
                value += gaussian(x, y, x1, y1, sigma1, amp1);
                if (Double.isFinite(x2)) {
                    value += gaussian(x, y, x2, y2, sigma2, amp2);
                }
                pixels[y * w + x] = (short) Math.round(clip(value));
            }
        }
        ImageStack stack = new ImageStack(w, h);
        stack.addSlice("frame_1", new ShortProcessor(w, h, pixels, null));
        return new ImagePlus("synthetic", stack);
    }

    private static ImagePlus uniformStack(int w, int h, double background) {
        short[] pixels = new short[w * h];
        fill(pixels, (short) Math.round(background));
        ImageStack stack = new ImageStack(w, h);
        stack.addSlice("frame_1", new ShortProcessor(w, h, pixels, null));
        return new ImagePlus("uniform", stack);
    }

    private static ImagePlus spotInSecondFrame(int w, int h,
                                               double cx, double cy,
                                               double sigma, double amplitude,
                                               double background) {
        ImageStack stack = new ImageStack(w, h);
        stack.addSlice("frame_1", new ShortProcessor(w, h,
                uniformPixels(w, h, background), null));
        stack.addSlice("frame_2", new ShortProcessor(w, h,
                spotPixels(w, h, cx, cy, sigma, amplitude, background), null));
        return new ImagePlus("two_frames", stack);
    }

    private static short[] uniformPixels(int w, int h, double background) {
        short[] pixels = new short[w * h];
        fill(pixels, (short) Math.round(background));
        return pixels;
    }

    private static short[] spotPixels(int w, int h,
                                      double cx, double cy,
                                      double sigma, double amplitude,
                                      double background) {
        short[] pixels = new short[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double value = background + gaussian(x, y, cx, cy, sigma, amplitude);
                pixels[y * w + x] = (short) Math.round(clip(value));
            }
        }
        return pixels;
    }

    private static double gaussian(int x, int y, double cx, double cy,
                                   double sigma, double amplitude) {
        if (sigma <= 0.0 || amplitude <= 0.0) {
            return 0.0;
        }
        double dx = x - cx;
        double dy = y - cy;
        return amplitude * Math.exp(-0.5 * (dx * dx + dy * dy) / (sigma * sigma));
    }

    private static double clip(double value) {
        return Math.max(0.0, Math.min(65535.0, value));
    }

    private static void fill(short[] pixels, short value) {
        java.util.Arrays.fill(pixels, value);
    }
}
