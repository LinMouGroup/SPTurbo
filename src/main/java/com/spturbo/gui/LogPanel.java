package com.spturbo.gui;

import com.spturbo.api.SptLogger;

import java.awt.BorderLayout;
import java.text.SimpleDateFormat;
import java.util.Date;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * 全局日志面板。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class LogPanel extends JPanel {

    private final JTextArea area = new JTextArea();
    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm:ss");

    public LogPanel() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Log"));
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        add(new JScrollPane(area), BorderLayout.CENTER);
    }

    public SptLogger logger() {
        return message -> log(message);
    }

    public void log(String message) {
        area.append("[" + timeFormat.format(new Date()) + "] " + message + "\n");
        area.setCaretPosition(area.getDocument().getLength());
    }
}
