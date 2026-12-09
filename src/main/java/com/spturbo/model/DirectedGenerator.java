package com.spturbo.model;

import java.util.Random;

/**
 * 定向运动轨迹生成器。
 *
 * <p>布朗运动叠加恒定漂移速度，模拟分子马达沿细胞骨架的主动运输。
 * 0° 为 x 轴正方向。轨迹起点位于原点。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class DirectedGenerator extends TrajectoryGenerator {

    public DirectedGenerator(ParticleConfig pConfig, int frames, double dt) {
        super(pConfig, frames, dt);
    }

    public DirectedGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        super(pConfig, frames, dt, rand);
    }

    @Override
    public double[][] generate() {
        double D = pConfig.directedD;
        double v = pConfig.directedV;
        double angle = Math.toRadians(pConfig.directedAngleDeg);

        double sigma = Math.sqrt(2 * D * dt) * 1000;          // nm
        double vx = v * Math.cos(angle) * 1000 * dt;          // nm/帧
        double vy = v * Math.sin(angle) * 1000 * dt;

        double[][] traj = new double[2][frames];
        traj[0][0] = 0;
        traj[1][0] = 0;
        for (int f = 1; f < frames; f++) {
            traj[0][f] = traj[0][f - 1] + vx + sigma * rand.nextGaussian();
            traj[1][f] = traj[1][f - 1] + vy + sigma * rand.nextGaussian();
        }
        return traj;
    }
}
