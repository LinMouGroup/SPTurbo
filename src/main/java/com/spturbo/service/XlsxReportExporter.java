package com.spturbo.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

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

    /** Tracking 报告：Readme / Tracks / Metrics / Evaluation / Ablation。 */
    public static Path exportTracking(Path tracksCsv, Path output)
            throws IOException {
        requireFile(tracksCsv, "Tracks CSV");
        List<Track> tracks = TrackingCsv.readTracks(tracksCsv);
        Map<String, String> params =
                TrackingReportSupport.readParameters(tracksCsv);

        try (Workbook workbook = new XSSFWorkbook()) {
            writeReadme(workbook, tracksCsv, params);
            writeTracks(workbook, tracks);
            writeMetrics(workbook, "Metrics",
                    TrackingReportSupport.readMetrics(tracksCsv));
            writeMetrics(workbook, "Evaluation",
                    EvaluationHeaderSupport.readEvaluation(tracksCsv));
            writeMetrics(workbook, "Ablation",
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
            writeMetrics(workbook, "Evaluation",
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
            writeMetrics(workbook, "Evaluation",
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

    private static void writeMetrics(Workbook workbook, String name,
                                     Map<String, Double> metrics) {
        Sheet sheet = workbook.createSheet(name);
        writeHeader(sheet, new String[]{"Metric", "Value"});
        int index = 1;
        for (Map.Entry<String, Double> entry : metrics.entrySet()) {
            Row row = sheet.createRow(index++);
            row.createCell(0).setCellValue(entry.getKey());
            row.createCell(1).setCellValue(entry.getValue().doubleValue());
        }
        finishTable(sheet, 2);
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
