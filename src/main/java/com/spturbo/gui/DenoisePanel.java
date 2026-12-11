package com.spturbo.gui;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DenoiseResult;
import com.spturbo.api.ProgressHandle;
import com.spturbo.api.SptLogger;
import com.spturbo.api.WorkingSet;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.service.DenoiseService;
import com.spturbo.service.XlsxReportExporter;

import ij.ImagePlus;
import ij.io.Opener;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/**
 * Denoise 面板。
 *
 * @author SPTurbo 开发组
 * @since 1.3.0
 */
public class DenoisePanel extends JPanel {

    private final WorkingSet workingSet;
    private final SptLogger logger;
    private final ProgressHandle progress;

    private Path inputPath;
    private ImagePlus inputImage;

    private SourcePanel sourcePanel;
    private JCheckBox rollingBallCheck;
    private JTextField radiusField;
    private JCheckBox gaussianCheck;
    private JTextField sigmaField;
    private JButton openXlsxButton;
    private JButton viewChartsButton;

    public DenoisePanel() {
        this(new WorkingSet(), SptLogger.NO_OP);
    }

    public DenoisePanel(WorkingSet workingSet, SptLogger logger) {
        this(workingSet, logger, null);
    }

    public DenoisePanel(WorkingSet workingSet, SptLogger logger,
                        ProgressHandle progress) {
        this.workingSet = workingSet == null ? new WorkingSet() : workingSet;
        this.logger = logger == null ? SptLogger.NO_OP : logger;
        this.progress = progress;
        buildUi();
    }

    private void buildUi() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Denoise"));

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        mainPanel.add(buildSourcePanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildRollingBallPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildGaussianPanel());
        mainPanel.add(Box.createVerticalStrut(6));

        JButton denoiseButton = new JButton("DENOISE");
        denoiseButton.addActionListener(e -> applyDenoise(denoiseButton));
        openXlsxButton = new JButton("Open XLSX Report");
        openXlsxButton.setName("openXlsxReport");
        openXlsxButton.setEnabled(false);
        openXlsxButton.addActionListener(e -> openXlsx());
        viewChartsButton = new JButton("View Report Charts");
        viewChartsButton.setName("viewReportCharts");
        viewChartsButton.setEnabled(false);
        viewChartsButton.addActionListener(e -> viewCharts());
        JPanel buttonPanel = new FixedHeightPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(denoiseButton);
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
        JButton useSimulatedButton = new JButton("Use Simulated Output");
        useSimulatedButton.addActionListener(e -> useSimulatedOutput());
        sourcePanel = new SourcePanel("Input Image", "No file selected",
                selectButton, useSimulatedButton);
        sourcePanel.setDropHint("Drop image file here");
        sourcePanel.setFileDropHandler(this::handleDroppedFiles);
        return sourcePanel;
    }

    private void handleDroppedFiles(List<File> files) {
        Path path = SourcePanel.singleDroppedPath(
                files, "Denoise", logger, null);
        if (path != null) {
            openInput(path);
        }
    }

    private JPanel buildRollingBallPanel() {
        JPanel panel = new FixedHeightPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Rolling Ball Background"));

        rollingBallCheck = new JCheckBox("Enable", true);
        radiusField = new JTextField("50");

        panel.add(rollingBallCheck);
        panel.add(new JLabel(""));
        panel.add(new JLabel("Radius (px)"));
        panel.add(radiusField);
        return panel;
    }

    private JPanel buildGaussianPanel() {
        JPanel panel = new FixedHeightPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Gaussian Blur"));

        gaussianCheck = new JCheckBox("Enable", true);
        sigmaField = new JTextField("1.0");

        panel.add(gaussianCheck);
        panel.add(new JLabel(""));
        panel.add(new JLabel("Sigma (px)"));
        panel.add(sigmaField);
        return panel;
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
        ImagePlus opened = new Opener().openImage(path.toString());
        if (opened == null) {
            logger.log("ERROR: Denoise: Could not open " + path);
            return;
        }
        setInput(path, opened);
    }

    private void useSimulatedOutput() {
        Path path = workingSet.simulatedTiff();
        if (path == null) {
            logger.log("No simulated output in Working Set.");
            return;
        }
        ImagePlus opened = new Opener().openImage(path.toString());
        if (opened == null) {
            logger.log("ERROR: Denoise: Could not open " + path);
            return;
        }
        setInput(path, opened);
    }

    private void setInput(Path path, ImagePlus image) {
        this.inputPath = path;
        this.inputImage = image;
        setSourceText(describe(image));
        workingSet.setSource(SimulationOutputPaths.sourceBaseForDenoise(path));
        logger.log("Denoise input: " + path);
    }

    private void applyDenoise(JButton button) {
        if (inputImage == null) {
            logger.log("Please select an input image first.");
            return;
        }

        final DenoiseConfig config;
        try {
            config = DenoiseConfig.builder()
                    .rollingBall(rollingBallCheck.isSelected())
                    .radius(Double.parseDouble(radiusField.getText().trim()))
                    .gaussian(gaussianCheck.isSelected())
                    .sigma(Double.parseDouble(sigmaField.getText().trim()))
                    .build();
        } catch (NumberFormatException ex) {
            logger.log("ERROR: Denoise: Invalid numeric parameter.");
            return;
        } catch (IllegalArgumentException ex) {
            logger.log("ERROR: Denoise: " + ex.getMessage());
            return;
        }

        final Path outputDir = inputPath == null
                ? Paths.get(System.getProperty("user.dir"))
                : inputPath.getParent();
        final Path sourcePath = inputPath == null
                ? Paths.get(inputImage.getTitle())
                : inputPath;

        TaskRunner.run(this, button, logger, "Denoise", progress,
                sink -> DenoiseService.run(inputImage, config, outputDir, logger,
                        SimulationOutputPaths.sourceBaseForDenoise(sourcePath),
                        sink, workingSet.groundTruth()),
                result -> onFinished(result));
    }

    private void onFinished(DenoiseResult result) {
        workingSet.setDenoisedTiff(result.outputPath);
        openXlsxButton.setEnabled(true);
        viewChartsButton.setEnabled(true);
        result.image.show();
    }

    private void openXlsx() {
        Path tiff = workingSet.denoisedTiff();
        if (tiff == null || !Files.isRegularFile(tiff)) {
            logger.log("ERROR: Denoise: No denoised TIFF available for XLSX export.");
            return;
        }
        String base = SimulationOutputPaths.sourceBaseForDenoise(tiff);
        Path output = tiff.resolveSibling(
                SimulationOutputPaths.denoiseReportXlsxName(base));
        XlsxReportOpener.show(this, openXlsxButton, logger, "Denoise",
                tiff, output,
                () -> XlsxReportExporter.exportDenoise(tiff, output));
    }

    private void viewCharts() {
        final Path tiff = workingSet.denoisedTiff();
        if (tiff == null || !Files.isRegularFile(tiff)) {
            logger.log("ERROR: Denoise: No denoised TIFF available for report charts.");
            return;
        }
        TaskRunner.run(this, viewChartsButton, logger, "Denoise Charts",
                () -> ReportChartData.forDenoise(tiff),
                data -> ReportChartsDialog.show(this, data));
    }

    private void setSourceText(String text) {
        sourcePanel.setText(text);
    }

    private String describe(ImagePlus imp) {
        return imp.getTitle() + "  [" + imp.getStack().getSize() + " frames]";
    }
}
