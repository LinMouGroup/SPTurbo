package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.ImageProcessor;
import ij.process.ShortProcessor;

import java.util.Arrays;

import org.junit.Test;

/**
 * {@link DenoiseProcessor} 的合成数据自验证。
 */
public class DenoiseProcessorTest {

    @Test
    public void gaussianBlurReducesSpikeAndSpreadsEnergy() {
        ImagePlus input = constantStack(32, 32, 1, 1000);
        input.getStack().getProcessor(1).setf(16, 16, 5000);

        ImagePlus output = DenoiseProcessor.denoise(
                input, false, 0.0, false, false, true, 1.0);

        ImageProcessor out = output.getStack().getProcessor(1);
        double center = out.getf(16, 16);
        double neighbor = out.getf(17, 16);

        assertTrue("spike center should be smoothed", center < 5000.0);
        assertTrue("spike center should remain above background", center > 1000.0);
        assertTrue("energy should spread to neighbors", neighbor > 1000.0);
    }

    @Test
    public void rollingBallReducesConstantBackground() {
        ImagePlus input = constantStack(32, 32, 2, 1000);

        ImagePlus output = DenoiseProcessor.denoise(
                input, true, 4.0, false, false, false, 0.0);

        double before = input.getStack().getProcessor(1).getf(16, 16);
        double after = output.getStack().getProcessor(1).getf(16, 16);

        assertTrue("constant background should be reduced", after < before);
        assertEquals("input image must not be modified", 1000.0, before, 0.0);
    }

    @Test
    public void denoiseReturnsNewImageAndPreservesStackShape() {
        ImagePlus input = constantStack(16, 16, 3, 1000);

        ImagePlus output = DenoiseProcessor.denoise(
                input, true, 3.0, false, true, true, 1.0);

        assertNotSame(input, output);
        assertEquals(16, output.getWidth());
        assertEquals(16, output.getHeight());
        assertEquals(3, output.getStack().getSize());
        assertTrue(output.getTitle().endsWith(" Denoised"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void nullInputIsRejected() {
        DenoiseProcessor.denoise(null, true, 3.0, false, false, false, 0.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void noDenoiseMethodIsRejected() {
        DenoiseProcessor.denoise(
                constantStack(8, 8, 1, 100), false, 0.0, false, false, false, 0.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void nonPositiveRadiusIsRejected() {
        DenoiseProcessor.denoise(
                constantStack(8, 8, 1, 100), true, 0.0, false, false, false, 0.0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void nonPositiveSigmaIsRejected() {
        DenoiseProcessor.denoise(
                constantStack(8, 8, 1, 100), false, 0.0, false, false, true, 0.0);
    }

    private static ImagePlus constantStack(int width, int height,
                                           int frames, int value) {
        ImageStack stack = new ImageStack(width, height);
        for (int slice = 1; slice <= frames; slice++) {
            short[] pixels = new short[width * height];
            Arrays.fill(pixels, (short) value);
            stack.addSlice("frame" + slice,
                    new ShortProcessor(width, height, pixels, null));
        }
        return new ImagePlus("synthetic", stack);
    }
}
