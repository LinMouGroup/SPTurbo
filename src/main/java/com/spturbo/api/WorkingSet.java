package com.spturbo.api;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.spturbo.model.SimulationOutputPaths;

/**
 * 显式工作流状态：保存各模块结果路径，供下一步按钮显式选用。
 *
 * <p>插件启动时为空，不会自动读取 ImageJ 活动图像。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class WorkingSet {

    private static final String MIXED = "mixed (check input selections)";

    /** 当前 SPTurbo run ID，所有结果文件共用 */
    private String runId;

    /** 最近一次显式选择的数据源 base：模拟为 sim_<runId>_data，真实数据为输入文件名去扩展名 */
    private String source;

    private Path simulatedTiff;
    private Path groundTruth;
    private Path denoisedTiff;
    private Path detectedSpots;
    private Path tracksCsv;
    private Path metricsCsv;
    private Path evaluationCsv;
    private Path ablationCsv;

    public synchronized String runId() {
        return runId;
    }

    public synchronized void setRunId(String value) {
        this.runId = value;
    }

    public synchronized String source() {
        return source;
    }

    public synchronized void setSource(String value) {
        this.source = value == null || value.trim().isEmpty()
                ? null : value.trim();
    }

    public synchronized Path simulatedTiff() {
        return simulatedTiff;
    }

    public synchronized void setSimulatedTiff(Path value) {
        this.simulatedTiff = value;
    }

    public synchronized Path groundTruth() {
        return groundTruth;
    }

    public synchronized void setGroundTruth(Path value) {
        this.groundTruth = value;
    }

    public synchronized Path denoisedTiff() {
        return denoisedTiff;
    }

    public synchronized void setDenoisedTiff(Path value) {
        this.denoisedTiff = value;
    }

    public synchronized Path detectedSpots() {
        return detectedSpots;
    }

    public synchronized void setDetectedSpots(Path value) {
        this.detectedSpots = value;
    }

    public synchronized Path tracksCsv() {
        return tracksCsv;
    }

    public synchronized void setTracksCsv(Path value) {
        this.tracksCsv = value;
    }

    public synchronized Path metricsCsv() {
        return metricsCsv;
    }

    public synchronized void setMetricsCsv(Path value) {
        this.metricsCsv = value;
    }

    public synchronized Path evaluationCsv() {
        return evaluationCsv;
    }

    public synchronized void setEvaluationCsv(Path value) {
        this.evaluationCsv = value;
    }

    public synchronized Path ablationCsv() {
        return ablationCsv;
    }

    public synchronized void setAblationCsv(Path value) {
        this.ablationCsv = value;
    }

    public synchronized String describe() {
        return "Source: " + sourceValue()
                + " | Simulated: " + name(simulatedTiff)
                + " | Ground Truth: " + name(groundTruth)
                + " | Denoised: " + name(denoisedTiff)
                + " | Detection: " + name(detectedSpots)
                + " | Tracks: " + name(tracksCsv)
                + " | Evaluation: " + name(evaluationCsv)
                + " | Ablation: " + name(ablationCsv);
    }

    /** 返回逐行 Working Set 状态，供 GUI 多行显示。 */
    public synchronized List<String> describeLines() {
        List<String> lines = new ArrayList<String>();
        lines.add(line("Source:", sourceValue()));
        lines.add(line("Simulated:", name(simulatedTiff)));
        lines.add(line("Ground Truth:", name(groundTruth)));
        lines.add(line("Denoised:", name(denoisedTiff)));
        lines.add(line("Detection:", name(detectedSpots)));
        lines.add(line("Tracks:", name(tracksCsv)));
        lines.add(line("Evaluation:", name(evaluationCsv)));
        lines.add(line("Ablation:", name(ablationCsv)));
        return Collections.unmodifiableList(lines);
    }

    /**
     * 显示最近一次显式选用的数据源；若已登记的结果文件来自不同 base，
     * 则显示 mixed 并提示检查输入选择。
     */
    private String sourceValue() {
        String latest = source == null || source.trim().isEmpty()
                ? null : source.trim();
        List<String> bases = new ArrayList<String>();
        if (simulatedTiff != null) {
            bases.add(SimulationOutputPaths.sourceBaseForDenoise(simulatedTiff));
        }
        if (denoisedTiff != null) {
            bases.add(SimulationOutputPaths.sourceBaseForDetection(denoisedTiff));
        }
        if (detectedSpots != null) {
            bases.add(SimulationOutputPaths.sourceBaseForTracking(detectedSpots));
        }
        if (tracksCsv != null) {
            bases.add(SimulationOutputPaths.sourceBaseForTracks(tracksCsv));
        }

        String fromResults = bases.isEmpty() ? null : bases.get(0);
        for (String base : bases) {
            if (!base.equals(fromResults)) {
                return MIXED;
            }
        }
        if (latest == null) {
            return fromResults == null ? "-" : fromResults;
        }
        return fromResults == null || fromResults.equals(latest) ? latest : MIXED;
    }

    private static String line(String label, String value) {
        return String.format(Locale.US, "%-10s %s", label, value);
    }

    private static String name(Path path) {
        return path == null ? "-" : path.getFileName().toString();
    }
}
