package com.spturbo.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DenoiseResult;
import com.spturbo.api.DetectionConfig;
import com.spturbo.api.DetectionResult;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;
import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.model.TrackingCsv;

import ij.ImagePlus;
import ij.ImageStack;
import ij.io.Opener;
import ij.process.FloatProcessor;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.Test;

/**
 * Service 层 CSV 参数头与 TrackingService 集成测试。
 */
public class ServiceCsvTest {

    @Test
    public void spotsCsvWithCommentsCanBeReadBack() throws Exception {
        Path path = Files.createTempFile("spt-detection", ".csv");
        try {
            Spot spot = new Spot(1, 10.0, 20.0, 1.5, 1000.0, 100.0,
                    10.0, 0.5, 100.0, "LoG");
            TrackingCsv.writeSpots(path, Arrays.asList(spot),
                    Arrays.asList("SPTurbo " + TrackingCsv.VERSION, "module=Detection"));

            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            assertEquals("# SPTurbo " + TrackingCsv.VERSION, lines.get(0));
            assertEquals(1, TrackingCsv.readSpots(path).size());
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void trackingServiceWritesParameterHeaders() throws Exception {
        Path dir = Files.createTempDirectory("spt-service");
        Path detectionCsv = dir.resolve("cell_stack-detection.csv");
        try {
            Files.write(detectionCsv, Arrays.asList(
                    SpotDetectorCsvHeader.header(),
                    "1,10.000,20.000,1.500,1000.00,100.00,10.00,0.500,100.000,LoG",
                    "2,10.200,20.100,1.500,1000.00,100.00,10.00,0.500,100.000,LoG"
            ), StandardCharsets.UTF_8);

            TrackingResult result = TrackingService.run(detectionCsv,
                    TrackingConfig.defaults(), null);

            List<String> tracks = Files.readAllLines(
                    result.tracksPath, StandardCharsets.UTF_8);

            assertEquals("cell_stack-tracks.csv",
                    result.tracksPath.getFileName().toString());
            assertEquals("# SPTurbo " + TrackingCsv.VERSION, tracks.get(0));
            assertTrue(tracks.contains("# section=evaluation"));
            assertFalse(tracks.contains("# section=metrics"));
            assertTrue(result.summary.contains("track"));
            assertFalse(Files.exists(dir.resolve("cell_stack-metrics.csv")));
        } finally {
            Files.deleteIfExists(dir.resolve("cell_stack-tracks.csv"));
            Files.deleteIfExists(detectionCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void trackingServiceUsesSourceCentricFileNames() throws Exception {
        Path dir = Files.createTempDirectory("spt-service-source");
        String base = "sim_20261203_142017_data";
        Path detectionCsv = dir.resolve(SimulationOutputPaths.detectionCsvName(base));
        Path tracks = dir.resolve(SimulationOutputPaths.tracksCsvName(base));
        try {
            Files.write(detectionCsv, Arrays.asList(
                    SpotDetectorCsvHeader.header(),
                    "1,10.000,20.000,1.500,1000.00,100.00,10.00,0.500,100.000,LoG"
            ), StandardCharsets.UTF_8);

            TrackingResult result = TrackingService.run(
                    detectionCsv, TrackingConfig.defaults(), null, base);

            assertEquals("sim_20261203_142017_data-tracks.csv",
                    result.tracksPath.getFileName().toString());
            assertFalse(Files.exists(
                    dir.resolve(SimulationOutputPaths.metricsCsvName(base))));
        } finally {
            Files.deleteIfExists(tracks);
            Files.deleteIfExists(detectionCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void trackingServiceUsesSourceBaseForGroundTruthInput() throws Exception {
        Path dir = Files.createTempDirectory("spt-service-gt");
        Path gtCsv = dir.resolve("L1_moderate-groundtruth.csv");
        Path tracks = dir.resolve("L1_moderate-tracks.csv");
        try {
            Files.write(gtCsv, Arrays.asList(
                    "# module=Simulation",
                    GroundTruthCsv.HEADER,
                    "1,1,STATIONARY,default,1,10.00,20.00,10.00,20.00,"
                            + "10.0000,20.0000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00",
                    "1,2,STATIONARY,default,1,10.10,20.10,10.10,20.10,"
                            + "10.1000,20.1000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00",
                    "1,3,STATIONARY,default,1,10.20,20.20,10.20,20.20,"
                            + "10.2000,20.2000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00"
            ), StandardCharsets.UTF_8);

            TrackingResult result = TrackingService.run(
                    gtCsv, TrackingConfig.defaults(), null);

            assertEquals("L1_moderate-tracks.csv",
                    result.tracksPath.getFileName().toString());
            Map<String, Double> embedded =
                    EvaluationHeaderSupport.readEvaluation(tracks);
            assertEquals(Double.valueOf(1.0),
                    Double.valueOf(embedded.get("ground_truth_available")));
            assertEquals(Double.valueOf(1.0),
                    Double.valueOf(embedded.get("gt_particles_visible")));
            assertEquals(Double.valueOf(1.0),
                    Double.valueOf(embedded.get("gt_particles_matched")));
            assertFalse(embedded.containsKey("gt_particles"));
            assertFalse(embedded.containsKey("tracks"));
            assertFalse(Files.exists(dir.resolve("L1_moderate-metrics.csv")));
            assertFalse(Files.exists(dir.resolve("L1_moderate-evaluation.csv")));
            assertFalse(Files.exists(dir.resolve("L1_moderate-ablation.csv")));
        } finally {
            Files.deleteIfExists(tracks);
            Files.deleteIfExists(gtCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void trackingServiceLogsGroupedEvaluationSummaries() throws Exception {
        Path dir = Files.createTempDirectory("spt-service-logs");
        Path gtCsv = dir.resolve("L0_ideal-groundtruth.csv");
        List<String> logs = new ArrayList<String>();
        try {
            Files.write(gtCsv, Arrays.asList(
                    "# module=Simulation",
                    GroundTruthCsv.HEADER,
                    "1,1,STATIONARY,default,1,10.00,20.00,10.00,20.00,"
                            + "10.0000,20.0000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00",
                    "1,2,STATIONARY,default,1,10.10,20.10,10.10,20.10,"
                            + "10.1000,20.1000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00",
                    "1,3,STATIONARY,default,1,10.20,20.20,10.20,20.20,"
                            + "10.2000,20.2000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00"
            ), StandardCharsets.UTF_8);

            TrackingService.run(gtCsv, TrackingConfig.defaults(), logs::add);

            assertTrue(logs.toString(), containsLineStarting(logs,
                    "Tracking evaluation:"));
            assertTrue(logs.toString(), containsLineStarting(logs,
                    "Error attribution:"));
            assertFalse(logs.toString(), containsLineStarting(logs,
                    "Metrics and evaluation embedded"));
            assertFalse(Files.exists(dir.resolve("L0_ideal-metrics.csv")));
            assertFalse(Files.exists(dir.resolve("L0_ideal-evaluation.csv")));
            assertFalse(Files.exists(dir.resolve("L0_ideal-ablation.csv")));
        } finally {
            Files.deleteIfExists(dir.resolve("L0_ideal-tracks.csv"));
            Files.deleteIfExists(gtCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void xlsxReportExportsTracksAndEmbeddedSections() throws Exception {
        Path dir = Files.createTempDirectory("spt-service-xlsx");
        Path gtCsv = dir.resolve("L0_ideal-groundtruth.csv");
        Path tracks = dir.resolve("L0_ideal-tracks.csv");
        Path report = dir.resolve(
                SimulationOutputPaths.trackingReportXlsxName("L0_ideal"));
        try {
            Files.write(gtCsv, Arrays.asList(
                    "# module=Simulation",
                    GroundTruthCsv.HEADER,
                    "1,1,STATIONARY,default,1,10.00,20.00,10.00,20.00,"
                            + "10.0000,20.0000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00",
                    "1,2,STATIONARY,default,1,10.10,20.10,10.10,20.10,"
                            + "10.1000,20.1000,1.50,1.50,1.50,0,"
                            + "10.00,10.00,1000.00"
            ), StandardCharsets.UTF_8);

            TrackingResult result = TrackingService.run(
                    gtCsv, TrackingConfig.defaults(), null);
            XlsxReportExporter.exportTracking(result.tracksPath, report);

            assertTrue(Files.isRegularFile(report));
            try (InputStream in = Files.newInputStream(report);
                 Workbook workbook = WorkbookFactory.create(in)) {
                assertEquals(4, workbook.getNumberOfSheets());
                assertNotNull(workbook.getSheet("Readme"));
                assertNotNull(workbook.getSheet("Tracks"));
                assertNull(workbook.getSheet("Metrics"));
                assertGroupedSheetHeader(workbook, "Evaluation");
                Sheet evaluationSheet = workbook.getSheet("Evaluation");
                assertEquals("Ground truth",
                        evaluationSheet.getRow(1).getCell(0)
                                .getStringCellValue());
                assertEquals("ground_truth_available",
                        evaluationSheet.getRow(1).getCell(1)
                                .getStringCellValue());
                assertNotNull(workbook.getSheet("Ablation"));
                assertGroupedSheetHeader(workbook, "Ablation");
                Sheet ablationSheet = workbook.getSheet("Ablation");
                assertEquals("Baseline (L0)",
                        ablationSheet.getRow(1).getCell(0)
                                .getStringCellValue());
                assertEquals("gt_particles_l0",
                        ablationSheet.getRow(1).getCell(1)
                                .getStringCellValue());

                List<String> expectedEvaluation = Arrays.asList(
                        "ground_truth_available",
                        "gt_particles_visible",
                        "gt_particles_matched",
                        "gt_particles_fragmented",
                        "gt_frames_covered",
                        "gt_frames_visible",
                        "completeness",
                        "purity",
                        "mean_rmse_px",
                        "identity_switch_rate",
                        "identity_switches",
                        "track_fragmentations",
                        "matched_tracks",
                        "matched_track_points",
                        "unmatched_tracks",
                        "total_spots",
                        "accepted_tracks",
                        "filtered_tracks",
                        "mean_track_length");
                List<String> evaluation =
                        evaluationMetricKeys(workbook);
                List<String> expectedAblation = Arrays.asList(
                        "gt_particles_l0",
                        "perfect_detection_points",
                        "l0_fragmentations",
                        "l0_identity_switches",
                        "l1_fragmentations",
                        "l1_identity_switches",
                        "l1_tracks",
                        "delta_fragmentation_from_tracking",
                        "delta_switch_from_tracking",
                        "l2_fragmentations",
                        "l2_identity_switches",
                        "l2_tracks",
                        "delta_fragmentation_from_detection",
                        "delta_switch_from_detection",
                        "delta_fragmentation_total",
                        "delta_switch_total");
                List<String> ablation =
                        metricSheetColumn(workbook, "Ablation", 1);
                assertEquals(expectedEvaluation, evaluation);
                assertEquals(expectedEvaluation, new ArrayList<String>(
                        EvaluationHeaderSupport.readEvaluation(tracks)
                                .keySet()));
                assertEquals(Arrays.asList(
                        "Ground truth", "Ground truth", "Ground truth",
                        "Ground truth", "Ground truth", "Ground truth",
                        "Evaluation", "Evaluation", "Evaluation", "Evaluation",
                        "Evaluation", "Evaluation", "Evaluation", "Evaluation",
                        "Evaluation",
                        "Supporting", "Supporting", "Supporting", "Supporting"),
                        evaluationGroups(workbook));
                assertEquals(evaluation.size(),
                        new HashSet<String>(evaluation).size());
                assertFalse(evaluation.contains("gt_particles"));
                assertFalse(evaluation.contains("tracks"));
                assertEquals(expectedAblation, ablation);
                assertEquals(expectedAblation, new ArrayList<String>(
                        TrackingReportSupport.readAblation(tracks).keySet()));
                assertEquals(Arrays.asList(
                        "Baseline (L0)", "Baseline (L0)",
                        "Baseline (L0)", "Baseline (L0)",
                        "Tracking stage (L1)", "Tracking stage (L1)",
                        "Tracking stage (L1)", "Tracking stage (L1)",
                        "Tracking stage (L1)", "Full pipeline (L2)",
                        "Full pipeline (L2)", "Full pipeline (L2)",
                        "Full pipeline (L2)", "Full pipeline (L2)",
                        "Total delta", "Total delta"),
                        metricSheetColumn(workbook, "Ablation", 0));
                assertTrue(ablation.toString(),
                        ablation.contains("gt_particles_l0"));
                assertFalse(ablation.contains("gt_particles"));

                List<String> csvLines = Files.readAllLines(
                        tracks, StandardCharsets.UTF_8);
                assertTrue(csvLines.contains("# section=evaluation"));
                assertFalse(csvLines.contains("# section=metrics"));
                assertTrue(csvLines.contains(
                        "# evaluation.ground_truth_available=1.000000"));
                assertTrue(containsLineStarting(csvLines,
                        "# evaluation.gt_particles_visible="));
                assertTrue(containsLineStarting(csvLines,
                        "# evaluation.gt_particles_matched="));
                assertTrue(containsLineStarting(csvLines,
                        "# evaluation.gt_particles_fragmented="));
                assertTrue(containsLineStarting(csvLines,
                        "# evaluation.gt_frames_covered="));
                assertTrue(containsLineStarting(csvLines,
                        "# evaluation.gt_frames_visible="));
                assertTrue(containsLineStarting(csvLines,
                        "# evaluation.matched_track_points="));
                assertTrue(csvLines.contains("# section=ablation"));
                assertTrue(containsLineStarting(csvLines,
                        "# ablation.gt_particles_l0="));
            }
        } finally {
            Files.deleteIfExists(report);
            Files.deleteIfExists(tracks);
            Files.deleteIfExists(gtCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void denoiseEmbedsEvaluationInTiffMetadata() throws Exception {
        Path dir = Files.createTempDirectory("spt-denoise-metadata");
        Path gtCsv = dir.resolve("cell_stack-groundtruth.csv");
        Path output = dir.resolve("cell_stack-denoised.tif");
        Path report = dir.resolve(
                SimulationOutputPaths.denoiseReportXlsxName("cell_stack"));
        try {
            writeTinyGroundTruth(gtCsv);
            DenoiseResult result = DenoiseService.run(
                    tinyImage("cell_stack.tif"),
                    DenoiseConfig.builder().rollingBall(false)
                            .gaussian(true).sigma(1.0).build(),
                    dir, null, "cell_stack", null, gtCsv);

            ImagePlus reopened = new Opener().openImage(output.toString());
            assertNotNull(reopened);
            String metadata = reopened.getInfoProperty();
            assertNotNull(metadata);
            assertTrue("metadata: " + metadata,
                    metadata.contains("section=evaluation"));
            assertTrue("metadata: " + metadata, metadata.contains(
                    "evaluation.ground_truth_available=1.000000"));
            List<String> expectedEvaluation = Arrays.asList(
                    "ground_truth_available",
                    "gt_visible_points",
                    "peak_retention",
                    "mean_peak_shift_px",
                    "noise_reduction_factor",
                    "snr_gain",
                    "frames_evaluated",
                    "matched_peaks",
                    "signal_before",
                    "signal_after",
                    "background_noise_before",
                    "background_noise_after",
                    "estimated_snr_before",
                    "estimated_snr_after");
            assertEquals(expectedEvaluation, new ArrayList<String>(
                    EvaluationHeaderSupport.readEvaluation(metadata)
                            .keySet()));
            assertFalse(Files.exists(dir.resolve("cell_stack-evaluation.csv")));

            XlsxReportExporter.exportDenoise(result.outputPath, report);
            try (InputStream in = Files.newInputStream(report);
                 Workbook workbook = WorkbookFactory.create(in)) {
                assertEquals(3, workbook.getNumberOfSheets());
                assertNotNull(workbook.getSheet("Readme"));
                assertNotNull(workbook.getSheet("Denoise"));
                assertGroupedSheetHeader(workbook, "Evaluation");
                assertEquals("Ground truth",
                        workbook.getSheet("Evaluation").getRow(1)
                                .getCell(0).getStringCellValue());
                assertEquals("ground_truth_available",
                        workbook.getSheet("Evaluation").getRow(1)
                                .getCell(1).getStringCellValue());
                assertEquals(expectedEvaluation,
                        evaluationMetricKeys(workbook));
                assertEquals(Arrays.asList(
                        "Ground truth", "Ground truth",
                        "Evaluation", "Evaluation", "Evaluation", "Evaluation",
                        "Supporting", "Supporting", "Supporting", "Supporting",
                        "Supporting", "Supporting", "Supporting", "Supporting"),
                        evaluationGroups(workbook));
            }
        } finally {
            Files.deleteIfExists(report);
            Files.deleteIfExists(output);
            Files.deleteIfExists(gtCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void detectionEmbedsEvaluationInCsvHeader() throws Exception {
        Path dir = Files.createTempDirectory("spt-detection-header");
        Path gtCsv = dir.resolve("cell_stack-groundtruth.csv");
        Path output = dir.resolve("cell_stack-detection.csv");
        Path report = dir.resolve(
                SimulationOutputPaths.detectionReportXlsxName("cell_stack"));
        try {
            writeTinyGroundTruth(gtCsv);
            DetectionResult result = DetectionService.run(
                    tinyImage("cell_stack.tif"), DetectionConfig.defaults(),
                    dir, null, "cell_stack", null, gtCsv);

            List<String> lines = Files.readAllLines(
                    output, StandardCharsets.UTF_8);
            assertTrue(lines.contains("# section=evaluation"));
            assertTrue(lines.contains(
                    "# evaluation.ground_truth_available=1.000000"));
            List<String> expectedEvaluation = Arrays.asList(
                    "ground_truth_available",
                    "gt_visible_points",
                    "brightness_q1",
                    "brightness_q2",
                    "brightness_q3",
                    "precision",
                    "recall",
                    "f1",
                    "mean_localization_error_px",
                    "mean_sigma_error_px",
                    "miss_rate_q4",
                    "true_positives",
                    "false_positives",
                    "false_negatives",
                    "detected_points");
            assertEquals(expectedEvaluation, new ArrayList<String>(
                    EvaluationHeaderSupport.readEvaluation(output).keySet()));
            assertFalse(Files.exists(dir.resolve("cell_stack-evaluation.csv")));

            XlsxReportExporter.exportDetection(result.csvPath, report);
            try (InputStream in = Files.newInputStream(report);
                 Workbook workbook = WorkbookFactory.create(in)) {
                assertEquals(3, workbook.getNumberOfSheets());
                assertNotNull(workbook.getSheet("Readme"));
                assertNotNull(workbook.getSheet("Detection"));
                assertGroupedSheetHeader(workbook, "Evaluation");
                assertEquals("Ground truth",
                        workbook.getSheet("Evaluation").getRow(1)
                                .getCell(0).getStringCellValue());
                assertEquals("ground_truth_available",
                        workbook.getSheet("Evaluation").getRow(1)
                                .getCell(1).getStringCellValue());
                assertEquals(expectedEvaluation,
                        evaluationMetricKeys(workbook));
                assertEquals(Arrays.asList(
                        "Ground truth", "Ground truth", "Ground truth",
                        "Ground truth", "Ground truth",
                        "Evaluation", "Evaluation", "Evaluation",
                        "Evaluation", "Evaluation", "Evaluation",
                        "Supporting", "Supporting", "Supporting", "Supporting"),
                        evaluationGroups(workbook));
            }
        } finally {
            Files.deleteIfExists(report);
            Files.deleteIfExists(output);
            Files.deleteIfExists(gtCsv);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void denoiseServiceUsesSourceCentricFileName() throws Exception {
        Path dir = Files.createTempDirectory("spt-denoise-service");
        Path output = dir.resolve("cell_stack-denoised.tif");
        try {
            DenoiseConfig config = DenoiseConfig.builder()
                    .rollingBall(false).gaussian(true).sigma(1.0).build();
            DenoiseResult result = DenoiseService.run(
                    tinyImage("cell_stack.tif"), config, dir, null);

            assertEquals("cell_stack-denoised.tif",
                    result.outputPath.getFileName().toString());
            assertTrue(Files.isRegularFile(output));
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void detectionServiceUsesSourceCentricFileName() throws Exception {
        Path dir = Files.createTempDirectory("spt-detection-service");
        Path output = dir.resolve("cell_stack-detection.csv");
        try {
            DetectionResult result = DetectionService.run(
                    tinyImage("cell_stack-denoised.tif"),
                    DetectionConfig.defaults(), dir, null);

            assertEquals("cell_stack-detection.csv",
                    result.csvPath.getFileName().toString());
            assertTrue(Files.isRegularFile(output));
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(dir);
        }
    }

    @Test
    public void servicesPublishFrameProgressWithoutPercentages() throws Exception {
        Path dir = Files.createTempDirectory("spt-progress");
        List<String> messages = new ArrayList<String>();
        ProgressSink sink = (percent, message) -> messages.add(message);
        try {
            DenoiseService.run(tinyImage("cell_stack.tif"),
                    DenoiseConfig.builder().rollingBall(false).gaussian(true)
                            .sigma(1.0).build(),
                    dir, SptLogger.NO_OP, "cell_stack", sink);
            DetectionService.run(tinyImage("cell_stack-denoised.tif"),
                    DetectionConfig.defaults(), dir, SptLogger.NO_OP,
                    "cell_stack", sink);

            List<String> frameMessages = new ArrayList<String>();
            for (String message : messages) {
                if (message.contains("frame ")) {
                    frameMessages.add(message);
                }
            }
            assertEquals(2, frameMessages.size());
            for (String message : frameMessages) {
                assertTrue(message, message.endsWith("frame 1 of 1"));
                assertFalse(message, message.contains("%"));
            }
        } finally {
            Files.deleteIfExists(dir.resolve("cell_stack-denoised.tif"));
            Files.deleteIfExists(dir.resolve("cell_stack-detection.csv"));
            Files.deleteIfExists(dir);
        }
    }

    private static void assertGroupedSheetHeader(Workbook workbook,
                                                 String sheetName) {
        Sheet sheet = workbook.getSheet(sheetName);
        assertNotNull(sheetName, sheet);
        Row header = sheet.getRow(0);
        assertEquals("Group", header.getCell(0).getStringCellValue());
        assertEquals("Metric", header.getCell(1).getStringCellValue());
        assertEquals("Value", header.getCell(2).getStringCellValue());
    }

    private static List<String> evaluationMetricKeys(Workbook workbook) {
        return metricSheetColumn(workbook, "Evaluation", 1);
    }

    private static List<String> evaluationGroups(Workbook workbook) {
        return metricSheetColumn(workbook, "Evaluation", 0);
    }

    private static List<String> metricSheetColumn(Workbook workbook,
                                                  String sheetName,
                                                  int column) {
        Sheet sheet = workbook.getSheet(sheetName);
        assertNotNull(sheetName, sheet);
        List<String> keys = new ArrayList<String>();
        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row == null || row.getCell(column) == null) {
                continue;
            }
            keys.add(row.getCell(column).getStringCellValue());
        }
        return keys;
    }

    private static boolean containsLineStarting(List<String> lines,
                                                String prefix) {
        for (String line : lines) {
            if (line.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static void writeTinyGroundTruth(Path gtCsv) throws Exception {
        Files.write(gtCsv, Arrays.asList(
                "# module=Simulation",
                GroundTruthCsv.HEADER,
                "1,1,STATIONARY,default,1,10.00,20.00,10.00,20.00,"
                        + "10.0000,20.0000,1.50,1.50,1.50,0,"
                        + "10.00,10.00,1000.00",
                "1,2,STATIONARY,default,1,10.10,20.10,10.10,20.10,"
                        + "10.1000,20.1000,1.50,1.50,1.50,0,"
                        + "10.00,10.00,1000.00"
        ), StandardCharsets.UTF_8);
    }

    private static ImagePlus tinyImage(String title) {
        ImageStack stack = new ImageStack(8, 8);
        stack.addSlice(new FloatProcessor(8, 8));
        return new ImagePlus(title, stack);
    }

    private static final class SpotDetectorCsvHeader {
        static String header() {
            return com.spturbo.model.SpotDetector.Spot.csvHeader();
        }
    }
}
