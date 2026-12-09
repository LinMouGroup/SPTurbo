package com.spturbo.model;

import com.spturbo.api.ProgressSink;

import ij.ImagePlus;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 模拟数据生成核心：把公共配置转换为粒子配置、真实/观测轨迹与图像栈。
 *
 * <p>整个流程只用一个由调用方注入的 {@link Random}，因此同一 seed 与
 * 同一组参数产生逐像素一致的结果。此类不写文件、不依赖 GUI，便于合成数据单测。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.3
 */
public final class SimulationEngine {

    private SimulationEngine() {
        // 工具类，禁止实例化
    }

    /** 生成结果的数据载体。 */
    public static final class Result {
        /** 每个粒子的配置，与轨迹列表一一对应 */
        public final List<ParticleConfig> particles;
        /** 真实轨迹，单位 nm */
        public final List<double[][]> trueTrajs;
        /** 叠加定位误差后的观测轨迹，单位 nm */
        public final List<double[][]> obsTrajs;
        /** 16 位多帧图像栈 */
        public final ImagePlus image;
        /** 多层 Ground Truth */
        public final GroundTruth groundTruth;
        /** {@code [particle][frame]} 可见性矩阵，与真值一致 */
        public final boolean[][] visibility;

        private Result(List<ParticleConfig> particles, List<double[][]> trueTrajs,
                List<double[][]> obsTrajs, ImagePlus image,
                GroundTruth groundTruth, boolean[][] visibility) {
            this.particles = particles;
            this.trueTrajs = trueTrajs;
            this.obsTrajs = obsTrajs;
            this.image = image;
            this.groundTruth = groundTruth;
            this.visibility = visibility;
        }
    }

    /**
     * 按配置生成完整模拟数据，使用 config 的 seed 驱动随机源。
     *
     * @param config        全局配置
     * @param progress      阶段进度回调，可为 null
     * @param frameProgress 逐帧进度回调，可为 null
     * @return 生成结果
     */
    public static Result generate(SimulationConfig config,
            ProgressSink progress, FrameProgressSink frameProgress) {
        return generate(config, progress, frameProgress, config.newRandom());
    }

    /**
     * 按配置生成完整模拟数据，使用调用方注入的随机源。
     *
     * @param config        全局配置
     * @param progress      阶段进度回调，可为 null
     * @param frameProgress 逐帧进度回调，可为 null
     * @param rand          随机数生成器
     * @return 生成结果
     */
    public static Result generate(SimulationConfig config,
            ProgressSink progress, FrameProgressSink frameProgress, Random rand) {
        if (config == null || rand == null) {
            throw new IllegalArgumentException("Config and random are required.");
        }
        config.validate();

        ProgressSink out = progress == null ? (percent, message) -> { } : progress;
        List<MotionModel> models = config.selectedModels;
        int nParticles = config.particleCount;

        config.particles.clear();
        for (int p = 0; p < nParticles; p++) {
            MotionModel model = models.get(rand.nextInt(models.size()));
            ParticleConfig particle = ParticleConfig.randomFor(model, rand,
                    config.randomizeD, config.brownianD, config);
            particle.validate();
            config.particles.add(particle);
        }
        out.publish(15, "Particle parameters generated.");

        List<double[][]> trueTrajs = new ArrayList<>(nParticles);
        List<TrajectoryGenerator> generators = new ArrayList<>(nParticles);
        int reportEvery = Math.max(1, nParticles / 10);
        for (int p = 0; p < nParticles; p++) {
            TrajectoryGenerator gen = TrajectoryGenerator.create(
                    config.particles.get(p), config.frames, config.dt, rand);
            generators.add(gen);
            trueTrajs.add(gen.generate());
            if ((p + 1) % reportEvery == 0 || p == nParticles - 1) {
                int percent = 15 + (int) (35.0 * (p + 1) / nParticles);
                out.publish(percent,
                        "Generating true trajectories: " + (p + 1) + "/" + nParticles);
            }
        }

        double maxCoord = config.resolution * config.pixelSize;
        boolean[][] visibility = ImageGenerator.decideVisibility(
                config.particles, config, rand);
        List<double[][]> obsTrajs = new ArrayList<>(nParticles);
        List<GroundTruth.Observation> observations = new ArrayList<>();
        for (int p = 0; p < nParticles; p++) {
            double[][] trueT = trueTrajs.get(p);
            double[][] obsT = new double[2][config.frames];
            double startX = rand.nextDouble() * maxCoord;
            double startY = rand.nextDouble() * maxCoord;
            ParticleConfig pCfg = config.particles.get(p);
            TrajectoryGenerator gen = generators.get(p);
            double baseSignal = config.snr * 200.0;
            double sigmaX = pCfg.psfSigma;
            double sigmaY = pCfg.psfSigma;
            if (pCfg.outOfFocus) {
                sigmaX *= ImageGenerator.OUT_OF_FOCUS_SIGMA_FACTOR;
                sigmaY *= ImageGenerator.OUT_OF_FOCUS_SIGMA_FACTOR;
            }
            if (config.psfShape == PsfShape.ANISOTROPIC) {
                sigmaY *= config.anisotropyRatio;
            }

            for (int f = 0; f < config.frames; f++) {
                double driftX = config.driftXPxPerFrame * config.pixelSize * f;
                double driftY = config.driftYPxPerFrame * config.pixelSize * f;
                double tx = trueT[0][f] + startX + driftX;
                double ty = trueT[1][f] + startY + driftY;
                trueT[0][f] = tx;
                trueT[1][f] = ty;
                obsT[0][f] = tx + config.locError * rand.nextGaussian();
                obsT[1][f] = ty + config.locError * rand.nextGaussian();
                double intensity = baseSignal * pCfg.brightness
                        * Math.pow(1.0 - config.photobleaching, f);
                if (pCfg.outOfFocus) {
                    intensity *= ImageGenerator.OUT_OF_FOCUS_SIGNAL_FACTOR;
                }
                observations.add(GroundTruth.Observation.builder()
                        .particleIndex(p + 1)
                        .frame(f + 1)
                        .motionModel(pCfg.model.name())
                        .state(gen.stateAt(f + 1))
                        .visible(visibility[p][f])
                        .trueXnm(tx)
                        .trueYnm(ty)
                        .obsXnm(obsT[0][f])
                        .obsYnm(obsT[1][f])
                        .obsXpx(obsT[0][f] / config.pixelSize)
                        .obsYpx(obsT[1][f] / config.pixelSize)
                        .psfSigmaPx(pCfg.psfSigma)
                        .sigmaXPx(sigmaX)
                        .sigmaYPx(sigmaY)
                        .outOfFocus(pCfg.outOfFocus)
                        .blinkOnRate(pCfg.blinkOnRate)
                        .blinkOffRate(pCfg.blinkOffRate)
                        .intensity(intensity)
                        .build());
            }
            obsTrajs.add(obsT);
            if ((p + 1) % reportEvery == 0 || p == nParticles - 1) {
                int percent = 50 + (int) (35.0 * (p + 1) / nParticles);
                out.publish(percent,
                        "Adding localization error: " + (p + 1) + "/" + nParticles);
            }
        }

        GroundTruth groundTruth = GroundTruth.builder()
                .frames(config.frames)
                .particleCount(nParticles)
                .resolution(config.resolution)
                .pixelSizeNm(config.pixelSize)
                .locErrorNm(config.locError)
                .snr(config.snr)
                .fps(config.fps)
                .dt(config.dt)
                .noiseSigma(config.snr * 200.0 / config.snr)
                .seed(config.seed)
                .randomizeD(config.randomizeD)
                .brownianD(config.brownianD)
                .psfShape(config.psfShape.name())
                .anisotropyRatio(config.anisotropyRatio)
                .anisotropyAngleDeg(config.anisotropyAngleDeg)
                .noiseModel(config.noiseModel.name())
                .backgroundLevel(config.backgroundLevel)
                .driftXPxPerFrame(config.driftXPxPerFrame)
                .driftYPxPerFrame(config.driftYPxPerFrame)
                .photobleaching(config.photobleaching)
                .outOfFocusFraction(config.outOfFocusFraction)
                .blinkOnRateMin(config.blinkOnRateMin)
                .blinkOnRateMax(config.blinkOnRateMax)
                .blinkOffRateMin(config.blinkOffRateMin)
                .blinkOffRateMax(config.blinkOffRateMax)
                .stateSwitchRate(config.stateSwitchRate)
                .ctrwHoldDuringWait(config.ctrwHoldDuringWait)
                .selectedModels(modelNames(models))
                .observations(observations)
                .build();

        ImagePlus image = ImageGenerator.generate(
                obsTrajs, config.particles, config, frameProgress,
                visibility, rand);
        out.publish(95, "Image stack rendered.");

        return new Result(config.particles, trueTrajs, obsTrajs, image,
                groundTruth, visibility);
    }

    private static List<String> modelNames(List<MotionModel> models) {
        List<String> names = new ArrayList<String>();
        for (MotionModel model : models) {
            names.add(model.name());
        }
        return names;
    }
}
