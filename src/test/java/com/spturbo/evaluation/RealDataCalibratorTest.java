package com.spturbo.evaluation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

import org.junit.Test;

import com.spturbo.model.MotionModel;
import com.spturbo.model.SimulationConfig;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.FloatProcessor;

/** 真实数据校准的合成数据自验证。 */
public class RealDataCalibratorTest {

    @Test
    public void estimatesKnownBackgroundNoiseAndPsf() {
        ImagePlus image = syntheticStack();
        RealDataCalibrator.Result result = RealDataCalibrator.estimate(image);

        assertNotNull(result);
        assertEquals(3, result.framesSampled);
        assertTrue("background=" + result.backgroundMean,
                Math.abs(result.backgroundMean - 100.0) < 20.0);
        assertTrue("noise=" + result.noiseSigma,
                result.noiseSigma > 2.0 && result.noiseSigma < 40.0);
        assertTrue("sigma=" + result.psfSigmaPx,
                result.psfSigmaPx > 0.5 && result.psfSigmaPx < 4.0);
        assertTrue("peak=" + result.peakIntensity,
                result.peakIntensity > result.backgroundMean);
        assertTrue(result.summary.contains("Calibration:"));
    }

    @Test
    public void calibrationBackfillsSimulationDefaults() {
        RealDataCalibrator.Result result =
                RealDataCalibrator.estimate(syntheticStack());
        SimulationConfig config = new SimulationConfig();
        config.selectedModels = Arrays.asList(MotionModel.BROWNIAN);

        RealDataCalibrator.applyTo(config, result);

        assertTrue(config.snr > 1.0);
        assertTrue(config.psfSigmaMin > 0.0);
        assertTrue(config.psfSigmaMax >= config.psfSigmaMin);
        assertTrue(config.backgroundLevel >= 0.0);
        assertEquals(0.8, config.brightnessMin, 1e-9);
        assertEquals(1.2, config.brightnessMax, 1e-9);
    }

    @Test
    public void calibrationCsvReusesEvaluationFormat() throws Exception {
        EvaluationResult evaluation = RealDataCalibrator.estimate(syntheticStack())
                .toEvaluation();
        Path dir = Files.createTempDirectory("spt-calibration-");
        Path path = dir.resolve(RealDataCalibrator.calibrationCsvName("real"));
        try {
            EvaluationCsv.write(path, evaluation, Arrays.asList("module=Calibration"));
            String content = new String(Files.readAllBytes(path),
                    StandardCharsets.UTF_8);
            assertTrue(content.contains("# evaluation_module=Calibration"));
            assertTrue(content.contains("background_mean,"));
            assertTrue(content.contains("psf_sigma_px,"));
            assertEquals("real-calibration.csv",
                    RealDataCalibrator.calibrationCsvName("real"));
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void invalidInputsAreRejectedOrReturnNull() {
        assertNull(RealDataCalibrator.estimate(null));
        RealDataCalibrator.Result result =
                RealDataCalibrator.estimate(syntheticStack());
        try {
            RealDataCalibrator.applyTo(null, result);
            assertTrue("null config must fail", false);
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("required"));
        }
        try {
            RealDataCalibrator.calibrationCsvName(" ");
            assertTrue("blank base must fail", false);
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("required"));
        }
    }

    private static ImagePlus syntheticStack() {
        int size = 64;
        ImageStack stack = new ImageStack(size, size);
        Random rand = new Random(23L);
        double[][] centers = {{16, 16}, {32, 20}, {45, 40}};
        for (int frame = 1; frame <= 3; frame++) {
            float[] pixels = new float[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    double value = 100.0 + 8.0 * rand.nextGaussian();
                    for (double[] center : centers) {
                        double dx = x - center[0];
                        double dy = y - center[1];
                        value += 800.0 * Math.exp(
                                -(dx * dx + dy * dy) / (2.0 * 1.5 * 1.5));
                    }
                    pixels[y * size + x] = (float) value;
                }
            }
            stack.addSlice("frame_" + frame,
                    new FloatProcessor(size, size, pixels, null));
        }
        return new ImagePlus("real", stack);
    }
}
