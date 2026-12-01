package com.spturbo.model;

/**
 * 从 Detection CSV 读入的单个检测点。
 *
 * <p>坐标单位为像素，frame 从 1 开始。字段与
 * {@link SpotDetector.Spot#csvHeader()} 保持一致。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.5.0
 */
public final class TrackingSpot {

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

    public TrackingSpot(int frame, double x, double y, double sigma,
                        double amplitude, double background, double snr,
                        double chi2, double response, String method) {
        this.frame = frame;
        this.x = x;
        this.y = y;
        this.sigma = sigma;
        this.amplitude = amplitude;
        this.background = background;
        this.snr = snr;
        this.chi2 = chi2;
        this.response = response;
        this.method = method == null ? "" : method;
    }
}
