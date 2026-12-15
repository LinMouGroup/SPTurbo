package com.spturbo.gui;

import com.spturbo.gui.ReportChartData.Grade;
import com.spturbo.gui.ReportChartData.Metric;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Locale;

import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/** Modeless dashboard that turns report metrics into a scannable chart view. */
public final class ReportChartsDialog extends JDialog {

    private static ReportChartsDialog activeDialog;

    private static final Color GOOD = new Color(46, 139, 87);
    private static final Color WARN = new Color(218, 165, 32);
    private static final Color BAD = new Color(178, 34, 34);
    private static final Color INFO = new Color(70, 130, 180);
    private static final Color UNAVAILABLE = new Color(120, 120, 120);
    private static final Color TEXT = new Color(45, 45, 45);
    private static final Color BAR_BG = new Color(236, 236, 236);

    private static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font SECTION = new Font(Font.SANS_SERIF, Font.BOLD, 14);
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 12);
    private static final Font VALUE = new Font(Font.SANS_SERIF, Font.BOLD, 22);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 11);

    private ReportChartsDialog(Component parent, ReportChartData data) {
        super((Frame) null, data.module + " Report Charts", false);
        Dashboard dashboard = new Dashboard(data);
        setContentPane(new JScrollPane(dashboard));
        getContentPane().setBackground(Color.WHITE);
        setSize(1040, 760);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
    }

    public static void show(Component parent, ReportChartData data) {
        if (activeDialog != null) {
            activeDialog.dispose();
            activeDialog = null;
        }
        ReportChartsDialog dialog = new ReportChartsDialog(parent, data);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                if (activeDialog == dialog) {
                    activeDialog = null;
                }
            }
        });
        activeDialog = dialog;
        dialog.setVisible(true);
    }

    private static final class Dashboard extends JPanel {
        private final ReportChartData data;

        Dashboard(ReportChartData data) {
            this.data = data;
            setBackground(Color.WHITE);
            int height = 176 + 132 + 34 + data.secondary.size() * 36;
            if (!data.ablation.isEmpty()) {
                height += 34 + data.ablation.size() * 36;
            }
            setPreferredSize(new Dimension(1000, Math.max(700, height + 12)));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                int y = 30;
                g.setColor(TEXT);
                g.setFont(TITLE);
                g.drawString(data.module + " Report Charts", 28, y);
                y += 22;
                g.setFont(SMALL);
                g.drawString("Source: " + data.source, 28, y);
                y += 22;
                drawBadge(g, 28, y,
                        data.groundTruthAvailable ? "GT available" : "GT unavailable",
                        data.groundTruthAvailable ? GOOD : UNAVAILABLE);
                y += 28;
                drawLegend(g, 28, y);
                y += 28;

                y = drawPrimary(g, y);
                y = drawBarSection(g, "Secondary metrics", data.secondary, y);
                if (!data.ablation.isEmpty()) {
                    y = drawBarSection(g, "Ablation: where error enters",
                            data.ablation, y);
                }
                g.setColor(UNAVAILABLE);
                g.setFont(SMALL);
                g.drawString(data.thresholdNote, 28, y + 8);
            } finally {
                g.dispose();
            }
        }

        private int drawPrimary(Graphics2D g, int y) {
            g.setColor(TEXT);
            g.setFont(SECTION);
            g.drawString("Key metrics", 28, y);
            y += 14;
            int cardWidth = 226;
            int gap = 16;
            int count = Math.min(4, data.primary.size());
            for (int i = 0; i < count; i++) {
                drawCard(g, data.primary.get(i),
                        28 + i * (cardWidth + gap), y, cardWidth, 108);
            }
            return y + 124;
        }

        private void drawCard(Graphics2D g, Metric metric, int x, int y,
                              int width, int height) {
            Color color = gradeColor(metric.grade());
            g.setColor(tint(color));
            g.fillRoundRect(x, y, width, height, 12, 12);
            g.setColor(color);
            g.setStroke(new BasicStroke(metric.available
                    ? 2.0f : 1.0f));
            g.drawRoundRect(x, y, width, height, 12, 12);
            g.setColor(TEXT);
            g.setFont(LABEL);
            g.drawString(metric.label, x + 14, y + 24);
            g.setColor(color);
            g.setFont(VALUE);
            String unit = metric.unit.isEmpty() ? "" : " " + metric.unit;
            g.drawString(metric.formattedValue() + unit, x + 14, y + 68);
            g.setFont(SMALL);
            String status = "not available";
            if (metric.available) {
                status = arrow(metric) + "  "
                        + (metric.grade() == Grade.INFO
                        ? "Info" : metric.grade().name());
            }
            g.drawString(status, x + 14, y + 94);
        }

        private int drawBarSection(Graphics2D g, String title,
                                   List<Metric> metrics, int y) {
            g.setColor(TEXT);
            g.setFont(SECTION);
            g.drawString(title, 28, y);
            y += 20;
            for (Metric metric : metrics) {
                drawBarRow(g, metric, y);
                y += 36;
            }
            return y + 8;
        }

        private void drawBarRow(Graphics2D g, Metric metric, int y) {
            int barX = 276;
            int barWidth = 540;
            int barY = y + 4;
            int barHeight = 16;

            g.setColor(TEXT);
            g.setFont(LABEL);
            g.drawString(metric.label, 28, y + 18);

            g.setColor(BAR_BG);
            g.fillRect(barX, barY, barWidth, barHeight);
            if (metric.available) {
                double span = metric.max - metric.min;
                if (span > 0.0) {
                    double ratio = (metric.value - metric.min) / span;
                    ratio = Math.max(0.0, Math.min(1.0, ratio));
                    Color color = gradeColor(metric.grade());
                    g.setColor(color);
                    g.fillRect(barX, barY, (int) Math.round(barWidth * ratio), barHeight);
                }
            }
            if (metric.min < 0.0 && metric.max > 0.0) {
                int zero = barX + (int) Math.round(
                        barWidth * (0.0 - metric.min) / (metric.max - metric.min));
                g.setColor(TEXT);
                g.setStroke(new BasicStroke(1.0f));
                g.drawLine(zero, barY - 2, zero, barY + barHeight + 2);
            }

            g.setColor(TEXT);
            g.setFont(LABEL);
            String suffix = metric.unit.isEmpty() ? "" : " " + metric.unit;
            g.drawString(arrow(metric) + " " + metric.formattedValue() + suffix,
                    836, y + 18);
            g.setColor(UNAVAILABLE);
            g.setFont(SMALL);
            g.drawString(formatRange(metric.min), barX, y + 33);
            g.drawString(formatRange(metric.max), barX + barWidth - 22, y + 33);
        }

        private void drawBadge(Graphics2D g, int x, int y,
                               String text, Color color) {
            g.setColor(tint(color));
            g.fillRoundRect(x, y - 14, 130, 22, 10, 10);
            g.setColor(color);
            g.drawRoundRect(x, y - 14, 130, 22, 10, 10);
            g.setFont(LABEL);
            g.drawString(text, x + 12, y + 1);
        }

        private void drawLegend(Graphics2D g, int x, int y) {
            String[] labels = {"Good", "Warn", "Bad", "Info", "Unavailable"};
            Color[] colors = {GOOD, WARN, BAD, INFO, UNAVAILABLE};
            int cursor = x;
            for (int i = 0; i < labels.length; i++) {
                g.setColor(colors[i]);
                g.fillRect(cursor, y - 10, 12, 12);
                g.setColor(TEXT);
                g.setFont(SMALL);
                g.drawString(labels[i], cursor + 18, y);
                cursor += 100;
            }
        }

        private String arrow(Metric metric) {
            return metric.direction == ReportChartData.Direction.HIGHER ? "↑" : "↓";
        }

        private String formatRange(double value) {
            if (value == Math.rint(value) && Math.abs(value) < 1000.0) {
                return String.format(Locale.US, "%.0f", Double.valueOf(value));
            }
            return String.format(Locale.US, "%.2f", Double.valueOf(value));
        }

        private Color gradeColor(Grade grade) {
            switch (grade) {
                case GOOD:
                    return GOOD;
                case WARN:
                    return WARN;
                case BAD:
                    return BAD;
                case INFO:
                    return INFO;
                default:
                    return UNAVAILABLE;
            }
        }

        private Color tint(Color color) {
            return new Color(
                    color.getRed() + (255 - color.getRed()) * 4 / 5,
                    color.getGreen() + (255 - color.getGreen()) * 4 / 5,
                    color.getBlue() + (255 - color.getBlue()) * 4 / 5);
        }
    }
}
