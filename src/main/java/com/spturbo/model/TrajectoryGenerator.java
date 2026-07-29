package com.spturbo.model;

import java.util.Random;

/**
 * 轨迹生成器抽象基类，使用工厂方法创建具体模型实例。
 *
 * <p>每个子类实现 {@link #generate()} 方法，
 * 产出以原点为起始、单位为 nm 的二维轨迹数组 {@code double[2][frames]}。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public abstract class TrajectoryGenerator {

    /** 共享随机数生成器 */
    protected static final Random RAND = new Random();

    /** 粒子运动配置 */
    protected final ParticleConfig pConfig;

    /** 总帧数 */
    protected final int frames;

    /** 时间步长 (s) */
    protected final double dt;

    /**
     * 构造轨迹生成器。
     *
     * @param pConfig 粒子运动配置
     * @param frames  总帧数
     * @param dt      时间步长 (s)
     */
    protected TrajectoryGenerator(ParticleConfig pConfig, int frames, double dt) {
        this.pConfig = pConfig;
        this.frames = frames;
        this.dt = dt;
    }

    /**
     * 生成粒子真实轨迹。
     *
     * @return double[2][frames] 轨迹，[0]=x 坐标 (nm)，[1]=y 坐标 (nm)
     */
    public abstract double[][] generate();

    /**
     * 根据粒子配置创建对应的轨迹生成器实例。
     *
     * @param pConfig 粒子运动配置
     * @param frames  总帧数
     * @param dt      时间步长 (s)
     * @return 对应运动模型的轨迹生成器
     */
    public static TrajectoryGenerator create(ParticleConfig pConfig,
            int frames, double dt) {
        switch (pConfig.model) {
            case BROWNIAN:   return new BrownianGenerator(pConfig, frames, dt);
            case DIRECTED:   return new DirectedGenerator(pConfig, frames, dt);
            case CONFINED:   return new ConfinedGenerator(pConfig, frames, dt);
            case CTRW:       return new CtrwGenerator(pConfig, frames, dt);
            case MULTISTATE: return new MultiStateGenerator(pConfig, frames, dt);
            case STATIONARY: return new StationaryGenerator(pConfig, frames, dt);
            case BLINKING:   return new BlinkingGenerator(pConfig, frames, dt);
            default:         return new BrownianGenerator(pConfig, frames, dt);
        }
    }
}
