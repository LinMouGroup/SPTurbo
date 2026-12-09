package com.spturbo.evaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.spturbo.model.DetectionAutoEstimator;
import com.spturbo.model.SimulationConfig;
import com.spturbo.model.SpotDetector;
import com.spturbo.model.SpotDetector.Method;
import com.spturbo.model.SpotDetector.Spot;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.FloatProcessor;

/**
 * 从真实图像栈估计模拟器的 PSF / 背景 / 噪声 / 亮度起点。
 *
 * <p>只读取像素，不修改输入图像，也不依赖 ImageJ 活动图像。估计结果只是
 * 模拟器参数的可复查起点；按 VERIFICATION.md §3 / §4，最终取值必须由用户
 * 结合真实实验确认。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class RealDataCalibrator {

    private static final double FALLBACK_SIGMA = 1.5;
    private static final double FALLBACK_SNR = 5.0;
    private static final double FALLBACK_NMS = 3.0;
    private static final int FALLBACK_STEPS = 6;

    private RealDataCalibrator() {
    }

    /** 从图像栈估计的校准结果。 */
    public static final class Result {
        public final int framesSampled;
        public final double backgroundMean;
        public final double noiseSigma;
        public final double psfSigmaPx;
        public final double peakIntensity;
        public final int spotSamples;
        public final String summary;

        Result(int framesSampled, double backgroundMean, double noiseSigma,
                double psfSigmaPx, double peakIntensity, int spotSamples,
                String summary) {
            this.framesSampled = framesSampled;
            this.backgroundMean = backgroundMean;
            this.noiseSigma = noiseSigma;
            this.psfSigmaPx = psfSigmaPx;
            this.peakIntensity = peakIntensity;
            this.spotSamples = spotSamples;
            this.summary = summary;
        }

        /** 转成通用评估结果，便于复用 EvaluationCsv 写出。 */
        public EvaluationResult toEvaluation() {
            double snr = (peakIntensity - backgroundMean)
                    / Math.max(noiseSigma, 1e-3);
            return EvaluationResult.builder("Calibration")
                    .groundTruthAvailable(false)
                    .metric("frames_sampled", framesSampled)
                    .metric("background_mean", backgroundMean)
                    .metric("noise_sigma", noiseSigma)
                    .metric("psf_sigma_px", psfSigmaPx)
                    .metric("peak_intensity", peakIntensity)
                    .metric("spot_samples", spotSamples)
                    .metric("estimated_snr", snr)
                    .summary(summary)
                    .build();
        }
    }

    /**
     * 采样首帧、中间帧和末帧，估计模拟器参数起点。
     *
     * @param input 真实图像栈，不能为 null
     * @return 校准结果；图像无像素时返回 null
     */
    public static Result estimate(ImagePlus input) {
        if (input == null || input.getStack() == null
                || input.getStack().getSize() < 1) {
            return null;
        }
        ImageStack stack = input.getStack();
        int[] frames = sampleFrames(stack.getSize());

        double backgroundSum = 0.0;
        double noiseSum = 0.0;
        List<Double> highPixels = new ArrayList<Double>();
        for (int frame : frames) {
            FloatProcessor fp = stack.getProcessor(frame).convertToFloatProcessor();
            int w = fp.getWidth();
            int h = fp.getHeight();
            if (w < 3 || h < 3) {
                continue;
            }
            float[] pixels = (float[]) fp.getPixels();
            backgroundSum += median(pixels);
            noiseSum += SpotDetector.estimateNoise(pixels, w, h);
            double[] sorted = new double[pixels.length];
            for (int i = 0; i < pixels.length; i++) {
                sorted[i] = pixels[i];
            }
            java.util.Arrays.sort(sorted);
            highPixels.add(Double.valueOf(
                    sorted[Math.min(sorted.length - 1,
                            (int) (sorted.length * 0.999))]));
        }
        if (highPixels.isEmpty()) {
            return null;
        }

        double background = backgroundSum / highPixels.size();
        double noise = noiseSum / highPixels.size();
        double sigmaMin = FALLBACK_SIGMA;
        double sigmaMax = FALLBACK_SIGMA;
        double snrThreshold = FALLBACK_SNR;
        double nms = FALLBACK_NMS;
        int steps = FALLBACK_STEPS;
        DetectionAutoEstimator.Result auto = DetectionAutoEstimator.estimate(input);
        if (auto != null) {
            sigmaMin = auto.sigmaMin;
            sigmaMax = auto.sigmaMax;
            snrThreshold = auto.snrThreshold;
            nms = auto.nmsRadius;
            steps = auto.sigmaSteps;
        }

        double psfSigma = (sigmaMin + sigmaMax) / 2.0;
        List<Spot> spots = SpotDetector.detect(input, Method.LOG,
                sigmaMin, sigmaMax, steps, snrThreshold, nms);
        double peakSum = 0.0;
        int peakCount = 0;
        for (Spot spot : spots) {
            double peak = spot.amplitude + spot.background;
            if (Double.isFinite(peak)) {
                peakSum += peak;
                peakCount++;
            }
        }
        double peak = peakCount == 0
                ? percentile(highPixels, 0.5) : peakSum / peakCount;
        if (!(peak > background)) {
            peak = background + Math.max(noise, 1.0);
        }

        String summary = String.format(Locale.US,
                "Calibration: frames=%d background=%.2f noise=%.2f "
                        + "PSF sigma=%.2f px peak=%.2f spots=%d.",
                Integer.valueOf(frames.length), Double.valueOf(background),
                Double.valueOf(noise), Double.valueOf(psfSigma),
                Double.valueOf(peak), Integer.valueOf(peakCount));
        return new Result(frames.length, background, noise, psfSigma,
                peak, peakCount, summary);
    }

    /**
     * 把校准结果回填到模拟配置的默认范围。
     *
     * <p>亮度倍率以 1.0 为中心，SNR 由峰值与噪声估计得到；用户仍需在
     * Simulated Data 面板复核这些值。</p>
     *
     * @param config     待更新的配置，不能为 null
     * @param calibration 校准结果，不能为 null
     * @return 同一个 config 实例，便于链式调用
     */
    public static SimulationConfig applyTo(SimulationConfig config,
            Result calibration) {
        if (config == null || calibration == null) {
            throw new IllegalArgumentException(
                    "Config and calibration are required.");
        }
        config.backgroundLevel = Math.max(0.0, calibration.backgroundMean);
        double snr = (calibration.peakIntensity - calibration.backgroundMean)
                / Math.max(calibration.noiseSigma, 1e-3);
        config.snr = Math.max(1.0, snr);
        config.psfSigmaMin = Math.max(0.5, calibration.psfSigmaPx * 0.8);
        config.psfSigmaMax = Math.max(config.psfSigmaMin,
                calibration.psfSigmaPx * 1.2);
        config.brightnessMin = 0.8;
        config.brightnessMax = 1.2;
        config.validate();
        return config;
    }

    /** 校准 CSV 的推荐文件名。 */
    public static String calibrationCsvName(String base) {
        if (base == null || base.trim().isEmpty()) {
            throw new IllegalArgumentException("Source base is required.");
        }
        return base.trim() + "-calibration.csv";
    }

    private static int[] sampleFrames(int frames) {
        int middle = (frames + 1) / 2;
        int[] raw = {1, middle, frames};
        int unique = 0;
        for (int value : raw) {
            boolean seen = false;
            for (int i = 0; i < unique; i++) {
                if (raw[i] == value) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                raw[unique++] = value;
            }
        }
        int[] result = new int[unique];
        System.arraycopy(raw, 0, result, 0, unique);
        return result;
    }

    private static double median(float[] values) {
        double[] sorted = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            sorted[i] = values[i];
        }
        java.util.Arrays.sort(sorted);
        return percentile(sorted, 0.5);
    }

    private static double percentile(double[] sorted, double fraction) {
        if (sorted.length == 1) {
            return sorted[0];
        }
        double position = (sorted.length - 1) * fraction;
        int low = (int) Math.floor(position);
        int high = (int) Math.ceil(position);
        if (low == high) {
            return sorted[low];
        }
        double weight = position - low;
        return sorted[low] * (1.0 - weight) + sorted[high] * weight;
    }

    private static double percentile(List<Double> sorted, double fraction) {
        double[] values = new double[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            values[i] = sorted.get(i).doubleValue();
        }
        java.util.Arrays.sort(values);
        return percentile(values, fraction);
    }
}
