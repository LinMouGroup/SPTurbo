package com.spturbo.gui;

import com.spturbo.model.DenoiseProcessor;

import ij.ImagePlus;
import ij.io.Opener;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/**
 * Denoise 面板。
 *
 * <p>支持两种经典 ImageJ 1.x 去噪方式：
 * <ul>
 *   <li>Rolling ball 背景扣除；</li>
 *   <li>Gaussian blur 平滑。</li>
 * </ul>
 * 输入通过面板内的文件选择按钮指定，不依赖 ImageJ 当前活动图像。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.3.0
 */
public class DenoisePanel extends JPanel {

    private ImagePlus inputImage;

    private JLabel sourceLabel;
    private JCheckBox rollingBallCheck;
    private JTextField radiusField;
    private JCheckBox lightBackgroundCheck;
    private JCheckBox paraboloidCheck;
    private JCheckBox gaussianCheck;
    private JTextField sigmaField;

    public DenoisePanel() {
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
        denoiseButton.addActionListener(e -> applyDenoise());
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(denoiseButton);
        mainPanel.add(buttonPanel);

        add(mainPanel, BorderLayout.CENTER);
    }

    private JPanel buildSourcePanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Input File"));

        sourceLabel = new JLabel("No file selected");

        JButton selectButton = new JButton("Select File...");
        selectButton.addActionListener(e -> selectFile());

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttonPanel.add(selectButton);

        panel.add(sourceLabel, BorderLayout.NORTH);
        panel.add(buttonPanel, BorderLayout.SOUTH);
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

    private void selectFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select image file");
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }

        ImagePlus opened = new Opener().openImage(
                chooser.getSelectedFile().getAbsolutePath());
        if (opened == null) {
            showError("Could not open the selected file.");
            return;
        }
        setInputImage(opened);
    }

    private void setInputImage(ImagePlus imp) {
        this.inputImage = imp;
        sourceLabel.setText(describe(imp));
    }

    private void applyDenoise() {
        if (inputImage == null) {
            showError("Please select a file first.");
            return;
        }

        boolean rollingBall = rollingBallCheck.isSelected();
        boolean gaussian = gaussianCheck.isSelected();
        if (!rollingBall && !gaussian) {
            showError("Select at least one denoise method.");
            return;
        }

        try {
            double radius = rollingBall
                    ? Double.parseDouble(radiusField.getText().trim())
                    : 0.0;
            double sigma = gaussian
                    ? Double.parseDouble(sigmaField.getText().trim())
                    : 0.0;

            ImagePlus result = DenoiseProcessor.denoise(
                    inputImage,
                    rollingBall,
                    radius,
                    lightBackgroundCheck.isSelected(),
                    paraboloidCheck.isSelected(),
                    gaussian,
                    sigma);
            result.show();
        } catch (NumberFormatException ex) {
            showError("Invalid numeric parameter.");
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        } catch (Exception ex) {
            showError("Denoise failed: "
                    + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private String describe(ImagePlus imp) {
        String title = imp.getTitle();
        if (title.length() > 24) {
            title = title.substring(0, 21) + "...";
        }
        return title + "  [" + imp.getStack().getSize() + " frames]";
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
