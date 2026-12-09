package com.spturbo.model;

import java.util.Random;

/**
 * 静止粒子轨迹生成器。
 *
 * <p>D=0，粒子位置始终在原点。
 * 定位误差由调用方叠加。用于评估定位精度。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class StationaryGenerator extends TrajectoryGenerator {

    public StationaryGenerator(ParticleConfig pConfig, int frames, double dt) {
        super(pConfig, frames, dt);
    }

    public StationaryGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        super(pConfig, frames, dt, rand);
    }

    @Override
    public double[][] generate() {
        double[][] traj = new double[2][frames];
        for (int f = 0; f < frames; f++) {
            traj[0][f] = 0;
            traj[1][f] = 0;
        }
        return traj;
    }
}
