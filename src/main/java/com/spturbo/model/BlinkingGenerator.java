package com.spturbo.model;

import java.util.Random;

/**
 * 闪烁粒子轨迹生成器。
 *
 * <p>轨迹与布朗运动一致。闪烁消失效果（每帧 10% 概率）
 * 由 {@link ImageGenerator} 在图像渲染阶段处理。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class BlinkingGenerator extends TrajectoryGenerator {

    public BlinkingGenerator(ParticleConfig pConfig, int frames, double dt) {
        super(pConfig, frames, dt);
    }

    public BlinkingGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        super(pConfig, frames, dt, rand);
    }

    @Override
    public double[][] generate() {
        return new BrownianGenerator(pConfig, frames, dt, rand).generate();
    }
}
