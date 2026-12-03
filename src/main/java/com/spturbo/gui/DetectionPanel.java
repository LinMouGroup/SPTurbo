package com.spturbo.gui;

import com.spturbo.api.DetectionConfig;
import com.spturbo.api.DetectionResult;
import com.spturbo.api.SptLogger;
import com.spturbo.api.WorkingSet;
import com.spturbo.model.SpotDetector.Method;
import com.spturbo.model.SpotDetector.Spot;
import com.spturbo.service.DetectionService;

import ij.ImagePlus;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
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

    private Path inputPath;
    private ImagePlus inputImage;

    private JLabel sourceLabel;
    private JComboBox<String> presetCombo;
    private JComboBox<String> methodCombo;
    private JTextField sigmaMinField;
    private JTextField sigmaMaxField;
    private JTextField sigmaStepsField;
    private JTextField snrField;
    private JTextField nmsField;

    public DetectionPanel() {
        this(new WorkingSet(), SptLogger.NO_OP);
    }

    public DetectionPanel(WorkingSet workingSet, SptLogger logger) {
        this.workingSet = workingSet == null ? new WorkingSet() : workingSet;
        this.logger = logger == null ? SptLogger.NO_OP : logger;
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

        JButton detectButton = new JButton("DETECT");
        detectButton.addActionListener(e -> applyDetection(detectButton));
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(detectButton);
        mainPanel.add(buttonPanel);

        add(mainPanel, BorderLayout.CENTER);
    }

    private JPanel buildSourcePanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Input Image"));

        sourceLabel = new JLabel("No file selected");
        JButton selectButton = new JButton("Select File...");
        selectButton.addActionListener(e -> selectFile());
        JButton useDenoisedButton = new JButton("Use Denoise Output");
        useDenoisedButton.addActionListener(e -> useDenoisedOutput());

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttonPanel.add(selectButton);
        buttonPanel.add(Box.createHorizontalStrut(4));
        buttonPanel.add(useDenoisedButton);

        panel.add(sourceLabel, BorderLayout.NORTH);
        panel.add(buttonPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildPresetPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setBorder(BorderFactory.createTitledBorder("Preset"));
        presetCombo = new JComboBox<>(new String[]{
                "Normal", "Low SNR", "High Density"});
        presetCombo.addActionListener(e -> applyPreset());
        panel.add(presetCombo);
        return panel;
    }

    private JPanel buildDetectorPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 2, 4, 2));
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
        logger.log("Detection preset: " + preset);
    }

    private void selectFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select image file");
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath().toAbsolutePath();
        ImagePlus opened = new ij.io.Opener().openImage(path.toString());
        if (opened == null) {
            logger.log("ERROR: Could not open " + path);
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
            logger.log("ERROR: Could not open " + path);
            return;
        }
        setInput(path, opened);
    }

    private void setInput(Path path, ImagePlus image) {
        this.inputPath = path;
        this.inputImage = image;
        sourceLabel.setText(describe(image));
        logger.log("Detection input: " + path);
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
            logger.log("ERROR: Invalid numeric parameter.");
            return;
        } catch (IllegalArgumentException ex) {
            logger.log("ERROR: " + ex.getMessage());
            return;
        }

        final Path outputDir = inputPath == null
                ? Paths.get(System.getProperty("user.dir"))
                : inputPath.getParent();

        TaskRunner.run(this, button, logger,
                () -> DetectionService.run(inputImage, config, outputDir, logger,
                        workingSet.runId()),
                result -> onFinished(result));
    }

    private void onFinished(DetectionResult result) {
        workingSet.setDetectedSpots(result.csvPath);
        ImagePlus display = buildResultImage(result.spots);
        display.show();
        logger.log("Detection output registered in Working Set: "
                + result.csvPath);
    }

    private ImagePlus buildResultImage(List<Spot> spots) {
        ImagePlus display = inputImage.duplicate();
        display.setTitle(inputImage.getTitle() + " Detected");
        RoiEnabler.addSpotOverlay(display, spots);
        return display;
    }

    private String describe(ImagePlus imp) {
        String title = imp.getTitle();
        if (title.length() > 24) {
            title = title.substring(0, 21) + "...";
        }
        return title + "  [" + imp.getStack().getSize() + " frames]";
    }
}
