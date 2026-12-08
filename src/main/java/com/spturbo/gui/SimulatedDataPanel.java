package com.spturbo.gui;

import com.spturbo.api.ProgressHandle;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;
import com.spturbo.api.WorkingSet;
import com.spturbo.model.FrameProgressSink;
import com.spturbo.model.ImageGenerator;
import com.spturbo.model.MotionModel;
import com.spturbo.model.ParticleConfig;
import com.spturbo.model.SimulationConfig;
import com.spturbo.model.SimulationOutputPaths;
import com.spturbo.model.TrajectoryExporter;
import com.spturbo.model.TrajectoryGenerator;

import ij.ImagePlus;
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
import java.util.Random;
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
import javax.swing.border.TitledBorder;

/**
 * 模拟数据生成面板（随机参数版）。
 *
 * <p>用户只需指定分辨率、粒子总数、帧数和信噪比等公共参数，
 * 并勾选需要包含的运动模型。后台自动：
 * <ol>
 *   <li>将粒子随机分配给选中的模型；</li>
 *   <li>从预设范围内随机抽取每个粒子的运动参数；</li>
 *   <li>生成多帧 TIFF 图像栈；</li>
 *   <li>将所有粒子的模型分配和真实参数写入 CSV 注释头。</li>
 * </ol></p>
 *
 * @author SPTurbo 开发组
 * @since 1.2.0
 */
public class SimulatedDataPanel extends JPanel {

    /** 共享随机数生成器 */
    private static final Random RAND = new Random();

    /** 上次使用的模拟输出根目录 */
    private static final String PREFS_OUTPUT_DIR = "simulated.outputDir";

    private final WorkingSet workingSet;
    private final SptLogger logger;
    private final ProgressHandle progress;
    private JButton simulateButton;

    // ---- 公共参数控件 ----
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

    // ---- 运动模型复选框 ----
    private final List<JCheckBox> modelCheckBoxes = new ArrayList<>();

    // ==================== 构造函数 ====================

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
        TitledBorder title = BorderFactory.createTitledBorder("Simulated Data");
        setBorder(title);

        JPanel formPanel = new JPanel();
        formPanel.setLayout(new BoxLayout(formPanel, BoxLayout.Y_AXIS));
        formPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        // ---- 公共参数：标签紧贴输入框，不再按半宽拉伸 ----
        JPanel commonPanel = new JPanel(new GridBagLayout());
        commonPanel.setBorder(BorderFactory.createTitledBorder("Simulation Parameters"));
        commonPanel.setAlignmentX(CENTER_ALIGNMENT);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(2, 4, 2, 8);
        gbc.anchor = GridBagConstraints.LINE_START;

        resolutionCombo = new JComboBox<>(new String[]{
                "256x256", "512x512", "1024x1024", "2048x2048"});
        addFormRow(commonPanel, gbc, 0, "Resolution", resolutionCombo, false);

        particleCountField = compactField("50");
        addFormRow(commonPanel, gbc, 1, "Particle Number",
                particleCountField, false);

        framesField = compactField("50");
        addFormRow(commonPanel, gbc, 2, "Frames", framesField, false);

        pixelSizeField = compactField("0.1");
        addFormRow(commonPanel, gbc, 3, "Pixel Size (µm/pixel)",
                pixelSizeField, false);

        snrField = compactField("10");
        addFormRow(commonPanel, gbc, 4, "SNR", snrField, false);

        locErrorField = compactField("0.01");
        addFormRow(commonPanel, gbc, 5, "Localization Error (µm)",
                locErrorField, false);

        fpsField = compactField("100");
        addFormRow(commonPanel, gbc, 6, "Frame Rate (fps)", fpsField, false);

        brownianDField = compactField("1.0");
        brownianDField.setEnabled(false);
        addFormRow(commonPanel, gbc, 7, "Brownian D (μm²/s)",
                brownianDField, false);

        randomizeDCheckBox = new JCheckBox("", true);
        randomizeDCheckBox.addActionListener(e ->
                brownianDField.setEnabled(!randomizeDCheckBox.isSelected()));
        addFormRow(commonPanel, gbc, 8, "Randomize D",
                randomizeDCheckBox, false);

        JPanel outputPanel = new JPanel(new BorderLayout(4, 0));
        outputDirField = new JTextField(loadOutputDirectory().toString(), 24);
        JButton browseButton = new JButton("Browse...");
        browseButton.addActionListener(e -> chooseOutputDirectory());
        outputPanel.add(outputDirField, BorderLayout.CENTER);
        outputPanel.add(browseButton, BorderLayout.EAST);
        addFormRow(commonPanel, gbc, 9, "Output Directory", outputPanel, true);

        formPanel.add(commonPanel);
        formPanel.add(Box.createVerticalStrut(6));

        // ---- 运动模型多选区 ----
        JPanel modelPanel = new JPanel(new GridLayout(0, 4, 4, 2));
        modelPanel.setBorder(BorderFactory.createTitledBorder(
                "Motion Combination"));
        modelPanel.setAlignmentX(CENTER_ALIGNMENT);
        for (MotionModel model : MotionModel.values()) {
            JCheckBox cb = new JCheckBox(model.label,
                    model == MotionModel.BROWNIAN);
            modelCheckBoxes.add(cb);
            modelPanel.add(cb);
        }
        formPanel.add(modelPanel);

        JScrollPane scrollPane = new JScrollPane(formPanel);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setVerticalScrollBarPolicy(
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        add(scrollPane, BorderLayout.CENTER);

        // ---- SIMULATE 按钮固定在底部，不会被 Log 面板遮挡 ----
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        simulateButton = new JButton("SIMULATE");
        simulateButton.addActionListener(e -> applySimulation());
        buttonPanel.add(simulateButton);
        add(buttonPanel, BorderLayout.SOUTH);
    }

    private void addFormRow(JPanel panel, GridBagConstraints gbc, int row,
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

    /**
     * 1. 解析公共参数
     * 2. 收集选中的运动模型
     * 3. 随机分配粒子到模型，并随机生成参数
     * 4. 生成轨迹 → 随机初始位置 → 加定位误差
     * 5. 渲染 TIFF → 导出 CSV
     */
    private void applySimulation() {
        TaskRunner.run(this, simulateButton, logger, "Simulated Data", progress,
                this::generateSimulatedDataCore,
                summary -> JOptionPane.showMessageDialog(this, summary,
                        "Done", JOptionPane.INFORMATION_MESSAGE));
    }

    private String generateSimulatedDataCore(ProgressSink sink) throws Exception {
        ProgressSink out = sink == null ? (percent, message) -> { } : sink;

        SimulationConfig config = buildConfig();
        if (config.frames <= 0) {
            throw new IllegalArgumentException("Frames must be > 0");
        }
        if (config.particleCount <= 0) {
            throw new IllegalArgumentException("Particle count must be > 0");
        }

        List<MotionModel> selectedModels = new ArrayList<>();
        for (int i = 0; i < modelCheckBoxes.size(); i++) {
            if (modelCheckBoxes.get(i).isSelected()) {
                selectedModels.add(MotionModel.values()[i]);
            }
        }
        if (selectedModels.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please select at least one motion model.");
        }
        config.selectedModels = selectedModels;

        int nParticles = config.particleCount;
        int nModels = selectedModels.size();
        out.publish(5, "Simulation started: particles=" + nParticles
                + " frames=" + config.frames + " models=" + nModels
                + " fps=" + config.fps
                + " D=" + (config.randomizeD ? "random" : config.brownianD));

        config.particles.clear();
        for (int p = 0; p < nParticles; p++) {
            MotionModel model = selectedModels.get(RAND.nextInt(nModels));
            config.particles.add(ParticleConfig.randomFor(model, RAND,
                    config.randomizeD, config.brownianD));
        }
        out.publish(15, "Particle parameters generated.");

        List<double[][]> trueTrajs = new ArrayList<>(nParticles);
        int reportEvery = Math.max(1, nParticles / 10);
        for (int p = 0; p < nParticles; p++) {
            TrajectoryGenerator gen = TrajectoryGenerator.create(
                    config.particles.get(p), config.frames, config.dt);
            trueTrajs.add(gen.generate());
            if ((p + 1) % reportEvery == 0 || p == nParticles - 1) {
                int percent = 15 + (int) (35.0 * (p + 1) / nParticles);
                out.publish(percent,
                        "Generating true trajectories: " + (p + 1) + "/" + nParticles);
            }
        }

        double maxCoord = config.resolution * config.pixelSize;
        List<double[][]> obsTrajs = new ArrayList<>(nParticles);
        for (int p = 0; p < nParticles; p++) {
            double[][] trueT = trueTrajs.get(p);
            double[][] obsT = new double[2][config.frames];
            double startX = RAND.nextDouble() * maxCoord;
            double startY = RAND.nextDouble() * maxCoord;

            for (int f = 0; f < config.frames; f++) {
                double tx = trueT[0][f] + startX;
                double ty = trueT[1][f] + startY;
                trueT[0][f] = tx;
                trueT[1][f] = ty;
                obsT[0][f] = tx + config.locError * RAND.nextGaussian();
                obsT[1][f] = ty + config.locError * RAND.nextGaussian();
            }
            obsTrajs.add(obsT);
            if ((p + 1) % reportEvery == 0 || p == nParticles - 1) {
                int percent = 50 + (int) (35.0 * (p + 1) / nParticles);
                out.publish(percent,
                        "Adding localization error: " + (p + 1) + "/" + nParticles);
            }
        }

        FrameProgressSink frameSink = (frame, total) -> {
            int percent = 85 + (int) (10.0 * frame / total);
            out.publish(percent,
                    "Rendering image stack: frame " + frame + " of " + total);
        };
        ImagePlus imp = ImageGenerator.generate(
                obsTrajs, config.particles, config, frameSink);
        out.publish(95, "Image stack rendered.");

        String outputText = outputDirField.getText().trim();
        if (outputText.isEmpty()) {
            throw new IllegalArgumentException("Output directory is required.");
        }
        Path baseDir = Paths.get(outputText);
        Files.createDirectories(baseDir);
        String runId = SimulationOutputPaths.uniqueRunId(
                baseDir, LocalDateTime.now());
        out.publish(96, "Run ID: " + runId);

        Path tiffPath = baseDir.resolve(
                SimulationOutputPaths.simulationTiffName(runId));
        if (!new FileSaver(imp).saveAsTiff(tiffPath.toString())) {
            throw new IOException("Failed to save TIFF: " + tiffPath);
        }
        out.publish(98, "TIFF saved.");

        Path csvPath = baseDir.resolve(
                SimulationOutputPaths.simulationCsvName(runId));
        TrajectoryExporter.saveCsv(config.particles, trueTrajs, obsTrajs,
                config.pixelSize, config.locError, csvPath);
        out.publish(99, "Trajectory CSV saved.");

        Preferences.userNodeForPackage(SimulatedDataPanel.class)
                .put(PREFS_OUTPUT_DIR,
                        SimulationOutputPaths.toPreferenceValue(
                                desktopDirectory(), baseDir));

        workingSet.setRunId(runId);
        workingSet.setSource(SimulationOutputPaths.simulationSourceBase(runId));
        workingSet.setSimulatedTiff(tiffPath);
        workingSet.setSimulatedTrajectory(csvPath);
        out.publish(100, "Simulation output registered in Working Set.");

        return "Simulated data saved:\n"
                + "  Run ID → " + runId + "\n"
                + "  TIFF → " + tiffPath + "\n"
                + "  Trajectory → " + csvPath + "\n"
                + "Particles: " + nParticles
                + "  Models: " + nModels
                + "  Frames: " + config.frames;
    }

    /** 返回当前机器的桌面目录。 */
    private Path desktopDirectory() {
        return SimulationOutputPaths.resolveDesktopDirectory();
    }

    /** 读取上次使用的输出目录，首次使用桌面下的默认目录。 */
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

    /** 弹出目录选择器设置输出根目录。 */
    private void chooseOutputDirectory() {
        JFileChooser chooser = new JFileChooser(outputDirField.getText().trim());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            outputDirField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    /**
     * 从 UI 控件构建 {@link SimulationConfig}。
     */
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

        return c;
    }

}
