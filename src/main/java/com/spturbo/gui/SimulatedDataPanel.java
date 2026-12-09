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
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * 模拟数据生成面板。
 *
 * <p>顶层分为 Generate / Batch Sweep / Presets 三个标签页；Generate 页
 * 再按 Basic / Imaging Physics / Motion Models 分组。参数按模型联动启用，
 * 顶部摘要实时显示派生值。所有计算委托给 model 层纯函数。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public class SimulatedDataPanel extends JPanel {

    private static final String PREFS_OUTPUT_DIR = "simulated.outputDir";

    private final WorkingSet workingSet;
    private final SptLogger logger;
    private final ProgressHandle progress;
    private JTabbedPane mainTabs;

    private JButton simulateButton;
    private JLabel summaryLabel;

    // ---- 场景预设 ----
    private JComboBox<String> presetCombo;
    private JTextField seedField;

    // ---- Basic ----
    private JComboBox<String> resolutionCombo;
    private JTextField particleCountField;
    private JTextField framesField;
    private JTextField pixelSizeField;
    private JTextField snrField;
    private JTextField locErrorField;
    private JTextField fpsField;
    private JTextField brownianDField;
    private JCheckBox randomizeDCheckBox;
    private JTextField outputDirField;

    // ---- Imaging Physics ----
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

    // ---- Motion Models ----
    private JTextField stateSwitchRateField;
    private JCheckBox ctrwHoldCheckBox;
    private final List<JCheckBox> modelCheckBoxes = new ArrayList<>();

    // ---- Batch Sweep ----
    private JComboBox<String> sweepParamCombo;
    private JTextField sweepStartField;
    private JTextField sweepEndField;
    private JTextField sweepStepsField;
    private JTextField sweepSeedField;

    // ---- 二级 Tab 引用（用于联动刷新） ----
    private JTabbedPane subTabs;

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
        applyPreset(Preset.STANDARD);
        refresh();
    }

    // ==================== UI 构建 ====================

    private void buildUi() {
        setLayout(new BorderLayout(6, 6));
        setBorder(BorderFactory.createTitledBorder("Simulated Data"));

        mainTabs = new JTabbedPane();
        mainTabs.addTab("Generate", buildGenerateTab());
        mainTabs.addTab("Batch Sweep", buildSweepTab());
        mainTabs.addTab("Presets", buildPresetsTab());
        add(mainTabs, BorderLayout.CENTER);
    }

    private JPanel buildGenerateTab() {
        JPanel tab = new JPanel(new BorderLayout(6, 6));

        JPanel topPanel = new JPanel(new GridBagLayout());
        topPanel.setBorder(new EmptyBorder(4, 4, 4, 4));
        GridBagConstraints gbc = baseConstraints();

        presetCombo = new JComboBox<>(new String[]{
                Preset.IDEAL.label, Preset.STANDARD.label,
                Preset.CHALLENGING.label, Preset.REALISTIC.label});
        presetCombo.addActionListener(e -> applyPreset(
                Preset.fromLabel((String) presetCombo.getSelectedItem())));
        addRow(topPanel, gbc, 0, "Scenario Preset", presetCombo, false);

        seedField = compactField("");
        attachRefresh(seedField);
        addRow(topPanel, gbc, 1, "Seed (optional)", seedField, false);

        summaryLabel = new JLabel(" ");
        summaryLabel.setBorder(new EmptyBorder(4, 4, 4, 4));
        addRow(topPanel, gbc, 2, "Summary", summaryLabel, true);

        tab.add(topPanel, BorderLayout.NORTH);

        subTabs = new JTabbedPane();
        subTabs.addTab("Basic", inScrollPane(buildBasicPanel()));
        subTabs.addTab("Imaging Physics", inScrollPane(buildImagingPanel()));
        subTabs.addTab("Motion Models", inScrollPane(buildMotionPanel()));
        tab.add(subTabs, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton previewButton = new JButton("Preview 1 Frame");
        previewButton.addActionListener(e -> applyPreview());
        buttons.add(previewButton);
        simulateButton = new JButton("SIMULATE");
        simulateButton.addActionListener(e -> applySimulation());
        buttons.add(simulateButton);
        tab.add(buttons, BorderLayout.SOUTH);
        return tab;
    }

    private JScrollPane inScrollPane(JPanel panel) {
        JScrollPane scroll = new JScrollPane(panel);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setVerticalScrollBarPolicy(
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        return scroll;
    }

    private JPanel buildBasicPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(new EmptyBorder(6, 6, 6, 6));
        GridBagConstraints gbc = baseConstraints();
        int row = 0;

        resolutionCombo = new JComboBox<>(new String[]{
                "256x256", "512x512", "1024x1024", "2048x2048"});
        resolutionCombo.addActionListener(e -> refresh());
        addRow(panel, gbc, row++, "Resolution", resolutionCombo, false);

        particleCountField = compactField("50");
        framesField = compactField("50");
        pixelSizeField = compactField("0.1");
        snrField = compactField("10");
        locErrorField = compactField("0.01");
        fpsField = compactField("100");
        attachRefresh(particleCountField, framesField, pixelSizeField,
                snrField, locErrorField, fpsField);

        addRow(panel, gbc, row++, "Particle Number", particleCountField, false);
        addRow(panel, gbc, row++, "Frames", framesField, false);
        addRow(panel, gbc, row++, "Pixel Size (µm/pixel)", pixelSizeField, false);
        addRow(panel, gbc, row++, "SNR", snrField, false);
        addRow(panel, gbc, row++, "Localization Error (µm)", locErrorField, false);
        addRow(panel, gbc, row++, "Frame Rate (fps)", fpsField, false);

        brownianDField = compactField("1.0");
        randomizeDCheckBox = new JCheckBox("", true);
        randomizeDCheckBox.addActionListener(e -> refresh());
        addRow(panel, gbc, row++, "Brownian D (µm²/s)", brownianDField, false);
        addRow(panel, gbc, row++, "Randomize D", randomizeDCheckBox, false);

        JPanel outputPanel = new JPanel(new BorderLayout(4, 0));
        outputDirField = new JTextField(loadOutputDirectory().toString(), 20);
        JButton browseButton = new JButton("Browse...");
        browseButton.addActionListener(e -> chooseOutputDirectory());
        outputPanel.add(outputDirField, BorderLayout.CENTER);
        outputPanel.add(browseButton, BorderLayout.EAST);
        addRow(panel, gbc, row++, "Output Directory", outputPanel, true);

        panel.add(Box.createVerticalStrut(4), gbc);
        return panel;
    }

    private JPanel buildImagingPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(new EmptyBorder(6, 6, 6, 6));
        GridBagConstraints gbc = baseConstraints();
        int row = 0;

        psfShapeCombo = new JComboBox<>(new String[]{
                PsfShape.GAUSSIAN.label, PsfShape.ANISOTROPIC.label});
        psfShapeCombo.addActionListener(e -> refresh());
        addRow(panel, gbc, row++, "PSF Shape", psfShapeCombo, false);

        anisotropyRatioField = compactField("1.0");
        anisotropyAngleField = compactField("0");
        psfSigmaMinField = compactField("1.0");
        psfSigmaMaxField = compactField("2.5");
        brightnessMinField = compactField("0.3");
        brightnessMaxField = compactField("2.0");
        blinkOnRateMinField = compactField("5");
        blinkOnRateMaxField = compactField("50");
        blinkOffRateMinField = compactField("5");
        blinkOffRateMaxField = compactField("50");
        backgroundLevelField = compactField("0");
        driftXField = compactField("0");
        driftYField = compactField("0");
        photobleachingField = compactField("0");
        outOfFocusFractionField = compactField("0");
        attachRefresh(anisotropyRatioField, anisotropyAngleField,
                psfSigmaMinField, psfSigmaMaxField,
                brightnessMinField, brightnessMaxField,
                blinkOnRateMinField, blinkOnRateMaxField,
                blinkOffRateMinField, blinkOffRateMaxField,
                backgroundLevelField, driftXField, driftYField,
                photobleachingField, outOfFocusFractionField);

        addRow(panel, gbc, row++, "Anisotropy Ratio", anisotropyRatioField, false);
        addRow(panel, gbc, row++, "Anisotropy Angle (deg)", anisotropyAngleField, false);
        addRow(panel, gbc, row++, "PSF Sigma Min (px)", psfSigmaMinField, false);
        addRow(panel, gbc, row++, "PSF Sigma Max (px)", psfSigmaMaxField, false);
        addRow(panel, gbc, row++, "Brightness Min", brightnessMinField, false);
        addRow(panel, gbc, row++, "Brightness Max", brightnessMaxField, false);
        addRow(panel, gbc, row++, "Blink On Rate Min (1/s)", blinkOnRateMinField, false);
        addRow(panel, gbc, row++, "Blink On Rate Max (1/s)", blinkOnRateMaxField, false);
        addRow(panel, gbc, row++, "Blink Off Rate Min (1/s)", blinkOffRateMinField, false);
        addRow(panel, gbc, row++, "Blink Off Rate Max (1/s)", blinkOffRateMaxField, false);

        noiseModelCombo = new JComboBox<>(new String[]{
                NoiseModel.GAUSSIAN.label, NoiseModel.POISSON_GAUSSIAN.label});
        noiseModelCombo.addActionListener(e -> refresh());
        addRow(panel, gbc, row++, "Noise Model", noiseModelCombo, false);
        addRow(panel, gbc, row++, "Background (ADU)", backgroundLevelField, false);
        addRow(panel, gbc, row++, "Drift X (px/frame)", driftXField, false);
        addRow(panel, gbc, row++, "Drift Y (px/frame)", driftYField, false);
        addRow(panel, gbc, row++, "Photobleaching (per frame)",
                photobleachingField, false);
        addRow(panel, gbc, row++, "Out-of-focus Fraction",
                outOfFocusFractionField, false);
        panel.add(Box.createVerticalStrut(4), gbc);
        return panel;
    }

    private JPanel buildMotionPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(new EmptyBorder(6, 6, 6, 6));
        GridBagConstraints gbc = baseConstraints();
        int row = 0;

        JPanel checkPanel = new JPanel(new GridLayout(0, 3, 4, 2));
        for (int i = 0; i < MotionModel.values().length; i++) {
            MotionModel model = MotionModel.values()[i];
            JCheckBox cb = new JCheckBox(model.label,
                    model == MotionModel.BROWNIAN);
            cb.addActionListener(e -> refresh());
            modelCheckBoxes.add(cb);
            checkPanel.add(cb);
        }
        gbc.gridx = 0;
        gbc.gridy = row++;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(checkPanel, gbc);
        gbc.gridwidth = 1;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;

        stateSwitchRateField = compactField("0.05");
        ctrwHoldCheckBox = new JCheckBox("", true);
        ctrwHoldCheckBox.addActionListener(e -> refresh());
        attachRefresh(stateSwitchRateField);
        addRow(panel, gbc, row++, "State Switch Rate", stateSwitchRateField, false);
        addRow(panel, gbc, row++, "CTRW Hold During Wait", ctrwHoldCheckBox, false);
        panel.add(Box.createVerticalStrut(4), gbc);
        return panel;
    }

    private JPanel buildSweepTab() {
        JPanel tab = new JPanel(new BorderLayout(6, 6));
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));
        GridBagConstraints gbc = baseConstraints();
        int row = 0;

        String[] labels = new String[SimulationSweeper.Parameter.values().length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = SimulationSweeper.Parameter.values()[i].label;
        }
        sweepParamCombo = new JComboBox<>(labels);
        sweepStartField = compactField("1");
        sweepEndField = compactField("10");
        sweepStepsField = compactField("4");
        sweepSeedField = compactField("");

        addRow(panel, gbc, row++, "Sweep Parameter", sweepParamCombo, false);
        addRow(panel, gbc, row++, "Start", sweepStartField, false);
        addRow(panel, gbc, row++, "End", sweepEndField, false);
        addRow(panel, gbc, row++, "Steps", sweepStepsField, false);
        addRow(panel, gbc, row++, "Base Seed (optional)", sweepSeedField, false);

        JTextArea hint = new JTextArea(
                "Each step uses seed = base seed + step index.\n"
                + "All parameters come from the Generate tab. "
                + "Each step writes its own TIFF, Ground Truth CSV, "
                + "and a shared manifest.", 3, 40);
        hint.setEditable(false);
        hint.setLineWrap(true);
        hint.setWrapStyleWord(true);
        hint.setBackground(panel.getBackground());
        gbc.gridx = 0;
        gbc.gridy = row++;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(hint, gbc);

        tab.add(new JScrollPane(panel), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton sweepButton = new JButton("BATCH SWEEP");
        sweepButton.addActionListener(e -> applySweep());
        buttons.add(sweepButton);
        tab.add(buttons, BorderLayout.SOUTH);
        return tab;
    }

    private JPanel buildPresetsTab() {
        JPanel panel = new JPanel(new BorderLayout());
        JTextArea text = new JTextArea(
                "Scenario Presets\n\n"
                + "Ideal\n"
                + "  Static particles, SNR=100, no noise, no drift. "
                + "Use to verify localization accuracy upper bound.\n\n"
                + "Standard\n"
                + "  Default parameters. Brownian + Blinking, moderate SNR. "
                + "Use as the general-purpose starting point.\n\n"
                + "Challenging\n"
                + "  Low SNR, high density, blinking, drift, defocus, "
                + "Poisson+Gaussian noise. Stress test for end-to-end pipeline.\n\n"
                + "Realistic-mimic\n"
                + "  Parameters approximating typical experiments. "
                + "Calibrate against real data before publication.\n\n"
                + "Select a preset on the Generate tab to fill all fields. "
                + "You can still fine-tune any parameter afterwards.", 12, 60);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(text.getFont().deriveFont(12f));
        panel.add(new JScrollPane(text), BorderLayout.CENTER);
        return panel;
    }

    // ==================== 联动与预设 ====================

    private void attachRefresh(JTextField... fields) {
        for (JTextField field : fields) {
            field.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { refresh(); }
                @Override public void removeUpdate(DocumentEvent e) { refresh(); }
                @Override public void changedUpdate(DocumentEvent e) { refresh(); }
            });
        }
    }

    private void refresh() {
        updateEnabledState();
        updateSummary();
    }

    private void updateEnabledState() {
        boolean anisotropic = PsfShape.ANISOTROPIC.label.equals(
                psfShapeCombo.getSelectedItem());
        anisotropyRatioField.setEnabled(anisotropic);
        anisotropyAngleField.setEnabled(anisotropic);

        boolean blinking = isSelected(MotionModel.BLINKING);
        blinkOnRateMinField.setEnabled(blinking);
        blinkOnRateMaxField.setEnabled(blinking);
        blinkOffRateMinField.setEnabled(blinking);
        blinkOffRateMaxField.setEnabled(blinking);

        stateSwitchRateField.setEnabled(isSelected(MotionModel.MULTISTATE));
        ctrwHoldCheckBox.setEnabled(isSelected(MotionModel.CTRW));
        brownianDField.setEnabled(!randomizeDCheckBox.isSelected());
    }

    private void updateSummary() {
        try {
            String res = (String) resolutionCombo.getSelectedItem();
            int n = Integer.parseInt(particleCountField.getText().trim());
            int frames = Integer.parseInt(framesField.getText().trim());
            double fps = Double.parseDouble(fpsField.getText().trim());
            double kOn = Double.parseDouble(blinkOnRateMinField.getText().trim());
            double kOff = Double.parseDouble(blinkOffRateMinField.getText().trim());
            int models = 0;
            for (JCheckBox cb : modelCheckBoxes) {
                if (cb.isSelected()) models++;
            }
            double visibleFraction = kOn / (kOn + kOff);
            summaryLabel.setText(String.format(java.util.Locale.US,
                    "%s · %d particles · %d frames · %d models · dt=%.4fs · "
                    + "blink on≈%.0f%%",
                    res, n, frames, models, 1.0 / fps, visibleFraction * 100.0));
        } catch (Exception e) {
            summaryLabel.setText("Check parameters: " + e.getMessage());
        }
    }

    private boolean isSelected(MotionModel model) {
        int index = model.ordinal();
        return index < modelCheckBoxes.size()
                && modelCheckBoxes.get(index).isSelected();
    }

    private enum Preset {
        IDEAL("Ideal"),
        STANDARD("Standard"),
        CHALLENGING("Challenging"),
        REALISTIC("Realistic-mimic");

        final String label;

        Preset(String label) {
            this.label = label;
        }

        static Preset fromLabel(String label) {
            for (Preset p : values()) {
                if (p.label.equals(label)) return p;
            }
            return STANDARD;
        }
    }

    private void applyPreset(Preset preset) {
        switch (preset) {
            case IDEAL:
                setText(particleCountField, "5");
                setText(framesField, "20");
                setText(snrField, "100");
                setText(locErrorField, "0");
                setText(psfSigmaMinField, "1.5");
                setText(psfSigmaMaxField, "1.5");
                setText(blinkOnRateMinField, "100");
                setText(blinkOnRateMaxField, "100");
                setText(blinkOffRateMinField, "100");
                setText(blinkOffRateMaxField, "100");
                setText(backgroundLevelField, "0");
                setText(driftXField, "0");
                setText(driftYField, "0");
                setText(photobleachingField, "0");
                setText(outOfFocusFractionField, "0");
                psfShapeCombo.setSelectedItem(PsfShape.GAUSSIAN.label);
                noiseModelCombo.setSelectedItem(NoiseModel.GAUSSIAN.label);
                setModels(MotionModel.STATIONARY);
                break;
            case CHALLENGING:
                setText(particleCountField, "100");
                setText(framesField, "80");
                setText(snrField, "3");
                setText(locErrorField, "0.05");
                setText(blinkOnRateMinField, "2");
                setText(blinkOnRateMaxField, "10");
                setText(blinkOffRateMinField, "20");
                setText(blinkOffRateMaxField, "60");
                setText(backgroundLevelField, "200");
                setText(driftXField, "0.2");
                setText(driftYField, "0.1");
                setText(photobleachingField, "0.02");
                setText(outOfFocusFractionField, "0.3");
                noiseModelCombo.setSelectedItem(
                        NoiseModel.POISSON_GAUSSIAN.label);
                setModels(MotionModel.BROWNIAN, MotionModel.BLINKING,
                        MotionModel.CTRW);
                break;
            case REALISTIC:
                setText(particleCountField, "40");
                setText(framesField, "100");
                setText(snrField, "10");
                setText(locErrorField, "0.01");
                setText(backgroundLevelField, "100");
                setText(driftXField, "0.01");
                setText(driftYField, "0.01");
                setText(photobleachingField, "0.005");
                setText(outOfFocusFractionField, "0.1");
                noiseModelCombo.setSelectedItem(NoiseModel.GAUSSIAN.label);
                setModels(MotionModel.BROWNIAN, MotionModel.DIRECTED,
                        MotionModel.BLINKING);
                break;
            case STANDARD:
            default:
                setText(particleCountField, "50");
                setText(framesField, "50");
                setText(snrField, "10");
                setText(locErrorField, "0.01");
                setText(psfSigmaMinField, "1.0");
                setText(psfSigmaMaxField, "2.5");
                setText(blinkOnRateMinField, "5");
                setText(blinkOnRateMaxField, "50");
                setText(blinkOffRateMinField, "5");
                setText(blinkOffRateMaxField, "50");
                setText(backgroundLevelField, "0");
                setText(driftXField, "0");
                setText(driftYField, "0");
                setText(photobleachingField, "0");
                setText(outOfFocusFractionField, "0");
                psfShapeCombo.setSelectedItem(PsfShape.GAUSSIAN.label);
                noiseModelCombo.setSelectedItem(NoiseModel.GAUSSIAN.label);
                setModels(MotionModel.BROWNIAN);
                break;
        }
        refresh();
    }

    private void setModels(MotionModel... models) {
        for (int i = 0; i < modelCheckBoxes.size(); i++) {
            MotionModel model = MotionModel.values()[i];
            boolean selected = false;
            for (MotionModel m : models) {
                if (m == model) selected = true;
            }
            modelCheckBoxes.get(i).setSelected(selected);
        }
    }

    private static void setText(JTextField field, String value) {
        field.setText(value);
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
                    double start = Double.parseDouble(
                            sweepStartField.getText().trim());
                    double end = Double.parseDouble(sweepEndField.getText().trim());
                    int steps = Integer.parseInt(sweepStepsField.getText().trim());
                    Long baseSeed = parseSeed(sweepSeedField.getText().trim());
                    long seed = baseSeed == null
                            ? System.currentTimeMillis() : baseSeed.longValue();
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
            if (s.label.equals(shape)) c.psfShape = s;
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
            if (n.label.equals(noise)) c.noiseModel = n;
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
        gbc.gridwidth = 1;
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
}
