package com.spturbo.model;

import java.util.Random;

/**
 * CTRW（连续时间随机游走）轨迹生成器。
 *
 * <p>反常亚扩散模型，MSD ∝ τᵅ (α &lt; 1)：</p>
 * <ol>
 *   <li>每步等待时间 τ 服从 Pareto 分布 ψ(τ) ~ α·τ₀ᵅ / τ^(1+α)</li>
 *   <li>等待期间粒子位置不变</li>
 *   <li>步长服从二维高斯 N(0, 2D·τ₀)</li>
 * </ol>
 * <p>轨迹起点位于原点。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class CtrwGenerator extends TrajectoryGenerator {

    public CtrwGenerator(ParticleConfig pConfig, int frames, double dt) {
        super(pConfig, frames, dt);
    }

    public CtrwGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        super(pConfig, frames, dt, rand);
    }

    @Override
    public double[][] generate() {
        double alpha = pConfig.ctrwAlpha;
        if (alpha <= 0 || alpha >= 1) {
            alpha = 0.7;
        }
        double D = pConfig.ctrwD;
        double sigma0 = Math.sqrt(2 * D * dt) * 1000; // nm

        double[][] traj = new double[2][frames];
        traj[0][0] = 0;
        traj[1][0] = 0;

        int f = 1;
        while (f < frames) {
            int waitFrames = drawCtrwWait(alpha);
            double stepX = sigma0 * rand.nextGaussian();
            double stepY = sigma0 * rand.nextGaussian();

            if (pConfig.ctrwHoldDuringWait) {
                // 文档语义：等待期内位置不变，等待结束后跳一次
                int hold = Math.min(waitFrames, frames - f);
                for (int w = 0; w < hold; w++) {
                    traj[0][f] = traj[0][f - 1];
                    traj[1][f] = traj[1][f - 1];
                    f++;
                }
                if (f < frames) {
                    traj[0][f] = traj[0][f - 1] + stepX;
                    traj[1][f] = traj[1][f - 1] + stepY;
                    f++;
                }
            } else {
                // 旧版行为：等待期内每帧累加同一位移
                for (int w = 0; w < waitFrames && f < frames; w++) {
                    traj[0][f] = traj[0][f - 1] + stepX;
                    traj[1][f] = traj[1][f - 1] + stepY;
                    f++;
                }
            }
        }
        return traj;
    }

    /**
     * 从 Pareto 分布抽取等待帧数 (≥1)。
     * <p>P(W &gt; w) = w^(-α) → W = ⌈U^(−1/α)⌉，U ~ Uniform(0,1)。</p>
     */
    private int drawCtrwWait(double alpha) {
        double u = rand.nextDouble();
        return (int) Math.ceil(Math.pow(u, -1.0 / alpha));
    }
}
