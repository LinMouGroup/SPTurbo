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

    /**
     * 对图像的每一帧依次执行背景扣除和高斯平滑。
     *
     * @param source          输入图像，不能为 null
     * @param rollingBall     是否启用 rolling ball 背景扣除
     * @param radius          rolling ball 半径，启用时必须大于 0
     * @param lightBackground 是否为亮背景荧光图
     * @param useParaboloid   是否用 sliding paraboloid 代替 rolling ball
     * @param gaussian        是否启用 Gaussian blur
     * @param sigma           Gaussian blur 标准差，启用时必须大于 0
     * @return 去噪后的新图像
     */
    public static ImagePlus denoise(ImagePlus source,
                                    boolean rollingBall,
                                    double radius,
                                    boolean lightBackground,
                                    boolean useParaboloid,
                                    boolean gaussian,
                                    double sigma) {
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

        for (int slice = 1; slice <= stack.getSize(); slice++) {
            ImageProcessor ip = stack.getProcessor(slice);

            if (rollingBall) {
                backgroundSubtracter.rollingBallBackground(
                        ip, radius, false, lightBackground, useParaboloid, false, true);
            }
            if (gaussian) {
                gaussianBlur.blurGaussian(ip, sigma);
            }

            stack.setProcessor(ip, slice);
        }

        result.setTitle(source.getTitle() + " Denoised");
        result.resetDisplayRange();
        result.updateAndDraw();
        return result;
    }
}
