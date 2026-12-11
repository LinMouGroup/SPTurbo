package com.spturbo.gui;

import com.spturbo.api.DetectionConfig;
import com.spturbo.api.DetectionResult;
import com.spturbo.api.ProgressHandle;
import com.spturbo.api.SptLogger;
import com.spturbo.api.WorkingSet;
import com.spturbo.model.DetectionAutoEstimator;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.SpotDetector.Method;
import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.model.TrackingCsv;
import com.spturbo.service.DetectionService;
import com.spturbo.service.XlsxReportExporter;

import ij.ImagePlus;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
import javax.swing.border.EmptyBorder;

/**
 * Detection 面板。
 *
 * @author SPTurbo 开发组
 * @since 1.4.0
 */
public class DetectionPanel extends JPanel {

    private final WorkingSet workingSet;
    private final SptLogger logger;
    private final ProgressHandle progress;

    private Path inputPath;
    private ImagePlus inputImage;

    private SourcePanel sourcePanel;
    private JComboBox<String> presetCombo;
    private JComboBox<String> methodCombo;
    private JTextField sigmaMinField;
    private JTextField sigmaMaxField;
    private JTextField sigmaStepsField;
    private JTextField snrField;
    private JTextField nmsField;
    private JButton openXlsxButton;
    private JButton viewChartsButton;

    public DetectionPanel() {
        this(new WorkingSet(), SptLogger.NO_OP);
    }

    public DetectionPanel(WorkingSet workingSet, SptLogger logger) {
        this(workingSet, logger, null);
    }

    public DetectionPanel(WorkingSet workingSet, SptLogger logger,
                          ProgressHandle progress) {
        this.workingSet = workingSet == null ? new WorkingSet() : workingSet;
        this.logger = logger == null ? SptLogger.NO_OP : logger;
        this.progress = progress;
        buildUi();
    }

    private void buildUi() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Detection"));

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        mainPanel.add(buildSourcePanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildPresetPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildDetectorPanel());
        mainPanel.add(Box.createVerticalStrut(6));

        JButton showOverlayButton = new JButton("Show Overlay");
        showOverlayButton.addActionListener(e -> reshowOverlay(showOverlayButton));
        JButton detectButton = new JButton("DETECT");
        detectButton.addActionListener(e -> applyDetection(detectButton));
        openXlsxButton = new JButton("Open XLSX Report");
        openXlsxButton.setName("openXlsxReport");
        openXlsxButton.setEnabled(false);
        openXlsxButton.addActionListener(e -> openXlsx());
        viewChartsButton = new JButton("View Report Charts");
        viewChartsButton.setName("viewReportCharts");
        viewChartsButton.setEnabled(false);
        viewChartsButton.addActionListener(e -> viewCharts());
        JPanel buttonPanel = new FixedHeightPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(detectButton);
        buttonPanel.add(showOverlayButton);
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
        JButton selectButton = new JButton("Select File...");
        selectButton.addActionListener(e -> selectFile());
        JButton useDenoisedButton = new JButton("Use Denoise Output");
        useDenoisedButton.addActionListener(e -> useDenoisedOutput());
        sourcePanel = new SourcePanel("Input Image", "No file selected",
                selectButton, useDenoisedButton);
        sourcePanel.setDropHint("Drop image file here");
        sourcePanel.setFileDropHandler(this::handleDroppedFiles);
        return sourcePanel;
    }

    private void handleDroppedFiles(List<File> files) {
        Path path = SourcePanel.singleDroppedPath(
                files, "Detection", logger, null);
        if (path != null) {
            openInput(path);
        }
    }

    private JPanel buildPresetPanel() {
        JPanel panel = new FixedHeightPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setBorder(BorderFactory.createTitledBorder("Parameter Setup"));
        presetCombo = new JComboBox<>(new String[]{
                "Normal", "Low SNR", "High Density"});
        presetCombo.addActionListener(e -> applyPreset());
        panel.add(presetCombo);
        panel.add(Box.createHorizontalStrut(8));
        JButton autoEstimateButton = new JButton("Suggest Parameters");
        autoEstimateButton.addActionListener(e -> autoEstimate(autoEstimateButton));
        panel.add(autoEstimateButton);
        return panel;
    }

    private JPanel buildDetectorPanel() {
        JPanel panel = new FixedHeightPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Blob Detection"));

        methodCombo = new JComboBox<>(new String[]{"LoG", "DoG"});
        sigmaMinField = new JTextField("0.8");
        sigmaMaxField = new JTextField("3.0");
        sigmaStepsField = new JTextField("6");
        snrField = new JTextField("5");
        nmsField = new JTextField("3");

        panel.add(new JLabel("Method"));
        panel.add(methodCombo);
        panel.add(new JLabel("Sigma Min (px)"));
        panel.add(sigmaMinField);
        panel.add(new JLabel("Sigma Max (px)"));
        panel.add(sigmaMaxField);
        panel.add(new JLabel("Sigma Steps"));
        panel.add(sigmaStepsField);
        panel.add(new JLabel("SNR Threshold"));
        panel.add(snrField);
        panel.add(new JLabel("NMS Radius (px)"));
        panel.add(nmsField);
        return panel;
    }

    private void applyPreset() {
        String preset = String.valueOf(presetCombo.getSelectedItem());
        if ("Low SNR".equals(preset)) {
            methodCombo.setSelectedIndex(1);
            snrField.setText("2.5");
            nmsField.setText("4");
        } else if ("High Density".equals(preset)) {
            methodCombo.setSelectedIndex(0);
            snrField.setText("6");
            nmsField.setText("2");
        } else {
            methodCombo.setSelectedIndex(0);
            snrField.setText("5");
            nmsField.setText("3");
        }
    }

    private void selectFile() {
        JFileChooser chooser = new JFileChooser(
                SimulationOutputPaths.resolveDesktopDirectory().toFile());
        chooser.setDialogTitle("Select image file");
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath().toAbsolutePath();
        openInput(path);
    }

    private void openInput(Path path) {
        ImagePlus opened = new ij.io.Opener().openImage(path.toString());
        if (opened == null) {
            logger.log("ERROR: Detection: Could not open " + path);
            return;
        }
        setInput(path, opened);
    }

    private void useDenoisedOutput() {
        Path path = workingSet.denoisedTiff();
        if (path == null) {
            logger.log("No denoised output in Working Set.");
            return;
        }
        ImagePlus opened = new ij.io.Opener().openImage(path.toString());
        if (opened == null) {
            logger.log("ERROR: Detection: Could not open " + path);
            return;
        }
        setInput(path, opened);
    }

    private void setInput(Path path, ImagePlus image) {
        this.inputPath = path;
        this.inputImage = image;
        setSourceText(describe(image));
        workingSet.setSource(SimulationOutputPaths.sourceBaseForDetection(path));
        logger.log("Detection input: " + path);
    }

    private void autoEstimate(JButton button) {
        final ImagePlus sourceImage = inputImage;
        if (sourceImage == null) {
            logger.log("Please select an input image first.");
            return;
        }

        TaskRunner.run(this, button, logger, "Suggest Parameters",
                () -> DetectionAutoEstimator.estimate(sourceImage),
                result -> {
                    if (result == null) {
                        logger.log("Suggest Parameters: insufficient isolated spots; "
                                + "kept current parameters.");
                        return;
                    }
                    sigmaMinField.setText(formatParam(result.sigmaMin));
                    sigmaMaxField.setText(formatParam(result.sigmaMax));
                    sigmaStepsField.setText(String.valueOf(result.sigmaSteps));
                    snrField.setText(formatParam(result.snrThreshold));
                    nmsField.setText(formatParam(result.nmsRadius));
                    logger.log(result.summary);
                });
    }

    private static String formatParam(double value) {
        return String.format(Locale.US, "%.1f", value);
    }

    private void applyDetection(JButton button) {
        if (inputImage == null) {
            logger.log("Please select an input image first.");
            return;
        }

        final DetectionConfig config;
        try {
            Method method = methodCombo.getSelectedIndex() == 0
                    ? Method.LOG : Method.DOG;
            config = DetectionConfig.builder()
                    .method(method)
                    .sigmaRange(
                            Double.parseDouble(sigmaMinField.getText().trim()),
                            Double.parseDouble(sigmaMaxField.getText().trim()),
                            Integer.parseInt(sigmaStepsField.getText().trim()))
                    .snrThreshold(Double.parseDouble(snrField.getText().trim()))
                    .nmsRadius(Double.parseDouble(nmsField.getText().trim()))
                    .build();
        } catch (NumberFormatException ex) {
            logger.log("ERROR: Detection: Invalid numeric parameter.");
            return;
        } catch (IllegalArgumentException ex) {
            logger.log("ERROR: Detection: " + ex.getMessage());
            return;
        }

        final Path outputDir = inputPath == null
                ? Paths.get(System.getProperty("user.dir"))
                : inputPath.getParent();
        final Path sourcePath = inputPath == null
                ? Paths.get(inputImage.getTitle())
                : inputPath;

        TaskRunner.run(this, button, logger, "Detection", progress,
                sink -> DetectionService.run(inputImage, config, outputDir, logger,
                        SimulationOutputPaths.sourceBaseForDetection(sourcePath),
                        sink, workingSet.groundTruth()),
                result -> onFinished(result));
    }

    private void onFinished(DetectionResult result) {
        workingSet.setDetectedSpots(result.csvPath);
        openXlsxButton.setEnabled(true);
        viewChartsButton.setEnabled(true);
        showOverlay(inputImage, result.spots);
    }

    private void openXlsx() {
        Path csv = workingSet.detectedSpots();
        if (csv == null || !Files.isRegularFile(csv)) {
            logger.log("ERROR: Detection: No detection CSV available for XLSX export.");
            return;
        }
        String base = SimulationOutputPaths.sourceBaseForDetection(csv);
        Path output = csv.resolveSibling(
                SimulationOutputPaths.detectionReportXlsxName(base));
        XlsxReportOpener.show(this, openXlsxButton, logger, "Detection",
                csv, output,
                () -> XlsxReportExporter.exportDetection(csv, output));
    }

    private void viewCharts() {
        final Path csv = workingSet.detectedSpots();
        if (csv == null || !Files.isRegularFile(csv)) {
            logger.log("ERROR: Detection: No detection CSV available for report charts.");
            return;
        }
        TaskRunner.run(this, viewChartsButton, logger, "Detection Charts",
                () -> ReportChartData.forDetection(csv),
                data -> ReportChartsDialog.show(this, data));
    }

    private void reshowOverlay(JButton button) {
        final ImagePlus sourceImage = inputImage;
        if (sourceImage == null) {
            logger.log("Please select the input image first.");
            return;
        }
        final Path spotsPath = workingSet.detectedSpots();
        if (spotsPath == null) {
            logger.log("No detection output in Working Set.");
            return;
        }
        if (!Files.isRegularFile(spotsPath)) {
            logger.log("ERROR: Show Overlay: Detection output not found: "
                    + spotsPath);
            return;
        }

        TaskRunner.run(this, button, logger, "Show Overlay",
                () -> TrackingCsv.readDetectionSpots(spotsPath),
                spots -> {
                    showOverlay(sourceImage, spots);
                    logger.log("Detection overlay shown: " + spots.size()
                            + " spot(s) from " + spotsPath);
                });
    }

    private void showOverlay(ImagePlus source, List<Spot> spots) {
        buildResultImage(source, spots).show();
    }

    private ImagePlus buildResultImage(ImagePlus source, List<Spot> spots) {
        ImagePlus display = source.duplicate();
        display.setTitle(source.getTitle() + " Detected");
        RoiEnabler.addSpotOverlay(display, spots);
        return display;
    }

    private void setSourceText(String text) {
        sourcePanel.setText(text);
    }

    private String describe(ImagePlus imp) {
        return imp.getTitle() + "  [" + imp.getStack().getSize() + " frames]";
    }
}
