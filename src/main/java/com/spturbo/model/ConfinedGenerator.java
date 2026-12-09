package com.spturbo.model;

import java.util.Random;

/**
 * 受限扩散轨迹生成器。
 *
 * <p>支持两种约束方式：</p>
 * <ul>
 *   <li><b>硬边界反射</b> — 粒子超出半径 R 时被弹回边界内</li>
 *   <li><b>软势阱</b> — 简谐回复力 F = -k·r 将粒子拉向原点</li>
 * </ul>
 * <p>约束中心位于原点，轨迹起点为原点。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class ConfinedGenerator extends TrajectoryGenerator {

    public ConfinedGenerator(ParticleConfig pConfig, int frames, double dt) {
        super(pConfig, frames, dt);
    }

    public ConfinedGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        super(pConfig, frames, dt, rand);
    }

    @Override
    public double[][] generate() {
        double D = pConfig.brownianD;
        double R = pConfig.confinedR;
        boolean hardBoundary = pConfig.confinedHardBoundary;

        double sigma = Math.sqrt(2 * D * dt) * 1000; // nm

        double[][] traj = new double[2][frames];
        traj[0][0] = 0;
        traj[1][0] = 0;

        for (int f = 1; f < frames; f++) {
            double nx = traj[0][f - 1] + sigma * rand.nextGaussian();
            double ny = traj[1][f - 1] + sigma * rand.nextGaussian();

            if (hardBoundary) {
                double dist = Math.sqrt(nx * nx + ny * ny);
                if (dist > R) {
                    nx = nx * (R - 1) / dist;
                    ny = ny * (R - 1) / dist;
                }
            } else {
                double k = 0.001;
                nx += -k * nx;
                ny += -k * ny;
            }
            traj[0][f] = nx;
            traj[1][f] = ny;
        }
        return traj;
    }
}
