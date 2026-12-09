package com.spturbo.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ground Truth CSV 读写。
 *
 * <p>表头固定为 13 列，每帧每粒子一行；参数头用 {@code #} 注释记录
 * 模块、版本、seed 和全部生成参数，确保真值文件自带可复现信息。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.7.0
 */
public final class GroundTruthCsv {

    /** 真值数据表头。 */
    public static final String HEADER =
            "particle_index,frame,motion_model,state,visible,"
            + "true_x_nm,true_y_nm,obs_x_nm,obs_y_nm,obs_x_px,obs_y_px,"
            + "psf_sigma_px,sigma_x_px,sigma_y_px,out_of_focus,"
            + "blink_on_rate,blink_off_rate,intensity";

    private GroundTruthCsv() {
    }

    /** 写入真值 CSV，附加默认注释头。 */
    public static void write(Path path, GroundTruth truth) throws IOException {
        write(path, truth, null);
    }

    /**
     * 写入真值 CSV。
     *
     * @param path     输出路径
     * @param truth    真值数据
     * @param comments 附加注释行，可为 null
     * @throws IOException 写失败时抛出
     */
    public static void write(Path path, GroundTruth truth, List<String> comments)
            throws IOException {
        if (path == null || truth == null) {
            throw new IllegalArgumentException("Path and ground truth are required.");
        }
        try (PrintWriter pw = new PrintWriter(
                Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            pw.println("# module=Simulation");
            pw.println("# version=" + TrackingCsv.VERSION);
            pw.println(String.format(Locale.US, "# seed=%s",
                    truth.seed == null ? "random" : truth.seed.toString()));
            pw.println(String.format(Locale.US, "# snr=%.6f", truth.snr));
            pw.println(String.format(Locale.US, "# fps=%.6f", truth.fps));
            pw.println(String.format(Locale.US, "# dt=%.6f", truth.dt));
            pw.println(String.format(Locale.US,
                    "# pixel_size_um=%.6f", truth.pixelSizeNm / 1000.0));
            pw.println(String.format(Locale.US,
                    "# pixel_size_nm=%.2f", truth.pixelSizeNm));
            pw.println(String.format(Locale.US,
                    "# loc_error_um=%.6f", truth.locErrorNm / 1000.0));
            pw.println(String.format(Locale.US,
                    "# loc_error_nm=%.2f", truth.locErrorNm));
            pw.println(String.format(Locale.US, "# noise_sigma=%.2f", truth.noiseSigma));
            pw.println("# resolution=" + truth.resolution);
            pw.println("# frames=" + truth.frames);
            pw.println("# particle_count=" + truth.particleCount);
            pw.println("# randomize_d=" + truth.randomizeD);
            pw.println(String.format(Locale.US,
                    "# brownian_d=%.2f", truth.brownianD));
            pw.println("# psf_shape=" + truth.psfShape);
            pw.println(String.format(Locale.US,
                    "# anisotropy_ratio=%.4f", truth.anisotropyRatio));
            pw.println(String.format(Locale.US,
                    "# anisotropy_angle_deg=%.2f", truth.anisotropyAngleDeg));
            pw.println("# noise_model=" + truth.noiseModel);
            pw.println(String.format(Locale.US,
                    "# background_level=%.2f", truth.backgroundLevel));
            pw.println(String.format(Locale.US,
                    "# drift_x_px_per_frame=%.4f", truth.driftXPxPerFrame));
            pw.println(String.format(Locale.US,
                    "# drift_y_px_per_frame=%.4f", truth.driftYPxPerFrame));
            pw.println(String.format(Locale.US,
                    "# photobleaching=%.6f", truth.photobleaching));
            pw.println(String.format(Locale.US,
                    "# out_of_focus_fraction=%.4f", truth.outOfFocusFraction));
            pw.println(String.format(Locale.US,
                    "# blink_on_rate_min=%.2f", truth.blinkOnRateMin));
            pw.println(String.format(Locale.US,
                    "# blink_on_rate_max=%.2f", truth.blinkOnRateMax));
            pw.println(String.format(Locale.US,
                    "# blink_off_rate_min=%.2f", truth.blinkOffRateMin));
            pw.println(String.format(Locale.US,
                    "# blink_off_rate_max=%.2f", truth.blinkOffRateMax));
            pw.println(String.format(Locale.US,
                    "# state_switch_rate=%.4f", truth.stateSwitchRate));
            pw.println("# ctrw_hold_during_wait=" + truth.ctrwHoldDuringWait);
            pw.println("# models=" + String.join(",", truth.selectedModels));
            if (comments != null) {
                for (String comment : comments) {
                    if (comment != null && !comment.trim().isEmpty()) {
                        pw.println("# " + comment);
                    }
                }
            }
            pw.println(HEADER);
            for (GroundTruth.Observation o : truth.observations) {
                pw.println(String.format(Locale.US,
                        "%d,%d,%s,%s,%d,%.2f,%.2f,%.2f,%.2f,%.4f,%.4f,"
                        + "%.2f,%.2f,%.2f,%d,%.2f,%.2f,%.2f",
                        o.particleIndex, o.frame, o.motionModel, o.state,
                        o.visible ? 1 : 0,
                        o.trueXnm, o.trueYnm, o.obsXnm, o.obsYnm,
                        o.obsXpx, o.obsYpx, o.psfSigmaPx,
                        o.sigmaXPx, o.sigmaYPx, o.outOfFocus ? 1 : 0,
                        o.blinkOnRate, o.blinkOffRate, o.intensity));
            }
        }
    }

    /** 读取真值 CSV，跳过注释头。 */
    public static GroundTruth read(Path path) throws IOException {
        if (path == null) {
            throw new IllegalArgumentException("Path is required.");
        }
        GroundTruth.Builder builder = GroundTruth.builder();
        Map<String, String> params = new LinkedHashMap<String, String>();
        Map<String, Integer> columns = null;
        try (BufferedReader reader = Files.newBufferedReader(
                path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                if (line.startsWith("#")) {
                    int eq = line.indexOf('=');
                    if (eq > 1) {
                        params.put(line.substring(1, eq).trim(),
                                line.substring(eq + 1).trim());
                    }
                    continue;
                }
                if (columns == null) {
                    columns = indexColumns(line);
                    require(columns, "particle_index");
                    require(columns, "frame");
                    require(columns, "obs_x_px");
                    require(columns, "obs_y_px");
                    applyParams(builder, params);
                    continue;
                }
                String[] parts = line.split(",", -1);
                int requiredMax = Math.max(Math.max(
                        columns.get("particle_index"), columns.get("frame")),
                        Math.max(columns.get("obs_x_px"), columns.get("obs_y_px")));
                if (parts.length <= requiredMax) {
                    continue;
                }
                builder.observation(GroundTruth.Observation.builder()
                        .particleIndex(parseInt(parts, columns, "particle_index"))
                        .frame(parseInt(parts, columns, "frame"))
                        .motionModel(optionalString(parts, columns, "motion_model"))
                        .state(optionalString(parts, columns, "state"))
                        .visible(optionalInt(parts, columns, "visible") != 0)
                        .trueXnm(optionalDouble(parts, columns, "true_x_nm"))
                        .trueYnm(optionalDouble(parts, columns, "true_y_nm"))
                        .obsXnm(optionalDouble(parts, columns, "obs_x_nm"))
                        .obsYnm(optionalDouble(parts, columns, "obs_y_nm"))
                        .obsXpx(optionalDouble(parts, columns, "obs_x_px"))
                        .obsYpx(optionalDouble(parts, columns, "obs_y_px"))
                        .psfSigmaPx(optionalDouble(parts, columns, "psf_sigma_px", 1.5))
                        .sigmaXPx(optionalDouble(parts, columns, "sigma_x_px", 1.5))
                        .sigmaYPx(optionalDouble(parts, columns, "sigma_y_px", 1.5))
                        .outOfFocus(optionalInt(parts, columns, "out_of_focus") != 0)
                        .blinkOnRate(optionalDouble(parts, columns,
                                "blink_on_rate", 10.0))
                        .blinkOffRate(optionalDouble(parts, columns,
                                "blink_off_rate", 10.0))
                        .intensity(optionalDouble(parts, columns, "intensity"))
                        .build());
            }
        }
        if (columns == null) {
            throw new IllegalArgumentException("Ground truth header is missing.");
        }
        return builder.build();
    }

    private static void applyParams(GroundTruth.Builder b, Map<String, String> p) {
        b.frames(parseIntParam(p, "frames", 1));
        b.particleCount(parseIntParam(p, "particle_count", 1));
        b.resolution(parseIntParam(p, "resolution", 1));
        b.pixelSizeNm(parseDoubleParam(p, "pixel_size_nm", 100.0));
        b.locErrorNm(parseDoubleParam(p, "loc_error_nm", 0.0));
        b.snr(parseDoubleParam(p, "snr", 1.0));
        b.fps(parseDoubleParam(p, "fps", 1.0));
        b.dt(parseDoubleParam(p, "dt", 1.0));
        b.noiseSigma(parseDoubleParam(p, "noise_sigma", 0.0));
        b.randomizeD(Boolean.parseBoolean(
                p.containsKey("randomize_d") ? p.get("randomize_d") : "true"));
        b.brownianD(parseDoubleParam(p, "brownian_d", 1.0));
        String psfShape = p.get("psf_shape");
        if (psfShape != null) {
            b.psfShape(psfShape);
        }
        b.anisotropyRatio(parseDoubleParam(p, "anisotropy_ratio", 1.0));
        b.anisotropyAngleDeg(parseDoubleParam(p, "anisotropy_angle_deg", 0.0));
        String noiseModel = p.get("noise_model");
        if (noiseModel != null) {
            b.noiseModel(noiseModel);
        }
        b.backgroundLevel(parseDoubleParam(p, "background_level", 0.0));
        b.driftXPxPerFrame(parseDoubleParam(p, "drift_x_px_per_frame", 0.0));
        b.driftYPxPerFrame(parseDoubleParam(p, "drift_y_px_per_frame", 0.0));
        b.photobleaching(parseDoubleParam(p, "photobleaching", 0.0));
        b.outOfFocusFraction(parseDoubleParam(p, "out_of_focus_fraction", 0.0));
        b.blinkOnRateMin(parseDoubleParam(p, "blink_on_rate_min", 5.0));
        b.blinkOnRateMax(parseDoubleParam(p, "blink_on_rate_max", 50.0));
        b.blinkOffRateMin(parseDoubleParam(p, "blink_off_rate_min", 5.0));
        b.blinkOffRateMax(parseDoubleParam(p, "blink_off_rate_max", 50.0));
        b.stateSwitchRate(parseDoubleParam(p, "state_switch_rate", 0.05));
        b.ctrwHoldDuringWait(Boolean.parseBoolean(
                p.containsKey("ctrw_hold_during_wait")
                        ? p.get("ctrw_hold_during_wait") : "true"));
        String seed = p.get("seed");
        if (seed != null && !"random".equals(seed)) {
            try {
                b.seed(Long.valueOf(seed));
            } catch (NumberFormatException ignored) {
                // 非法 seed 视为未记录
            }
        }
        String models = p.get("models");
        if (models != null && !models.trim().isEmpty()) {
            List<String> list = new ArrayList<String>();
            for (String model : models.split(",")) {
                if (!model.trim().isEmpty()) {
                    list.add(model.trim());
                }
            }
            b.selectedModels(list);
        }
    }

    private static int parseIntParam(Map<String, String> p, String key, int fallback) {
        String v = p.get(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double parseDoubleParam(Map<String, String> p,
            String key, double fallback) {
        String v = p.get(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static Map<String, Integer> indexColumns(String header) {
        Map<String, Integer> columns = new HashMap<String, Integer>();
        String[] parts = header.split(",", -1);
        for (int i = 0; i < parts.length; i++) {
            columns.put(parts[i].trim().toLowerCase(), Integer.valueOf(i));
        }
        return columns;
    }

    private static void require(Map<String, Integer> columns, String name) {
        if (!columns.containsKey(name)) {
            throw new IllegalArgumentException("Missing ground truth column: " + name);
        }
    }

    private static int parseInt(String[] parts, Map<String, Integer> columns,
            String name) {
        return Integer.parseInt(parts[columns.get(name).intValue()].trim());
    }

    private static double optionalDouble(String[] parts,
            Map<String, Integer> columns, String name) {
        return optionalDouble(parts, columns, name, 0.0);
    }

    private static double optionalDouble(String[] parts,
            Map<String, Integer> columns, String name, double fallback) {
        Integer index = columns.get(name);
        if (index == null || index.intValue() >= parts.length
                || parts[index.intValue()].trim().isEmpty()) {
            return fallback;
        }
        return Double.parseDouble(parts[index.intValue()].trim());
    }

    private static int optionalInt(String[] parts, Map<String, Integer> columns,
            String name) {
        Integer index = columns.get(name);
        if (index == null || index.intValue() >= parts.length
                || parts[index.intValue()].trim().isEmpty()) {
            return 0;
        }
        return Integer.parseInt(parts[index.intValue()].trim());
    }

    private static String optionalString(String[] parts,
            Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        if (index == null || index.intValue() >= parts.length) {
            return name.equals("state") ? GroundTruth.STATE_DEFAULT : "";
        }
        String v = parts[index.intValue()].trim();
        if (name.equals("state") && v.isEmpty()) {
            return GroundTruth.STATE_DEFAULT;
        }
        return v;
    }
}
