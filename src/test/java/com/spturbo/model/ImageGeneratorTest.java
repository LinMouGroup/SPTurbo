package com.spturbo.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import ij.ImagePlus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/**
 * ImageGenerator 逐帧进度回调自验证。
 */
public class ImageGeneratorTest {

    @Test
    public void frameProgressReportsEachFrameForSmallStack() {
        SimulationConfig config = new SimulationConfig();
        config.resolution = 16;
        config.frames = 5;
        config.pixelSize = 100;
        config.snr = 10;

        ParticleConfig particle = new ParticleConfig();
        double[][] trajectory = new double[2][config.frames];

        List<Integer> reportedFrames = new ArrayList<>();
        List<Integer> reportedTotals = new ArrayList<>();
        FrameProgressSink sink = (frame, total) -> {
            reportedFrames.add(frame);
            reportedTotals.add(total);
        };

        ImagePlus result = ImageGenerator.generate(
                Collections.singletonList(trajectory),
                Collections.singletonList(particle),
                config,
                sink);

        assertNotNull(result);
        assertEquals(5, result.getStack().getSize());
        assertEquals(Arrays.asList(1, 2, 3, 4, 5), reportedFrames);
        for (int total : reportedTotals) {
            assertEquals(5, total);
        }
    }

    @Test
    public void frameProgressReportsEveryFrameForLargerStack() {
        SimulationConfig config = new SimulationConfig();
        config.resolution = 8;
        config.frames = 12;

        ParticleConfig particle = new ParticleConfig();
        double[][] trajectory = new double[2][config.frames];
        List<Integer> reportedFrames = new ArrayList<>();

        ImageGenerator.generate(
                Collections.singletonList(trajectory),
                Collections.singletonList(particle),
                config,
                (frame, total) -> reportedFrames.add(frame));

        List<Integer> expected = new ArrayList<>();
        for (int frame = 1; frame <= config.frames; frame++) {
            expected.add(frame);
        }
        assertEquals(expected, reportedFrames);
    }

    @Test
    public void defaultGenerateStillWorksWithoutProgress() {
        SimulationConfig config = new SimulationConfig();
        config.resolution = 8;
        config.frames = 2;

        ParticleConfig particle = new ParticleConfig();
        double[][] trajectory = new double[2][config.frames];

        ImagePlus result = ImageGenerator.generate(
                Collections.singletonList(trajectory),
                Collections.singletonList(particle),
                config);

        assertNotNull(result);
        assertEquals(2, result.getStack().getSize());
    }
}
