package com.spturbo.model;

import ij.ImagePlus;
import ij.ImageStack;
import ij.plugin.filter.BackgroundSubtracter;
import ij.plugin.filter.GaussianBlur;
import ij.process.ImageProcessor;

/**
 * SPT 图像去噪处理器。
 *
 * <p>当前实现两种 ImageJ 1.x 经典方法：
 * <ol>
 *   <li>Rolling ball 背景扣除；</li>
 *   <li>Gaussian blur 平滑。</li>
 * </ol>
 * 处理在副本上完成，不会修改输入图像。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.3.0
 */
public final class DenoiseProcessor {

    private DenoiseProcessor() {
    }

    /** 对图像的每一帧依次执行背景扣除和高斯平滑。 */
    public static ImagePlus denoise(ImagePlus source,
                                    boolean rollingBall,
                                    double radius,
                                    boolean gaussian,
                                    double sigma) {
        return denoise(source, rollingBall, radius, gaussian, sigma,
                FrameProgressSink.NO_OP);
    }

    /**
     * 对图像的每一帧依次执行背景扣除和高斯平滑，并逐帧发布进度。
     *
     * @param source      输入图像，不能为 null
     * @param rollingBall 是否启用 rolling ball 背景扣除
     * @param radius      rolling ball 半径，启用时必须大于 0
     * @param gaussian    是否启用 Gaussian blur
     * @param sigma       Gaussian blur 标准差，启用时必须大于 0
     * @param progress    逐帧进度回调，null 时忽略
     * @return 去噪后的新图像
     */
    public static ImagePlus denoise(ImagePlus source,
                                    boolean rollingBall,
                                    double radius,
                                    boolean gaussian,
                                    double sigma,
                                    FrameProgressSink progress) {
        if (source == null) {
            throw new IllegalArgumentException("Input image is null.");
        }
        if (!rollingBall && !gaussian) {
            throw new IllegalArgumentException("Select at least one denoise method.");
        }
        if (rollingBall && !(radius > 0.0)) {
            throw new IllegalArgumentException("Rolling ball radius must be > 0.");
        }
        if (gaussian && !(sigma > 0.0)) {
            throw new IllegalArgumentException("Gaussian sigma must be > 0.");
        }

        ImagePlus result = source.duplicate();
        ImageStack stack = result.getStack();
        BackgroundSubtracter backgroundSubtracter = new BackgroundSubtracter();
        GaussianBlur gaussianBlur = new GaussianBlur();
        FrameProgressSink sink = progress == null
                ? FrameProgressSink.NO_OP : progress;
        int total = stack.getSize();

        for (int slice = 1; slice <= total; slice++) {
            ImageProcessor ip = stack.getProcessor(slice);

            if (rollingBall) {
                backgroundSubtracter.rollingBallBackground(
                        ip, radius, false, false, false, false, true);
            }
            if (gaussian) {
                gaussianBlur.blurGaussian(ip, sigma);
            }

            stack.setProcessor(ip, slice);
            sink.frame(slice, total);
        }

        result.setTitle(source.getTitle() + " Denoised");
        result.resetDisplayRange();
        result.updateAndDraw();
        return result;
    }
}
