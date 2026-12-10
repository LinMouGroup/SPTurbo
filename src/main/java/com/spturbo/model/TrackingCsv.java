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
 * Tracking CSV 读写工具。
 *
 * <p>读取 Detection 输出的 detection CSV（base-detection.csv），或显式选择的
 * ground truth CSV（perfect-detection ablation）；写出 base-tracks.csv 与
 * base-metrics.csv。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.5.0
 */
public final class TrackingCsv {

    /** SPTurbo 版本号，供各模块 CSV 参数头共用。 */
    public static final String VERSION = "1.6.0";

    private TrackingCsv() {
    }

    /**
     * 读取 detection CSV，或显式选择的 ground truth CSV（perfect detection）。
     *
     * <p>detection CSV 使用 {@code x_px/y_px}；GT CSV 使用 {@code obs_x_px/obs_y_px}，
     * 只保留 {@code visible=1} 的观测，sigma 取 {@code psf_sigma_px}，
     * method 标记为 {@code GroundTruth}。</p>
     */
    public static List<TrackingSpot> readSpots(Path path) throws IOException {
        List<TrackingSpot> spots = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(
                path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty() && !line.startsWith("#")) {
                    break;
                }
            }
            if (line == null) {
                return spots;
            }
            Map<String, Integer> columns = indexColumns(line);
            int frameCol = require(columns, "frame");
            boolean groundTruth = isGroundTruthHeader(columns);
            int xCol = require(columns, groundTruth ? "obs_x_px" : "x_px");
            int yCol = require(columns, groundTruth ? "obs_y_px" : "y_px");

            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split(",", -1);
                if (groundTruth && optionalInt(parts, columns, "visible") == 0) {
                    continue;
                }
                int frame = Integer.parseInt(parts[frameCol].trim());
                double x = Double.parseDouble(parts[xCol].trim());
                double y = Double.parseDouble(parts[yCol].trim());
                if (groundTruth) {
                    spots.add(new TrackingSpot(frame, x, y,
                            firstOptionalDouble(parts, columns,
                                    "psf_sigma_px", "sigma_x_px", "sigma_px"),
                            optionalDouble(parts, columns, "intensity"),
                            0.0, 100.0, 0.0, 0.0, "GroundTruth"));
                } else {
                    spots.add(new TrackingSpot(frame, x, y,
                            optionalDouble(parts, columns, "sigma_px"),
                            optionalDouble(parts, columns, "amplitude"),
                            optionalDouble(parts, columns, "background"),
                            optionalDouble(parts, columns, "snr"),
                            optionalDouble(parts, columns, "chi2"),
                            optionalDouble(parts, columns, "response"),
                            optionalString(parts, columns, "method")));
                }
            }
        }
        return spots;
    }

    /**
     * 读取 Detection spots CSV，并还原为可重建 overlay 的检测点列表。
     *
     * @param path Detection spots CSV 路径，不能为 null
     * @return 检测点列表；CSV 只有注释行时返回空列表
     * @throws IOException 文件读取失败
     */
    public static List<SpotDetector.Spot> readDetectionSpots(Path path)
            throws IOException {
        List<TrackingSpot> spots = readSpots(path);
        List<SpotDetector.Spot> result = new ArrayList<>(spots.size());
        for (TrackingSpot spot : spots) {
            result.add(new SpotDetector.Spot(spot.frame, spot.x, spot.y,
                    spot.sigma, spot.amplitude, spot.background, spot.snr,
                    spot.chi2, spot.response, spot.method));
        }
        return result;
    }

    /**
     * 读取 Tracking 输出的 tracks CSV，恢复轨迹与 gap link 标记。
     *
     * @param path tracks CSV 路径，不能为 null
     * @return 按 track_id 顺序排列的轨迹列表
     * @throws IOException 文件读取失败
     */
    public static List<Track> readTracks(Path path) throws IOException {
        Map<Integer, Track> tracks = new LinkedHashMap<Integer, Track>();
        try (BufferedReader reader = Files.newBufferedReader(
                path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty() && !line.startsWith("#")) {
                    break;
                }
            }
            if (line == null) {
                return new ArrayList<Track>();
            }
            Map<String, Integer> columns = indexColumns(line);
            int idCol = require(columns, "track_id");
            int frameCol = require(columns, "frame");
            int xCol = require(columns, "x_px");
            int yCol = require(columns, "y_px");
            int maxRequired = Math.max(Math.max(idCol, frameCol),
                    Math.max(xCol, yCol));

            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split(",", -1);
                if (parts.length <= maxRequired) {
                    continue;
                }
                int id = Integer.parseInt(parts[idCol].trim());
                int frame = Integer.parseInt(parts[frameCol].trim());
                double x = Double.parseDouble(parts[xCol].trim());
                double y = Double.parseDouble(parts[yCol].trim());
                boolean gapLink = optionalInt(parts, columns, "gap_link") != 0;
                TrackingSpot spot = new TrackingSpot(frame, x, y,
                        optionalDouble(parts, columns, "sigma_px"),
                        0.0, 0.0,
                        optionalDouble(parts, columns, "snr"),
                        0.0, 0.0,
                        optionalString(parts, columns, "method"));
                Track track = tracks.get(id);
                if (track == null) {
                    track = new Track(id);
                    tracks.put(id, track);
                }
                track.add(spot, gapLink);
            }
        }
        return new ArrayList<Track>(tracks.values());
    }

    public static void writeSpots(Path path,
                                  List<SpotDetector.Spot> spots,
                                  List<String> comments) throws IOException {
        try (PrintWriter pw = new PrintWriter(
                Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            writeComments(pw, comments);
            pw.println(SpotDetector.Spot.csvHeader());
            for (SpotDetector.Spot spot : spots) {
                pw.println(spot.toCsv());
            }
        }
    }

    public static void writeTracks(Path path, List<Track> tracks)
            throws IOException {
        writeTracks(path, tracks, null);
    }

    public static void writeTracks(Path path, List<Track> tracks,
                                   List<String> comments) throws IOException {
        try (PrintWriter pw = new PrintWriter(
                Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            writeComments(pw, comments);
            pw.println(Track.csvHeader());
            for (Track track : tracks) {
                pw.print(track.toCsv());
            }
        }
    }

    public static void writeMetrics(Path path, TrackingMetrics metrics)
            throws IOException {
        writeMetrics(path, metrics, null);
    }

    public static void writeMetrics(Path path, TrackingMetrics metrics,
                                    List<String> comments) throws IOException {
        try (PrintWriter pw = new PrintWriter(
                Files.newBufferedWriter(path, StandardCharsets.UTF_8))) {
            writeComments(pw, comments);
            pw.println("ground_truth_available,total_spots,accepted_tracks,"
                    + "filtered_tracks,mean_track_length,gt_particles,"
                    + "matched_tracks,unmatched_tracks,mean_rmse_px,"
                    + "completeness,purity");
            pw.println(String.format(Locale.US,
                    "%d,%d,%d,%d,%.3f,%d,%d,%d,%.4f,%.4f,%.4f",
                    metrics.groundTruthAvailable ? 1 : 0,
                    metrics.totalSpots, metrics.acceptedTracks,
                    metrics.filteredTracks, metrics.meanTrackLength,
                    metrics.gtParticles, metrics.matchedTracks,
                    metrics.unmatchedTracks, metrics.meanRmsePx,
                    metrics.completeness, metrics.purity));
        }
    }

    private static void writeComments(PrintWriter pw, List<String> comments) {
        if (comments == null) {
            return;
        }
        for (String comment : comments) {
            if (comment != null && !comment.trim().isEmpty()) {
                pw.println("# " + comment);
            }
        }
    }

    private static boolean isGroundTruthHeader(Map<String, Integer> columns) {
        return columns.containsKey("obs_x_px") && columns.containsKey("obs_y_px")
                && !columns.containsKey("x_px") && !columns.containsKey("y_px");
    }

    private static double firstOptionalDouble(String[] parts,
                                              Map<String, Integer> columns,
                                              String... names) {
        for (String name : names) {
            Integer index = columns.get(name);
            if (index != null && index < parts.length
                    && !parts[index].trim().isEmpty()) {
                return Double.parseDouble(parts[index].trim());
            }
        }
        return 0.0;
    }

    private static Map<String, Integer> indexColumns(String header) {
        Map<String, Integer> columns = new HashMap<>();
        String[] parts = header.split(",", -1);
        for (int i = 0; i < parts.length; i++) {
            columns.put(parts[i].trim().toLowerCase(), i);
        }
        return columns;
    }

    private static int require(Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        if (index == null) {
            throw new IllegalArgumentException("Missing column: " + name);
        }
        return index;
    }

    private static double optionalDouble(String[] parts,
                                         Map<String, Integer> columns,
                                         String name) {
        Integer index = columns.get(name);
        if (index == null || index >= parts.length
                || parts[index].trim().isEmpty()) {
            return 0.0;
        }
        return Double.parseDouble(parts[index].trim());
    }

    private static int optionalInt(String[] parts,
                                   Map<String, Integer> columns,
                                   String name) {
        Integer index = columns.get(name);
        if (index == null || index >= parts.length
                || parts[index].trim().isEmpty()) {
            return 0;
        }
        return Integer.parseInt(parts[index].trim());
    }

    private static String optionalString(String[] parts,
                                         Map<String, Integer> columns,
                                         String name) {
        Integer index = columns.get(name);
        if (index == null || index >= parts.length) {
            return "";
        }
        return parts[index].trim();
    }
}
