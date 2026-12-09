package com.spturbo.model;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.ShortProcessor;

import java.util.List;
import java.util.Random;

/**
 * 模拟图像生成器。
 *
 * <p>根据多条观测轨迹生成多帧 16 位 TIFF 图像栈：每帧叠加所有可见粒子的
 * 高斯 PSF 斑点、常量背景与噪声。支持各向异性 PSF、光漂白、失焦、
 * 以及高斯或 Poisson+高斯读出噪声。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class ImageGenerator {

    /** 失焦粒子 sigma 放大倍数 */
    public static final double OUT_OF_FOCUS_SIGMA_FACTOR = 2.5;
    /** 失焦粒子峰值信号比例 */
    public static final double OUT_OF_FOCUS_SIGNAL_FACTOR = 0.25;

    private ImageGenerator() {
        // 工具类，禁止实例化
    }

    /** 根据观测轨迹生成图像栈。 */
    public static ImagePlus generate(List<double[][]> obsTrajs,
            List<ParticleConfig> particles, SimulationConfig config) {
        return generate(obsTrajs, particles, config, FrameProgressSink.NO_OP);
    }

    /** 生成图像栈并发布逐帧进度。 */
    public static ImagePlus generate(List<double[][]> obsTrajs,
            List<ParticleConfig> particles, SimulationConfig config,
            FrameProgressSink frameProgress) {
        return generate(obsTrajs, particles, config, frameProgress, new Random());
    }

    /** 生成图像栈，使用调用方注入的随机源。 */
    public static ImagePlus generate(List<double[][]> obsTrajs,
            List<ParticleConfig> particles, SimulationConfig config,
            FrameProgressSink frameProgress, Random rand) {
        boolean[][] visibility = decideVisibility(particles, config, rand);
        return generate(obsTrajs, particles, config, frameProgress,
                visibility, rand);
    }

    /**
     * 按显式可见性矩阵生成图像栈。
     *
     * @param obsTrajs      观测轨迹，单位 nm
     * @param particles     粒子配置
     * @param config        全局配置
     * @param frameProgress 逐帧进度回调，可为 null
     * @param visibility    {@code [particle][frame]} 可见性矩阵，为 null 时全部可见
     * @param rand          随机源
     * @return 多帧 16 位 ImagePlus
     */
    public static ImagePlus generate(List<double[][]> obsTrajs,
            List<ParticleConfig> particles, SimulationConfig config,
            FrameProgressSink frameProgress, boolean[][] visibility, Random rand) {
        if (obsTrajs.isEmpty()) {
            return null;
        }
        if (config == null || rand == null) {
            throw new IllegalArgumentException("Config and random are required.");
        }
        FrameProgressSink sink = frameProgress == null
                ? FrameProgressSink.NO_OP : frameProgress;

        double baseSignal = config.snr * 200.0;
        double readNoise = baseSignal / config.snr;
        int n = config.resolution * config.resolution;
        double cosA = Math.cos(Math.toRadians(config.anisotropyAngleDeg));
        double sinA = Math.sin(Math.toRadians(config.anisotropyAngleDeg));
        boolean anisotropic = config.psfShape == PsfShape.ANISOTROPIC;

        ImageStack stack = new ImageStack(config.resolution, config.resolution);

        for (int f = 0; f < config.frames; f++) {
            float[] pixels = new float[n];

            for (int p = 0; p < obsTrajs.size(); p++) {
                double[][] traj = obsTrajs.get(p);
                ParticleConfig pCfg = particles.get(p);

                if (visibility != null && p < visibility.length
                        && f < visibility[p].length && !visibility[p][f]) {
                    continue;
                }

                double px = traj[0][f] / config.pixelSize;
                double py = traj[1][f] / config.pixelSize;
                double signal = baseSignal * pCfg.brightness
                        * Math.pow(1.0 - config.photobleaching, f);
                double sigmaX = pCfg.psfSigma;
                double sigmaY = pCfg.psfSigma;

                if (pCfg.outOfFocus) {
                    sigmaX *= OUT_OF_FOCUS_SIGMA_FACTOR;
                    sigmaY *= OUT_OF_FOCUS_SIGMA_FACTOR;
                    signal *= OUT_OF_FOCUS_SIGNAL_FACTOR;
                }
                if (anisotropic) {
                    sigmaY *= config.anisotropyRatio;
                }

                double denomX = 2.0 * sigmaX * sigmaX;
                double denomY = 2.0 * sigmaY * sigmaY;

                for (int y = 0; y < config.resolution; y++) {
                    for (int x = 0; x < config.resolution; x++) {
                        double dx = x - px;
                        double dy = y - py;
                        double u = dx * cosA + dy * sinA;
                        double v = -dx * sinA + dy * cosA;
                        pixels[y * config.resolution + x] += (float)
                                (signal * Math.exp(
                                        -(u * u / denomX + v * v / denomY)));
                    }
                }
            }

            short[] shortPixels = new short[n];
            for (int i = 0; i < n; i++) {
                double mean = pixels[i] + config.backgroundLevel;
                double value;
                if (config.noiseModel == NoiseModel.POISSON_GAUSSIAN) {
                    // Poisson 正态近似，避免大 lambda 下 Knuth 算法过慢
                    double poisson = mean + Math.sqrt(Math.max(mean, 0.0))
                            * rand.nextGaussian();
                    value = Math.max(0.0, poisson) + readNoise * rand.nextGaussian();
                } else {
                    value = mean + readNoise * rand.nextGaussian();
                }
                if (value < 0) value = 0;
                if (value > 65535) value = 65535;
                shortPixels[i] = (short) value;
            }

            ShortProcessor ip = new ShortProcessor(
                    config.resolution, config.resolution, shortPixels, null);
            stack.addSlice("frame_" + (f + 1), ip);
            sink.frame(f + 1, config.frames);
        }

        return new ImagePlus("simulated_data", stack);
    }

    /**
     * 为闪烁粒子生成可见性矩阵，采用两态 Markov 模型。
     *
     * <p>对闪烁粒子，on→off 与 off→on 的每帧转移概率由速率决定：
     * <code>p = 1 - exp(-k·dt)</code>。驻留时间因此服从几何分布，
     * 比逐帧独立伯努利更符合真实 blinking 的记忆性。非闪烁粒子恒可见。</p>
     *
     * @param particles 粒子配置
     * @param config    全局配置
     * @param rand      随机源
     * @return {@code [particle][frame]} 可见性矩阵
     */
    public static boolean[][] decideVisibility(List<ParticleConfig> particles,
            SimulationConfig config, Random rand) {
        boolean[][] visibility = new boolean[particles.size()][config.frames];
        for (int p = 0; p < particles.size(); p++) {
            ParticleConfig pCfg = particles.get(p);
            if (pCfg.model != MotionModel.BLINKING) {
                for (int f = 0; f < config.frames; f++) {
                    visibility[p][f] = true;
                }
                continue;
            }
            double pOff = 1.0 - Math.exp(-pCfg.blinkOffRate * config.dt);
            double pOn = 1.0 - Math.exp(-pCfg.blinkOnRate * config.dt);
            boolean on = true;
            for (int f = 0; f < config.frames; f++) {
                if (on) {
                    if (rand.nextDouble() < pOff) on = false;
                } else {
                    if (rand.nextDouble() < pOn) on = true;
                }
                visibility[p][f] = on;
            }
        }
        return visibility;
    }
}
