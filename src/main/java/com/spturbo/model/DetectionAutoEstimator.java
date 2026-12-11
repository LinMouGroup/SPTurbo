package com.spturbo.model;

import ij.ImagePlus;
import ij.ImageStack;
import ij.plugin.filter.GaussianBlur;
import ij.process.FloatProcessor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Detection 参数自动估计：从当前图像给出 5 个数值参数的推荐起始值。
 *
 * <p>该类只处理像素数据，不依赖 UI，也不修改输入图像。V2 采用两层策略：
 * 先用高阈值 LoG 候选 + 2D 高斯拟合质量筛选得到可信亮点，再用背景响应
 * 的 robust tail 估计 SNR 阈值。sigma / NMS 来自拟合结果而非粗糙响应尺度。
 * 若可信亮点不足或背景无法分离，返回 null，由调用方保留原参数。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DetectionAutoEstimator {

    private static final double SEARCH_SIGMA_MIN = 0.8;
    private static final double SEARCH_SIGMA_MAX = 4.0;
    private static final int SEARCH_SIGMA_STEPS = 7;
    private static final double SEARCH_SNR = 3.0;
    private static final double SEARCH_NMS_RADIUS = 4.0;
    private static final int MIN_GOOD_FITS = 6;
    private static final double TARGET_SCALE_RATIO = 1.3;

    private static final double MIN_FIT_SIGMA = 0.5;
    private static final double MAX_FIT_SIGMA = 5.0;
    private static final double MIN_FIT_SNR = 6.0;
    private static final double MAX_FIT_CHI2_FACTOR = 4.0;
    private static final double MAX_FIT_CHI2_FLOOR = 25.0;

    private static final int NULL_SAMPLE_STEP = 4;
    private static final int NULL_MAX_SAMPLES = 50000;
    private static final double NULL_EXCLUSION_RADIUS = 6.0;
    private static final double NULL_TAIL_MULTIPLIER = 6.0;
    private static final double SNR_FLOOR = 5.0;
    private static final double SNR_CAP = 10.0;

    private static final double DEFAULT_SIGMA_MIN = 0.8;
    private static final double DEFAULT_SIGMA_MAX = 3.0;
    private static final double SHRINK_TO_DEFAULT = 0.20;

    /** 自动估计结果，全部为 GUI 可直接填入的推荐值。 */
    public static final class Result {
        public final double sigmaMin;
        public final double sigmaMax;
        public final int sigmaSteps;
        public final double snrThreshold;
        public final double nmsRadius;
        public final int candidateCount;
        public final double noise;
        public final String summary;

        Result(double sigmaMin, double sigmaMax, int sigmaSteps,
               double snrThreshold, double nmsRadius,
               int candidateCount, double noise, String summary) {
            this.sigmaMin = sigmaMin;
            this.sigmaMax = sigmaMax;
            this.sigmaSteps = sigmaSteps;
            this.snrThreshold = snrThreshold;
            this.nmsRadius = nmsRadius;
            this.candidateCount = candidateCount;
            this.noise = noise;
            this.summary = summary;
        }
    }

    private static final class Candidate {
        final int x;
        final int y;
        final double sigma;
        final double score;
        final double response;

        Candidate(int x, int y, double sigma, double score, double response) {
            this.x = x;
            this.y = y;
            this.sigma = sigma;
            this.score = score;
            this.response = response;
        }
    }

    private static final class FrameSample {
        final double noise;
        final List<SpotDetector.Spot> spots;
        final List<Double> nullScores;

        FrameSample(double noise, List<SpotDetector.Spot> spots,
                    List<Double> nullScores) {
            this.noise = noise;
            this.spots = spots;
            this.nullScores = nullScores;
        }
    }

    private DetectionAutoEstimator() {
    }

    /**
     * 从图像栈估计 Detection 参数。样本帧为第一帧、中间帧和最后一帧（去重）。
     *
     * @param input 输入图像，不能为 null
     * @return 推荐参数；可信亮点不足或背景无法分离时返回 null
     */
    public static Result estimate(ImagePlus input) {
        if (input == null || input.getStack() == null) {
            return null;
        }
        ImageStack stack = input.getStack();
        int frames = stack.getSize();
        if (frames < 1) {
            return null;
        }

        List<SpotDetector.Spot> allSpots = new ArrayList<SpotDetector.Spot>();
        List<Double> nullScores = new ArrayList<Double>();
        double noiseSum = 0.0;
        int noiseCount = 0;

        for (int frame : sampleFrames(frames)) {
            FloatProcessor fp = (FloatProcessor) stack.getProcessor(frame).convertToFloat();
            FrameSample sample = estimateFrame(fp, frame);
            if (sample == null) {
                continue;
            }
            noiseSum += sample.noise;
            noiseCount++;
            allSpots.addAll(sample.spots);
            nullScores.addAll(sample.nullScores);
        }

        if (allSpots.size() < MIN_GOOD_FITS || nullScores.size() < 100) {
            return null;
        }

        List<Double> sigmas = new ArrayList<Double>();
        List<Double> fitSnrs = new ArrayList<Double>();
        for (SpotDetector.Spot spot : allSpots) {
            sigmas.add(spot.sigma);
            fitSnrs.add(spot.snr);
        }
        Collections.sort(sigmas);
        Collections.sort(fitSnrs);

        double medianSigma = percentile(sigmas, 0.5);
        double rawMin = clamp(percentile(sigmas, 0.10) * 0.90, 0.6, 1.5);
        double rawMax = clamp(percentile(sigmas, 0.90) * 1.10, 2.0, 5.0);
        double sigmaMin = round1(clamp(
                (1.0 - SHRINK_TO_DEFAULT) * rawMin
                        + SHRINK_TO_DEFAULT * DEFAULT_SIGMA_MIN, 0.6, 1.5));
        double sigmaMax = round1(clamp(
                (1.0 - SHRINK_TO_DEFAULT) * rawMax
                        + SHRINK_TO_DEFAULT * DEFAULT_SIGMA_MAX, 2.0, 5.0));
        if (sigmaMax < sigmaMin + 0.5) {
            sigmaMax = round1(Math.min(5.0, sigmaMin + 0.5));
        }

        int steps = suggestSigmaSteps(sigmaMin, sigmaMax);
        double nullThreshold = suggestSnrThresholdFromNull(nullScores);
        double maxFitSnr = percentile(fitSnrs, 1.0);
        double threshold = clamp(nullThreshold, SNR_FLOOR, SNR_CAP);
        if (threshold > maxFitSnr - 1.0) {
            threshold = clamp(maxFitSnr - 1.0, SNR_FLOOR, SNR_CAP);
        }
        threshold = round1(threshold);

        double nms = suggestNmsRadius(medianSigma);
        double noise = noiseCount == 0 ? 0.0 : noiseSum / noiseCount;

        String summary = String.format(Locale.US,
                "Suggest Parameters: good fits=%d, background samples=%d, noise=%.2f, "
                        + "sigma=%.1f-%.1f px, steps=%d, SNR=%.1f, NMS=%.1f px.",
                allSpots.size(), nullScores.size(), noise,
                sigmaMin, sigmaMax, steps, threshold, nms);

        return new Result(sigmaMin, sigmaMax, steps, threshold, nms,
                allSpots.size(), noise, summary);
    }

    static int[] sampleFrames(int frames) {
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

    static FrameSample estimateFrame(FloatProcessor fp, int frame) {
        if (fp == null || fp.getWidth() < 8 || fp.getHeight() < 8) {
            return null;
        }
        int w = fp.getWidth();
        int h = fp.getHeight();
        float[] pixels = (float[]) fp.getPixels();
        double noise = SpotDetector.estimateNoise(pixels, w, h);
        double[] scales = SpotDetector.buildScales(
                SEARCH_SIGMA_MIN, SEARCH_SIGMA_MAX, SEARCH_SIGMA_STEPS);
        GaussianBlur blur = new GaussianBlur();

        List<float[]> responses = new ArrayList<float[]>();
        List<Candidate> candidates = new ArrayList<Candidate>();
        for (double sigma : scales) {
            float[] response = SpotDetector.buildResponse(
                    fp, sigma, SpotDetector.Method.LOG, blur);
            responses.add(response);
            for (int y = 1; y < h - 1; y++) {
                for (int x = 1; x < w - 1; x++) {
                    int idx = y * w + x;
                    double value = response[idx];
                    if (!(value > 0.0) || value / noise < SEARCH_SNR) {
                        continue;
                    }
                    if (!isSpatialMaximum(response, idx, w, h)) {
                        continue;
                    }
                    candidates.add(new Candidate(
                            x, y, sigma, value / noise, value));
                }
            }
        }

        List<Candidate> strong = suppress(candidates, SEARCH_NMS_RADIUS);
        List<Double> nullScores = collectNullScores(
                responses, w, h, strong, noise);
        List<SpotDetector.Spot> spots = new ArrayList<SpotDetector.Spot>();
        for (Candidate candidate : strong) {
            SpotDetector.Spot spot = SpotDetector.fitGaussian(
                    fp, candidate.x, candidate.y, candidate.sigma,
                    noise, candidate.response, frame,
                    SpotDetector.Method.LOG.label());
            if (isGoodFit(spot, noise)) {
                spots.add(spot);
            }
        }
        return new FrameSample(noise, spots, nullScores);
    }

    static int suggestSigmaSteps(double sigmaMin, double sigmaMax) {
        if (!(sigmaMin > 0.0) || sigmaMax < sigmaMin) {
            throw new IllegalArgumentException("Invalid sigma range.");
        }
        double raw = Math.ceil(
                Math.log(sigmaMax / sigmaMin) / Math.log(TARGET_SCALE_RATIO)) + 1.0;
        return clampInt((int) raw, 4, 8);
    }

    static double suggestNmsRadius(double medianSigma) {
        if (!(medianSigma > 0.0)) {
            throw new IllegalArgumentException("Median sigma must be > 0.");
        }
        return round1(clamp(1.5 * medianSigma, 2.0, 4.0));
    }

    static double suggestSnrThresholdFromNull(List<Double> nullScores) {
        if (nullScores == null || nullScores.isEmpty()) {
            return SNR_FLOOR;
        }
        List<Double> sorted = new ArrayList<Double>(nullScores);
        Collections.sort(sorted);
        double median = percentile(sorted, 0.5);

        List<Double> deviations = new ArrayList<Double>(sorted.size());
        for (double value : sorted) {
            deviations.add(Math.abs(value - median));
        }
        Collections.sort(deviations);
        double mad = percentile(deviations, 0.5);
        double robustSigma = 1.4826 * mad;
        return round1(clamp(
                median + NULL_TAIL_MULTIPLIER * robustSigma,
                SNR_FLOOR, SNR_CAP));
    }

    static double percentile(List<Double> sortedValues, double fraction) {
        if (sortedValues == null || sortedValues.isEmpty()) {
            throw new IllegalArgumentException("Values are required.");
        }
        if (sortedValues.size() == 1) {
            return sortedValues.get(0);
        }
        double position = (sortedValues.size() - 1) * clamp(fraction, 0.0, 1.0);
        int low = (int) Math.floor(position);
        int high = (int) Math.ceil(position);
        if (low == high) {
            return sortedValues.get(low);
        }
        double weight = position - low;
        return sortedValues.get(low) * (1.0 - weight)
                + sortedValues.get(high) * weight;
    }

    private static List<Double> collectNullScores(List<float[]> responses,
                                                  int w, int h,
                                                  List<Candidate> strong,
                                                  double noise) {
        List<Double> scores = new ArrayList<Double>();
        double exclusion2 = NULL_EXCLUSION_RADIUS * NULL_EXCLUSION_RADIUS;
        for (float[] response : responses) {
            for (int y = 2; y < h - 2; y += NULL_SAMPLE_STEP) {
                for (int x = 2; x < w - 2; x += NULL_SAMPLE_STEP) {
                    if (isNearCandidate(x, y, strong, exclusion2)) {
                        continue;
                    }
                    scores.add((double) response[y * w + x] / noise);
                    if (scores.size() >= NULL_MAX_SAMPLES) {
                        return scores;
                    }
                }
            }
        }
        return scores;
    }

    private static boolean isNearCandidate(int x, int y,
                                           List<Candidate> candidates,
                                           double exclusion2) {
        for (Candidate candidate : candidates) {
            double dx = x - candidate.x;
            double dy = y - candidate.y;
            if (dx * dx + dy * dy < exclusion2) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGoodFit(SpotDetector.Spot spot, double noise) {
        if (spot == null) {
            return false;
        }
        if (!Double.isFinite(spot.sigma) || !Double.isFinite(spot.snr)
                || !Double.isFinite(spot.chi2)) {
            return false;
        }
        double chiLimit = Math.max(
                MAX_FIT_CHI2_FLOOR, MAX_FIT_CHI2_FACTOR * noise * noise);
        return spot.sigma >= MIN_FIT_SIGMA && spot.sigma <= MAX_FIT_SIGMA
                && spot.snr >= MIN_FIT_SNR
                && spot.chi2 >= 0.0 && spot.chi2 <= chiLimit;
    }

    private static boolean isSpatialMaximum(float[] response, int idx, int w, int h) {
        double value = response[idx];
        int y = idx / w;
        int x = idx - y * w;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int nx = x + dx;
                int ny = y + dy;
                if (nx <= 0 || nx >= w - 1 || ny <= 0 || ny >= h - 1) {
                    continue;
                }
                if (response[ny * w + nx] > value) {
                    return false;
                }
            }
        }
        return true;
    }

    private static List<Candidate> suppress(List<Candidate> candidates, double radius) {
        List<Candidate> sorted = new ArrayList<Candidate>(candidates);
        Collections.sort(sorted, new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                return Double.compare(b.score, a.score);
            }
        });

        double radius2 = radius * radius;
        List<Candidate> kept = new ArrayList<Candidate>();
        for (Candidate candidate : sorted) {
            boolean tooClose = false;
            for (Candidate other : kept) {
                double dx = candidate.x - other.x;
                double dy = candidate.y - other.y;
                if (dx * dx + dy * dy < radius2) {
                    tooClose = true;
                    break;
                }
            }
            if (!tooClose) {
                kept.add(candidate);
            }
        }
        return kept;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
