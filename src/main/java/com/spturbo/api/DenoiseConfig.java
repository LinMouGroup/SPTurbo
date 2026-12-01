package com.spturbo.api;

/**
 * Denoise 参数配置（不可变）。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DenoiseConfig {

    public final boolean rollingBall;
    public final double radius;
    public final boolean lightBackground;
    public final boolean useParaboloid;
    public final boolean gaussian;
    public final double sigma;

    private DenoiseConfig(Builder b) {
        this.rollingBall = b.rollingBall;
        this.radius = b.radius;
        this.lightBackground = b.lightBackground;
        this.useParaboloid = b.useParaboloid;
        this.gaussian = b.gaussian;
        this.sigma = b.sigma;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static DenoiseConfig defaults() {
        return builder().build();
    }

    public static final class Builder {
        private boolean rollingBall = true;
        private double radius = 50.0;
        private boolean lightBackground = false;
        private boolean useParaboloid = false;
        private boolean gaussian = true;
        private double sigma = 1.0;

        public Builder rollingBall(boolean value) {
            this.rollingBall = value;
            return this;
        }

        public Builder radius(double value) {
            this.radius = value;
            return this;
        }

        public Builder lightBackground(boolean value) {
            this.lightBackground = value;
            return this;
        }

        public Builder useParaboloid(boolean value) {
            this.useParaboloid = value;
            return this;
        }

        public Builder gaussian(boolean value) {
            this.gaussian = value;
            return this;
        }

        public Builder sigma(double value) {
            this.sigma = value;
            return this;
        }

        public DenoiseConfig build() {
            if (!rollingBall && !gaussian) {
                throw new IllegalArgumentException("Select at least one denoise method.");
            }
            if (rollingBall && !(radius > 0.0)) {
                throw new IllegalArgumentException("Rolling ball radius must be > 0.");
            }
            if (gaussian && !(sigma > 0.0)) {
                throw new IllegalArgumentException("Gaussian sigma must be > 0.");
            }
            return new DenoiseConfig(this);
        }
    }
}
