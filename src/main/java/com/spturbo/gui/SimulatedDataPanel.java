package com.spturbo.gui;

import com.spturbo.api.ProgressHandle;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;
import com.spturbo.api.WorkingSet;
import com.spturbo.model.FrameProgressSink;
import com.spturbo.model.MotionModel;
import com.spturbo.model.NoiseModel;
import com.spturbo.model.PsfShape;
import com.spturbo.model.SimulationConfig;
import com.spturbo.model.SimulationEngine;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.SimulationSweeper;
import com.spturbo.model.TrajectoryExporter;

import ij.io.FileSaver;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/**
 * 模拟数据生成面板。
 *
 * <p>基本参数与高级物理参数分组显示；支持单档生成、单帧预览与批量梯度扫描。
 * 所有计算委托给 model 层纯函数，GUI 只做参数收集与结果展示。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public class SimulatedDataPanel extends JPanel {

    private static final String PREFS_OUTPUT_DIR = "simulated.outputDir";

    private final WorkingSet workingSet;
    private final SptLogger logger;
    private final ProgressHandle progress;
    private JButton simulateButton;

    // ---- 基本参数 ----
    private JComboBox<String> resolutionCombo;
    private JTextField particleCountField;
    private JTextField framesField;
    private JTextField pixelSizeField;
    private JTextField snrField;
    private JTextField locErrorField;
    private JTextField fpsField;
    private JTextField brownianDField;
    private JCheckBox randomizeDCheckBox;
    private JTextField seedField;
    private JTextField outputDirField;

    // ---- 高级物理参数 ----
    private JComboBox<String> psfShapeCombo;
    private JTextField anisotropyRatioField;
    private JTextField anisotropyAngleField;
    private JTextField psfSigmaMinField;
    private JTextField psfSigmaMaxField;
    private JTextField brightnessMinField;
    private JTextField brightnessMaxField;
    private JTextField blinkOnRateMinField;
    private JTextField blinkOnRateMaxField;
    private JTextField blinkOffRateMinField;
    private JTextField blinkOffRateMaxField;
    private JComboBox<String> noiseModelCombo;
    private JTextField backgroundLevelField;
    private JTextField driftXField;
    private JTextField driftYField;
    private JTextField photobleachingField;
    private JTextField outOfFocusFractionField;
    private JTextField stateSwitchRateField;
    private JCheckBox ctrwHoldCheckBox;

    // ---- 批量扫描 ----
    private JComboBox<String> sweepParamCombo;
    private JTextField sweepStartField;
    private JTextField sweepEndField;
    private JTextField sweepStepsField;

    private final List<JCheckBox> modelCheckBoxes = new ArrayList<>();

    public SimulatedDataPanel() {
        this(new WorkingSet(), SptLogger.NO_OP, null);
    }

    public SimulatedDataPanel(WorkingSet workingSet, SptLogger logger) {
        this(workingSet, logger, null);
    }

    public SimulatedDataPanel(WorkingSet workingSet, SptLogger logger,
            ProgressHandle progress) {
        this.workingSet = workingSet == null ? new WorkingSet() : workingSet;
        this.logger = logger == null ? SptLogger.NO_OP : logger;
        this.progress = progress;
        buildUi();
    }

    private void buildUi() {
        setLayout(new BorderLayout(6, 6));
        setBorder(BorderFactory.createTitledBorder("Simulated Data"));

        JPanel formPanel = new JPanel();
        formPanel.setLayout(new BoxLayout(formPanel, BoxLayout.Y_AXIS));
        formPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        formPanel.add(buildBasicPanel());
        formPanel.add(Box.createVerticalStrut(6));
        formPanel.add(buildAdvancedPanel());
        formPanel.add(Box.createVerticalStrut(6));
        formPanel.add(buildMotionPanel());
        formPanel.add(Box.createVerticalStrut(6));
        formPanel.add(buildSweepPanel());

        JScrollPane scrollPane = new JScrollPane(formPanel);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        add(scrollPane, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton previewButton = new JButton("Preview 1 Frame");
        previewButton.addActionListener(e -> applyPreview());
        buttonPanel.add(previewButton);
        JButton sweepButton = new JButton("BATCH SWEEP");
        sweepButton.addActionListener(e -> applySweep());
        buttonPanel.add(sweepButton);
        simulateButton = new JButton("SIMULATE");
        simulateButton.addActionListener(e -> applySimulation());
        buttonPanel.add(simulateButton);
        add(buttonPanel, BorderLayout.SOUTH);
    }

    private JPanel buildBasicPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder("Basic Parameters"));
        panel.setAlignmentX(CENTER_ALIGNMENT);
        GridBagConstraints gbc = baseConstraints();

        resolutionCombo = new JComboBox<>(new String[]{
                "256x256", "512x512", "1024x1024", "2048x2048"});
        addRow(panel, gbc, 0, "Resolution", resolutionCombo, false);

        particleCountField = compactField("50");
        addRow(panel, gbc, 1, "Particle Number", particleCountField, false);
        framesField = compactField("50");
        addRow(panel, gbc, 2, "Frames", framesField, false);
        pixelSizeField = compactField("0.1");
        addRow(panel, gbc, 3, "Pixel Size (µm/pixel)", pixelSizeField, false);
        snrField = compactField("10");
        addRow(panel, gbc, 4, "SNR", snrField, false);
        locErrorField = compactField("0.01");
        addRow(panel, gbc, 5, "Localization Error (µm)", locErrorField, false);
        fpsField = compactField("100");
        addRow(panel, gbc, 6, "Frame Rate (fps)", fpsField, false);

        brownianDField = compactField("1.0");
        brownianDField.setEnabled(false);
        addRow(panel, gbc, 7, "Brownian D (µm²/s)", brownianDField, false);
        randomizeDCheckBox = new JCheckBox("", true);
        randomizeDCheckBox.addActionListener(e ->
                brownianDField.setEnabled(!randomizeDCheckBox.isSelected()));
        addRow(panel, gbc, 8, "Randomize D", randomizeDCheckBox, false);

        seedField = compactField("");
        addRow(panel, gbc, 9, "Seed (optional)", seedField, false);

        JPanel outputPanel = new JPanel(new BorderLayout(4, 0));
        outputDirField = new JTextField(loadOutputDirectory().toString(), 24);
        JButton browseButton = new JButton("Browse...");
        browseButton.addActionListener(e -> chooseOutputDirectory());
        outputPanel.add(outputDirField, BorderLayout.CENTER);
        outputPanel.add(browseButton, BorderLayout.EAST);
        addRow(panel, gbc, 10, "Output Directory", outputPanel, true);
        return panel;
    }

    private JPanel buildAdvancedPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder(
                "Advanced Imaging Physics"));
        panel.setAlignmentX(CENTER_ALIGNMENT);
        GridBagConstraints gbc = baseConstraints();
        int row = 0;

        psfShapeCombo = new JComboBox<>(new String[]{
                PsfShape.GAUSSIAN.label, PsfShape.ANISOTROPIC.label});
        addRow(panel, gbc, row++, "PSF Shape", psfShapeCombo, false);
        anisotropyRatioField = compactField("1.0");
        addRow(panel, gbc, row++, "Anisotropy Ratio", anisotropyRatioField, false);
        anisotropyAngleField = compactField("0");
        addRow(panel, gbc, row++, "Anisotropy Angle (deg)",
                anisotropyAngleField, false);
        psfSigmaMinField = compactField("1.0");
        addRow(panel, gbc, row++, "PSF Sigma Min (px)", psfSigmaMinField, false);
        psfSigmaMaxField = compactField("2.5");
        addRow(panel, gbc, row++, "PSF Sigma Max (px)", psfSigmaMaxField, false);
        brightnessMinField = compactField("0.3");
        addRow(panel, gbc, row++, "Brightness Min", brightnessMinField, false);
        brightnessMaxField = compactField("2.0");
        addRow(panel, gbc, row++, "Brightness Max", brightnessMaxField, false);
        blinkOnRateMinField = compactField("5");
        addRow(panel, gbc, row++, "Blink On Rate Min (1/s)",
                blinkOnRateMinField, false);
        blinkOnRateMaxField = compactField("50");
        addRow(panel, gbc, row++, "Blink On Rate Max (1/s)",
                blinkOnRateMaxField, false);
        blinkOffRateMinField = compactField("5");
        addRow(panel, gbc, row++, "Blink Off Rate Min (1/s)",
                blinkOffRateMinField, false);
        blinkOffRateMaxField = compactField("50");
        addRow(panel, gbc, row++, "Blink Off Rate Max (1/s)",
                blinkOffRateMaxField, false);
        noiseModelCombo = new JComboBox<>(new String[]{
                NoiseModel.GAUSSIAN.label, NoiseModel.POISSON_GAUSSIAN.label});
        addRow(panel, gbc, row++, "Noise Model", noiseModelCombo, false);
        backgroundLevelField = compactField("0");
        addRow(panel, gbc, row++, "Background (ADU)", backgroundLevelField, false);
        driftXField = compactField("0");
        addRow(panel, gbc, row++, "Drift X (px/frame)", driftXField, false);
        driftYField = compactField("0");
        addRow(panel, gbc, row++, "Drift Y (px/frame)", driftYField, false);
        photobleachingField = compactField("0");
        addRow(panel, gbc, row++, "Photobleaching (per frame)",
                photobleachingField, false);
        outOfFocusFractionField = compactField("0");
        addRow(panel, gbc, row++, "Out-of-focus Fraction",
                outOfFocusFractionField, false);
        stateSwitchRateField = compactField("0.05");
        addRow(panel, gbc, row++, "State Switch Rate", stateSwitchRateField, false);
        ctrwHoldCheckBox = new JCheckBox("", false);
        addRow(panel, gbc, row++, "CTRW Hold During Wait",
                ctrwHoldCheckBox, false);
        return panel;
    }

    private JPanel buildMotionPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 4, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Motion Combination"));
        panel.setAlignmentX(CENTER_ALIGNMENT);
        for (MotionModel model : MotionModel.values()) {
            JCheckBox cb = new JCheckBox(model.label,
                    model == MotionModel.BROWNIAN);
            modelCheckBoxes.add(cb);
            panel.add(cb);
        }
        return panel;
    }

    private JPanel buildSweepPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder("Batch Sweep"));
        panel.setAlignmentX(CENTER_ALIGNMENT);
        GridBagConstraints gbc = baseConstraints();
        String[] labels = new String[SimulationSweeper.Parameter.values().length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = SimulationSweeper.Parameter.values()[i].label;
        }
        sweepParamCombo = new JComboBox<>(labels);
        addRow(panel, gbc, 0, "Sweep Parameter", sweepParamCombo, false);
        sweepStartField = compactField("1");
        addRow(panel, gbc, 1, "Start", sweepStartField, false);
        sweepEndField = compactField("10");
        addRow(panel, gbc, 2, "End", sweepEndField, false);
        sweepStepsField = compactField("4");
        addRow(panel, gbc, 3, "Steps", sweepStepsField, false);
        return panel;
    }

    private GridBagConstraints baseConstraints() {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(2, 4, 2, 8);
        gbc.anchor = GridBagConstraints.LINE_START;
        return gbc;
    }

    private void addRow(JPanel panel, GridBagConstraints gbc, int row,
            String labelText, JComponent field, boolean growField) {
        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        panel.add(new JLabel(labelText), gbc);

        gbc.gridx = 1;
        gbc.weightx = growField ? 1.0 : 0.0;
        gbc.fill = growField
                ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        panel.add(field, gbc);
    }

    private JTextField compactField(String value) {
        return new JTextField(value, 10);
    }

    // ==================== 核心流程 ====================

    private void applySimulation() {
        TaskRunner.run(this, simulateButton, logger, "Simulated Data", progress,
                this::generateSimulatedDataCore,
                summary -> JOptionPane.showMessageDialog(this, summary,
                        "Done", JOptionPane.INFORMATION_MESSAGE));
    }

    private void applyPreview() {
        TaskRunner.run(this, null, logger, "Preview", progress,
                sink -> {
                    SimulationConfig config = fullyConfiguredConfig();
                    config.frames = 1;
                    config.particleCount = Math.min(config.particleCount, 5);
                    SimulationEngine.Result result =
                            SimulationEngine.generate(config, sink, null);
                    if (result.image != null) {
                        result.image.show();
                    }
                    return "Preview rendered: " + config.particleCount
                            + " particles, 1 frame.";
                },
                summary -> JOptionPane.showMessageDialog(this, summary,
                        "Preview", JOptionPane.INFORMATION_MESSAGE));
    }

    private void applySweep() {
        TaskRunner.run(this, null, logger, "Batch Sweep", progress,
                sink -> {
                    SimulationConfig config = fullyConfiguredConfig();
                    SimulationSweeper.Parameter parameter =
                            selectedSweepParameter();
                    double start = Double.parseDouble(sweepStartField.getText().trim());
                    double end = Double.parseDouble(sweepEndField.getText().trim());
                    int steps = Integer.parseInt(sweepStepsField.getText().trim());
                    long seed = config.seed == null
                            ? System.currentTimeMillis() : config.seed.longValue();
                    SimulationSweeper.Result result = SimulationSweeper.sweep(
                            config, parameter, start, end, steps, seed,
                            outputDirectory(), sink);
                    return "Batch sweep done: " + result.entries.size()
                            + " datasets\nManifest: " + result.manifest
                            + "\nParameter: " + parameter.label;
                },
                summary -> JOptionPane.showMessageDialog(this, summary,
                        "Batch Sweep", JOptionPane.INFORMATION_MESSAGE));
    }

    private String generateSimulatedDataCore(ProgressSink sink) throws Exception {
        ProgressSink out = sink == null ? (percent, message) -> { } : sink;
        SimulationConfig config = fullyConfiguredConfig();

        int nParticles = config.particleCount;
        int nModels = config.selectedModels.size();
        out.publish(5, "Simulation started: particles=" + nParticles
                + " frames=" + config.frames + " models=" + nModels
                + " fps=" + config.fps + " seed=" + config.seed);

        FrameProgressSink frameSink = (frame, total) -> {
            int percent = 85 + (int) (10.0 * frame / total);
            out.publish(percent,
                    "Rendering image stack: frame " + frame + " of " + total);
        };
        SimulationEngine.Result result = SimulationEngine.generate(
                config, out, frameSink);

        Path baseDir = outputDirectory();
        String runId = SimulationOutputPaths.uniqueRunId(
                baseDir, LocalDateTime.now());
        out.publish(96, "Run ID: " + runId);

        Path tiffPath = baseDir.resolve(
                SimulationOutputPaths.simulationTiffName(runId));
        if (!new FileSaver(result.image).saveAsTiff(tiffPath.toString())) {
            throw new IOException("Failed to save TIFF: " + tiffPath);
        }
        out.publish(98, "TIFF saved.");

        Path csvPath = baseDir.resolve(
                SimulationOutputPaths.simulationCsvName(runId));
        TrajectoryExporter.saveCsv(result.groundTruth, csvPath);
        out.publish(99, "Ground truth CSV saved.");

        saveOutputPreference(baseDir);
        workingSet.setRunId(runId);
        workingSet.setSource(SimulationOutputPaths.simulationSourceBase(runId));
        workingSet.setSimulatedTiff(tiffPath);
        workingSet.setGroundTruth(csvPath);
        out.publish(100, "Simulation output registered in Working Set.");

        return "Simulated data saved:\n"
                + "  Run ID → " + runId + "\n"
                + "  TIFF → " + tiffPath + "\n"
                + "  Ground Truth → " + csvPath + "\n"
                + "Particles: " + nParticles
                + "  Models: " + nModels
                + "  Frames: " + config.frames;
    }

    /** 收集全部参数并选中模型，供三种操作共用。 */
    private SimulationConfig fullyConfiguredConfig() {
        SimulationConfig c = buildConfig();
        c.seed = parseSeed(seedField.getText().trim());

        List<MotionModel> selectedModels = new ArrayList<>();
        for (int i = 0; i < modelCheckBoxes.size(); i++) {
            if (modelCheckBoxes.get(i).isSelected()) {
                selectedModels.add(MotionModel.values()[i]);
            }
        }
        c.selectedModels = selectedModels;
        c.validate();
        return c;
    }

    private SimulationSweeper.Parameter selectedSweepParameter() {
        String label = (String) sweepParamCombo.getSelectedItem();
        for (SimulationSweeper.Parameter p
                : SimulationSweeper.Parameter.values()) {
            if (p.label.equals(label)) {
                return p;
            }
        }
        throw new IllegalArgumentException("Unknown sweep parameter: " + label);
    }

    private Long parseSeed(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Seed must be a whole number.");
        }
    }

    private Path outputDirectory() throws IOException {
        String text = outputDirField.getText().trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("Output directory is required.");
        }
        Path dir = Paths.get(text);
        Files.createDirectories(dir);
        return dir;
    }

    private void saveOutputPreference(Path baseDir) {
        Preferences.userNodeForPackage(SimulatedDataPanel.class)
                .put(PREFS_OUTPUT_DIR,
                        SimulationOutputPaths.toPreferenceValue(
                                desktopDirectory(), baseDir));
    }

    private Path desktopDirectory() {
        return SimulationOutputPaths.resolveDesktopDirectory();
    }

    private Path loadOutputDirectory() {
        Path desktop = desktopDirectory();
        String saved = Preferences.userNodeForPackage(SimulatedDataPanel.class)
                .get(PREFS_OUTPUT_DIR, null);
        if (saved != null && !saved.trim().isEmpty()) {
            Path stored = Paths.get(saved.trim());
            Path configured = SimulationOutputPaths.fromPreferenceValue(
                    desktop, saved.trim());
            configured = SimulationOutputPaths.normalizePreferencePath(
                    desktop, configured);
            if (!stored.isAbsolute() || Files.isDirectory(configured)) {
                return configured;
            }
        }
        return SimulationOutputPaths.defaultDirectory();
    }

    private void chooseOutputDirectory() {
        JFileChooser chooser = new JFileChooser(outputDirField.getText().trim());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            outputDirField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private SimulationConfig buildConfig() {
        SimulationConfig c = new SimulationConfig();

        c.resolution = Integer.parseInt(
                ((String) resolutionCombo.getSelectedItem()).split("x")[0]);
        c.particleCount = Integer.parseInt(particleCountField.getText().trim());
        c.frames = Integer.parseInt(framesField.getText().trim());
        double pixelSizeUm = Double.parseDouble(pixelSizeField.getText().trim());
        if (!(pixelSizeUm > 0.0)) {
            throw new IllegalArgumentException("Pixel size must be > 0 µm/pixel.");
        }
        c.pixelSize = pixelSizeUm * 1000.0;
        c.snr = Double.parseDouble(snrField.getText().trim());

        double locErrorUm = Double.parseDouble(locErrorField.getText().trim());
        if (!(locErrorUm >= 0.0)) {
            throw new IllegalArgumentException("Localization error must be >= 0 µm.");
        }
        c.locError = locErrorUm * 1000.0;
        c.setFps(Double.parseDouble(fpsField.getText().trim()));
        c.randomizeD = randomizeDCheckBox.isSelected();
        c.brownianD = Double.parseDouble(brownianDField.getText().trim());
        if (!c.randomizeD && !(c.brownianD > 0.0)) {
            throw new IllegalArgumentException("Brownian D must be > 0.");
        }

        String shape = (String) psfShapeCombo.getSelectedItem();
        for (PsfShape s : PsfShape.values()) {
            if (s.label.equals(shape)) {
                c.psfShape = s;
            }
        }
        c.anisotropyRatio = Double.parseDouble(anisotropyRatioField.getText().trim());
        c.anisotropyAngleDeg = Double.parseDouble(anisotropyAngleField.getText().trim());
        c.psfSigmaMin = Double.parseDouble(psfSigmaMinField.getText().trim());
        c.psfSigmaMax = Double.parseDouble(psfSigmaMaxField.getText().trim());
        c.brightnessMin = Double.parseDouble(brightnessMinField.getText().trim());
        c.brightnessMax = Double.parseDouble(brightnessMaxField.getText().trim());
        c.blinkOnRateMin = Double.parseDouble(blinkOnRateMinField.getText().trim());
        c.blinkOnRateMax = Double.parseDouble(blinkOnRateMaxField.getText().trim());
        c.blinkOffRateMin = Double.parseDouble(blinkOffRateMinField.getText().trim());
        c.blinkOffRateMax = Double.parseDouble(blinkOffRateMaxField.getText().trim());

        String noise = (String) noiseModelCombo.getSelectedItem();
        for (NoiseModel n : NoiseModel.values()) {
            if (n.label.equals(noise)) {
                c.noiseModel = n;
            }
        }
        c.backgroundLevel = Double.parseDouble(backgroundLevelField.getText().trim());
        c.driftXPxPerFrame = Double.parseDouble(driftXField.getText().trim());
        c.driftYPxPerFrame = Double.parseDouble(driftYField.getText().trim());
        c.photobleaching = Double.parseDouble(photobleachingField.getText().trim());
        c.outOfFocusFraction = Double.parseDouble(
                outOfFocusFractionField.getText().trim());
        c.stateSwitchRate = Double.parseDouble(stateSwitchRateField.getText().trim());
        c.ctrwHoldDuringWait = ctrwHoldCheckBox.isSelected();
        return c;
    }
}
