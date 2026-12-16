package com.spturbo.gui;

import com.spturbo.api.WorkingSet;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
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

    private final WorkingSet workingSet;
    private final LogPanel logPanel = new LogPanel();
    private final JTextArea workingSetText = new JTextArea();
    private final Timer workingSetRefreshTimer;
    private final Runnable workingSetListener = this::refreshWorkingSetOnEdt;

    public SPTFrame() {
        this(new WorkingSet(), null);
    }

    public SPTFrame(String initialTabArg) {
        this(new WorkingSet(), initialTabArg);
    }

    SPTFrame(WorkingSet workingSet) {
        this(workingSet, null);
    }

    SPTFrame(WorkingSet workingSet, String initialTabArg) {
        if (workingSet == null) {
            throw new IllegalArgumentException("workingSet must not be null");
        }
        this.workingSet = workingSet;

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
        String initialTab = StartupTab.resolveTitle(initialTabArg);
        if (initialTab != null) {
            int index = tabs.indexOfTab(initialTab);
            if (index >= 0) {
                tabs.setSelectedIndex(index);
            }
        }
        tabs.addChangeListener(e -> refreshWorkingSet());
        add(tabs, BorderLayout.CENTER);

        logPanel.setPreferredSize(new Dimension(0, 120));
        logPanel.logger().log("SPTurbo workbench ready.");
        add(logPanel, BorderLayout.SOUTH);

        workingSet.addChangeListener(workingSetListener);
        refreshWorkingSet();
        workingSetRefreshTimer = new Timer(WORKING_SET_REFRESH_MS,
                e -> refreshWorkingSet());
        workingSetRefreshTimer.start();
    }

    @Override
    public void dispose() {
        workingSetRefreshTimer.stop();
        workingSet.removeChangeListener(workingSetListener);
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

        panel.add(workingSetText, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildPlaceholder(String name, String note) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(name));
        panel.add(new JLabel(note, JLabel.CENTER), BorderLayout.CENTER);
        return panel;
    }

    private void refreshWorkingSetOnEdt() {
        if (SwingUtilities.isEventDispatchThread()) {
            refreshWorkingSet();
        } else {
            SwingUtilities.invokeLater(this::refreshWorkingSet);
        }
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
