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

public class SimulatedDataPanel extends JPanel {

    private final JComboBox<String> resolutionCombo;
    private final JTextField framesField;

    public SimulatedDataPanel() {
        setLayout(new BorderLayout());
        TitledBorder title = BorderFactory.createTitledBorder("Simulated Data");
        setBorder(title);

        JPanel paramsPanel = new JPanel(new GridLayout(6, 2));

        paramsPanel.add(new JLabel("Resolution"));
        resolutionCombo = new JComboBox<>(new String[]{"256×256", "512×512", "1024×1024", "2048×2048"});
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

    private void generateSimulatedData() {
        try {
            // 1. 解析分辨率
            String resStr = (String) resolutionCombo.getSelectedItem();
            int resolution = Integer.parseInt(resStr.split("×")[0]);

            // 2. 解析帧数
            int frames = Integer.parseInt(framesField.getText().trim());
            if (frames <= 0) {
                JOptionPane.showMessageDialog(this, "Frames must be > 0", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            // 3. 创建 ImageStack
            ImageStack stack = new ImageStack(resolution, resolution);

            Random rand = new Random();
            double cx = resolution / 2.0;   // 初始粒子 x 位置
            double cy = resolution / 2.0;   // 初始粒子 y 位置
            double sigma = resolution / 40.0;  // 高斯斑点大小
            double D = 2.0;  // 扩散系数 (pixel²/frame)

            for (int f = 0; f < frames; f++) {
                // 布朗运动步进
                cx += Math.sqrt(2 * D) * rand.nextGaussian();
                cy += Math.sqrt(2 * D) * rand.nextGaussian();

                short[] pixels = new short[resolution * resolution];
                for (int y = 0; y < resolution; y++) {
                    for (int x = 0; x < resolution; x++) {
                        double dx = x - cx;
                        double dy = y - cy;
                        double value = 2000.0 * Math.exp(-(dx * dx + dy * dy) / (2 * sigma * sigma));
                        value += 20.0 * rand.nextGaussian();  // 背景噪声
                        if (value < 0) value = 0;
                        if (value > 65535) value = 65535;
                        pixels[y * resolution + x] = (short) value;
                    }
                }
                ShortProcessor ip = new ShortProcessor(resolution, resolution, pixels, null);
                stack.addSlice("frame_" + (f + 1), ip);
            }

            // 4. 保存为多帧 TIFF
            ImagePlus imp = new ImagePlus("simulated_data", stack);
            String filePath = System.getProperty("user.dir") + "/simulated_data.tif";
            new FileSaver(imp).saveAsTiff(filePath);

            JOptionPane.showMessageDialog(this,
                    "Simulated data saved to:\n" + filePath,
                    "Done", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Invalid Frames value", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
