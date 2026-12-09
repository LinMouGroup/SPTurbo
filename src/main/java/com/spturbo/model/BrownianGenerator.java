package com.spturbo.model;

import java.util.Random;

/**
 * 布朗运动轨迹生成器。
 *
 * <p>二维自由扩散：Δx ~ N(0, 2D·Δt)，MSD ∝ τ。
 * 轨迹起点位于原点。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class BrownianGenerator extends TrajectoryGenerator {

    public BrownianGenerator(ParticleConfig pConfig, int frames, double dt) {
        super(pConfig, frames, dt);
    }

    public BrownianGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        super(pConfig, frames, dt, rand);
    }

    @Override
    public double[][] generate() {
        double D = pConfig.brownianD;
        double sigma = Math.sqrt(2 * D * dt) * 1000; // 转为 nm

        double[][] traj = new double[2][frames];
        traj[0][0] = 0;
        traj[1][0] = 0;
        for (int f = 1; f < frames; f++) {
            traj[0][f] = traj[0][f - 1] + sigma * rand.nextGaussian();
            traj[1][f] = traj[1][f - 1] + sigma * rand.nextGaussian();
        }
        return traj;
    }
}
