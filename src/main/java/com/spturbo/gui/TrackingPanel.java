package com.spturbo.gui;

import com.spturbo.api.SptLogger;
import com.spturbo.api.TrackingConfig;
import com.spturbo.api.TrackingResult;
import com.spturbo.api.WorkingSet;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.Track;
import com.spturbo.model.TrackingAutoEstimator;
import com.spturbo.model.TrackingCsv;
import com.spturbo.model.TrackingProcessor.LinkerMethod;
import com.spturbo.service.TrackingService;
import com.spturbo.service.XlsxReportExporter;

import ij.ImagePlus;
import ij.io.Opener;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.border.EmptyBorder;

/**
 * Tracking V1 面板。
 *
 * @author SPTurbo 开发组
 * @since 1.5.0
 */
public class TrackingPanel extends JPanel {

    private final WorkingSet workingSet;
    private final SptLogger logger;

    private Path inputCsv;
    private SourcePanel sourcePanel;
    private JComboBox<String> presetCombo;
    private JComboBox<String> linkerCombo;
    private JTextField maxDisplacementField;
    private JTextField maxGapField;
    private JTextField minTrackLengthField;
    private JButton openXlsxButton;
    private JButton viewChartsButton;

    public TrackingPanel() {
        this(new WorkingSet(), SptLogger.NO_OP);
    }

    public TrackingPanel(WorkingSet workingSet, SptLogger logger) {
        this.workingSet = workingSet == null ? new WorkingSet() : workingSet;
        this.logger = logger == null ? SptLogger.NO_OP : logger;
        buildUi();
    }

    private void buildUi() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Tracking"));

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        mainPanel.add(buildSourcePanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildPresetPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildLinkerPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildFilterPanel());
        mainPanel.add(Box.createVerticalStrut(6));

        JButton trackButton = new JButton("TRACK");
        trackButton.addActionListener(e -> applyTracking(trackButton));
        JButton showTracksButton = new JButton("Show Tracks");
        showTracksButton.addActionListener(e -> showTracks(showTracksButton));
        openXlsxButton = new JButton("Open XLSX Report");
        openXlsxButton.setName("openXlsxReport");
        openXlsxButton.setEnabled(false);
        openXlsxButton.addActionListener(e -> openXlsx());
        viewChartsButton = new JButton("View Report Charts");
        viewChartsButton.setName("viewReportCharts");
        viewChartsButton.setEnabled(false);
        viewChartsButton.addActionListener(e -> viewCharts());

        JPanel buttonPanel = new FixedHeightPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(trackButton);
        buttonPanel.add(showTracksButton);
        buttonPanel.add(openXlsxButton);
        buttonPanel.add(viewChartsButton);
        mainPanel.add(buttonPanel);
        mainPanel.add(Box.createVerticalGlue());

        JScrollPane scrollPane = new JScrollPane(mainPanel);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setVerticalScrollBarPolicy(
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        add(scrollPane, BorderLayout.CENTER);
    }

    private JPanel buildSourcePanel() {
        JButton selectButton = new JButton("Select CSV...");
        selectButton.addActionListener(e -> selectCsv());
        JButton useDetectedButton = new JButton("Use Detection Output");
        useDetectedButton.addActionListener(e -> useDetectionOutput());
        sourcePanel = new SourcePanel("Input CSV", "No file selected",
                selectButton, useDetectedButton);
        sourcePanel.setDropHint("Drop CSV file here");
        sourcePanel.setFileDropHandler(this::handleDroppedFiles);
        return sourcePanel;
    }

    private void handleDroppedFiles(List<File> files) {
        Path path = SourcePanel.singleDroppedPath(
                files, "Tracking", logger, "csv");
        if (path != null) {
            setInput(path);
        }
    }

    private JPanel buildPresetPanel() {
        JPanel panel = new FixedHeightPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setBorder(BorderFactory.createTitledBorder("Parameter Setup"));
        presetCombo = new JComboBox<>(new String[]{
                "Normal", "Slow Diffusion", "Blinking"});
        presetCombo.addActionListener(e -> applyPreset());
        panel.add(presetCombo);
        panel.add(Box.createHorizontalStrut(4));
        JButton autoButton = new JButton("Suggest Parameters");
        autoButton.addActionListener(e -> autoEstimate(autoButton));
        panel.add(autoButton);
        return panel;
    }

    private JPanel buildLinkerPanel() {
        JPanel panel = new FixedHeightPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Frame Linking"));

        linkerCombo = new JComboBox<>(new String[]{
                "Hungarian / LAP", "Nearest Neighbor"});
        panel.add(new JLabel("Linker"));
        panel.add(linkerCombo);
        return panel;
    }

    private JPanel buildFilterPanel() {
        JPanel panel = new FixedHeightPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Track Constraints"));

        maxDisplacementField = new JTextField("10");
        maxGapField = new JTextField("3");
        minTrackLengthField = new JTextField("3");

        panel.add(new JLabel("Max Displacement (px)"));
        panel.add(maxDisplacementField);
        panel.add(new JLabel("Max Gap (frames)"));
        panel.add(maxGapField);
        panel.add(new JLabel("Min Track Length"));
        panel.add(minTrackLengthField);
        return panel;
    }

    private void openXlsx() {
        Path tracksCsv = workingSet.tracksCsv();
        if (tracksCsv == null || !Files.isRegularFile(tracksCsv)) {
            logger.log("ERROR: Tracking: No tracks CSV available for XLSX export.");
            return;
        }
        String base = SimulationOutputPaths.sourceBaseForTracks(tracksCsv);
        Path output = tracksCsv.resolveSibling(
                SimulationOutputPaths.trackingReportXlsxName(base));
        XlsxReportOpener.show(this, openXlsxButton, logger, "Tracking",
                tracksCsv, output,
                () -> XlsxReportExporter.exportTracking(tracksCsv, output));
    }

    private void viewCharts() {
        final Path tracksCsv = workingSet.tracksCsv();
        if (tracksCsv == null || !Files.isRegularFile(tracksCsv)) {
            logger.log("ERROR: Tracking: No tracks CSV available for report charts.");
            return;
        }
        TaskRunner.run(this, viewChartsButton, logger, "Tracking Charts",
                () -> ReportChartData.forTracking(tracksCsv),
                data -> ReportChartsDialog.show(this, data));
    }

    private void applyPreset() {
        String preset = String.valueOf(presetCombo.getSelectedItem());
        if ("Slow Diffusion".equals(preset)) {
            linkerCombo.setSelectedIndex(0);
            maxDisplacementField.setText("5");
            maxGapField.setText("2");
        } else if ("Blinking".equals(preset)) {
            linkerCombo.setSelectedIndex(0);
            maxDisplacementField.setText("12");
            maxGapField.setText("5");
            minTrackLengthField.setText("2");
        } else {
            linkerCombo.setSelectedIndex(0);
            maxDisplacementField.setText("10");
            maxGapField.setText("3");
            minTrackLengthField.setText("3");
        }
    }

    private void autoEstimate(JButton button) {
        final Path csv = inputCsv;
        if (csv == null) {
            logger.log("ERROR: Tracking: Select a spots CSV first.");
            return;
        }
        TaskRunner.run(this, button, logger, "Tracking Suggest Parameters",
                () -> TrackingAutoEstimator.estimate(
                        TrackingCsv.readSpots(csv)),
                result -> {
                    if (result == null) {
                        logger.log("Tracking Suggest Parameters: insufficient data; "
                                + "kept current parameters.");
                        return;
                    }
                    logger.log(result.summary);
                    if (!result.hasSuggestion()) {
                        return;
                    }
                    maxDisplacementField.setText(String.format(Locale.US,
                            "%.1f", result.maxDisplacement));
                    if (result.maxGap != null) {
                        maxGapField.setText(String.valueOf(result.maxGap));
                    }
                });
    }

    private void selectCsv() {
        JFileChooser chooser = new JFileChooser(
                SimulationOutputPaths.resolveDesktopDirectory().toFile());
        chooser.setDialogTitle("Select spots CSV");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files", "csv"));
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        setInput(chooser.getSelectedFile().toPath().toAbsolutePath());
    }

    private void useDetectionOutput() {
        Path path = workingSet.detectedSpots();
        if (path == null) {
            logger.log("No detection output in Working Set.");
            return;
        }
        setInput(path);
    }

    private void setInput(Path path) {
        this.inputCsv = path;
        setSourceText(path.getFileName().toString());
        String fileName = path.getFileName().toString();
        boolean groundTruth = fileName.endsWith("-groundtruth.csv")
                || fileName.endsWith("_groundtruth.csv");
        workingSet.setSource(
                SimulationOutputPaths.sourceBaseForTrackingInput(path));
        logger.log("Tracking input: " + path);
        if (groundTruth) {
            logger.log("Tracking input: ground truth CSV; using perfect "
                    + "detections for ablation only.");
        }
    }

    private void applyTracking(JButton button) {
        if (inputCsv == null) {
            logger.log("Please select a spots CSV first.");
            return;
        }

        final TrackingConfig config;
        try {
            LinkerMethod method = linkerCombo.getSelectedIndex() == 0
                    ? LinkerMethod.HUNGARIAN : LinkerMethod.NN;
            config = TrackingConfig.builder()
                    .method(method)
                    .maxDisplacement(Double.parseDouble(
                            maxDisplacementField.getText().trim()))
                    .maxGap(Integer.parseInt(maxGapField.getText().trim()))
                    .minTrackLength(Integer.parseInt(
                            minTrackLengthField.getText().trim()))
                    .build();
        } catch (NumberFormatException ex) {
            logger.log("ERROR: Tracking: Invalid numeric parameter.");
            return;
        } catch (IllegalArgumentException ex) {
            logger.log("ERROR: Tracking: " + ex.getMessage());
            return;
        }

        final Path csv = inputCsv;
        TaskRunner.run(this, button, logger, "Tracking",
                () -> TrackingService.run(csv, config, logger,
                        SimulationOutputPaths.sourceBaseForTrackingInput(csv),
                        workingSet.groundTruth()),
                result -> onFinished(result, button, csv));
    }

    private void onFinished(TrackingResult result, JButton button, Path csv) {
        workingSet.setTracksCsv(result.tracksPath);
        openXlsxButton.setEnabled(true);
        viewChartsButton.setEnabled(true);
        showTracks(button, true, csv);
    }

    private void showTracks(JButton button) {
        showTracks(button, false, inputCsv);
    }

    private void showTracks(JButton button, boolean auto, Path csv) {
        if (csv == null) {
            if (auto) {
                logger.log("Tracking overlay skipped: no input CSV.");
                return;
            }
            logger.log("ERROR: Show Tracks: Select a spots CSV first.");
            return;
        }
        double parsedRadius = TrackingConfig.defaults().maxDisplacement;
        try {
            double value = Double.parseDouble(
                    maxDisplacementField.getText().trim());
            if (value > 0.0) {
                parsedRadius = value;
            }
        } catch (NumberFormatException ignored) {
        }
        final double matchRadius = parsedRadius;

        String module = auto ? "Tracking overlay" : "Show Tracks";
        TaskRunner.run(this, button, logger, module,
                () -> {
                    try {
                        Path truthPath = workingSet.groundTruth();
                        if (truthPath == null
                                || !Files.isRegularFile(truthPath)) {
                            String base =
                                    SimulationOutputPaths.sourceBaseForTrackingInput(csv);
                            truthPath = csv.toAbsolutePath().getParent()
                                    .resolve(SimulationOutputPaths.truthCsvName(base));
                        }
                        GroundTruth truth = Files.isRegularFile(truthPath)
                                ? GroundTruthCsv.read(truthPath) : null;
                        return new OverlayAttempt(
                                buildTrackOverlayData(
                                        csv, truth, matchRadius),
                                null);
                    } catch (Exception ex) {
                        if (auto) {
                            return new OverlayAttempt(null, ex);
                        }
                        throw ex;
                    }
                },
                attempt -> {
                    if (attempt.error != null) {
                        logger.log("Tracking overlay skipped: "
                                + attempt.error.getMessage());
                        return;
                    }
                    OverlayData data = attempt.data;
                    ImagePlus display = data.image.duplicate();
                    display.setTitle(data.image.getTitle() + " Tracked");
                    RoiEnabler.addTrackOverlay(display, data.tracks,
                            data.truth, data.matchRadius);
                    display.show();
                    logger.log((auto ? "Tracking overlay shown: "
                                    : "Tracking overlay: ")
                            + data.tracks.size()
                            + " track(s) from " + data.tracksPath
                            + " on " + data.tiffPath);
                });
    }

    private static OverlayData buildTrackOverlayData(
            Path csv, GroundTruth truth, double matchRadius)
            throws IOException {
        Path dir = csv.toAbsolutePath().getParent();
        String base = SimulationOutputPaths.sourceBaseForTrackingInput(csv);
        Path tracksPath = dir.resolve(SimulationOutputPaths.tracksCsvName(base));
        if (!Files.isRegularFile(tracksPath)) {
            throw new IOException("Tracks CSV not found: " + tracksPath);
        }
        List<Track> tracks = TrackingCsv.readTracks(tracksPath);
        List<String> candidates = new ArrayList<String>();
        candidates.add(SimulationOutputPaths.denoisedTiffName(base));
        candidates.add(base + ".tif");
        for (String candidate : candidates) {
            Path tiff = dir.resolve(candidate);
            if (!Files.isRegularFile(tiff)) {
                continue;
            }
            ImagePlus image = new Opener().openImage(tiff.toString());
            if (image != null) {
                return new OverlayData(tracks, image, tiff, tracksPath,
                        truth, matchRadius);
            }
        }
        throw new IOException("No denoised or raw TIFF found beside " + csv);
    }

    private static final class OverlayAttempt {
        final OverlayData data;
        final Exception error;

        OverlayAttempt(OverlayData data, Exception error) {
            this.data = data;
            this.error = error;
        }
    }

    private static final class OverlayData {
        final List<Track> tracks;
        final ImagePlus image;
        final Path tiffPath;
        final Path tracksPath;
        final GroundTruth truth;
        final double matchRadius;

        OverlayData(List<Track> tracks, ImagePlus image,
                    Path tiffPath, Path tracksPath,
                    GroundTruth truth, double matchRadius) {
            this.tracks = tracks;
            this.image = image;
            this.tiffPath = tiffPath;
            this.tracksPath = tracksPath;
            this.truth = truth;
            this.matchRadius = matchRadius;
        }
    }

    private void setSourceText(String text) {
        sourcePanel.setText(text);
    }
}
