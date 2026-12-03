package com.spturbo.model;

import ij.ImagePlus;
import ij.ImageStack;
import ij.process.ShortProcessor;

import java.util.List;
import java.util.Random;

/**
 * 模拟图像生成器。
 *
 * <p>根据多条观测轨迹生成多帧 16 位 TIFF 图像栈：
 * 每帧叠加所有（可见）粒子的高斯 PSF 斑点和高斯背景噪声。
 * 支持多粒子、闪烁粒子场景。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class ImageGenerator {

    /** 共享随机数生成器 */
    private static final Random RAND = new Random();

    private ImageGenerator() {
        // 工具类，禁止实例化
    }

    /**
     * 根据多条观测轨迹生成多粒子 ImagePlus 图像栈。
     *
     * @param obsTrajs  观测轨迹列表，每条轨迹 double[2][frames]，单位 nm
     * @param particles 对应的粒子配置列表
     * @param config    全局模拟配置
     * @return 多帧 16 位 ImagePlus
     */
    public static ImagePlus generate(List<double[][]> obsTrajs,
            List<ParticleConfig> particles, SimulationConfig config) {
        return generate(obsTrajs, particles, config, FrameProgressSink.NO_OP);
    }

    /**
     * 生成图像栈，并在每帧完成后发布进度。
     *
     * @param obsTrajs      观测轨迹
     * @param particles     粒子配置
     * @param config        全局配置
     * @param frameProgress 逐帧进度回调，可为 null
     * @return 多帧 16 位 ImagePlus
     */
    public static ImagePlus generate(List<double[][]> obsTrajs,
            List<ParticleConfig> particles, SimulationConfig config,
            FrameProgressSink frameProgress) {
        if (obsTrajs.isEmpty()) {
            return null;
        }
        FrameProgressSink sink = frameProgress == null
                ? FrameProgressSink.NO_OP : frameProgress;

        double baseSignal = config.snr * 200.0;
        double noise = baseSignal / config.snr;
        int n = config.resolution * config.resolution;

        ImageStack stack = new ImageStack(config.resolution, config.resolution);

        for (int f = 0; f < config.frames; f++) {
            float[] pixels = new float[n];

            for (int p = 0; p < obsTrajs.size(); p++) {
                double[][] traj = obsTrajs.get(p);
                ParticleConfig pCfg = particles.get(p);

                // 闪烁粒子：每帧 10% 概率不可见
                if (pCfg.model == MotionModel.BLINKING && RAND.nextDouble() < 0.10) {
                    continue;
                }

                double px = traj[0][f] / config.pixelSize;
                double py = traj[1][f] / config.pixelSize;

                // 每个粒子独立的大小和亮度
                double signal = baseSignal * pCfg.brightness;
                double sigma = pCfg.psfSigma;
                double denom = 2.0 * sigma * sigma;

                for (int y = 0; y < config.resolution; y++) {
                    for (int x = 0; x < config.resolution; x++) {
                        double dx = x - px;
                        double dy = y - py;
                        pixels[y * config.resolution + x] += (float)
                                (signal * Math.exp(-(dx * dx + dy * dy) / denom));
                    }
                }
            }

            // 叠加背景噪声并转为 short
            short[] shortPixels = new short[n];
            for (int i = 0; i < n; i++) {
                double value = pixels[i] + noise * RAND.nextGaussian();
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
}
