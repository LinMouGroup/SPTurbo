package com.spturbo.gui;

import com.spturbo.api.DenoiseConfig;
import com.spturbo.api.DenoiseResult;
import com.spturbo.api.SptLogger;
import com.spturbo.api.WorkingSet;
import com.spturbo.service.DenoiseService;

import ij.ImagePlus;
import ij.io.Opener;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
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

    private Path inputPath;
    private ImagePlus inputImage;

    private JLabel sourceLabel;
    private JComboBox<String> presetCombo;
    private JCheckBox rollingBallCheck;
    private JTextField radiusField;
    private JCheckBox lightBackgroundCheck;
    private JCheckBox paraboloidCheck;
    private JCheckBox gaussianCheck;
    private JTextField sigmaField;

    public DenoisePanel() {
        this(new WorkingSet(), SptLogger.NO_OP);
    }

    public DenoisePanel(WorkingSet workingSet, SptLogger logger) {
        this.workingSet = workingSet == null ? new WorkingSet() : workingSet;
        this.logger = logger == null ? SptLogger.NO_OP : logger;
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
        mainPanel.add(buildPresetPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildRollingBallPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildGaussianPanel());
        mainPanel.add(Box.createVerticalStrut(6));

        JButton denoiseButton = new JButton("DENOISE");
        denoiseButton.addActionListener(e -> applyDenoise(denoiseButton));
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(denoiseButton);
        mainPanel.add(buttonPanel);

        add(mainPanel, BorderLayout.CENTER);
    }

    private JPanel buildSourcePanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Input Image"));

        sourceLabel = new JLabel("No file selected");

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

    private JPanel buildPresetPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setBorder(BorderFactory.createTitledBorder("Preset"));
        presetCombo = new JComboBox<>(new String[]{
                "Default", "Light Denoise", "Strong Denoise"});
        presetCombo.addActionListener(e -> applyPreset());
        panel.add(presetCombo);
        return panel;
    }

    private JPanel buildRollingBallPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Rolling Ball Background"));

        rollingBallCheck = new JCheckBox("Enable", true);
        radiusField = new JTextField("50");
        lightBackgroundCheck = new JCheckBox("Light background", false);
        paraboloidCheck = new JCheckBox("Sliding paraboloid", false);

        panel.add(rollingBallCheck);
        panel.add(new JLabel(""));
        panel.add(new JLabel("Radius (px)"));
        panel.add(radiusField);
        panel.add(new JLabel("Light background"));
        panel.add(lightBackgroundCheck);
        panel.add(new JLabel("Use paraboloid"));
        panel.add(paraboloidCheck);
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

    private void applyPreset() {
        String preset = String.valueOf(presetCombo.getSelectedItem());
        if ("Light Denoise".equals(preset)) {
            rollingBallCheck.setSelected(true);
            radiusField.setText("20");
            gaussianCheck.setSelected(true);
            sigmaField.setText("0.6");
        } else if ("Strong Denoise".equals(preset)) {
            rollingBallCheck.setSelected(true);
            radiusField.setText("80");
            gaussianCheck.setSelected(true);
            sigmaField.setText("1.5");
        } else {
            rollingBallCheck.setSelected(true);
            radiusField.setText("50");
            gaussianCheck.setSelected(true);
            sigmaField.setText("1.0");
        }
        logger.log("Denoise preset: " + preset);
    }

    private void selectFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select image file");
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath().toAbsolutePath();
        ImagePlus opened = new Opener().openImage(path.toString());
        if (opened == null) {
            logger.log("ERROR: Could not open " + path);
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
            logger.log("ERROR: Could not open " + path);
            return;
        }
        setInput(path, opened);
    }

    private void setInput(Path path, ImagePlus image) {
        this.inputPath = path;
        this.inputImage = image;
        sourceLabel.setText(describe(image));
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
                    .lightBackground(lightBackgroundCheck.isSelected())
                    .useParaboloid(paraboloidCheck.isSelected())
                    .gaussian(gaussianCheck.isSelected())
                    .sigma(Double.parseDouble(sigmaField.getText().trim()))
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
                () -> DenoiseService.run(inputImage, config, outputDir, logger,
                        workingSet.runId()),
                result -> onFinished(result));
    }

    private void onFinished(DenoiseResult result) {
        workingSet.setDenoisedTiff(result.outputPath);
        result.image.show();
        logger.log("Denoise output registered in Working Set: "
                + result.outputPath);
    }

    private String describe(ImagePlus imp) {
        String title = imp.getTitle();
        if (title.length() > 24) {
            title = title.substring(0, 21) + "...";
        }
        return title + "  [" + imp.getStack().getSize() + " frames]";
    }
}
