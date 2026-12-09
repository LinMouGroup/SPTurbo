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

    /** 本次生成使用的随机数生成器 */
    protected final Random rand;

    /** 粒子运动配置 */
    protected final ParticleConfig pConfig;

    /** 总帧数 */
    protected final int frames;

    /** 时间步长 (s) */
    protected final double dt;

    /**
     * 构造轨迹生成器，使用系统熵初始化的随机源。
     *
     * @param pConfig 粒子运动配置
     * @param frames  总帧数
     * @param dt      时间步长 (s)
     */
    protected TrajectoryGenerator(ParticleConfig pConfig, int frames, double dt) {
        this(pConfig, frames, dt, new Random());
    }

    /**
     * 构造轨迹生成器，使用调用方注入的随机源。
     *
     * @param pConfig 粒子运动配置
     * @param frames  总帧数
     * @param dt      时间步长 (s)
     * @param rand    随机数生成器
     */
    protected TrajectoryGenerator(ParticleConfig pConfig, int frames, double dt,
            Random rand) {
        if (pConfig == null || rand == null) {
            throw new IllegalArgumentException("Particle config and random are required.");
        }
        this.pConfig = pConfig;
        this.frames = frames;
        this.dt = dt;
        this.rand = rand;
    }

    /**
     * 生成粒子真实轨迹。
     *
     * @return double[2][frames] 轨迹，[0]=x 坐标 (nm)，[1]=y 坐标 (nm)
     */
    public abstract double[][] generate();

    /**
     * 返回指定帧的运动状态，供 Ground Truth 记录。
     *
     * @param frame 帧号，从 1 开始
     * @return 状态名，默认 {@link GroundTruth#STATE_DEFAULT}
     */
    public String stateAt(int frame) {
        return GroundTruth.STATE_DEFAULT;
    }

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
        return create(pConfig, frames, dt, new Random());
    }

    /**
     * 根据粒子配置创建生成器，并使用调用方注入的随机源。
     *
     * @param pConfig 粒子运动配置
     * @param frames  总帧数
     * @param dt      时间步长 (s)
     * @param rand    随机数生成器
     * @return 对应运动模型的轨迹生成器
     */
    public static TrajectoryGenerator create(ParticleConfig pConfig,
            int frames, double dt, Random rand) {
        if (rand == null) {
            throw new IllegalArgumentException("Random is required.");
        }
        switch (pConfig.model) {
            case BROWNIAN:   return new BrownianGenerator(pConfig, frames, dt, rand);
            case DIRECTED:   return new DirectedGenerator(pConfig, frames, dt, rand);
            case CONFINED:   return new ConfinedGenerator(pConfig, frames, dt, rand);
            case CTRW:       return new CtrwGenerator(pConfig, frames, dt, rand);
            case MULTISTATE: return new MultiStateGenerator(pConfig, frames, dt, rand);
            case STATIONARY: return new StationaryGenerator(pConfig, frames, dt, rand);
            case BLINKING:   return new BlinkingGenerator(pConfig, frames, dt, rand);
            default:         return new BrownianGenerator(pConfig, frames, dt, rand);
        }
    }
}
