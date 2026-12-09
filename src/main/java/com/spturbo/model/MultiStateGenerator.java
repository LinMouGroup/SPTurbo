package com.spturbo.model;

import java.util.Random;

/**
 * 多状态切换轨迹生成器。
 *
 * <p>两状态隐马尔可夫模型（HMM）：粒子在<b>自由扩散</b>和<b>定向运动</b>
 * 之间随机切换。每帧有 5% 概率切换状态，状态持续时间服从几何分布。
 * 进入定向态时随机选取新方向。轨迹起点位于原点。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class MultiStateGenerator extends TrajectoryGenerator {

    /** 每帧状态，索引 0 对应 frame 1 */
    private String[] states = new String[0];

    public MultiStateGenerator(ParticleConfig pConfig, int frames, double dt) {
        super(pConfig, frames, dt);
    }

    public MultiStateGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        super(pConfig, frames, dt, rand);
    }

    @Override
    public String stateAt(int frame) {
        if (frame >= 1 && frame <= states.length) {
            return states[frame - 1];
        }
        return GroundTruth.STATE_DEFAULT;
    }

    @Override
    public double[][] generate() {
        double Dfree = pConfig.msDfree;
        double Ddir  = pConfig.msDdir;
        double v     = pConfig.msV;

        double sigmaFree = Math.sqrt(2 * Dfree * dt) * 1000;
        double sigmaDir  = Math.sqrt(2 * Ddir * dt) * 1000;
        double vStep     = v * 1000 * dt; // nm/帧

        double[][] traj = new double[2][frames];
        states = new String[frames];
        double angle = rand.nextDouble() * 2 * Math.PI;
        boolean inDirected = false;

        traj[0][0] = 0;
        traj[1][0] = 0;
        for (int f = 0; f < frames; f++) {
            states[f] = GroundTruth.STATE_FREE;
        }

        for (int f = 1; f < frames; f++) {
            if (rand.nextDouble() < pConfig.stateSwitchRate) {
                inDirected = !inDirected;
                if (inDirected) {
                    angle = rand.nextDouble() * 2 * Math.PI;
                }
            }
            states[f] = inDirected
                    ? GroundTruth.STATE_DIRECTED : GroundTruth.STATE_FREE;

            double stepX, stepY;
            if (inDirected) {
                stepX = vStep * Math.cos(angle) + sigmaDir * rand.nextGaussian();
                stepY = vStep * Math.sin(angle) + sigmaDir * rand.nextGaussian();
            } else {
                stepX = sigmaFree * rand.nextGaussian();
                stepY = sigmaFree * rand.nextGaussian();
            }

            traj[0][f] = traj[0][f - 1] + stepX;
            traj[1][f] = traj[1][f - 1] + stepY;
        }
        return traj;
    }
}
