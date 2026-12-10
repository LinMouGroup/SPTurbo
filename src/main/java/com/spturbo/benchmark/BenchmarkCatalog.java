package com.spturbo.benchmark;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DetectionConfig;
import com.spturbo.api.TrackingConfig;
import com.spturbo.model.MotionModel;
import com.spturbo.model.SimulationConfig;
import com.spturbo.model.TrackingProcessor.LinkerMethod;

/**
 * Phase 4 固定种子基准场景目录。
 *
 * <p>每个难度级别包含一个调参场景和一个留出场景。留出场景只用于最终验收，
 * 不得用于选择算法参数。所有场景只在这里定义，快照与黄金数据由
 * {@link BenchmarkArtifacts} 从这里生成。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class BenchmarkCatalog {

    private static final List<BenchmarkScenario> ALL = build();

    private BenchmarkCatalog() {
    }

    /** 全部场景，按难度排序。 */
    public static List<BenchmarkScenario> all() {
        return ALL;
    }

    /** 可用于调参与日常回归的场景。 */
    public static List<BenchmarkScenario> tuning() {
        List<BenchmarkScenario> list = new ArrayList<BenchmarkScenario>();
        for (BenchmarkScenario scenario : ALL) {
            if (!scenario.holdout) {
                list.add(scenario);
            }
        }
        return list;
    }

    /** 只用于最终验收的留出场景。 */
    public static List<BenchmarkScenario> holdout() {
        List<BenchmarkScenario> list = new ArrayList<BenchmarkScenario>();
        for (BenchmarkScenario scenario : ALL) {
            if (scenario.holdout) {
                list.add(scenario);
            }
        }
        return list;
    }

    /** 按 id 查找场景。 */
    public static BenchmarkScenario byId(String id) {
        for (BenchmarkScenario scenario : ALL) {
            if (scenario.id.equals(id)) {
                return scenario;
            }
        }
        throw new IllegalArgumentException("Unknown benchmark scenario: " + id);
    }

    private static List<BenchmarkScenario> build() {
        DenoiseConfig denoise = DenoiseConfig.builder()
                .rollingBall(true).radius(10.0)
                .gaussian(true).sigma(1.0).build();
        DenoiseConfig idealDenoise = DenoiseConfig.builder()
                .rollingBall(false)
                .gaussian(true).sigma(0.6).build();
        DetectionConfig idealDetection = DetectionConfig.builder()
                .sigmaRange(0.8, 3.0, 6).snrThreshold(7.0).nmsRadius(3.0).build();
        DetectionConfig standardDetection = DetectionConfig.builder()
                .sigmaRange(0.8, 3.0, 6).snrThreshold(5.0).nmsRadius(3.0).build();
        DetectionConfig denseDetection = DetectionConfig.builder()
                .sigmaRange(0.8, 3.0, 6).snrThreshold(4.5).nmsRadius(3.0).build();
        DetectionConfig lowSnrDetection = DetectionConfig.builder()
                .sigmaRange(0.8, 3.0, 6).snrThreshold(4.0).nmsRadius(3.0).build();

        List<BenchmarkScenario> list = new ArrayList<BenchmarkScenario>();
        list.add(new BenchmarkScenario("L0_ideal", BenchmarkLevel.L0, 41001L, false,
                () -> {
                    SimulationConfig c = config(256, 20, 5, 20.0, 0.0,
                            0.0, 0.0, 0.0, 0.0, 1.0, 1.0,
                            MotionModel.BROWNIAN);
                    c.locError = 0.0;
                    return c;
                }, idealDenoise, idealDetection,
                tracking(8.0, 0, 2)));

        list.add(new BenchmarkScenario("L0_holdout", BenchmarkLevel.L0, 41002L, true,
                () -> {
                    SimulationConfig c = config(256, 20, 5, 18.0, 0.0,
                            0.0, 0.0, 0.0, 0.0, 1.0, 1.0,
                            MotionModel.STATIONARY);
                    c.locError = 0.0;
                    return c;
                }, idealDenoise, idealDetection,
                tracking(3.0, 0, 2)));

        list.add(new BenchmarkScenario("L1_moderate", BenchmarkLevel.L1, 42001L, false,
                () -> config(256, 20, 10, 8.0, 20.0, 0.0, 0.0, 0.0, 0.0,
                        0.8, 1.2, MotionModel.BROWNIAN, MotionModel.DIRECTED),
                denoise, standardDetection,
                tracking(8.0, 1, 3)));

        list.add(new BenchmarkScenario("L1_holdout", BenchmarkLevel.L1, 42002L, true,
                () -> config(256, 20, 10, 9.0, 25.0, 0.0, 0.0, 0.0, 0.0,
                        0.8, 1.2, MotionModel.BROWNIAN, MotionModel.CONFINED),
                denoise, standardDetection,
                tracking(8.0, 1, 3)));

        list.add(new BenchmarkScenario("L2_crowded", BenchmarkLevel.L2, 43001L, false,
                () -> blinkConfig(config(256, 20, 20, 7.0, 40.0, 0.0, 0.0,
                        0.01, 0.10, 0.4, 2.0,
                        MotionModel.BROWNIAN, MotionModel.BLINKING,
                        MotionModel.MULTISTATE)),
                denoise, denseDetection,
                tracking(10.0, 1, 3)));

        list.add(new BenchmarkScenario("L2_holdout", BenchmarkLevel.L2, 43002L, true,
                () -> blinkConfig(config(256, 20, 20, 7.5, 35.0, 0.0, 0.0,
                        0.02, 0.15, 0.5, 1.8,
                        MotionModel.BROWNIAN, MotionModel.BLINKING,
                        MotionModel.CTRW)),
                denoise, denseDetection,
                tracking(10.0, 1, 3)));

        list.add(new BenchmarkScenario("L3_low_snr", BenchmarkLevel.L3, 44001L, false,
                () -> lowSnrConfig(config(256, 20, 15, 3.5, 150.0, 0.15, 0.10,
                        0.02, 0.15, 0.5, 1.6,
                        MotionModel.BROWNIAN, MotionModel.BLINKING)),
                denoise, lowSnrDetection,
                tracking(12.0, 2, 2)));

        list.add(new BenchmarkScenario("L3_holdout", BenchmarkLevel.L3, 44002L, true,
                () -> lowSnrConfig(config(256, 20, 15, 3.8, 140.0, 0.20, 0.05,
                        0.03, 0.10, 0.6, 1.5,
                        MotionModel.BROWNIAN, MotionModel.DIRECTED)),
                denoise, lowSnrDetection,
                tracking(12.0, 2, 2)));

        return Collections.unmodifiableList(list);
    }

    private static SimulationConfig config(int resolution, int frames, int count,
            double snr, double background, double driftX, double driftY,
            double bleaching, double outOfFocus, double brightnessMin,
            double brightnessMax, MotionModel... models) {
        SimulationConfig c = new SimulationConfig();
        c.resolution = resolution;
        c.frames = frames;
        c.particleCount = count;
        c.pixelSize = 100.0;
        c.snr = snr;
        c.locError = 8.0;
        c.setFps(100.0);
        c.randomizeD = true;
        c.backgroundLevel = background;
        c.driftXPxPerFrame = driftX;
        c.driftYPxPerFrame = driftY;
        c.photobleaching = bleaching;
        c.outOfFocusFraction = outOfFocus;
        c.brightnessMin = brightnessMin;
        c.brightnessMax = brightnessMax;
        c.selectedModels = new ArrayList<MotionModel>(Arrays.asList(models));
        return c;
    }

    private static SimulationConfig blinkConfig(SimulationConfig c) {
        c.blinkOnRateMin = 2.0;
        c.blinkOnRateMax = 8.0;
        c.blinkOffRateMin = 8.0;
        c.blinkOffRateMax = 30.0;
        return c;
    }

    private static SimulationConfig lowSnrConfig(SimulationConfig c) {
        blinkConfig(c);
        c.psfSigmaMin = 1.2;
        c.psfSigmaMax = 2.5;
        return c;
    }

    private static TrackingConfig tracking(double maxDisplacement, int maxGap,
            int minTrackLength) {
        return TrackingConfig.builder()
                .method(LinkerMethod.HUNGARIAN)
                .maxDisplacement(maxDisplacement)
                .maxGap(maxGap)
                .minTrackLength(minTrackLength)
                .build();
    }

    /** 场景定义清单，作为黄金数据集的一部分持久化。 */
    public static String renderManifest() {
        StringBuilder sb = new StringBuilder();
        sb.append("# Phase 4 benchmark scenario manifest\n");
        sb.append("# tuning scenarios are used for regression; holdout only for final acceptance\n");
        sb.append("scenario_id,level,seed,holdout,resolution,frames,particles,snr,background,drift_x_px,drift_y_px,brightness_min,brightness_max,models\n");
        for (BenchmarkScenario scenario : ALL) {
            SimulationConfig c = scenario.newSimulationConfig();
            List<String> models = new ArrayList<String>();
            for (MotionModel model : c.selectedModels) {
                models.add(model.name());
            }
            sb.append(String.format(java.util.Locale.US,
                    "%s,%s,%d,%b,%d,%d,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%s%n",
                    scenario.id, scenario.level.name(), Long.valueOf(scenario.seed),
                    Boolean.valueOf(scenario.holdout), Integer.valueOf(c.resolution),
                    Integer.valueOf(c.frames), Integer.valueOf(c.particleCount),
                    Double.valueOf(c.snr), Double.valueOf(c.backgroundLevel),
                    Double.valueOf(c.driftXPxPerFrame), Double.valueOf(c.driftYPxPerFrame),
                    Double.valueOf(c.brightnessMin), Double.valueOf(c.brightnessMax),
                    join(models, "+")));
        }
        return sb.toString();
    }

    private static String join(List<String> values, String separator) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(separator);
            }
            sb.append(values.get(i));
        }
        return sb.toString();
    }
}
