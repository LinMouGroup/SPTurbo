package com.spturbo.model;

import ij.ImagePlus;
import ij.plugin.filter.GaussianBlur;
import ij.process.FloatProcessor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * SPT 粒子检测核心：LoG / DoG blob 检测 + 2D 对称高斯拟合。
 *
 * <p>该类只处理像素数据，不依赖任何 UI；输入 {@link ImagePlus} 不被修改。
 * 检测在尺度空间寻找局部极值，拟合使用带阻尼的 Gauss-Newton 迭代，
 * 输出亚像素中心、PSF sigma、幅度和拟合质量。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.4.0
 */
public final class SpotDetector {

    /** DoG 高低尺度比例，常用值 1.6。 */
    private static final double DOG_K = 1.6;

    private SpotDetector() {
    }

    /** blob 检测方法。 */
    public enum Method {
        LOG("LoG"),
        DOG("DoG");

        private final String label;

        Method(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** 单个检测结果。坐标单位为像素，frame 从 1 开始。 */
    public static final class Spot {
        public final int frame;
        public final double x;
        public final double y;
        public final double sigma;
        public final double amplitude;
        public final double background;
        public final double snr;
        public final double chi2;
        public final double response;
        public final String method;

        public Spot(int frame, double x, double y, double sigma, double amplitude,
             double background, double snr, double chi2, double response,
             String method) {
            this.frame = frame;
            this.x = x;
            this.y = y;
            this.sigma = sigma;
            this.amplitude = amplitude;
            this.background = background;
            this.snr = snr;
            this.chi2 = chi2;
            this.response = response;
            this.method = method;
        }

        public static String csvHeader() {
            return "frame,x_px,y_px,sigma_px,amplitude,background,snr,chi2,response,method";
        }

        public String toCsv() {
            return String.format(Locale.US,
                    "%d,%.3f,%.3f,%.3f,%.2f,%.2f,%.2f,%.3f,%.3f,%s",
                    frame, x, y, sigma, amplitude, background, snr, chi2,
                    response, method);
        }
    }

    /** 对图像栈逐帧执行检测和高斯拟合。 */
    public static List<Spot> detect(ImagePlus input,
                                    Method method,
                                    double sigmaMin,
                                    double sigmaMax,
                                    int sigmaSteps,
                                    double snrThreshold,
                                    double nmsRadius) {
        return detect(input, method, sigmaMin, sigmaMax, sigmaSteps,
                snrThreshold, nmsRadius, FrameProgressSink.NO_OP);
    }

    /**
     * 对图像栈逐帧执行检测和高斯拟合，并逐帧发布进度。
     *
     * @param input        输入图像，不能为 null
     * @param method       LoG 或 DoG
     * @param sigmaMin     最小尺度（像素），必须大于 0
     * @param sigmaMax     最大尺度（像素），必须不小于 sigmaMin
     * @param sigmaSteps   尺度数量，至少为 1
     * @param snrThreshold 检测响应信噪比阈值，必须大于 0
     * @param nmsRadius    非极大值抑制半径（像素），必须大于 0
     * @param progress     逐帧进度回调，null 时忽略
     * @return 检测到的粒子列表，按帧号和响应排序
     */
    public static List<Spot> detect(ImagePlus input,
                                    Method method,
                                    double sigmaMin,
                                    double sigmaMax,
                                    int sigmaSteps,
                                    double snrThreshold,
                                    double nmsRadius,
                                    FrameProgressSink progress) {
        if (input == null) {
            throw new IllegalArgumentException("Input image is null.");
        }
        if (method == null) {
            throw new IllegalArgumentException("Detection method is null.");
        }
        if (!(sigmaMin > 0.0)) {
            throw new IllegalArgumentException("Sigma min must be > 0.");
        }
        if (!(sigmaMax >= sigmaMin)) {
            throw new IllegalArgumentException("Sigma max must be >= sigma min.");
        }
        if (sigmaSteps < 1) {
            throw new IllegalArgumentException("Sigma steps must be >= 1.");
        }
        if (!(snrThreshold > 0.0)) {
            throw new IllegalArgumentException("SNR threshold must be > 0.");
        }
        if (!(nmsRadius > 0.0)) {
            throw new IllegalArgumentException("NMS radius must be > 0.");
        }

        List<Spot> allSpots = new ArrayList<>();
        GaussianBlur blur = new GaussianBlur();
        double[] scales = buildScales(sigmaMin, sigmaMax, sigmaSteps);
        FrameProgressSink sink = progress == null
                ? FrameProgressSink.NO_OP : progress;
        int frames = input.getStack().getSize();

        for (int frame = 1; frame <= frames; frame++) {
            sink.frame(frame, frames);
            FloatProcessor fp = input.getStack().getProcessor(frame)
                    .convertToFloatProcessor();
            int w = fp.getWidth();
            int h = fp.getHeight();
            if (w < 3 || h < 3) {
                continue;
            }

            float[] pixels = (float[]) fp.getPixels();
            double noise = estimateNoise(pixels, w, h);

            List<float[]> responses = new ArrayList<>();
            for (double sigma : scales) {
                responses.add(buildResponse(fp, sigma, method, blur));
            }

            List<Candidate> candidates = findCandidates(
                    responses, scales, w, h, noise, snrThreshold);
            List<Candidate> suppressed = nonMaximumSuppression(candidates, nmsRadius);

            for (Candidate candidate : suppressed) {
                Spot spot = fitGaussian(fp, candidate, noise, frame, method.label());
                if (spot != null) {
                    allSpots.add(spot);
                }
            }
        }

        Collections.sort(allSpots, new Comparator<Spot>() {
            @Override
            public int compare(Spot a, Spot b) {
                int byFrame = Integer.compare(a.frame, b.frame);
                if (byFrame != 0) {
                    return byFrame;
                }
                return Double.compare(b.response, a.response);
            }
        });
        return allSpots;
    }

    /** 按等比级数生成检测尺度，供自动估计复用。 */
    public static double[] buildScales(double min, double max, int steps) {
        double[] scales = new double[steps];
        if (steps == 1) {
            scales[0] = min;
            return scales;
        }
        double ratio = Math.pow(max / min, 1.0 / (steps - 1));
        for (int i = 0; i < steps; i++) {
            scales[i] = min * Math.pow(ratio, i);
        }
        return scales;
    }

    /** 构建单一尺度下的 LoG 或 DoG 响应图，供自动估计复用。 */
    public static float[] buildResponse(FloatProcessor fp,
                                         double sigma,
                                         Method method,
                                         GaussianBlur blur) {
        int w = fp.getWidth();
        int h = fp.getHeight();
        float[] response = new float[w * h];

        if (method == Method.DOG) {
            FloatProcessor low = copyFloat(fp);
            FloatProcessor high = copyFloat(fp);
            blur.blurGaussian(low, sigma / DOG_K);
            blur.blurGaussian(high, sigma * DOG_K);
            float[] a = (float[]) low.getPixels();
            float[] b = (float[]) high.getPixels();
            for (int i = 0; i < response.length; i++) {
                response[i] = (float) (a[i] - b[i]);
            }
            return response;
        }

        FloatProcessor smooth = copyFloat(fp);
        blur.blurGaussian(smooth, sigma);
        float[] s = (float[]) smooth.getPixels();
        double sigma2 = sigma * sigma;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int idx = y * w + x;
                double laplacian = s[idx - 1] + s[idx + 1]
                        + s[idx - w] + s[idx + w] - 4.0 * s[idx];
                response[idx] = (float) (-sigma2 * laplacian);
            }
        }
        return response;
    }

    /** 对给定候选做 2D 高斯拟合，供 Suggest Parameters 复用。 */
    public static Spot fitGaussian(FloatProcessor fp,
                                   double x, double y, double sigma,
                                   double noise, double response,
                                   int frame, String method) {
        return fitGaussian(fp, new Candidate(x, y, sigma,
                response / noise, response), noise, frame, method);
    }

    private static FloatProcessor copyFloat(FloatProcessor fp) {
        float[] src = (float[]) fp.getPixels();
        return new FloatProcessor(fp.getWidth(), fp.getHeight(),
                Arrays.copyOf(src, src.length), null);
    }

    /** 用水平相邻差的中位数估计高斯噪声，供自动估计复用。 */
    public static double estimateNoise(float[] pixels, int w, int h) {
        int n = (w - 1) * h;
        if (n <= 0) {
            return 1.0;
        }
        double[] absDiffs = new double[n];
        int k = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w - 1; x++) {
                absDiffs[k++] = Math.abs(pixels[y * w + x + 1] - pixels[y * w + x]);
            }
        }
        Arrays.sort(absDiffs);
        double median = absDiffs[n / 2];
        double noise = 1.4826 * median / Math.sqrt(2.0);
        if (!Double.isFinite(noise) || noise < 1e-3) {
            noise = 1e-3;
        }
        return noise;
    }

    private static List<Candidate> findCandidates(List<float[]> responses,
                                                  double[] scales,
                                                  int w, int h,
                                                  double noise,
                                                  double snrThreshold) {
        List<Candidate> candidates = new ArrayList<>();
        int lastScale = responses.size() - 1;

        for (int s = 0; s <= lastScale; s++) {
            float[] resp = responses.get(s);
            for (int y = 1; y < h - 1; y++) {
                for (int x = 1; x < w - 1; x++) {
                    int idx = y * w + x;
                    double value = resp[idx];
                    if (!(value > 0.0) || value / noise < snrThreshold) {
                        continue;
                    }

                    boolean isMax = true;
                    for (int dy = -1; dy <= 1 && isMax; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (dx == 0 && dy == 0) {
                                continue;
                            }
                            if (resp[idx + dy * w + dx] > value) {
                                isMax = false;
                                break;
                            }
                        }
                    }
                    if (isMax && s > 0 && responses.get(s - 1)[idx] > value) {
                        isMax = false;
                    }
                    if (isMax && s < lastScale && responses.get(s + 1)[idx] > value) {
                        isMax = false;
                    }

                    if (isMax) {
                        candidates.add(new Candidate(x, y, scales[s],
                                value / noise, value));
                    }
                }
            }
        }
        return candidates;
    }

    private static List<Candidate> nonMaximumSuppression(List<Candidate> candidates,
                                                         double radius) {
        List<Candidate> sorted = new ArrayList<>(candidates);
        Collections.sort(sorted, new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                return Double.compare(b.score, a.score);
            }
        });

        double radius2 = radius * radius;
        List<Candidate> kept = new ArrayList<>();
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

    private static Spot fitGaussian(FloatProcessor fp,
                                    Candidate candidate,
                                    double noise,
                                    int frame,
                                    String method) {
        int w = fp.getWidth();
        int h = fp.getHeight();
        float[] pixels = (float[]) fp.getPixels();

        int cx = (int) Math.round(candidate.x);
        int cy = (int) Math.round(candidate.y);
        int radius = Math.max(3, (int) Math.ceil(3.0 * candidate.sigma));
        int xMin = Math.max(0, cx - radius);
        int xMax = Math.min(w - 1, cx + radius);
        int yMin = Math.max(0, cy - radius);
        int yMax = Math.min(h - 1, cy + radius);
        if (xMax - xMin < 4 || yMax - yMin < 4) {
            return null;
        }

        List<Double> border = new ArrayList<>();
        for (int x = xMin; x <= xMax; x++) {
            border.add((double) pixels[yMin * w + x]);
            border.add((double) pixels[yMax * w + x]);
        }
        for (int y = yMin + 1; y < yMax; y++) {
            border.add((double) pixels[y * w + xMin]);
            border.add((double) pixels[y * w + xMax]);
        }
        Collections.sort(border);
        double bg = border.get(border.size() / 2);
        double amplitude = pixels[cy * w + cx] - bg;
        if (!(amplitude > 0.0)) {
            amplitude = candidate.response;
        }
        if (!(amplitude > 0.0)) {
            return null;
        }

        double[] p = {bg, amplitude, candidate.x, candidate.y, candidate.sigma};
        double lambda = 1e-3;
        final int maxIterations = 30;

        for (int iteration = 0; iteration < maxIterations; iteration++) {
            double[][] hessian = new double[5][5];
            double[] gradient = new double[5];

            for (int y = yMin; y <= yMax; y++) {
                for (int x = xMin; x <= xMax; x++) {
                    int idx = y * w + x;
                    double dx = x - p[2];
                    double dy = y - p[3];
                    double sigma2 = p[4] * p[4];
                    double r2 = dx * dx + dy * dy;
                    double e = Math.exp(-0.5 * r2 / sigma2);
                    double model = p[0] + p[1] * e;
                    double residual = pixels[idx] - model;

                    double[] jac = new double[5];
                    jac[0] = 1.0;
                    jac[1] = e;
                    jac[2] = p[1] * e * dx / sigma2;
                    jac[3] = p[1] * e * dy / sigma2;
                    jac[4] = p[1] * e * r2 / (sigma2 * p[4]);

                    for (int i = 0; i < 5; i++) {
                        gradient[i] += jac[i] * residual;
                        for (int j = 0; j < 5; j++) {
                            hessian[i][j] += jac[i] * jac[j];
                        }
                    }
                }
            }

            double[][] damped = new double[5][5];
            for (int i = 0; i < 5; i++) {
                for (int j = 0; j < 5; j++) {
                    damped[i][j] = hessian[i][j];
                }
                damped[i][i] += lambda * Math.max(1.0, hessian[i][i]);
            }

            double[] delta = solve5(damped, gradient);
            if (delta == null) {
                lambda *= 10.0;
                continue;
            }

            double[] next = p.clone();
            for (int i = 0; i < 5; i++) {
                next[i] += delta[i];
            }
            if (!isValidFit(next, candidate, xMin, xMax, yMin, yMax)) {
                lambda *= 10.0;
                continue;
            }

            double oldChi = computeChi(pixels, w, xMin, xMax, yMin, yMax, p);
            double newChi = computeChi(pixels, w, xMin, xMax, yMin, yMax, next);
            if (newChi < oldChi) {
                p = next;
                lambda = Math.max(lambda * 0.3, 1e-6);
                if (maxAbs(delta) < 1e-3) {
                    break;
                }
            } else {
                lambda *= 10.0;
            }
        }

        int count = (xMax - xMin + 1) * (yMax - yMin + 1);
        double chi2 = computeChi(pixels, w, xMin, xMax, yMin, yMax, p)
                / Math.max(1, count - 5);
        double snr = p[1] / noise;
        if (!Double.isFinite(p[2]) || !Double.isFinite(p[3])
                || !Double.isFinite(p[4]) || !(snr > 0.0)) {
            return null;
        }

        return new Spot(frame, p[2], p[3], p[4], p[1], p[0], snr, chi2,
                candidate.response, method);
    }

    private static boolean isValidFit(double[] p, Candidate candidate,
                                      int xMin, int xMax, int yMin, int yMax) {
        if (!Double.isFinite(p[0]) || !Double.isFinite(p[1])
                || !Double.isFinite(p[2]) || !Double.isFinite(p[3])
                || !Double.isFinite(p[4])) {
            return false;
        }
        if (p[1] <= 0.0 || p[4] < 0.4 || p[4] > 8.0) {
            return false;
        }
        if (Math.abs(p[2] - candidate.x) > 2.0
                || Math.abs(p[3] - candidate.y) > 2.0) {
            return false;
        }
        return p[2] >= xMin - 1 && p[2] <= xMax + 1
                && p[3] >= yMin - 1 && p[3] <= yMax + 1;
    }

    private static double computeChi(float[] pixels, int w,
                                     int xMin, int xMax, int yMin, int yMax,
                                     double[] p) {
        double chi = 0.0;
        double sigma2 = p[4] * p[4];
        for (int y = yMin; y <= yMax; y++) {
            for (int x = xMin; x <= xMax; x++) {
                double dx = x - p[2];
                double dy = y - p[3];
                double model = p[0] + p[1] * Math.exp(
                        -0.5 * (dx * dx + dy * dy) / sigma2);
                double residual = pixels[y * w + x] - model;
                chi += residual * residual;
            }
        }
        return chi;
    }

    private static double maxAbs(double[] values) {
        double max = 0.0;
        for (double value : values) {
            max = Math.max(max, Math.abs(value));
        }
        return max;
    }

    private static double[] solve5(double[][] matrix, double[] rhs) {
        double[][] a = new double[5][6];
        for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 5; j++) {
                a[i][j] = matrix[i][j];
            }
            a[i][5] = rhs[i];
        }

        for (int col = 0; col < 5; col++) {
            int pivot = col;
            for (int row = col + 1; row < 5; row++) {
                if (Math.abs(a[row][col]) > Math.abs(a[pivot][col])) {
                    pivot = row;
                }
            }
            if (Math.abs(a[pivot][col]) < 1e-12) {
                return null;
            }
            if (pivot != col) {
                double[] tmp = a[pivot];
                a[pivot] = a[col];
                a[col] = tmp;
            }
            double divisor = a[col][col];
            for (int c = col; c < 6; c++) {
                a[col][c] /= divisor;
            }
            for (int row = 0; row < 5; row++) {
                if (row == col) {
                    continue;
                }
                double factor = a[row][col];
                for (int c = col; c < 6; c++) {
                    a[row][c] -= factor * a[col][c];
                }
            }
        }

        double[] result = new double[5];
        for (int i = 0; i < 5; i++) {
            result[i] = a[i][5];
        }
        return result;
    }

    private static final class Candidate {
        final double x;
        final double y;
        final double sigma;
        final double score;
        final double response;

        Candidate(double x, double y, double sigma, double score, double response) {
            this.x = x;
            this.y = y;
            this.sigma = sigma;
            this.score = score;
            this.response = response;
        }
    }
}
