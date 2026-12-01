package com.spturbo.gui;

import com.spturbo.model.SpotDetector;
import com.spturbo.model.SpotDetector.Method;
import com.spturbo.model.SpotDetector.Spot;

import ij.ImagePlus;
import ij.gui.OvalRoi;
import ij.gui.Overlay;
import ij.gui.Roi;
import ij.io.Opener;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.PrintWriter;
import java.util.List;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/**
 * Detection 面板。
 *
 * <p>使用 LoG / DoG 尺度空间 blob 检测 + 2D 对称高斯拟合。
 * 输入通过面板内的文件选择按钮指定，不依赖 ImageJ 当前活动图像。
 * 检测结果以黄色圆圈叠加在图像副本上，并导出 CSV。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.4.0
 */
public class DetectionPanel extends JPanel {

    private ImagePlus inputImage;

    private JLabel sourceLabel;
    private JComboBox<String> methodCombo;
    private JTextField sigmaMinField;
    private JTextField sigmaMaxField;
    private JTextField sigmaStepsField;
    private JTextField snrField;
    private JTextField nmsField;

    public DetectionPanel() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Detection"));

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        mainPanel.add(buildSourcePanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildDetectorPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildFitPanel());
        mainPanel.add(Box.createVerticalStrut(6));

        JButton detectButton = new JButton("DETECT");
        detectButton.addActionListener(e -> applyDetection());
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(detectButton);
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

    private JPanel buildFitPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder("Gaussian Fit"));
        panel.add(new JLabel("2D symmetric fit (automatic)"), BorderLayout.WEST);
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

    private void applyDetection() {
        if (inputImage == null) {
            showError("Please select a file first.");
            return;
        }

        try {
            Method method = methodCombo.getSelectedIndex() == 0
                    ? Method.LOG : Method.DOG;
            double sigmaMin = Double.parseDouble(sigmaMinField.getText().trim());
            double sigmaMax = Double.parseDouble(sigmaMaxField.getText().trim());
            int sigmaSteps = Integer.parseInt(sigmaStepsField.getText().trim());
            double snr = Double.parseDouble(snrField.getText().trim());
            double nms = Double.parseDouble(nmsField.getText().trim());

            List<Spot> spots = SpotDetector.detect(
                    inputImage, method, sigmaMin, sigmaMax,
                    sigmaSteps, snr, nms);

            ImagePlus display = buildResultImage(spots);
            display.show();

            String csvPath = exportCsv(spots);
            JOptionPane.showMessageDialog(this,
                    "Detected spots: " + spots.size() + "\n"
                            + "CSV → " + csvPath,
                    "Done", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException ex) {
            showError("Invalid numeric parameter.");
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        } catch (Exception ex) {
            showError("Detection failed: "
                    + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private ImagePlus buildResultImage(List<Spot> spots) {
        ImagePlus display = inputImage.duplicate();
        display.setTitle(inputImage.getTitle() + " Detected");

        Overlay overlay = new Overlay();
        for (Spot spot : spots) {
            double r = Math.max(2.0, spot.sigma * 1.5);
            Roi roi = new OvalRoi(spot.x - r, spot.y - r, 2.0 * r, 2.0 * r);
            roi.setPosition(spot.frame);
            roi.setStrokeColor(Color.YELLOW);
            overlay.add(roi);
        }
        display.setOverlay(overlay);
        return display;
    }

    private String exportCsv(List<Spot> spots) throws Exception {
        String path = System.getProperty("user.dir") + "/detected_spots.csv";
        try (PrintWriter pw = new PrintWriter(path, "UTF-8")) {
            pw.println(Spot.csvHeader());
            for (Spot spot : spots) {
                pw.println(spot.toCsv());
            }
        }
        return path;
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
