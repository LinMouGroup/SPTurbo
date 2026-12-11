package com.spturbo.gui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** 紧凑型输入状态区：文件名在上，按钮紧随其下，避免挤压下方参数区。 */
final class SourcePanel extends FixedHeightPanel {

    private static final int MAX_VISIBLE_CHARS = 48;

    private final JLabel label;

    SourcePanel(String title, String emptyText, JButton... buttons) {
        super(new BorderLayout(4, 2));
        setBorder(BorderFactory.createTitledBorder(title));

        label = new JLabel(emptyText);
        label.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        label.setToolTipText(emptyText);
        add(label, BorderLayout.NORTH);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        for (int i = 0; i < buttons.length; i++) {
            if (i > 0) {
                buttonPanel.add(Box.createHorizontalStrut(4));
            }
            buttonPanel.add(buttons[i]);
        }
        add(buttonPanel, BorderLayout.SOUTH);
    }

    void setText(String text) {
        String value = text == null ? "" : text;
        label.setText(value.length() > MAX_VISIBLE_CHARS
                ? value.substring(0, MAX_VISIBLE_CHARS - 3) + "..."
                : value);
        label.setToolTipText(value);
    }
}
