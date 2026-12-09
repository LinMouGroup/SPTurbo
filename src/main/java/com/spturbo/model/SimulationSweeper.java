package com.spturbo.model;

import com.spturbo.api.ProgressSink;

import ij.io.FileSaver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 批量梯度模拟：按指定参数从起点到终点等距取样，逐档生成独立数据集。
 *
 * <p>每一档使用同一个基础 seed 加档位偏移，保证整批可复现；
 * 所有档位的参数写入 manifest CSV，便于回归对比。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class SimulationSweeper {

    /** 可扫描的参数。 */
    public enum Parameter {
        SNR("SNR"),
        PARTICLE_COUNT("Particle Number"),
        BLINK_OFF_RATE("Blink Off Rate (1/s)"),
        PSF_SIGMA("PSF Sigma"),
        LOC_ERROR("Localization Error"),
        OUT_OF_FOCUS_FRACTION("Out-of-focus Fraction"),
        PHOTOBLEACHING("Photobleaching");

        public final String label;

        Parameter(String label) {
            this.label = label;
        }
    }

    /** 单档结果摘要。 */
    public static final class SweepEntry {
        public final int index;
        public final double value;
        public final long seed;
        public final String runId;
        public final Path tiff;
        public final Path groundTruth;

        SweepEntry(int index, double value, long seed, String runId,
                Path tiff, Path groundTruth) {
            this.index = index;
            this.value = value;
            this.seed = seed;
            this.runId = runId;
            this.tiff = tiff;
            this.groundTruth = groundTruth;
        }
    }

    /** 批量结果。 */
    public static final class Result {
        public final List<SweepEntry> entries;
        public final Path manifest;
        public final Parameter parameter;

        Result(List<SweepEntry> entries, Path manifest, Parameter parameter) {
            this.entries = entries;
            this.manifest = manifest;
            this.parameter = parameter;
        }
    }

    private SimulationSweeper() {
    }

    /**
     * 执行批量扫描。
     *
     * @param base      基础配置，其 selectedModels 必须已设置
     * @param parameter 扫描参数
     * @param start     起点（含）
     * @param end       终点（含）
     * @param steps     档数，至少 2
     * @param baseSeed  基础 seed，不能为 null
     * @param baseDir   输出目录
     * @param progress  进度回调，可为 null
     * @return 批量结果
     * @throws IOException 文件写出失败
     */
    public static Result sweep(SimulationConfig base, Parameter parameter,
            double start, double end, int steps, long baseSeed,
            Path baseDir, ProgressSink progress) throws IOException {
        if (base == null || parameter == null || baseDir == null) {
            throw new IllegalArgumentException("Base, parameter and directory are required.");
        }
        if (steps < 2) {
            throw new IllegalArgumentException("Sweep steps must be >= 2.");
        }
        if (!(end > start)) {
            throw new IllegalArgumentException("Sweep end must be > start.");
        }
        base.validate();
        Files.createDirectories(baseDir);
        ProgressSink out = progress == null ? (p, m) -> { } : progress;

        List<SweepEntry> entries = new ArrayList<SweepEntry>();
        for (int i = 0; i < steps; i++) {
            double value = start + (end - start) * i / (steps - 1);
            SimulationConfig config = copy(base);
            applyParameter(config, parameter, value);
            config.seed = Long.valueOf(baseSeed + i);
            config.validate();

            SimulationEngine.Result generated = SimulationEngine.generate(
                    config, null, FrameProgressSink.NO_OP);
            String runId = SimulationOutputPaths.uniqueRunId(
                    baseDir, LocalDateTime.now().plusSeconds(i));

            Path tiffPath = baseDir.resolve(
                    SimulationOutputPaths.simulationTiffName(runId));
            if (!new FileSaver(generated.image).saveAsTiff(tiffPath.toString())) {
                throw new IOException("Failed to save TIFF: " + tiffPath);
            }
            Path csvPath = baseDir.resolve(
                    SimulationOutputPaths.simulationCsvName(runId));
            TrajectoryExporter.saveCsv(generated.groundTruth, csvPath);

            entries.add(new SweepEntry(i, value, config.seed.longValue(),
                    runId, tiffPath, csvPath));
            out.publish((int) (100.0 * (i + 1) / steps),
                    "Sweep " + (i + 1) + " of " + steps + " done.");
        }

        Path manifestPath = baseDir.resolve("sweep_manifest_"
                + SimulationOutputPaths.uniqueRunId(
                        baseDir, LocalDateTime.now()) + ".csv");
        writeManifest(manifestPath, parameter, entries);
        return new Result(entries, manifestPath, parameter);
    }

    private static SimulationConfig copy(SimulationConfig base) {
        SimulationConfig c = new SimulationConfig();
        c.resolution = base.resolution;
        c.frames = base.frames;
        c.pixelSize = base.pixelSize;
        c.snr = base.snr;
        c.locError = base.locError;
        c.fps = base.fps;
        c.dt = base.dt;
        c.randomizeD = base.randomizeD;
        c.brownianD = base.brownianD;
        c.particleCount = base.particleCount;
        c.psfShape = base.psfShape;
        c.anisotropyRatio = base.anisotropyRatio;
        c.anisotropyAngleDeg = base.anisotropyAngleDeg;
        c.psfSigmaMin = base.psfSigmaMin;
        c.psfSigmaMax = base.psfSigmaMax;
        c.brightnessMin = base.brightnessMin;
        c.brightnessMax = base.brightnessMax;
        c.blinkOnRateMin = base.blinkOnRateMin;
        c.blinkOnRateMax = base.blinkOnRateMax;
        c.blinkOffRateMin = base.blinkOffRateMin;
        c.blinkOffRateMax = base.blinkOffRateMax;
        c.noiseModel = base.noiseModel;
        c.backgroundLevel = base.backgroundLevel;
        c.driftXPxPerFrame = base.driftXPxPerFrame;
        c.driftYPxPerFrame = base.driftYPxPerFrame;
        c.photobleaching = base.photobleaching;
        c.outOfFocusFraction = base.outOfFocusFraction;
        c.stateSwitchRate = base.stateSwitchRate;
        c.ctrwHoldDuringWait = base.ctrwHoldDuringWait;
        c.selectedModels = new ArrayList<MotionModel>(base.selectedModels);
        return c;
    }

    private static void applyParameter(SimulationConfig c,
            Parameter parameter, double value) {
        switch (parameter) {
            case SNR:
                c.snr = value;
                break;
            case PARTICLE_COUNT:
                c.particleCount = (int) Math.round(value);
                break;
            case BLINK_OFF_RATE:
                c.blinkOffRateMin = value;
                c.blinkOffRateMax = value;
                break;
            case PSF_SIGMA:
                c.psfSigmaMin = value;
                c.psfSigmaMax = value;
                break;
            case LOC_ERROR:
                c.locError = value;
                break;
            case OUT_OF_FOCUS_FRACTION:
                c.outOfFocusFraction = value;
                break;
            case PHOTOBLEACHING:
                c.photobleaching = value;
                break;
            default:
                break;
        }
    }

    private static void writeManifest(Path path, Parameter parameter,
            List<SweepEntry> entries) throws IOException {
        Map<String, String> header = new LinkedHashMap<String, String>();
        header.put("module", "Simulation");
        header.put("operation", "Batch Sweep");
        header.put("parameter", parameter.name());
        try (java.io.PrintWriter pw = new java.io.PrintWriter(
                Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            for (Map.Entry<String, String> e : header.entrySet()) {
                pw.println("# " + e.getKey() + "=" + e.getValue());
            }
            pw.println("index,parameter_value,seed,run_id,tiff,ground_truth");
            for (SweepEntry e : entries) {
                pw.println(String.format(java.util.Locale.US,
                        "%d,%.6f,%d,%s,%s,%s",
                        e.index, e.value, e.seed, e.runId,
                        e.tiff.getFileName(), e.groundTruth.getFileName()));
            }
        }
    }
}
