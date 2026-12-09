package com.spturbo.benchmark;

import java.util.function.Supplier;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DetectionConfig;
import com.spturbo.api.TrackingConfig;
import com.spturbo.model.SimulationConfig;

/**
 * 一个固定种子的基准场景，包含模拟配置与三段流水线参数。
 *
 * <p>配置通过 factory 惰性创建，避免同一个 {@link SimulationConfig}
 * 在多次运行之间共享可变的粒子列表。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class BenchmarkScenario {

    public final String id;
    public final BenchmarkLevel level;
    public final long seed;
    /** 留出集场景只用于最终验收，不参与调参。 */
    public final boolean holdout;
    public final DenoiseConfig denoiseConfig;
    public final DetectionConfig detectionConfig;
    public final TrackingConfig trackingConfig;

    private final Supplier<SimulationConfig> simulationFactory;

    BenchmarkScenario(String id, BenchmarkLevel level, long seed, boolean holdout,
            Supplier<SimulationConfig> simulationFactory,
            DenoiseConfig denoiseConfig, DetectionConfig detectionConfig,
            TrackingConfig trackingConfig) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("Scenario id is required.");
        }
        if (level == null || simulationFactory == null || denoiseConfig == null
                || detectionConfig == null || trackingConfig == null) {
            throw new IllegalArgumentException("Scenario dependencies are required.");
        }
        this.id = id.trim();
        this.level = level;
        this.seed = seed;
        this.holdout = holdout;
        this.simulationFactory = simulationFactory;
        this.denoiseConfig = denoiseConfig;
        this.detectionConfig = detectionConfig;
        this.trackingConfig = trackingConfig;
    }

    /** 创建本次运行专用的模拟配置。 */
    public SimulationConfig newSimulationConfig() {
        SimulationConfig config = simulationFactory.get();
        config.seed = Long.valueOf(seed);
        config.validate();
        return config;
    }

    /** source-centric 输出 base。 */
    public String sourceBase() {
        return "bench_" + id;
    }

    /** 黄金真值文件名。 */
    public String groundTruthFileName() {
        return sourceBase() + "-groundtruth.csv";
    }
}
