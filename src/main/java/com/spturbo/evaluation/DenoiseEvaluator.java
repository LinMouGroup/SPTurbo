package com.spturbo.evaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.spturbo.model.GroundTruth;

import ij.ImagePlus;
import ij.process.ImageProcessor;

/**
 * Denoise 分层评估：粒子中心偏移、峰值保持率、背景噪声与 SNR 提升。
 *
 * <p>对 GT 中每个可见粒子，在原图与去噪图同一帧的邻域内寻找局部峰值，
 * 比较峰值位置偏移与背景扣除后的幅度保持率；噪声与 SNR 均由图像本身估计，
 * 不使用 Ground Truth 中记录的名义 SNR。输入图像均不被修改。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class DenoiseEvaluator {

    /** 峰值搜索邻域半径（像素） */
    private static final int NEIGHBORHOOD = 3;
    /** 背景采样步长（像素） */
    private static final int BACKGROUND_STEP = 7;

    private DenoiseEvaluator() {
    }

    /**
     * 评估去噪结果。
     *
     * @param before      原始图像
     * @param after       去噪图像
     * @param truth       Ground Truth
     * @param pixelSizeNm 像素尺寸 (nm/pixel)
     * @return 评估结果
     */
    public static EvaluationResult evaluate(ImagePlus before, ImagePlus after,
            GroundTruth truth, double pixelSizeNm) {
        if (before == null || after == null || truth == null) {
            throw new IllegalArgumentException(
                    "Images and ground truth are required.");
        }
        if (!(pixelSizeNm > 0.0)) {
            throw new IllegalArgumentException("Pixel size must be > 0.");
        }
        int frames = Math.min(before.getStack().getSize(),
                after.getStack().getSize());

        double shiftSum = 0.0;
        int shiftCount = 0;
        double peakSum = 0.0;
        double signalBeforeSum = 0.0;
        double signalAfterSum = 0.0;
        int peakCount = 0;
        double noiseBeforeSum = 0.0;
        double noiseAfterSum = 0.0;
        int noiseFrames = 0;

        for (int f = 1; f <= frames; f++) {
            ImageProcessor pb = before.getStack().getProcessor(f);
            ImageProcessor pa = after.getStack().getProcessor(f);
            Background background = backgroundStats(pb, pa, truth, f);
            noiseBeforeSum += background.noiseBefore;
            noiseAfterSum += background.noiseAfter;
            noiseFrames++;

            for (GroundTruth.Observation o : truth.observations) {
                if (!o.visible || o.frame != f) {
                    continue;
                }
                int cx = clamp((int) Math.round(o.obsXpx),
                        0, pb.getWidth() - 1);
                int cy = clamp((int) Math.round(o.obsYpx),
                        0, pb.getHeight() - 1);
                double[] peakB = findPeak(pb, cx, cy);
                double[] peakA = findPeak(pa, cx, cy);

                double dx = peakA[0] - peakB[0];
                double dy = peakA[1] - peakB[1];
                shiftSum += Math.sqrt(dx * dx + dy * dy);
                shiftCount++;

                double signalB = peakB[2] - background.meanBefore;
                double signalA = peakA[2] - background.meanAfter;
                if (signalB > 0.0 && signalA > 0.0) {
                    peakSum += signalA / signalB;
                    signalBeforeSum += signalB;
                    signalAfterSum += signalA;
                    peakCount++;
                }
            }
        }

        double meanShiftPx = shiftCount == 0 ? 0.0 : shiftSum / shiftCount;
        double peakRetention = peakCount == 0 ? 0.0 : peakSum / peakCount;
        double meanNoiseBefore = noiseFrames == 0
                ? 0.0 : noiseBeforeSum / noiseFrames;
        double meanNoiseAfter = noiseFrames == 0
                ? 0.0 : noiseAfterSum / noiseFrames;
        double meanSignalBefore = peakCount == 0
                ? 0.0 : signalBeforeSum / peakCount;
        double meanSignalAfter = peakCount == 0
                ? 0.0 : signalAfterSum / peakCount;
        double noiseReduction = meanNoiseBefore == 0.0
                ? 0.0 : meanNoiseBefore / Math.max(meanNoiseAfter, 1e-9);
        double snrBefore = meanNoiseBefore == 0.0 || peakCount == 0
                ? 0.0 : meanSignalBefore / meanNoiseBefore;
        double snrAfter = meanNoiseAfter == 0.0 || peakCount == 0
                ? 0.0 : meanSignalAfter / meanNoiseAfter;

        return EvaluationResult.builder("Denoise")
                .groundTruthAvailable(true)
                .metric("frames_evaluated", frames)
                .metric("gt_visible_points", shiftCount)
                .metric("matched_peaks", peakCount)
                .metric("mean_peak_shift_px", meanShiftPx)
                .metric("peak_retention", peakRetention)
                .metric("signal_before", meanSignalBefore)
                .metric("signal_after", meanSignalAfter)
                .metric("background_noise_before", meanNoiseBefore)
                .metric("background_noise_after", meanNoiseAfter)
                .metric("noise_reduction_factor", noiseReduction)
                .metric("estimated_snr_before", snrBefore)
                .metric("estimated_snr_after", snrAfter)
                .metric("snr_gain", snrBefore == 0.0
                        ? 0.0 : snrAfter / snrBefore)
                .summary(String.format(Locale.US,
                        "Denoise: peak retention=%.3f shift=%.3f px "
                        + "noise x%.2f SNR %.2f→%.2f",
                        peakRetention, meanShiftPx, noiseReduction,
                        snrBefore, snrAfter))
                .build();
    }

    /** 在邻域内寻找 [x, y, value] 峰值。 */
    private static double[] findPeak(ImageProcessor ip, int cx, int cy) {
        int w = ip.getWidth();
        int h = ip.getHeight();
        double best = Double.NEGATIVE_INFINITY;
        int bx = cx;
        int by = cy;
        for (int y = Math.max(0, cy - NEIGHBORHOOD);
                y <= Math.min(h - 1, cy + NEIGHBORHOOD); y++) {
            for (int x = Math.max(0, cx - NEIGHBORHOOD);
                    x <= Math.min(w - 1, cx + NEIGHBORHOOD); x++) {
                double value = ip.getf(x, y);
                if (value > best) {
                    best = value;
                    bx = x;
                    by = y;
                }
            }
        }
        return new double[]{bx, by, best};
    }

    /** 在远离粒子的位置采样背景均值与标准差。 */
    private static Background backgroundStats(ImageProcessor before,
            ImageProcessor after, GroundTruth truth, int frame) {
        List<int[]> samples = new ArrayList<int[]>();
        int w = before.getWidth();
        int h = before.getHeight();
        for (int y = BACKGROUND_STEP; y < h; y += BACKGROUND_STEP) {
            for (int x = BACKGROUND_STEP; x < w; x += BACKGROUND_STEP) {
                if (!nearParticle(truth, frame, x, y)) {
                    samples.add(new int[]{x, y});
                }
            }
        }
        if (samples.isEmpty()) {
            return new Background(0.0, 0.0, 0.0, 0.0);
        }
        double[] vb = new double[samples.size()];
        double[] va = new double[samples.size()];
        for (int i = 0; i < samples.size(); i++) {
            int x = samples.get(i)[0];
            int y = samples.get(i)[1];
            vb[i] = before.getf(x, y);
            va[i] = after.getf(x, y);
        }
        return new Background(mean(vb), stddev(vb, mean(vb)),
                mean(va), stddev(va, mean(va)));
    }

    private static boolean nearParticle(GroundTruth truth, int frame,
            int x, int y) {
        for (GroundTruth.Observation o : truth.observations) {
            if (o.frame == frame && o.visible) {
                double dx = x - o.obsXpx;
                double dy = y - o.obsYpx;
                if (dx * dx + dy * dy <= 100.0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static double mean(double[] values) {
        if (values.length == 0) {
            return 0.0;
        }
        double sum = 0.0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.length;
    }

    private static double stddev(double[] values, double mean) {
        if (values.length == 0) {
            return 0.0;
        }
        double variance = 0.0;
        for (double value : values) {
            double difference = value - mean;
            variance += difference * difference;
        }
        return Math.sqrt(variance / values.length);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class Background {
        final double meanBefore;
        final double noiseBefore;
        final double meanAfter;
        final double noiseAfter;

        Background(double meanBefore, double noiseBefore,
                double meanAfter, double noiseAfter) {
            this.meanBefore = meanBefore;
            this.noiseBefore = noiseBefore;
            this.meanAfter = meanAfter;
            this.noiseAfter = noiseAfter;
        }
    }
}
