package com.spturbo.api;

import com.spturbo.model.SpotDetector.Method;

/**
 * Detection 参数配置（不可变）。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DetectionConfig {

    public final Method method;
    public final double sigmaMin;
    public final double sigmaMax;
    public final int sigmaSteps;
    public final double snrThreshold;
    public final double nmsRadius;

    private DetectionConfig(Builder b) {
        this.method = b.method;
        this.sigmaMin = b.sigmaMin;
        this.sigmaMax = b.sigmaMax;
        this.sigmaSteps = b.sigmaSteps;
        this.snrThreshold = b.snrThreshold;
        this.nmsRadius = b.nmsRadius;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static DetectionConfig defaults() {
        return builder().build();
    }

    public static final class Builder {
        private Method method = Method.LOG;
        private double sigmaMin = 0.8;
        private double sigmaMax = 3.0;
        private int sigmaSteps = 6;
        private double snrThreshold = 5.0;
        private double nmsRadius = 3.0;

        public Builder method(Method value) {
            this.method = value;
            return this;
        }

        public Builder sigmaRange(double min, double max, int steps) {
            this.sigmaMin = min;
            this.sigmaMax = max;
            this.sigmaSteps = steps;
            return this;
        }

        public Builder snrThreshold(double value) {
            this.snrThreshold = value;
            return this;
        }

        public Builder nmsRadius(double value) {
            this.nmsRadius = value;
            return this;
        }

        public DetectionConfig build() {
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
            return new DetectionConfig(this);
        }
    }
}
