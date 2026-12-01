package com.spturbo.gui;

import com.spturbo.model.TrackingCsv;
import com.spturbo.model.TrackingMetrics;
import com.spturbo.model.TrackingProcessor;
import com.spturbo.model.TrackingProcessor.LinkerMethod;
import com.spturbo.model.TrackingProcessor.Result;
import com.spturbo.model.TrackingSpot;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.nio.file.Path;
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
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.border.EmptyBorder;

/**
 * Tracking V1 面板。
 *
 * <p>读取 Detection 输出的 {@code detected_spots.csv}，使用 NN 或
 * Hungarian/LAP 做帧间关联，支持 max displacement 与 gap closing。
 * 输出 {@code tracked_trajectories.csv} 和 {@code tracking_metrics.csv}。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.5.0
 */
public class TrackingPanel extends JPanel {

    private Path inputCsv;
    private JLabel sourceLabel;
    private JComboBox<String> linkerCombo;
    private JTextField maxDisplacementField;
    private JTextField maxGapField;
    private JTextField minTrackLengthField;

    public TrackingPanel() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Tracking"));

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBorder(new EmptyBorder(4, 4, 4, 4));

        mainPanel.add(buildSourcePanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildLinkerPanel());
        mainPanel.add(Box.createVerticalStrut(6));
        mainPanel.add(buildFilterPanel());
        mainPanel.add(Box.createVerticalStrut(6));

        JButton trackButton = new JButton("TRACK");
        trackButton.addActionListener(e -> applyTracking());
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(trackButton);
        mainPanel.add(buttonPanel);

        add(mainPanel, BorderLayout.CENTER);
    }

    private JPanel buildSourcePanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Input CSV"));

        sourceLabel = new JLabel("No file selected");
        JButton selectButton = new JButton("Select CSV...");
        selectButton.addActionListener(e -> selectCsv());

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttonPanel.add(selectButton);

        panel.add(sourceLabel, BorderLayout.NORTH);
        panel.add(buttonPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildLinkerPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Frame Linking"));

        linkerCombo = new JComboBox<>(new String[]{
                "Hungarian / LAP", "Nearest Neighbor"});

        panel.add(new JLabel("Linker"));
        panel.add(linkerCombo);
        return panel;
    }

    private JPanel buildFilterPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 2, 4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Track Constraints"));

        maxDisplacementField = new JTextField("10");
        maxGapField = new JTextField("3");
        minTrackLengthField = new JTextField("3");

        panel.add(new JLabel("Max Displacement (px)"));
        panel.add(maxDisplacementField);
        panel.add(new JLabel("Max Gap (frames)"));
        panel.add(maxGapField);
        panel.add(new JLabel("Min Track Length"));
        panel.add(minTrackLengthField);
        return panel;
    }

    private void selectCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select detected_spots.csv");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files", "csv"));
        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        inputCsv = chooser.getSelectedFile().toPath().toAbsolutePath();
        sourceLabel.setText(inputCsv.getFileName().toString());
    }

    private void applyTracking() {
        if (inputCsv == null) {
            showError("Please select detected_spots.csv first.");
            return;
        }

        try {
            LinkerMethod method = linkerCombo.getSelectedIndex() == 0
                    ? LinkerMethod.HUNGARIAN : LinkerMethod.NN;
            double maxDisplacement = Double.parseDouble(
                    maxDisplacementField.getText().trim());
            int maxGap = Integer.parseInt(maxGapField.getText().trim());
            int minTrackLength = Integer.parseInt(
                    minTrackLengthField.getText().trim());

            List<TrackingSpot> spots = TrackingCsv.readSpots(inputCsv);
            Result result = TrackingProcessor.track(
                    spots, method, maxDisplacement, maxGap, minTrackLength);

            Path dir = inputCsv.getParent();
            Path tracksPath = dir.resolve("tracked_trajectories.csv");
            Path metricsPath = dir.resolve("tracking_metrics.csv");
            Path truthPath = dir.resolve("simulated_trajectory.csv");

            TrackingCsv.writeTracks(tracksPath, result.tracks);
            TrackingMetrics metrics = TrackingMetrics.evaluate(result, truthPath);
            TrackingCsv.writeMetrics(metricsPath, metrics);

            JOptionPane.showMessageDialog(this,
                    "Accepted tracks: " + result.tracks.size() + "\n"
                            + "Filtered tracks: " + result.filteredTracks + "\n"
                            + "Ground truth: "
                            + (metrics.groundTruthAvailable ? "yes" : "no") + "\n"
                            + "CSV → " + tracksPath + "\n"
                            + "Metrics → " + metricsPath,
                    "Done", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException ex) {
            showError("Invalid numeric parameter.");
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        } catch (Exception ex) {
            showError("Tracking failed: "
                    + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
