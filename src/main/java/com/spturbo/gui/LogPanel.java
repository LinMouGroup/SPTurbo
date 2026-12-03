package com.spturbo.gui;

import com.spturbo.api.ProgressHandle;
import com.spturbo.api.SptLogger;

import java.awt.BorderLayout;
import java.text.SimpleDateFormat;
import java.util.Date;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * 全局日志面板：滚动文字显示任务阶段与状态。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class LogPanel extends JPanel implements ProgressHandle {

    private final JTextArea area = new JTextArea();
    private final JLabel statusLabel = new JLabel("Ready");
    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm:ss");

    public LogPanel() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Log"));

        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        add(new JScrollPane(area), BorderLayout.CENTER);

        JPanel statusPanel = new JPanel(new BorderLayout());
        statusPanel.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
        statusPanel.add(statusLabel, BorderLayout.WEST);
        add(statusPanel, BorderLayout.SOUTH);
    }

    public SptLogger logger() {
        return message -> log(message);
    }

    public void log(String message) {
        area.append("[" + timeFormat.format(new Date()) + "] " + message + "\n");
        area.setCaretPosition(area.getDocument().getLength());
        if (message != null && !message.isEmpty()) {
            statusLabel.setText(message);
        }
    }

    @Override
    public void begin(String message) {
        log(message);
    }

    @Override
    public void update(int percent, String message) {
        if (message != null && !message.isEmpty()) {
            log(message);
        }
    }

    @Override
    public void finish(String message) {
        log(message);
    }

    @Override
    public void fail(String message) {
        log("ERROR: " + message);
    }
}
