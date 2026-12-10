package com.spturbo.benchmark;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

import com.spturbo.api.DenoiseResult;
import com.spturbo.api.DetectionResult;
import com.spturbo.api.SptLogger;
import com.spturbo.api.TrackingResult;
import com.spturbo.evaluation.EvaluationCsv;
import com.spturbo.evaluation.EvaluationResult;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationConfig;
import com.spturbo.model.SimulationEngine;
import com.spturbo.service.DenoiseService;
import com.spturbo.service.DetectionService;
import com.spturbo.service.TrackingService;

/**
 * 执行一个基准场景的完整 Simulate → Denoise → Detection → Tracking 流水线。
 *
 * <p>只使用显式配置与固定 seed，不读取 ImageJ 活动图像；所有中间产物写在调用方
 * 提供的工作目录，便于复现与检查。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class BenchmarkRunner {

    private BenchmarkRunner() {
    }

    /**
     * 运行场景并返回分层评估。
     *
     * @param scenario 基准场景
     * @param workDir  中间产物目录
     * @return 评估结果
     * @throws Exception 任一阶段失败时抛出
     */
    public static BenchmarkResult run(BenchmarkScenario scenario,
            Path workDir) throws Exception {
        if (scenario == null || workDir == null) {
            throw new IllegalArgumentException("Scenario and work directory are required.");
        }
        Files.createDirectories(workDir);

        SimulationConfig simConfig = scenario.newSimulationConfig();
        SimulationEngine.Result simulated = SimulationEngine.generate(
                simConfig, null, null, new Random(scenario.seed));
        String base = scenario.sourceBase();
        Path truthCsv = workDir.resolve(scenario.groundTruthFileName());
        GroundTruthCsv.write(truthCsv, simulated.groundTruth, Arrays.asList(
                "module=Benchmark",
                "scenario=" + scenario.id,
                "level=" + scenario.level.name(),
                "holdout=" + scenario.holdout));

        DenoiseResult denoised = DenoiseService.run(
                simulated.image, scenario.denoiseConfig, workDir,
                SptLogger.NO_OP, base, null, truthCsv);
        writeIfPresent(denoised.evaluation,
                workDir.resolve(base + "-denoise-evaluation.csv"));

        DetectionResult detected = DetectionService.run(
                denoised.image, scenario.detectionConfig, workDir,
                SptLogger.NO_OP, base, null, truthCsv);
        writeIfPresent(detected.evaluation,
                workDir.resolve(base + "-detection-evaluation.csv"));

        TrackingResult tracked = TrackingService.run(
                detected.csvPath, scenario.trackingConfig,
                SptLogger.NO_OP, base, truthCsv);
        writeIfPresent(tracked.evaluation,
                workDir.resolve(base + "-tracking-evaluation.csv"));
        writeIfPresent(tracked.ablation,
                workDir.resolve(base + "-ablation.csv"));

        return new BenchmarkResult(scenario, denoised.evaluation,
                detected.evaluation, tracked.evaluation, tracked.ablation);
    }

    private static void writeIfPresent(EvaluationResult result,
                                       Path target) throws IOException {
        if (result != null) {
            EvaluationCsv.write(target, result, null);
        }
    }
}
