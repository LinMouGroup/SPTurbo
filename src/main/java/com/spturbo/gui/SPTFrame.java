package com.spturbo.gui;

import com.spturbo.api.WorkingSet;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

/**
 * SPTurbo 主窗口：Tabbed 工作台 + 全局 Working Set + 日志面板。
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class SPTFrame extends JFrame {

    private static final int WORKING_SET_REFRESH_MS = 2000;

    private final WorkingSet workingSet = new WorkingSet();
    private final LogPanel logPanel = new LogPanel();
    private final JTextArea workingSetText = new JTextArea();
    private final Timer workingSetRefreshTimer;

    public SPTFrame() {
        setLayout(new BorderLayout(6, 6));
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(6, 6, 6, 6));

        add(buildWorkingSetPanel(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Simulated Data",
                new SimulatedDataPanel(workingSet, logPanel.logger(), logPanel));
        tabs.addTab("Denoise",
                new DenoisePanel(workingSet, logPanel.logger(), logPanel));
        tabs.addTab("Detection",
                new DetectionPanel(workingSet, logPanel.logger(), logPanel));
        tabs.addTab("Tracking",
                new TrackingPanel(workingSet, logPanel.logger()));
        tabs.addTab("Analysis",
                buildPlaceholder("Analysis", "Available in a future release."));
        tabs.addChangeListener(e -> refreshWorkingSet());
        add(tabs, BorderLayout.CENTER);

        logPanel.setPreferredSize(new Dimension(0, 120));
        logPanel.logger().log("SPTurbo workbench ready.");
        add(logPanel, BorderLayout.SOUTH);

        refreshWorkingSet();
        workingSetRefreshTimer = new Timer(WORKING_SET_REFRESH_MS,
                e -> refreshWorkingSet());
        workingSetRefreshTimer.start();
        logPanel.logger().log("Working Set auto-refresh enabled (every 2 s).");
    }

    @Override
    public void dispose() {
        workingSetRefreshTimer.stop();
        super.dispose();
    }

    private JPanel buildWorkingSetPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 2));
        panel.setBorder(BorderFactory.createTitledBorder("Working Set"));

        workingSetText.setEditable(false);
        workingSetText.setFocusable(false);
        workingSetText.setLineWrap(true);
        workingSetText.setWrapStyleWord(true);
        workingSetText.setOpaque(false);
        workingSetText.setBorder(null);
        workingSetText.setRows(5);
        workingSetText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        setWorkingSetText();

        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> {
            refreshWorkingSet();
            logPanel.logger().log("Working Set refreshed.");
        });

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttonPanel.add(refreshButton);

        panel.add(workingSetText, BorderLayout.CENTER);
        panel.add(buttonPanel, BorderLayout.EAST);
        return panel;
    }

    private JPanel buildPlaceholder(String name, String note) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(name));
        panel.add(new JLabel(note, JLabel.CENTER), BorderLayout.CENTER);
        return panel;
    }

    private void refreshWorkingSet() {
        setWorkingSetText();
    }

    private void setWorkingSetText() {
        String text = String.join("\n", workingSet.describeLines());
        if (!text.equals(workingSetText.getText())) {
            workingSetText.setText(text);
            workingSetText.setCaretPosition(0);
        }
    }
}
