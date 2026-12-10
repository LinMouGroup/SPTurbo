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
import java.awt.Font;
import java.awt.GridLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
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

    private JTextArea sourceLabel;
    private JCheckBox rollingBallCheck;
    private JTextField radiusField;
    private JCheckBox gaussianCheck;
    private JTextField sigmaField;
    private JButton exportXlsxButton;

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
        exportXlsxButton = new JButton("Export XLSX Report");
        exportXlsxButton.setName("exportXlsxReport");
        exportXlsxButton.setEnabled(false);
        exportXlsxButton.addActionListener(e -> exportXlsx());
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(denoiseButton);
        buttonPanel.add(exportXlsxButton);
        mainPanel.add(buttonPanel);

        JScrollPane scrollPane = new JScrollPane(mainPanel);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setVerticalScrollBarPolicy(
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        add(scrollPane, BorderLayout.CENTER);
    }

    private JPanel buildSourcePanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Input Image"));

        sourceLabel = createSourceLabel();

        JButton selectButton = new JButton("Select File...");
        selectButton.addActionListener(e -> selectFile());
        JButton useSimulatedButton = new JButton("Use Simulated Output");
        useSimulatedButton.addActionListener(e -> useSimulatedOutput());

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttonPanel.add(selectButton);
        buttonPanel.add(Box.createHorizontalStrut(4));
        buttonPanel.add(useSimulatedButton);

        panel.add(sourceLabel, BorderLayout.NORTH);
        panel.add(buttonPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildRollingBallPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 2, 4, 2));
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
        JPanel panel = new JPanel(new GridLayout(0, 2, 4, 2));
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
        exportXlsxButton.setEnabled(true);
        result.image.show();
        logger.log("Denoise output registered in Working Set: "
                + result.outputPath);
    }

    private void exportXlsx() {
        Path tiff = workingSet.denoisedTiff();
        if (tiff == null || !Files.isRegularFile(tiff)) {
            logger.log("ERROR: Denoise: No denoised TIFF available for XLSX export.");
            return;
        }
        String base = SimulationOutputPaths.sourceBaseForDenoise(tiff);
        Path output = tiff.resolveSibling(
                SimulationOutputPaths.denoiseReportXlsxName(base));
        TaskRunner.run(this, exportXlsxButton, logger, "Export XLSX Report",
                () -> XlsxReportExporter.exportDenoise(tiff, output),
                path -> logger.log("XLSX report → " + path));
    }

    private static JTextArea createSourceLabel() {
        JTextArea area = new JTextArea("No file selected");
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setRows(2);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        return area;
    }

    private void setSourceText(String text) {
        sourceLabel.setText(text);
        sourceLabel.setCaretPosition(0);
    }

    private String describe(ImagePlus imp) {
        return imp.getTitle() + "  [" + imp.getStack().getSize() + " frames]";
    }
}
