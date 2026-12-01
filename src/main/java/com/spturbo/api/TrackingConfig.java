package com.spturbo.api;

import com.spturbo.model.TrackingProcessor.LinkerMethod;

/**
 * Tracking 参数配置（不可变）。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class TrackingConfig {

    public final LinkerMethod method;
    public final double maxDisplacement;
    public final int maxGap;
    public final int minTrackLength;

    private TrackingConfig(Builder b) {
        this.method = b.method;
        this.maxDisplacement = b.maxDisplacement;
        this.maxGap = b.maxGap;
        this.minTrackLength = b.minTrackLength;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static TrackingConfig defaults() {
        return builder().build();
    }

    public static final class Builder {
        private LinkerMethod method = LinkerMethod.HUNGARIAN;
        private double maxDisplacement = 10.0;
        private int maxGap = 3;
        private int minTrackLength = 3;

        public Builder method(LinkerMethod value) {
            this.method = value;
            return this;
        }

        public Builder maxDisplacement(double value) {
            this.maxDisplacement = value;
            return this;
        }

        public Builder maxGap(int value) {
            this.maxGap = value;
            return this;
        }

        public Builder minTrackLength(int value) {
            this.minTrackLength = value;
            return this;
        }

        public TrackingConfig build() {
            if (method == null) {
                throw new IllegalArgumentException("Linker method is null.");
            }
            if (!(maxDisplacement > 0.0)) {
                throw new IllegalArgumentException("Max displacement must be > 0.");
            }
            if (maxGap < 0) {
                throw new IllegalArgumentException("Max gap must be >= 0.");
            }
            if (minTrackLength < 1) {
                throw new IllegalArgumentException("Min track length must be >= 1.");
            }
            return new TrackingConfig(this);
        }
    }
}
