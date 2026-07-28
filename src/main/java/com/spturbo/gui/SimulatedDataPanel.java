package com.spturbo.gui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Random;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.TitledBorder;

import ij.ImagePlus;
import ij.ImageStack;
import ij.io.FileSaver;
import ij.process.ShortProcessor;

/**
 * 模拟数据生成面板。
 *
 * <p>提供分辨率选择和帧数输入控件。点击 {@code SIMULATE} 按钮后，生成一个多帧
 * 16 位 TIFF 文件，其中包含一个做布朗运动的高斯粒子斑点和背景噪声。</p>
 *
 * <p>输出文件保存为当前工作目录下的 {@code simulated_data.tif}。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class SimulatedDataPanel extends JPanel {

    /** 分辨率下拉框（宽高相等）。 */
    private final JComboBox<String> resolutionCombo;

    /** 帧数输入框。 */
    private final JTextField framesField;

    /**
     * 构造模拟数据面板，使用默认布局并初始化所有 UI 组件。
     */
    public SimulatedDataPanel() {
        setLayout(new BorderLayout());
        TitledBorder title = BorderFactory.createTitledBorder("Simulated Data");
        setBorder(title);

        JPanel paramsPanel = new JPanel(new GridLayout(6, 2));

        paramsPanel.add(new JLabel("Resolution"));
        resolutionCombo = new JComboBox<>(new String[]{
                "256x256", "512x512", "1024x1024", "2048x2048"});
        paramsPanel.add(resolutionCombo);

        paramsPanel.add(new JLabel("Frames"));
        framesField = new JTextField("10");
        paramsPanel.add(framesField);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton simulateButton = new JButton("SIMULATE");
        simulateButton.addActionListener(e -> generateSimulatedData());
        buttonPanel.add(simulateButton);

        add(paramsPanel, BorderLayout.CENTER);
        add(buttonPanel, BorderLayout.SOUTH);
    }

    /**
     * 解析用户输入并生成多帧模拟 TIFF 文件。
     *
     * <p>每帧包含一个服从二维布朗运动的高斯斑点，并叠加高斯背景噪声。
     * 生成的图像栈通过 ImageJ 的 {@link FileSaver} 保存为 16 位 TIFF。</p>
     *
     * <p>关键参数：</p>
     * <ul>
     *   <li>粒子初始位置：图像中心</li>
     *   <li>高斯斑点宽度：分辨率的 1/40</li>
     *   <li>扩散系数 D = 2.0 px<sup>2</sup>/帧</li>
     *   <li>斑点峰值强度：约 2000（16 位）</li>
     *   <li>背景噪声标准差：约 20</li>
     * </ul>
     */
    private void generateSimulatedData() {
        try {
            String resStr = (String) resolutionCombo.getSelectedItem();
            int resolution = Integer.parseInt(resStr.split("x")[0]);

            int frames = Integer.parseInt(framesField.getText().trim());
            if (frames <= 0) {
                JOptionPane.showMessageDialog(this,
                        "Frames must be > 0", "Error",
                        JOptionPane.ERROR_MESSAGE);
                return;
            }

            ImageStack stack = new ImageStack(resolution, resolution);

            Random rand = new Random();
            double cx = resolution / 2.0;       // 初始粒子 x 坐标
            double cy = resolution / 2.0;       // 初始粒子 y 坐标
            double sigma = resolution / 40.0;   // 高斯斑点宽度
            double D = 2.0;                     // 扩散系数（px²/帧）

            for (int f = 0; f < frames; f++) {
                // 布朗运动步进
                cx += Math.sqrt(2 * D) * rand.nextGaussian();
                cy += Math.sqrt(2 * D) * rand.nextGaussian();

                short[] pixels = new short[resolution * resolution];
                for (int y = 0; y < resolution; y++) {
                    for (int x = 0; x < resolution; x++) {
                        double dx = x - cx;
                        double dy = y - cy;
                        double value = 2000.0
                                * Math.exp(-(dx * dx + dy * dy)
                                        / (2 * sigma * sigma));
                        value += 20.0 * rand.nextGaussian();  // 背景噪声
                        if (value < 0) value = 0;
                        if (value > 65535) value = 65535;
                        pixels[y * resolution + x] = (short) value;
                    }
                }
                ShortProcessor ip = new ShortProcessor(resolution, resolution,
                        pixels, null);
                stack.addSlice("frame_" + (f + 1), ip);
            }

            ImagePlus imp = new ImagePlus("simulated_data", stack);
            String filePath = System.getProperty("user.dir")
                    + "/simulated_data.tif";
            new FileSaver(imp).saveAsTiff(filePath);

            JOptionPane.showMessageDialog(this,
                    "Simulated data saved to:\n" + filePath,
                    "Done", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Invalid Frames value", "Error",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}
