package com.spturbo.gui;

import com.spturbo.api.SptLogger;
import com.spturbo.api.WorkingSet;
import com.spturbo.model.ImageGenerator;
import com.spturbo.model.MotionModel;
import com.spturbo.model.ParticleConfig;
import com.spturbo.model.SimulationConfig;
import com.spturbo.model.TrajectoryExporter;
import com.spturbo.model.TrajectoryGenerator;

import ij.ImagePlus;
import ij.io.FileSaver;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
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

    private final WorkingSet workingSet;
    private final SptLogger logger;
    private JButton simulateButton;

    // ---- 公共参数控件 ----
    private JComboBox<String> resolutionCombo;
    private JTextField particleCountField;
    private JTextField framesField;
    private JTextField pixelSizeField;
    private JTextField snrField;
    private JTextField locErrorField;

    // ---- 运动模型复选框 ----
    private final List<JCheckBox> modelCheckBoxes = new ArrayList<>();

    // ==================== 构造函数 ====================

    public SimulatedDataPanel() {
        this(new WorkingSet(), SptLogger.NO_OP);
    }

    public SimulatedDataPanel(WorkingSet workingSet, SptLogger logger) {
        this.workingSet = workingSet == null ? new WorkingSet() : workingSet;
        this.logger = logger == null ? SptLogger.NO_OP : logger;
        buildUi();
    }

    private void buildUi() {
        setLayout(new BorderLayout());
        TitledBorder title = BorderFactory.createTitledBorder("Simulated Data");
        setBorder(title);

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        // ---- 公共参数 ----
        JPanel commonPanel = new JPanel(new GridLayout(0, 2, 4, 2));
        commonPanel.setBorder(BorderFactory.createTitledBorder("Simulation Parameters"));

        // 第1行：分辨率
        commonPanel.add(new JLabel("Resolution"));
        resolutionCombo = new JComboBox<>(new String[]{
                "256x256", "512x512", "1024x1024", "2048x2048"});
        commonPanel.add(resolutionCombo);

        // 第2行：粒子个数（文本输入）
        commonPanel.add(new JLabel("Particle Number"));
        particleCountField = new JTextField("50");
        commonPanel.add(particleCountField);

        // 后续行
        commonPanel.add(new JLabel("Frames"));
        framesField = new JTextField("100");
        commonPanel.add(framesField);

        commonPanel.add(new JLabel("Pixel Size (nm)"));
        pixelSizeField = new JTextField("100");
        commonPanel.add(pixelSizeField);

        commonPanel.add(new JLabel("SNR"));
        snrField = new JTextField("10");
        commonPanel.add(snrField);

        commonPanel.add(new JLabel("Localization Error (nm)"));
        locErrorField = new JTextField("10");
        commonPanel.add(locErrorField);

        mainPanel.add(commonPanel);
        mainPanel.add(Box.createVerticalStrut(6));

        // ---- 运动模型多选区 ----
        JPanel modelPanel = new JPanel(new GridLayout(0, 1, 4, 2));
        modelPanel.setBorder(BorderFactory.createTitledBorder(
                "Motion Combination"));

        for (MotionModel model : MotionModel.values()) {
            JCheckBox cb = new JCheckBox(model.label, true);
            modelCheckBoxes.add(cb);
            modelPanel.add(cb);
        }

        mainPanel.add(modelPanel);
        mainPanel.add(Box.createVerticalStrut(6));

        // ---- SIMULATE 按钮 ----
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        simulateButton = new JButton("SIMULATE");
        simulateButton.addActionListener(e -> applySimulation());
        buttonPanel.add(simulateButton);
        mainPanel.add(buttonPanel);

        add(mainPanel, BorderLayout.CENTER);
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
        TaskRunner.run(this, simulateButton, logger,
                this::generateSimulatedDataCore,
                summary -> JOptionPane.showMessageDialog(this, summary,
                        "Done", JOptionPane.INFORMATION_MESSAGE));
    }

    private String generateSimulatedDataCore() throws Exception {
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
        logger.log("Simulation started: particles=" + nParticles
                + " frames=" + config.frames + " models=" + nModels);

        config.particles.clear();
        for (int p = 0; p < nParticles; p++) {
            MotionModel model = selectedModels.get(RAND.nextInt(nModels));
            config.particles.add(ParticleConfig.randomFor(model, RAND));
        }

        List<double[][]> trueTrajs = new ArrayList<>(nParticles);
        for (ParticleConfig pc : config.particles) {
            TrajectoryGenerator gen = TrajectoryGenerator.create(
                    pc, config.frames, config.dt);
            trueTrajs.add(gen.generate());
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
        }

        ImagePlus imp = ImageGenerator.generate(
                obsTrajs, config.particles, config);
        Path dir = Paths.get(System.getProperty("user.dir"));
        Path tiffPath = dir.resolve("simulated_data.tif");
        new FileSaver(imp).saveAsTiff(tiffPath.toString());

        TrajectoryExporter.saveCsv(
                config.particles, trueTrajs, obsTrajs, config.pixelSize);
        Path csvPath = dir.resolve("simulated_trajectory.csv");

        workingSet.setSimulatedTiff(tiffPath);
        workingSet.setSimulatedTrajectory(csvPath);

        String summary = "Simulated data saved:\n"
                + "  TIFF → " + tiffPath + "\n"
                + "  Trajectory → " + csvPath + "\n"
                + "Particles: " + nParticles
                + "  Models: " + nModels
                + "  Frames: " + config.frames;
        logger.log("Simulation output registered in Working Set.");
        return summary;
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
        c.pixelSize = Double.parseDouble(pixelSizeField.getText().trim());
        c.snr = Double.parseDouble(snrField.getText().trim());
        c.locError = Double.parseDouble(locErrorField.getText().trim());

        return c;
    }

}
