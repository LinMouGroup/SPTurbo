package com.spturbo.api;

import java.nio.file.Path;

/**
 * 显式工作流状态：保存各模块结果路径，供下一步按钮显式选用。
 *
 * <p>插件启动时为空，不会自动读取 ImageJ 活动图像。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class WorkingSet {

    /** 当前 SPTurbo run ID，所有结果文件共用 */
    private String runId;

    private Path simulatedTiff;
    private Path simulatedTrajectory;
    private Path denoisedTiff;
    private Path detectedSpots;
    private Path tracksCsv;
    private Path metricsCsv;

    public synchronized String runId() {
        return runId;
    }

    public synchronized void setRunId(String value) {
        this.runId = value;
    }

    public synchronized Path simulatedTiff() {
        return simulatedTiff;
    }

    public synchronized void setSimulatedTiff(Path value) {
        this.simulatedTiff = value;
    }

    public synchronized Path simulatedTrajectory() {
        return simulatedTrajectory;
    }

    public synchronized void setSimulatedTrajectory(Path value) {
        this.simulatedTrajectory = value;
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

    public synchronized String describe() {
        return "Run: " + (runId == null || runId.trim().isEmpty() ? "-" : runId)
                + " | Simulated: " + name(simulatedTiff)
                + " | Denoised: " + name(denoisedTiff)
                + " | Spots: " + name(detectedSpots)
                + " | Tracks: " + name(tracksCsv);
    }

    private static String name(Path path) {
        return path == null ? "-" : path.getFileName().toString();
    }
}
