package com.spturbo.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 多层 Ground Truth 不可变数据模型。
 *
 * <p>每条 {@link Observation} 对应一个粒子在一帧上的完整真值：真实位置、
 * 含定位误差的观测位置、可见性、强度、PSF sigma 与运动状态。顶层元数据
 * 记录生成时的全部参数与 seed，保证任何一次模拟都能原样复现并定量评估。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class GroundTruth {

    /** 默认运动状态（非多状态模型） */
    public static final String STATE_DEFAULT = "default";
    /** 多状态模型的自由扩散态 */
    public static final String STATE_FREE = "free";
    /** 多状态模型的定向运动态 */
    public static final String STATE_DIRECTED = "directed";

    /** 单个粒子单帧的真值记录。 */
    public static final class Observation {
        public final int particleIndex;
        public final int frame;
        public final String motionModel;
        public final String state;
        public final boolean visible;
        public final double trueXnm;
        public final double trueYnm;
        public final double obsXnm;
        public final double obsYnm;
        public final double obsXpx;
        public final double obsYpx;
        public final double psfSigmaPx;
        public final double sigmaXPx;
        public final double sigmaYPx;
        public final boolean outOfFocus;
        public final double blinkOnRate;
        public final double blinkOffRate;
        public final double intensity;

        private Observation(Builder b) {
            this.particleIndex = b.particleIndex;
            this.frame = b.frame;
            this.motionModel = b.motionModel;
            this.state = b.state;
            this.visible = b.visible;
            this.trueXnm = b.trueXnm;
            this.trueYnm = b.trueYnm;
            this.obsXnm = b.obsXnm;
            this.obsYnm = b.obsYnm;
            this.obsXpx = b.obsXpx;
            this.obsYpx = b.obsYpx;
            this.psfSigmaPx = b.psfSigmaPx;
            this.sigmaXPx = b.sigmaXPx;
            this.sigmaYPx = b.sigmaYPx;
            this.outOfFocus = b.outOfFocus;
            this.blinkOnRate = b.blinkOnRate;
            this.blinkOffRate = b.blinkOffRate;
            this.intensity = b.intensity;
        }

        /** 创建记录构造器。 */
        public static Builder builder() {
            return new Builder();
        }

        /** 记录构造器。 */
        public static final class Builder {
            private int particleIndex;
            private int frame;
            private String motionModel = "BROWNIAN";
            private String state = STATE_DEFAULT;
            private boolean visible = true;
            private double trueXnm;
            private double trueYnm;
            private double obsXnm;
            private double obsYnm;
            private double obsXpx;
            private double obsYpx;
            private double psfSigmaPx = 1.5;
            private double sigmaXPx = 1.5;
            private double sigmaYPx = 1.5;
            private boolean outOfFocus = false;
            private double blinkOnRate = 10.0;
            private double blinkOffRate = 10.0;
            private double intensity;

            public Builder particleIndex(int v) { this.particleIndex = v; return this; }
            public Builder frame(int v) { this.frame = v; return this; }
            public Builder motionModel(String v) { this.motionModel = v; return this; }
            public Builder state(String v) { this.state = v; return this; }
            public Builder visible(boolean v) { this.visible = v; return this; }
            public Builder trueXnm(double v) { this.trueXnm = v; return this; }
            public Builder trueYnm(double v) { this.trueYnm = v; return this; }
            public Builder obsXnm(double v) { this.obsXnm = v; return this; }
            public Builder obsYnm(double v) { this.obsYnm = v; return this; }
            public Builder obsXpx(double v) { this.obsXpx = v; return this; }
            public Builder obsYpx(double v) { this.obsYpx = v; return this; }
            public Builder psfSigmaPx(double v) { this.psfSigmaPx = v; return this; }
            public Builder sigmaXPx(double v) { this.sigmaXPx = v; return this; }
            public Builder sigmaYPx(double v) { this.sigmaYPx = v; return this; }
            public Builder outOfFocus(boolean v) { this.outOfFocus = v; return this; }
            public Builder blinkOnRate(double v) { this.blinkOnRate = v; return this; }
            public Builder blinkOffRate(double v) { this.blinkOffRate = v; return this; }
            public Builder intensity(double v) { this.intensity = v; return this; }

            public Observation build() {
                if (particleIndex < 1 || frame < 1) {
                    throw new IllegalArgumentException(
                            "Particle index and frame must start at 1.");
                }
                if (motionModel == null || motionModel.trim().isEmpty()) {
                    throw new IllegalArgumentException("Motion model is required.");
                }
                if (state == null || state.trim().isEmpty()) {
                    throw new IllegalArgumentException("State is required.");
                }
                if (!(psfSigmaPx > 0.0)) {
                    throw new IllegalArgumentException("PSF sigma must be > 0.");
                }
                return new Observation(this);
            }
        }
    }

    public final int frames;
    public final int particleCount;
    public final int resolution;
    public final double pixelSizeNm;
    public final double locErrorNm;
    public final double snr;
    public final double fps;
    public final double dt;
    public final double noiseSigma;
    public final Long seed;
    public final boolean randomizeD;
    public final double brownianD;

    /** 成像物理参数 */
    public final String psfShape;
    public final double anisotropyRatio;
    public final double anisotropyAngleDeg;
    public final String noiseModel;
    public final double backgroundLevel;
    public final double driftXPxPerFrame;
    public final double driftYPxPerFrame;
    public final double photobleaching;
    public final double outOfFocusFraction;
    public final double blinkOnRateMin;
    public final double blinkOnRateMax;
    public final double blinkOffRateMin;
    public final double blinkOffRateMax;
    public final double stateSwitchRate;
    public final boolean ctrwHoldDuringWait;

    public final List<String> selectedModels;
    public final List<Observation> observations;

    private GroundTruth(Builder b) {
        this.frames = b.frames;
        this.particleCount = b.particleCount;
        this.resolution = b.resolution;
        this.pixelSizeNm = b.pixelSizeNm;
        this.locErrorNm = b.locErrorNm;
        this.snr = b.snr;
        this.fps = b.fps;
        this.dt = b.dt;
        this.noiseSigma = b.noiseSigma;
        this.seed = b.seed;
        this.randomizeD = b.randomizeD;
        this.brownianD = b.brownianD;
        this.psfShape = b.psfShape;
        this.anisotropyRatio = b.anisotropyRatio;
        this.anisotropyAngleDeg = b.anisotropyAngleDeg;
        this.noiseModel = b.noiseModel;
        this.backgroundLevel = b.backgroundLevel;
        this.driftXPxPerFrame = b.driftXPxPerFrame;
        this.driftYPxPerFrame = b.driftYPxPerFrame;
        this.photobleaching = b.photobleaching;
        this.outOfFocusFraction = b.outOfFocusFraction;
        this.blinkOnRateMin = b.blinkOnRateMin;
        this.blinkOnRateMax = b.blinkOnRateMax;
        this.blinkOffRateMin = b.blinkOffRateMin;
        this.blinkOffRateMax = b.blinkOffRateMax;
        this.stateSwitchRate = b.stateSwitchRate;
        this.ctrwHoldDuringWait = b.ctrwHoldDuringWait;
        this.selectedModels = Collections.unmodifiableList(
                new ArrayList<String>(b.selectedModels));
        this.observations = Collections.unmodifiableList(
                new ArrayList<Observation>(b.observations));
    }

    /** 创建 Ground Truth 构造器。 */
    public static Builder builder() {
        return new Builder();
    }

    /** Ground Truth 构造器。 */
    public static final class Builder {
        private int frames;
        private int particleCount;
        private int resolution;
        private double pixelSizeNm;
        private double locErrorNm;
        private double snr;
        private double fps;
        private double dt;
        private double noiseSigma;
        private Long seed;
        private boolean randomizeD = true;
        private double brownianD = 1.0;
        private String psfShape = PsfShape.GAUSSIAN.name();
        private double anisotropyRatio = 1.0;
        private double anisotropyAngleDeg = 0.0;
        private String noiseModel = NoiseModel.GAUSSIAN.name();
        private double backgroundLevel = 0.0;
        private double driftXPxPerFrame = 0.0;
        private double driftYPxPerFrame = 0.0;
        private double photobleaching = 0.0;
        private double outOfFocusFraction = 0.0;
        private double blinkOnRateMin = 5.0;
        private double blinkOnRateMax = 50.0;
        private double blinkOffRateMin = 5.0;
        private double blinkOffRateMax = 50.0;
        private double stateSwitchRate = 0.05;
        private boolean ctrwHoldDuringWait = true;
        private final List<String> selectedModels = new ArrayList<String>();
        private final List<Observation> observations = new ArrayList<Observation>();

        public Builder frames(int v) { this.frames = v; return this; }
        public Builder particleCount(int v) { this.particleCount = v; return this; }
        public Builder resolution(int v) { this.resolution = v; return this; }
        public Builder pixelSizeNm(double v) { this.pixelSizeNm = v; return this; }
        public Builder locErrorNm(double v) { this.locErrorNm = v; return this; }
        public Builder snr(double v) { this.snr = v; return this; }
        public Builder fps(double v) { this.fps = v; return this; }
        public Builder dt(double v) { this.dt = v; return this; }
        public Builder noiseSigma(double v) { this.noiseSigma = v; return this; }
        public Builder seed(Long v) { this.seed = v; return this; }
        public Builder randomizeD(boolean v) { this.randomizeD = v; return this; }
        public Builder brownianD(double v) { this.brownianD = v; return this; }
        public Builder psfShape(String v) { this.psfShape = v; return this; }
        public Builder anisotropyRatio(double v) { this.anisotropyRatio = v; return this; }
        public Builder anisotropyAngleDeg(double v) {
            this.anisotropyAngleDeg = v;
            return this;
        }
        public Builder noiseModel(String v) { this.noiseModel = v; return this; }
        public Builder backgroundLevel(double v) { this.backgroundLevel = v; return this; }
        public Builder driftXPxPerFrame(double v) {
            this.driftXPxPerFrame = v;
            return this;
        }
        public Builder driftYPxPerFrame(double v) {
            this.driftYPxPerFrame = v;
            return this;
        }
        public Builder photobleaching(double v) { this.photobleaching = v; return this; }
        public Builder outOfFocusFraction(double v) {
            this.outOfFocusFraction = v;
            return this;
        }
        public Builder blinkOnRateMin(double v) { this.blinkOnRateMin = v; return this; }
        public Builder blinkOnRateMax(double v) { this.blinkOnRateMax = v; return this; }
        public Builder blinkOffRateMin(double v) { this.blinkOffRateMin = v; return this; }
        public Builder blinkOffRateMax(double v) { this.blinkOffRateMax = v; return this; }
        public Builder stateSwitchRate(double v) { this.stateSwitchRate = v; return this; }
        public Builder ctrwHoldDuringWait(boolean v) {
            this.ctrwHoldDuringWait = v;
            return this;
        }
        public Builder selectedModels(List<String> v) {
            this.selectedModels.clear();
            this.selectedModels.addAll(v);
            return this;
        }
        public Builder observation(Observation v) {
            this.observations.add(v);
            return this;
        }
        public Builder observations(List<Observation> v) {
            this.observations.clear();
            this.observations.addAll(v);
            return this;
        }

        public GroundTruth build() {
            if (!(frames > 0) || !(particleCount > 0) || !(resolution > 0)) {
                throw new IllegalArgumentException(
                        "Frames, particle count and resolution must be > 0.");
            }
            if (!(pixelSizeNm > 0.0) || !(locErrorNm >= 0.0)) {
                throw new IllegalArgumentException(
                        "Invalid pixel size or localization error.");
            }
            return new GroundTruth(this);
        }
    }

    /** 返回唯一粒子编号（升序）。 */
    public List<Integer> particleIds() {
        List<Integer> ids = new ArrayList<Integer>();
        for (Observation o : observations) {
            if (!ids.contains(Integer.valueOf(o.particleIndex))) {
                ids.add(Integer.valueOf(o.particleIndex));
            }
        }
        Collections.sort(ids);
        return Collections.unmodifiableList(ids);
    }
}
