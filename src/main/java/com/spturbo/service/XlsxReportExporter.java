package com.spturbo.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.spturbo.model.SpotDetector;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingCsv;

import ij.ImagePlus;
import ij.io.Opener;

/**
 * 三个模块的 XLSX 人工核验报告导出。
 *
 * @author SPTurbo 开发组
 * @since 1.8.0
 */
public final class XlsxReportExporter {

    private XlsxReportExporter() {
    }

    /** Tracking 报告：Readme / Tracks / Evaluation / Ablation。 */
    public static Path exportTracking(Path tracksCsv, Path output)
            throws IOException {
        requireFile(tracksCsv, "Tracks CSV");
        List<Track> tracks = TrackingCsv.readTracks(tracksCsv);
        Map<String, String> params =
                TrackingReportSupport.readParameters(tracksCsv);

        try (Workbook workbook = new XSSFWorkbook()) {
            writeReadme(workbook, tracksCsv, params);
            writeTracks(workbook, tracks);
            writeEvaluation(workbook, "Evaluation",
                    EvaluationHeaderSupport.readEvaluation(tracksCsv));
            writeAblation(workbook,
                    TrackingReportSupport.readAblation(tracksCsv));
            write(workbook, output);
        }
        return output;
    }

    /** Detection 报告：Readme / Detection / Evaluation。 */
    public static Path exportDetection(Path detectionCsv, Path output)
            throws IOException {
        requireFile(detectionCsv, "Detection CSV");
        List<SpotDetector.Spot> spots =
                TrackingCsv.readDetectionSpots(detectionCsv);
        Map<String, String> params =
                TrackingReportSupport.readParameters(detectionCsv);

        try (Workbook workbook = new XSSFWorkbook()) {
            writeReadme(workbook, detectionCsv, params);
            writeDetection(workbook, spots);
            writeEvaluation(workbook, "Evaluation",
                    EvaluationHeaderSupport.readEvaluation(detectionCsv));
            write(workbook, output);
        }
        return output;
    }

    /** Denoise 报告：Readme / Denoise / Evaluation。 */
    public static Path exportDenoise(Path denoisedTiff, Path output)
            throws IOException {
        requireFile(denoisedTiff, "Denoised TIFF");
        ImagePlus image = new Opener().openImage(denoisedTiff.toString());
        if (image == null) {
            throw new IOException("Could not open denoised TIFF: " + denoisedTiff);
        }
        String metadata = image.getInfoProperty();
        Map<String, String> params =
                EvaluationHeaderSupport.readParameters(metadata);

        try (Workbook workbook = new XSSFWorkbook()) {
            writeReadme(workbook, denoisedTiff, params);
            writeDenoise(workbook, image);
            writeEvaluation(workbook, "Evaluation",
                    EvaluationHeaderSupport.readEvaluation(metadata));
            write(workbook, output);
        }
        return output;
    }

    private static void requireFile(Path path, String label) throws IOException {
        if (path == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        if (!Files.isRegularFile(path)) {
            throw new IOException(label + " not found: " + path);
        }
    }

    private static void write(Workbook workbook, Path output) throws IOException {
        if (output == null) {
            throw new IllegalArgumentException("Output is required.");
        }
        try (OutputStream out = Files.newOutputStream(output)) {
            workbook.write(out);
        }
    }

    private static void writeReadme(Workbook workbook, Path source,
                                    Map<String, String> params) {
        Sheet sheet = workbook.createSheet("Readme");
        Row title = sheet.createRow(0);
        title.createCell(0).setCellValue("SPTurbo XLSX Report");
        styleHeader(sheet, title, 1);

        int index = 1;
        writePair(sheet, index++, "Source file", source.getFileName().toString());
        for (Map.Entry<String, String> entry : params.entrySet()) {
            writePair(sheet, index++, entry.getKey(), entry.getValue());
        }
        sheet.autoSizeColumn(0);
        sheet.autoSizeColumn(1);
    }

    private static void writePair(Sheet sheet, int index, String key,
                                  String value) {
        Row row = sheet.createRow(index);
        row.createCell(0).setCellValue(key);
        row.createCell(1).setCellValue(value == null ? "" : value);
    }

    private static void writeTracks(Workbook workbook, List<Track> tracks) {
        Sheet sheet = workbook.createSheet("Tracks");
        String[] headers = Track.csvHeader().split(",");
        writeHeader(sheet, headers);

        int index = 1;
        for (Track track : tracks) {
            for (Track.Point point : track.points()) {
                Row row = sheet.createRow(index++);
                row.createCell(0).setCellValue(track.id());
                row.createCell(1).setCellValue(point.spot.frame);
                row.createCell(2).setCellValue(point.spot.x);
                row.createCell(3).setCellValue(point.spot.y);
                row.createCell(4).setCellValue(point.spot.sigma);
                row.createCell(5).setCellValue(point.spot.snr);
                row.createCell(6).setCellValue(point.gapLink ? 1 : 0);
                row.createCell(7).setCellValue(
                        point.spot.method == null ? "" : point.spot.method);
            }
        }
        finishTable(sheet, headers.length);
    }

    private static void writeDetection(Workbook workbook,
                                       List<SpotDetector.Spot> spots) {
        Sheet sheet = workbook.createSheet("Detection");
        String[] headers = SpotDetector.Spot.csvHeader().split(",");
        writeHeader(sheet, headers);

        int index = 1;
        for (SpotDetector.Spot spot : spots) {
            Row row = sheet.createRow(index++);
            row.createCell(0).setCellValue(spot.frame);
            row.createCell(1).setCellValue(spot.x);
            row.createCell(2).setCellValue(spot.y);
            row.createCell(3).setCellValue(spot.sigma);
            row.createCell(4).setCellValue(spot.amplitude);
            row.createCell(5).setCellValue(spot.background);
            row.createCell(6).setCellValue(spot.snr);
            row.createCell(7).setCellValue(spot.chi2);
            row.createCell(8).setCellValue(spot.response);
            row.createCell(9).setCellValue(spot.method);
        }
        finishTable(sheet, headers.length);
    }

    private static void writeDenoise(Workbook workbook, ImagePlus image) {
        Sheet sheet = workbook.createSheet("Denoise");
        writeHeader(sheet, new String[]{"Property", "Value"});
        writePair(sheet, 1, "frames", String.valueOf(image.getStack().getSize()));
        writePair(sheet, 2, "width", String.valueOf(image.getWidth()));
        writePair(sheet, 3, "height", String.valueOf(image.getHeight()));
        finishTable(sheet, 2);
    }

    private static final String GROUP_GROUND_TRUTH = "Ground truth";
    private static final String GROUP_EVALUATION = "Evaluation";
    private static final String GROUP_SUPPORTING = "Supporting";
    private static final String GROUP_ABLATION_BASELINE = "Baseline (L0)";
    private static final String GROUP_ABLATION_TRACKING = "Tracking stage (L1)";
    private static final String GROUP_ABLATION_FULL = "Full pipeline (L2)";
    private static final String GROUP_ABLATION_TOTAL = "Total delta";
    private static final String GROUP_ABLATION_OTHER = "Other";
    private static final Set<String> EVALUATION_METRICS =
            new HashSet<String>(Arrays.asList(
                    "completeness", "purity", "mean_rmse_px",
                    "identity_switch_rate", "identity_switches",
                    "track_fragmentations", "matched_tracks",
                    "matched_track_points", "unmatched_tracks",
                    "precision", "recall", "f1",
                    "mean_localization_error_px", "mean_sigma_error_px",
                    "peak_retention", "mean_peak_shift_px",
                    "noise_reduction_factor", "snr_gain"));

    private static void writeEvaluation(Workbook workbook, String name,
                                        Map<String, Double> metrics) {
        Sheet sheet = workbook.createSheet(name);
        writeHeader(sheet, new String[]{"Group", "Metric", "Value"});
        List<Map.Entry<String, Double>> groundTruth =
                new ArrayList<Map.Entry<String, Double>>();
        List<Map.Entry<String, Double>> evaluation =
                new ArrayList<Map.Entry<String, Double>>();
        List<Map.Entry<String, Double>> supporting =
                new ArrayList<Map.Entry<String, Double>>();
        for (Map.Entry<String, Double> entry : metrics.entrySet()) {
            String group = evaluationGroup(entry.getKey());
            if (GROUP_GROUND_TRUTH.equals(group)) {
                groundTruth.add(entry);
            } else if (GROUP_EVALUATION.equals(group)) {
                evaluation.add(entry);
            } else {
                supporting.add(entry);
            }
        }
        int index = writeEvaluationGroup(sheet, 1, GROUP_GROUND_TRUTH,
                groundTruth);
        index = writeEvaluationGroup(sheet, index, GROUP_EVALUATION,
                evaluation);
        writeEvaluationGroup(sheet, index, GROUP_SUPPORTING, supporting);
        finishTable(sheet, 3);
    }

    private static String evaluationGroup(String metric) {
        if ("ground_truth_available".equals(metric)
                || metric.startsWith("gt_")
                || metric.startsWith("brightness_q")) {
            return GROUP_GROUND_TRUTH;
        }
        if (EVALUATION_METRICS.contains(metric)
                || metric.startsWith("miss_rate_")) {
            return GROUP_EVALUATION;
        }
        return GROUP_SUPPORTING;
    }

    private static int writeEvaluationGroup(
            Sheet sheet, int index, String group,
            List<Map.Entry<String, Double>> entries) {
        for (Map.Entry<String, Double> entry : entries) {
            Row row = sheet.createRow(index++);
            row.createCell(0).setCellValue(group);
            row.createCell(1).setCellValue(entry.getKey());
            row.createCell(2).setCellValue(entry.getValue().doubleValue());
        }
        return index;
    }

    private static void writeAblation(Workbook workbook,
                                      Map<String, Double> metrics) {
        Sheet sheet = workbook.createSheet("Ablation");
        writeHeader(sheet, new String[]{"Group", "Metric", "Value"});
        List<Map.Entry<String, Double>> baseline =
                new ArrayList<Map.Entry<String, Double>>();
        List<Map.Entry<String, Double>> tracking =
                new ArrayList<Map.Entry<String, Double>>();
        List<Map.Entry<String, Double>> full =
                new ArrayList<Map.Entry<String, Double>>();
        List<Map.Entry<String, Double>> total =
                new ArrayList<Map.Entry<String, Double>>();
        List<Map.Entry<String, Double>> other =
                new ArrayList<Map.Entry<String, Double>>();
        for (Map.Entry<String, Double> entry : metrics.entrySet()) {
            String group = ablationGroup(entry.getKey());
            if (GROUP_ABLATION_BASELINE.equals(group)) {
                baseline.add(entry);
            } else if (GROUP_ABLATION_TRACKING.equals(group)) {
                tracking.add(entry);
            } else if (GROUP_ABLATION_FULL.equals(group)) {
                full.add(entry);
            } else if (GROUP_ABLATION_TOTAL.equals(group)) {
                total.add(entry);
            } else {
                other.add(entry);
            }
        }
        int index = writeEvaluationGroup(sheet, 1,
                GROUP_ABLATION_BASELINE, baseline);
        index = writeEvaluationGroup(sheet, index,
                GROUP_ABLATION_TRACKING, tracking);
        index = writeEvaluationGroup(sheet, index,
                GROUP_ABLATION_FULL, full);
        index = writeEvaluationGroup(sheet, index,
                GROUP_ABLATION_TOTAL, total);
        writeEvaluationGroup(sheet, index, GROUP_ABLATION_OTHER, other);
        finishTable(sheet, 3);
    }

    private static String ablationGroup(String metric) {
        if ("gt_particles_l0".equals(metric)
                || "perfect_detection_points".equals(metric)
                || metric.startsWith("l0_")) {
            return GROUP_ABLATION_BASELINE;
        }
        if (metric.startsWith("l1_")
                || metric.endsWith("_from_tracking")) {
            return GROUP_ABLATION_TRACKING;
        }
        if (metric.startsWith("l2_")
                || metric.endsWith("_from_detection")) {
            return GROUP_ABLATION_FULL;
        }
        if (metric.endsWith("_total")) {
            return GROUP_ABLATION_TOTAL;
        }
        return GROUP_ABLATION_OTHER;
    }

    private static void writeHeader(Sheet sheet, String[] headers) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            row.createCell(i).setCellValue(headers[i]);
        }
        styleHeader(sheet, row, headers.length);
    }

    private static void styleHeader(Sheet sheet, Row row, int columns) {
        CellStyle style = sheet.getWorkbook().createCellStyle();
        Font font = sheet.getWorkbook().createFont();
        font.setBold(true);
        style.setFont(font);
        for (int i = 0; i < columns; i++) {
            Cell cell = row.getCell(i);
            if (cell != null) {
                cell.setCellStyle(style);
            }
        }
        sheet.createFreezePane(0, 1);
    }

    private static void finishTable(Sheet sheet, int columns) {
        for (int i = 0; i < columns; i++) {
            sheet.autoSizeColumn(i);
        }
    }
}
