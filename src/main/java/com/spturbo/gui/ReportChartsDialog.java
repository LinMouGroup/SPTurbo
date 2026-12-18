package com.spturbo.gui;

import com.spturbo.gui.ReportChartData.Direction;
import com.spturbo.gui.ReportChartData.Grade;
import com.spturbo.gui.ReportChartData.Metric;
import com.spturbo.gui.ReportChartData.MetricGroup;
import com.spturbo.model.Track;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/** Modeless dashboard that turns report metrics into a scannable chart view. */
public final class ReportChartsDialog extends JFrame {

    private static ReportChartsDialog activeDialog;

    private static final int PANEL_WIDTH = 1000;
    private static final int CONTENT_TOP_PAD = 24;
    private static final Color GOOD = new Color(46, 139, 87);
    private static final Color WARN = new Color(218, 165, 32);
    private static final Color BAD = new Color(178, 34, 34);
    private static final Color INFO = new Color(70, 130, 180);
    private static final Color UNAVAILABLE = new Color(120, 120, 120);
    private static final Color MUTED = new Color(100, 100, 100);
    private static final Color TEXT = new Color(45, 45, 45);
    private static final Color BAR_BG = new Color(236, 236, 236);

    private static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font SECTION = new Font(Font.SANS_SERIF, Font.BOLD, 14);
    private static final Font SUBSECTION = new Font(Font.SANS_SERIF, Font.BOLD, 12);
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 12);
    private static final Font VALUE = new Font(Font.SANS_SERIF, Font.BOLD, 22);
    private static final Font DETAIL = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
    private static final Font AXIS_TITLE =
            new Font(Font.SANS_SERIF, Font.PLAIN, 10);
    private static final Font AXIS_TITLE_COMPACT =
            new Font(Font.SANS_SERIF, Font.PLAIN, 9);
    private static final Color[] LENGTH_COLORS_BRIGHT_BG = {
            new Color(0x9ECAE1), new Color(0x3182BD),
            new Color(0x08519C)
    };
    private static final Color[] LENGTH_COLORS_DARK_BG = {
            new Color(0xD55E00), new Color(0xF0E442),
            new Color(0xFFFFFF)
    };
    /** α 的对比色：受限(蓝) → 布朗(灰/白) → 定向(红)。 */
    private static final Color[] ALPHA_COLORS_BRIGHT_BG = {
            new Color(0x3182BD), new Color(0xD9D9D9),
            new Color(0xD73027)
    };
    private static final Color[] ALPHA_COLORS_DARK_BG = {
            new Color(0x56B4E9), new Color(0xFFFFFF),
            new Color(0xFF5A5A)
    };

    private ReportChartsDialog(Component parent, ReportChartData data) {
        super(data.module + " Report Charts");
        setContentPane(new JScrollPane(new Dashboard(data)));
        getContentPane().setBackground(Color.WHITE);
        setSize(1040, 760);
        setLocationRelativeTo(parent);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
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

    private interface Painter {
        void paint(Graphics2D g);
    }

    static final class Region {
        public final Rectangle rect;
        public final String role;
        public final String label;

        Region(Rectangle rect, String role, String label) {
            this.rect = rect;
            this.role = role;
            this.label = label;
        }
    }

    static final class LayoutAudit {
        boolean enabled;
        final List<Region> headers = new ArrayList<Region>();
        final List<Region> panels = new ArrayList<Region>();
        final List<Region> frames = new ArrayList<Region>();
        final List<Region> titles = new ArrayList<Region>();
        final List<Region> texts = new ArrayList<Region>();
        final List<Region> axes = new ArrayList<Region>();
        final List<Region> ticks = new ArrayList<Region>();

        void clear() {
            headers.clear();
            panels.clear();
            frames.clear();
            titles.clear();
            texts.clear();
            axes.clear();
            ticks.clear();
        }
    }

    private abstract static class ChartCanvas extends JPanel {
        final ReportChartData data;
        final MiniChartPalette miniPalette;
        final LayoutAudit audit;

        ChartCanvas(ReportChartData data, LayoutAudit audit) {
            this.data = data;
            this.audit = audit;
            this.miniPalette = MiniChartPalette.forLuminance(
                    data.trajectoryBackgroundLuminance);
            setBackground(Color.WHITE);
            setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        abstract int contentHeight();

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(PANEL_WIDTH, contentHeight());
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        void paintCanvas(Graphics graphics, Painter painter) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                recordPanelRegion();
                painter.paint(g);
            } finally {
                g.dispose();
            }
        }

        private int[] offsetInDashboard() {
            int x = 0;
            int y = 0;
            Component current = this;
            while (current != null && !(current instanceof Dashboard)) {
                x += current.getX();
                y += current.getY();
                current = current.getParent();
            }
            return new int[]{x, y};
        }

        private Rectangle toDashboard(Rectangle local) {
            int[] offset = offsetInDashboard();
            return new Rectangle(local.x + offset[0], local.y + offset[1],
                    local.width, local.height);
        }

        private Rectangle textBounds(Graphics2D g, String text, int x, int y) {
            Rectangle2D bounds = g.getFontMetrics().getStringBounds(text, g);
            return new Rectangle(
                    Math.round(x + (float) bounds.getMinX()),
                    Math.round(y + (float) bounds.getMinY()),
                    Math.max(1, Math.round((float) bounds.getWidth())),
                    Math.max(1, Math.round((float) bounds.getHeight())));
        }

        private void recordPanelRegion() {
            if (audit == null || !audit.enabled) {
                return;
            }
            int[] offset = offsetInDashboard();
            audit.panels.add(new Region(
                    new Rectangle(offset[0], offset[1], getWidth(), getHeight()),
                    "PANEL", getClass().getSimpleName()));
        }

        void recordText(Graphics2D g, String text, int x, int y, String role) {
            if (audit == null || !audit.enabled || text == null
                    || text.isEmpty()) {
                return;
            }
            Region region = new Region(toDashboard(textBounds(g, text, x, y)),
                    role, text);
            if ("AXIS".equals(role)) {
                audit.axes.add(region);
            } else if ("TICK".equals(role)) {
                audit.ticks.add(region);
            } else {
                audit.texts.add(region);
            }
        }

        void recordAxisRegion(Rectangle local, String label) {
            if (audit == null || !audit.enabled) {
                return;
            }
            audit.axes.add(new Region(toDashboard(local), "AXIS", label));
        }

        void recordFrame(Rectangle local, String label) {
            if (audit == null || !audit.enabled) {
                return;
            }
            audit.frames.add(new Region(toDashboard(local), "FRAME", label));
        }

        void recordTitle(Graphics2D g, String text, int x, int y) {
            if (audit == null || !audit.enabled || text == null
                    || text.isEmpty()) {
                return;
            }
            audit.titles.add(new Region(
                    toDashboard(textBounds(g, text, x, y)), "TITLE", text));
        }

        void paintForAudit(Graphics2D g) {
            int[] offset = offsetInDashboard();
            Graphics2D canvasGraphics = (Graphics2D) g.create(
                    offset[0], offset[1], getWidth(), getHeight());
            try {
                paint(canvasGraphics);
            } finally {
                canvasGraphics.dispose();
            }
        }

        boolean darkPalette() {
            return data.trajectoryBackgroundLuminance < 0.4;
        }

        Metric diagnosticMetric(String key, String label, String unit,
                                double value, boolean available) {
            return new Metric(key, label, unit, value, Direction.HIGHER,
                    0.0, 1.0, 0.0, 0.0, false, available);
        }

        Metric diagnosticFractionMetric(String key, String label,
                                        double value, boolean available) {
            return diagnosticFractionMetric(key, label, value, available, null);
        }

        Metric diagnosticFractionMetric(String key, String label,
                                        double value, boolean available,
                                        String detail) {
            return new Metric(key, label, "", value, Direction.HIGHER,
                    0.0, 1.0, 0.0, 0.0, false, available, true, detail);
        }

        Metric gradedFractionMetric(String key, String label, double value,
                                    boolean available, Direction direction,
                                    double good, double warn, String detail) {
            return new Metric(key, label, "", value, direction,
                    0.0, 1.0, good, warn, true, available, true, detail);
        }

        double[] toDoubles(int[] values) {
            double[] out = new double[values.length];
            for (int i = 0; i < values.length; i++) {
                out[i] = values[i];
            }
            return out;
        }

        int[] frameRange() {
            int first = Integer.MAX_VALUE;
            int last = 0;
            for (Track track : data.tracks) {
                if (track == null || track.points().isEmpty()) {
                    continue;
                }
                first = Math.min(first, track.firstFrame());
                last = Math.max(last, track.lastFrame());
            }
            if (first == Integer.MAX_VALUE) {
                return new int[]{1, 1};
            }
            return new int[]{first, last};
        }

        int cardGroupHeight(List<MetricGroup> groups, boolean majorTitles) {
            return cardGroupHeight(groups, majorTitles, null);
        }

        int cardGroupHeight(List<MetricGroup> groups, boolean majorTitles,
                            String skippedTitle) {
            int height = 0;
            for (MetricGroup group : groups) {
                int rows = Math.max(1,
                        (group.metrics.size() + group.columns - 1) / group.columns);
                boolean skipTitle = skippedTitle != null
                        && skippedTitle.equals(group.title);
                height += (skipTitle ? 0 : (majorTitles ? 20 : 18))
                        + rows * 124 + 8;
            }
            return height;
        }

        int drawCardGroups(Graphics2D g, int y,
                           List<MetricGroup> groups) {
            return drawCardGroups(g, y, groups, false);
        }

        int drawCardGroups(Graphics2D g, int y,
                           List<MetricGroup> groups, boolean majorTitles) {
            return drawCardGroups(g, y, groups, majorTitles, null);
        }

        int drawCardGroups(Graphics2D g, int y,
                           List<MetricGroup> groups, boolean majorTitles,
                           String skippedTitle) {
            int gap = 16;
            for (MetricGroup group : groups) {
                boolean skipTitle = skippedTitle != null
                        && skippedTitle.equals(group.title);
                if (!skipTitle) {
                    g.setColor(TEXT);
                    g.setFont(majorTitles ? SECTION : SUBSECTION);
                    g.drawString(group.title, 28, y);
                    recordText(g, group.title, 28, y, "TEXT");
                    y += majorTitles ? 20 : 18;
                }
                int cardWidth = (PANEL_WIDTH - 56
                        - (group.columns - 1) * gap) / group.columns;
                int count = group.metrics.size();
                for (int i = 0; i < count; i++) {
                    drawCard(g, group.metrics.get(i),
                            28 + (i % group.columns) * (cardWidth + gap),
                            y + (i / group.columns) * 124, cardWidth, 108);
                }
                int rows = Math.max(1,
                        (count + group.columns - 1) / group.columns);
                y += rows * 124 + 8;
            }
            return y;
        }

        void drawCard(Graphics2D g, Metric metric, int x, int y,
                      int width, int height) {
            Color color = gradeColor(metric.grade());
            g.setColor(tint(color));
            g.fillRoundRect(x, y, width, height, 12, 12);
            g.setColor(color);
            g.setStroke(new BasicStroke(metric.available ? 2.0f : 1.0f));
            g.drawRoundRect(x, y, width, height, 12, 12);
            g.setColor(TEXT);
            g.setFont(LABEL);
            int labelY = y + 24;
            for (String line : metric.label.split("\\n", -1)) {
                g.drawString(line, x + 14, labelY);
                labelY += 16;
            }
            g.setColor(color);
            g.setFont(VALUE);
            String unit = metric.unit.isEmpty() ? "" : " " + metric.unit;
            String main = metric.formattedValue() + unit;
            g.drawString(main, x + 14, y + 68);
            if (metric.detail != null) {
                int mainWidth = g.getFontMetrics(VALUE).stringWidth(main);
                g.setColor(MUTED);
                g.setFont(DETAIL);
                g.drawString(" " + metric.detail, x + 14 + mainWidth, y + 66);
            }
            g.setFont(SMALL);
            g.setColor(color);
            g.drawString(metric.initialJudgment(), x + 14, y + 94);
        }

        int drawBarSection(Graphics2D g, String title,
                           List<Metric> metrics, int y) {
            g.setColor(TEXT);
            g.setFont(SECTION);
            g.drawString(title, 28, y);
            recordText(g, title, 28, y, "TEXT");
            y += 20;
            for (Metric metric : metrics) {
                drawBarRow(g, metric, y);
                y += 36;
            }
            return y + 8;
        }

        void drawBarRow(Graphics2D g, Metric metric, int y) {
            int barX = 276;
            int barWidth = 540;
            int barY = y + 4;
            int barHeight = 16;
            g.setColor(TEXT);
            g.setFont(LABEL);
            g.drawString(metric.label.split("\\n", -1)[0], 28, y + 18);
            g.setColor(BAR_BG);
            g.fillRect(barX, barY, barWidth, barHeight);
            if (metric.available) {
                double span = metric.max - metric.min;
                if (span > 0.0) {
                    double ratio = (metric.value - metric.min) / span;
                    ratio = Math.max(0.0, Math.min(1.0, ratio));
                    g.setColor(gradeColor(metric.grade()));
                    g.fillRect(barX, barY,
                            (int) Math.round(barWidth * ratio), barHeight);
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
            g.drawString(metric.formattedValue() + suffix, 836, y + 18);
            g.setColor(UNAVAILABLE);
            g.setFont(SMALL);
            g.drawString(formatRange(metric, metric.min), barX, y + 33);
            g.drawString(formatRange(metric, metric.max),
                    barX + barWidth - 22, y + 33);
        }

        void drawBadge(Graphics2D g, int x, int y,
                       String text, Color color) {
            g.setColor(tint(color));
            g.fillRoundRect(x, y - 14, 130, 22, 10, 10);
            g.setColor(color);
            g.drawRoundRect(x, y - 14, 130, 22, 10, 10);
            g.setFont(LABEL);
            g.drawString(text, x + 12, y + 1);
        }

        void drawLegend(Graphics2D g, int x, int y) {
            String[] labels = {"within range", "review", "outside range",
                    "reference", "unavailable"};
            Color[] colors = {GOOD, WARN, BAD, INFO, UNAVAILABLE};
            g.setFont(SMALL);
            int cursor = x;
            for (int i = 0; i < labels.length; i++) {
                g.setColor(colors[i]);
                g.fillRect(cursor, y - 10, 12, 12);
                g.setColor(TEXT);
                g.drawString(labels[i], cursor + 18, y);
                cursor += 18 + g.getFontMetrics().stringWidth(labels[i]) + 24;
            }
            g.setColor(UNAVAILABLE);
            g.drawString("Card color = threshold band; text = initial judgment",
                    x, y + 18);
        }

        void drawMiniFrame(Graphics2D g, int x, int y, int w, int h,
                           String title) {
            drawMiniFrame(g, x, y, w, h, title, null);
        }

        void drawMiniFrame(Graphics2D g, int x, int y, int w, int h,
                           String title, String judgment) {
            String fullTitle = judgment == null || judgment.isEmpty()
                    ? title : title + " — " + judgment;
            recordFrame(new Rectangle(x, y, w, h), fullTitle);
            g.setColor(miniPalette.frameBackground);
            g.fillRect(x, y, w, h);
            g.setColor(miniPalette.border);
            g.drawRect(x, y, w, h);
            g.setFont(SUBSECTION);
            recordTitle(g, fullTitle, x + 8, y + 16);
            if (judgment == null || judgment.isEmpty()) {
                g.setColor(miniPalette.text);
                g.drawString(title, x + 8, y + 16);
                return;
            }
            String prefix = title + " — ";
            g.setColor(miniPalette.text);
            g.drawString(prefix, x + 8, y + 16);
            g.setColor(diagnosticAccent());
            g.drawString(judgment,
                    x + 8 + g.getFontMetrics().stringWidth(prefix), y + 16);
        }

        Color diagnosticAccent() {
            return darkPalette() ? new Color(0x56B4E9) : INFO;
        }

        void drawAxisTitles(Graphics2D g, int px, int py, int pw,
                            int ph, String xTitle, String yTitle) {
            Color color = darkPalette() ? Color.WHITE : TEXT;
            if (yTitle != null && !yTitle.isEmpty()) {
                Graphics2D vertical = (Graphics2D) g.create();
                try {
                    vertical.setFont(AXIS_TITLE);
                    int width = vertical.getFontMetrics().stringWidth(yTitle);
                    if (width > ph - 8) {
                        vertical.setFont(AXIS_TITLE_COMPACT);
                        width = vertical.getFontMetrics().stringWidth(yTitle);
                    }
                    int ascent = vertical.getFontMetrics().getAscent();
                    int descent = vertical.getFontMetrics().getDescent();
                    recordAxisRegion(new Rectangle(
                            px - 24 - ascent / 2, py + ph / 2 - width / 2,
                            ascent + descent, width), "Y: " + yTitle);
                    vertical.setColor(color);
                    vertical.translate(px - 24, py + ph / 2);
                    vertical.rotate(-Math.PI / 2);
                    vertical.drawString(yTitle, -width / 2, ascent / 2);
                } finally {
                    vertical.dispose();
                }
            }
            if (xTitle != null && !xTitle.isEmpty()) {
                g.setFont(AXIS_TITLE);
                int width = g.getFontMetrics().stringWidth(xTitle);
                if (width > pw) {
                    g.setFont(AXIS_TITLE_COMPACT);
                    width = g.getFontMetrics().stringWidth(xTitle);
                }
                int titleX = px + Math.max(0, (pw - width) / 2);
                int titleY = py + ph + 30;
                g.setColor(color);
                g.drawString(xTitle, titleX, titleY);
                recordText(g, xTitle, titleX, titleY, "AXIS");
            }
            g.setFont(SMALL);
        }

        void drawMiniBars(Graphics2D g, int x, int y, int w, int h,
                          int[] counts, Color fixedColor,
                          double lo, double hi, boolean decimals) {
            int px = x + 30;
            int py = y + 22;
            int pw = w - 38;
            int ph = h - 60;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            int maxCount = 1;
            for (int count : counts) {
                maxCount = Math.max(maxCount, count);
            }
            drawCountAxis(g, px, py, pw, ph, maxCount);
            double binW = pw / (double) counts.length;
            for (int i = 0; i < counts.length; i++) {
                int barH = (int) Math.round(ph * counts[i] / (double) maxCount);
                if (fixedColor == null) {
                    double t = counts.length == 1 ? 1.0
                            : i / (double) (counts.length - 1);
                    g.setColor(lengthColor(t,
                            data.trajectoryBackgroundLuminance));
                } else {
                    g.setColor(fixedColor);
                }
                g.fillRect(px + (int) Math.round(i * binW) + 1,
                        py + ph - barH, Math.max(1, (int) binW - 2), barH);
            }
            drawHorizontalAxis(g, px, py + ph, pw, lo, hi, decimals);
        }

        void drawHorizontalAxis(Graphics2D g, int px, int py, int pw,
                                double lo, double hi, boolean decimals) {
            double[] ticks = ReportChartData.linearTicks(lo, hi, 5);
            g.setFont(SMALL);
            for (double tick : ticks) {
                int tx = px + (int) Math.round(
                        (tick - lo) / Math.max(1e-9, hi - lo) * pw);
                g.setColor(miniPalette.border);
                g.drawLine(tx, py, tx, py + 4);
                String label = decimals
                        ? String.format(Locale.US, "%.1f", Double.valueOf(tick))
                        : String.valueOf((int) Math.round(tick));
                int labelW = g.getFontMetrics().stringWidth(label);
                int labelX = tx - labelW / 2;
                if (labelX < px) {
                    labelX = px;
                } else if (labelX + labelW > px + pw) {
                    labelX = px + pw - labelW;
                }
                g.setColor(miniPalette.text);
                g.drawString(label, labelX, py + 16);
                recordText(g, label, labelX, py + 16, "TICK");
            }
        }

        void drawCountAxis(Graphics2D g, int px, int py,
                           int pw, int ph, int maxCount) {
            int[] ticks = ReportChartData.countAxisTicks(maxCount);
            g.setFont(SMALL);
            for (int tick : ticks) {
                int lineY = py + ph - (int) Math.round(
                        ph * tick / (double) maxCount);
                g.setColor(miniPalette.border);
                g.drawLine(px, lineY, px + pw, lineY);
                String label = String.valueOf(tick);
                g.setColor(miniPalette.text);
                int labelX = px - 6 - g.getFontMetrics().stringWidth(label);
                g.drawString(label, labelX, lineY + 4);
                recordText(g, label, labelX, lineY + 4, "TICK");
            }
        }

        void drawValueAxis(Graphics2D g, int px, int py,
                           int pw, int ph, double min, double max) {
            g.setFont(SMALL);
            String[] labels = {
                    String.format(Locale.US, "%.0f", Double.valueOf(max)),
                    String.format(Locale.US, "%.0f", Double.valueOf(min))
            };
            int[] ys = {py, py + ph};
            for (int i = 0; i < labels.length; i++) {
                g.setColor(miniPalette.border);
                g.drawLine(px, ys[i], px + pw, ys[i]);
                g.setColor(miniPalette.text);
                int labelX = px - 6 - g.getFontMetrics().stringWidth(labels[i]);
                int labelY = ys[i] + (i == 0 ? 10 : 3);
                g.drawString(labels[i], labelX, labelY);
                recordText(g, labels[i], labelX, labelY, "TICK");
            }
        }

        void drawDualLineChart(Graphics2D g, int x, int y, int w,
                               int h, int[] detections, int[] active,
                               int first, int last) {
            drawMiniFrame(g, x, y, w, h,
                    "Detections vs active tracks / frame",
                    ReportChartData.coverageAgreementPattern(detections, active));
            int px = x + 34;
            int py = y + 22;
            int pw = w - 42;
            int ph = h - 60;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            int maxCount = 1;
            for (int i = 0; i < detections.length; i++) {
                maxCount = Math.max(maxCount, detections[i]);
                if (i < active.length) {
                    maxCount = Math.max(maxCount, active[i]);
                }
            }
            drawCountAxis(g, px, py, pw, ph, maxCount);
            drawSeries(g, detections, px, py, pw, ph, maxCount,
                    miniPalette.fixedBar, false, false);
            drawSeries(g, active, px, py, pw, ph, maxCount,
                    new Color(0xE0820C), true, true);
            g.setFont(SMALL);
            int legendX = px + pw - 150;
            drawSeriesLegend(g, legendX, py + 12, miniPalette.fixedBar,
                    false, false, "detections");
            drawSeriesLegend(g, legendX, py + 26, new Color(0xE0820C),
                    true, true, "active tracks");
            drawHorizontalAxis(g, px, py + ph, pw, first, last, false);
            drawAxisTitles(g, px, py, pw, ph, "Frame", "Count");
        }

        void drawSeries(Graphics2D g, int[] values, int px, int py,
                        int pw, int ph, int maxCount, Color color,
                        boolean dashed, boolean squareMarkers) {
            if (values.length < 2) {
                return;
            }
            Stroke previousStroke = g.getStroke();
            g.setColor(color);
            g.setStroke(dashed
                    ? new BasicStroke(1.4f, BasicStroke.CAP_ROUND,
                            BasicStroke.JOIN_ROUND, 1.0f,
                            new float[]{4.0f, 3.0f}, 0.0f)
                    : new BasicStroke(1.4f));
            int previousX = px;
            int previousY = py + ph - (int) Math.round(
                    ph * values[0] / (double) maxCount);
            for (int i = 1; i < values.length; i++) {
                int currentX = px + (int) Math.round(
                        (i / (double) (values.length - 1)) * pw);
                int currentY = py + ph - (int) Math.round(
                        ph * values[i] / (double) maxCount);
                g.drawLine(previousX, previousY, currentX, currentY);
                previousX = currentX;
                previousY = currentY;
            }
            g.setStroke(previousStroke);
            int markerStep = Math.max(1, (int) Math.ceil(values.length / 30.0));
            for (int i = 0; i < values.length; i += markerStep) {
                int markerX = px + (int) Math.round(
                        (i / (double) (values.length - 1)) * pw);
                int markerY = py + ph - (int) Math.round(
                        ph * values[i] / (double) maxCount);
                if (squareMarkers) {
                    g.drawRect(markerX - 3, markerY - 3, 6, 6);
                } else {
                    g.drawOval(markerX - 3, markerY - 3, 6, 6);
                }
            }
        }

        void drawSeriesLegend(Graphics2D g, int x, int y, Color color,
                              boolean dashed, boolean squareMarker,
                              String label) {
            Stroke previousStroke = g.getStroke();
            g.setColor(color);
            g.setStroke(dashed
                    ? new BasicStroke(1.2f, BasicStroke.CAP_ROUND,
                            BasicStroke.JOIN_ROUND, 1.0f,
                            new float[]{3.0f, 2.0f}, 0.0f)
                    : new BasicStroke(1.2f));
            g.drawLine(x, y, x + 14, y);
            g.setStroke(previousStroke);
            if (squareMarker) {
                g.drawRect(x + 5, y - 3, 6, 6);
            } else {
                g.drawOval(x + 5, y - 3, 6, 6);
            }
            g.drawString(label, x + 20, y + 4);
        }

        String formatRange(Metric metric, double value) {
            if (metric.percent) {
                return String.format(Locale.US, "%.0f%%",
                        Double.valueOf(value * 100.0));
            }
            if (value == Math.rint(value) && Math.abs(value) < 1000.0) {
                return String.format(Locale.US, "%.0f", Double.valueOf(value));
            }
            return String.format(Locale.US, "%.2f", Double.valueOf(value));
        }

        Color gradeColor(Grade grade) {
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

        Color tint(Color color) {
            return new Color(
                    color.getRed() + (255 - color.getRed()) * 4 / 5,
                    color.getGreen() + (255 - color.getGreen()) * 4 / 5,
                    color.getBlue() + (255 - color.getBlue()) * 4 / 5);
        }

        static Color lengthColor(double t, double backgroundLuminance) {
            double value = Double.isNaN(t) ? 0.0 : Math.max(0.0, Math.min(1.0, t));
            Color[] palette = backgroundLuminance < 0.4
                    ? LENGTH_COLORS_DARK_BG : LENGTH_COLORS_BRIGHT_BG;
            double scaled = value * (palette.length - 1);
            int index = (int) Math.min(palette.length - 2, Math.floor(scaled));
            double f = scaled - index;
            Color a = palette[index];
            Color b = palette[index + 1];
            return new Color(
                    (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * f),
                    (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * f),
                    (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * f));
        }

        static Color divergingColor(double t, double backgroundLuminance) {
            double value = Double.isNaN(t) ? 0.5 : Math.max(0.0, Math.min(1.0, t));
            Color[] palette = backgroundLuminance < 0.4
                    ? ALPHA_COLORS_DARK_BG : ALPHA_COLORS_BRIGHT_BG;
            double scaled = value * (palette.length - 1);
            int index = (int) Math.min(palette.length - 2, Math.floor(scaled));
            double f = scaled - index;
            Color a = palette[index];
            Color b = palette[index + 1];
            return new Color(
                    (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * f),
                    (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * f),
                    (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * f));
        }

        static Color shortTrackColor(double backgroundLuminance) {
            return backgroundLuminance < 0.4
                    ? new Color(0x777777) : new Color(0x9E9E9E);
        }
    }

    private static final class Dashboard extends JPanel implements Scrollable {
        private final List<SectionPanel> sections = new ArrayList<SectionPanel>();
        private final List<ChartCanvas> canvases = new ArrayList<ChartCanvas>();
        private final LayoutAudit audit = new LayoutAudit();

        Dashboard(ReportChartData data) {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(Color.WHITE);
            addComponent(new HeaderPanel(data, audit));
            addSection("Overview", new OverviewPanel(data, audit));
            addSection("Trajectories", new TrajectoriesPanel(data, audit));
            addSection("Diagnostics", new DiagnosticsPanel(data, audit));
            if (data.trackingEventsAvailable) {
                addSection("Events", new EventsPanel(data, audit));
            }
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect,
                                              int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect,
                                               int orientation, int direction) {
            return Math.max(16, orientation == SwingConstants.VERTICAL
                    ? visibleRect.height : visibleRect.width);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }

        void enableLayoutAudit() {
            audit.enabled = true;
            audit.clear();
        }

        LayoutAudit layoutAudit() {
            return audit;
        }

        void recordLayoutRegions() {
            if (!audit.enabled) {
                return;
            }
            audit.clear();
            for (SectionPanel section : sections) {
                Rectangle bounds = SwingUtilities.convertRectangle(
                        section.header, section.header.getBounds(), this);
                audit.headers.add(new Region(
                        bounds, "HEADER", section.header.getText()));
            }
        }

        private void addComponent(JComponent component) {
            component.setAlignmentX(Component.LEFT_ALIGNMENT);
            if (component instanceof ChartCanvas) {
                canvases.add((ChartCanvas) component);
            }
            add(component);
            add(Box.createVerticalStrut(8));
        }

        private SectionPanel addSection(String title, ChartCanvas content) {
            SectionPanel section = new SectionPanel(title, content);
            sections.add(section);
            canvases.add(content);
            addComponent(section);
            return section;
        }

        void paintAudit(Graphics2D g) {
            for (ChartCanvas canvas : canvases) {
                canvas.paintForAudit(g);
            }
        }
    }

    private static final class SectionPanel extends JPanel {
        private final JButton header;
        private final ChartCanvas content;
        private final String title;

        SectionPanel(String title, ChartCanvas content) {
            this.title = title;
            this.content = content;
            setLayout(new BorderLayout());
            setBackground(Color.WHITE);
            setAlignmentX(Component.LEFT_ALIGNMENT);
            header = new JButton("- " + title);
            header.setHorizontalAlignment(SwingConstants.LEFT);
            header.setFont(SECTION);
            header.setBackground(BAR_BG);
            header.setForeground(TEXT);
            header.setFocusPainted(false);
            header.setBorder(new EmptyBorder(6, 10, 6, 10));
            header.setMaximumSize(new Dimension(PANEL_WIDTH, 36));
            header.addActionListener(event -> setExpanded(
                    !content.isVisible()));
            add(header, BorderLayout.NORTH);
            add(content, BorderLayout.CENTER);
        }

        void setExpanded(boolean expanded) {
            content.setVisible(expanded);
            header.setText((expanded ? "- " : "+ ") + title);
            revalidate();
            repaint();
        }

        @Override
        public Dimension getMaximumSize() {
            Dimension preferred = getPreferredSize();
            return new Dimension(PANEL_WIDTH, preferred.height);
        }
    }

    private static final class HeaderPanel extends ChartCanvas {
        HeaderPanel(ReportChartData data, LayoutAudit audit) {
            super(data, audit);
        }

        @Override
        int contentHeight() {
            return 120;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            paintCanvas(graphics, g -> {
                g.setColor(TEXT);
                g.setFont(TITLE);
                g.drawString(data.module + " Report Charts", 28, 30);
                g.setFont(SMALL);
                g.drawString("Source: " + data.source, 28, 52);
                if (data.groundTruthAvailable) {
                    drawBadge(g, 28, 74, "GT available", GOOD);
                }
                drawLegend(g, 28, 96);
            });
        }
    }

    private static final class OverviewPanel extends ChartCanvas {
        OverviewPanel(ReportChartData data, LayoutAudit audit) {
            super(data, audit);
        }

        private List<MetricGroup> diagnosticGroups() {
            if (data.tracks.isEmpty()) {
                return Collections.emptyList();
            }
            int trackCount = 0;
            for (Track track : data.tracks) {
                if (track != null && !track.points().isEmpty()) {
                    trackCount++;
                }
            }
            ReportChartData.FitReliability fits =
                    ReportChartData.fitReliability(data.tracks);
            double near = ReportChartData.nearThresholdStepFraction(
                    ReportChartData.stepDistances(data.tracks),
                    data.maxDisplacementPx, 0.8);
            List<Metric> cards = Arrays.asList(
                    gradedFractionMetric("gap_track_fraction",
                            "Tracks with gap links",
                            ReportChartData.gapTrackFraction(data.tracks),
                            true, Direction.LOWER, 0.20, 0.50, null),
                    gradedFractionMetric("near_threshold_fraction",
                            "Steps >= 0.8 x maxDisp", near,
                            Double.isFinite(near), Direction.LOWER,
                            0.05, 0.20, null),
                    gradedFractionMetric("d_reliable_tracks",
                            "Reliable D fits",
                            fitFraction(fits.dReliable, trackCount),
                            trackCount > 0, Direction.HIGHER,
                            0.50, 0.25, fitDetail(fits.dReliable, trackCount)),
                    gradedFractionMetric("alpha_reliable_tracks",
                            "Reliable alpha fits",
                            fitFraction(fits.alphaReliable, trackCount),
                            trackCount > 0, Direction.HIGHER,
                            0.50, 0.25,
                            fitDetail(fits.alphaReliable, trackCount)));
            return Arrays.asList(
                    new MetricGroup("Diagnostic summary", cards, 4));
        }

        private List<MetricGroup> parameterGroups() {
            if (!"Tracking".equals(data.module)) {
                return Collections.emptyList();
            }
            List<Metric> cards = new ArrayList<Metric>();
            cards.add(diagnosticMetric("track_count", "Tracks", "",
                    data.tracks.size(), true));
            cards.add(diagnosticMetric("max_displacement_px",
                    "Max displacement", "px", data.maxDisplacementPx,
                    Double.isFinite(data.maxDisplacementPx)));
            String pointSource = data.detectionPointSource;
            cards.add(new Metric("detection_points", "Detection points", "",
                    data.detectionPointCount, Direction.HIGHER,
                    0.0, Math.max(10.0, data.detectionPointCount * 1.25),
                    0.0, 0.0, false, !pointSource.isEmpty(), false,
                    pointSource.isEmpty() ? null : "(" + pointSource + ")"));
            if (data.trackingEventsAvailable) {
                cards.add(new Metric("event_count", "GT events", "",
                        data.trackingEvents.size(), Direction.HIGHER,
                        0.0, Math.max(4.0, data.trackingEvents.size()),
                        0.0, 0.0, false, true, false, null, false,
                        ReportChartData.gtEventJudgment(data.trackingEvents)));
            }
            return Arrays.asList(
                    new MetricGroup("Parameter snapshot", cards, 4));
        }

        private double fitFraction(int reliable, int total) {
            return total > 0 ? reliable / (double) total : 0.0;
        }

        private String fitDetail(int reliable, int total) {
            return "(" + reliable + "/" + total + ")";
        }

        @Override
        int contentHeight() {
            int height = CONTENT_TOP_PAD + 20;
            height += cardGroupHeight(data.primaryGroups, false,
                    "Track behaviour");
            height += cardGroupHeight(diagnosticGroups(), false);
            height += cardGroupHeight(parameterGroups(), false);
            if (!data.groundTruth.isEmpty()) {
                height += 34 + data.groundTruth.size() * 36;
            }
            if (!data.supporting.isEmpty()) {
                height += 34 + data.supporting.size() * 36;
            }
            height += cardGroupHeight(data.ablationGroups, true);
            return height + 16;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            paintCanvas(graphics, g -> {
                int y = CONTENT_TOP_PAD;
                g.setColor(TEXT);
                g.setFont(SECTION);
                g.drawString("Evaluation Metrics", 28, y);
                recordText(g, "Evaluation Metrics", 28, y, "TEXT");
                y += 20;
                y = drawCardGroups(g, y, data.primaryGroups, false,
                        "Track behaviour");
                y = drawCardGroups(g, y, diagnosticGroups(), false);
                y = drawCardGroups(g, y, parameterGroups(), false);
                if (!data.groundTruth.isEmpty()) {
                    y = drawBarSection(g, "Ground truth", data.groundTruth, y);
                }
                if (!data.supporting.isEmpty()) {
                    y = drawBarSection(g, "Supporting evaluation metrics",
                            data.supporting, y);
                }
                if (!data.ablationGroups.isEmpty()) {
                    drawCardGroups(g, y, data.ablationGroups, true);
                }
            });
        }
    }

    private static final class TrajectoriesPanel extends ChartCanvas {
        TrajectoriesPanel(ReportChartData data, LayoutAudit audit) {
            super(data, audit);
        }

        @Override
        int contentHeight() {
            if (data.tracks.isEmpty()) {
                return 48;
            }
            return CONTENT_TOP_PAD + 16 + 18 + 232 + 22 + 160 + 12
                    + 160 + 12 + 160 + 8 + 8;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            paintCanvas(graphics, g -> {
                int y = CONTENT_TOP_PAD;
                if (data.tracks.isEmpty()) {
                    g.setColor(miniPalette.unavailable);
                    g.setFont(SMALL);
                    g.drawString("No tracks available.", 28, y + 12);
                    return;
                }
                drawTrajectoryOverview(g, y);
            });
        }

        private void drawTrajectoryOverview(Graphics2D g, int y) {
            g.setColor(UNAVAILABLE);
            g.setFont(SMALL);
            String note = "Track paths in XY, coloured by length / D / α "
                    + "(grey = too short to fit)";
            g.drawString(note, 28, y);
            recordText(g, note, 28, y, "TEXT");
            y += 16;

            double minX = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            int minLen = Integer.MAX_VALUE;
            int maxLen = 0;
            int minFrame = Integer.MAX_VALUE;
            int maxFrame = 0;
            for (Track track : data.tracks) {
                if (track == null || track.points().isEmpty()) {
                    continue;
                }
                minLen = Math.min(minLen, track.size());
                maxLen = Math.max(maxLen, track.size());
                for (Track.Point point : track.points()) {
                    minX = Math.min(minX, point.spot.x);
                    maxX = Math.max(maxX, point.spot.x);
                    minY = Math.min(minY, point.spot.y);
                    maxY = Math.max(maxY, point.spot.y);
                    minFrame = Math.min(minFrame, point.spot.frame);
                    maxFrame = Math.max(maxFrame, point.spot.frame);
                }
            }
            if (!Double.isFinite(minX)) {
                minX = 0.0;
                maxX = 1.0;
                minY = 0.0;
                maxY = 1.0;
                minLen = 0;
                maxLen = 1;
                minFrame = 0;
                maxFrame = 1;
            }
            double originX = minX;
            double originY = minY;
            double worldW = Math.max(1.0, maxX - minX);
            double worldH = Math.max(1.0, maxY - minY);
            Image background = data.trajectoryBackground;
            if (background != null) {
                int bw = background.getWidth(null);
                int bh = background.getHeight(null);
                if (bw > 0 && bh > 0) {
                    originX = 0.0;
                    originY = 0.0;
                    worldW = bw;
                    worldH = bh;
                } else {
                    background = null;
                }
            }

            Map<Integer, ReportChartData.DiffusionFit> fits =
                    new HashMap<Integer, ReportChartData.DiffusionFit>();
            List<Double> logDs = new ArrayList<Double>();
            List<Double> alphas = new ArrayList<Double>();
            double minLogD = Double.POSITIVE_INFINITY;
            double maxLogD = Double.NEGATIVE_INFINITY;
            for (Track track : data.tracks) {
                if (track == null || track.points().size() < 2) {
                    continue;
                }
                ReportChartData.DiffusionFit fit =
                        ReportChartData.fitDiffusion(track);
                if (fit != null) {
                    fits.put(Integer.valueOf(track.id()), fit);
                    if (fit.dReliable && fit.d > 0.0) {
                        double logD = Math.log(fit.d);
                        minLogD = Math.min(minLogD, logD);
                        maxLogD = Math.max(maxLogD, logD);
                        logDs.add(Double.valueOf(logD));
                    }
                    if (fit.alphaReliable) {
                        alphas.add(Double.valueOf(fit.alpha));
                    }
                }
            }
            if (!Double.isFinite(minLogD)) {
                minLogD = 0.0;
                maxLogD = 1.0;
            }

            String lengthPattern = ReportChartData.trackLengthPattern(data.tracks);
            String dPattern = ReportChartData.diffusionDPattern(
                    toDoubleArray(logDs));
            String alphaPattern = ReportChartData.alphaPattern(
                    toDoubleArray(alphas));

            int panelGap = 12;
            int panelW = (PANEL_WIDTH - 56 - 2 * panelGap) / 3;
            int panelH = 232;
            int panelY = y + 18;
            drawTrajPanel(g, 28, panelY, panelW, panelH, 0,
                    originX, originY, worldW, worldH, background,
                    minLen, maxLen, minLogD, maxLogD, fits,
                    "Length (frames)", lengthPattern);
            drawTrajPanel(g, 28 + panelW + panelGap, panelY, panelW, panelH, 1,
                    originX, originY, worldW, worldH, background,
                    minLen, maxLen, minLogD, maxLogD, fits,
                    "D (px²/frame, log)", dPattern);
            drawTrajPanel(g, 28 + 2 * (panelW + panelGap), panelY,
                    panelW, panelH, 2,
                    originX, originY, worldW, worldH, background,
                    minLen, maxLen, minLogD, maxLogD, fits,
                    "α (motion type)", alphaPattern);

            int miniY = panelY + panelH + 22;
            int miniGap = 12;
            int miniW = (PANEL_WIDTH - 56 - miniGap) / 2;
            int miniH = 160;
            drawLengthHistogram(g, 28, miniY, miniW, miniH, minLen, maxLen);
            drawTrackTimeline(g, 28 + miniW + miniGap, miniY, miniW, miniH,
                    minLen, maxLen, minFrame, maxFrame);
            int secondMiniY = miniY + miniH + miniGap;
            drawStepSizeHistogram(g, 28, secondMiniY, miniW, miniH);
            drawMsdChart(g, 28 + miniW + miniGap, secondMiniY, miniW, miniH,
                    minLen, maxLen);
            int bottomY = secondMiniY + miniH + 12;
            int halfW = (PANEL_WIDTH - 56 - miniGap) / 2;
            drawDirectionRose(g, 28, bottomY, halfW, 160);
            drawActivityChart(g, 28 + halfW + miniGap, bottomY,
                    halfW, 160, minFrame, maxFrame);
        }

        private double[] toDoubleArray(List<Double> values) {
            double[] out = new double[values.size()];
            for (int i = 0; i < out.length; i++) {
                out[i] = values.get(i).doubleValue();
            }
            return out;
        }

        private void drawTrajPanel(Graphics2D g, int plotX, int plotY,
                                   int plotW, int plotH, int mode,
                                   double originX, double originY,
                                   double worldW, double worldH,
                                   Image background,
                                   int minLen, int maxLen,
                                   double minLogD, double maxLogD,
                                   Map<Integer, ReportChartData.DiffusionFit> fits,
                                   String title, String judgment) {
            g.setFont(SUBSECTION);
            String prefix = title + " — ";
            g.setColor(TEXT);
            g.drawString(prefix, plotX, plotY - 6);
            g.setColor(diagnosticAccent());
            g.drawString(judgment,
                    plotX + g.getFontMetrics().stringWidth(prefix),
                    plotY - 6);
            double scale = Math.min((plotW - 125) / worldW,
                    (plotH - 8) / worldH);
            double offsetX = plotX + 8;
            double offsetY = plotY + (plotH - worldH * scale) / 2.0;
            int drawX = (int) Math.round(offsetX);
            int drawY = (int) Math.round(offsetY);
            int drawW = (int) Math.round(worldW * scale);
            int drawH = (int) Math.round(worldH * scale);
            g.setColor(new Color(250, 250, 250));
            g.fillRect(drawX, drawY, drawW, drawH);
            if (background != null) {
                g.drawImage(background, drawX, drawY, drawW, drawH, null);
            }

            boolean darkBackground = data.trajectoryBackground != null
                    && data.trajectoryBackgroundLuminance < 0.4;
            double lum = data.trajectoryBackgroundLuminance;
            List<Path2D> paths = new ArrayList<Path2D>();
            List<Color> colors = new ArrayList<Color>();
            List<Path2D> gapSegments = new ArrayList<Path2D>();
            for (Track track : data.tracks) {
                if (track == null || track.points().size() < 2) {
                    continue;
                }
                colors.add(trackPanelColor(track, mode, minLen, maxLen,
                        minLogD, maxLogD, fits, lum));
                Path2D path = new Path2D.Double();
                boolean first = true;
                double prevX = 0.0;
                double prevY = 0.0;
                for (Track.Point point : track.points()) {
                    double px = offsetX + (point.spot.x - originX) * scale;
                    double py = offsetY + (point.spot.y - originY) * scale;
                    if (first) {
                        path.moveTo(px, py);
                        first = false;
                    } else {
                        path.lineTo(px, py);
                        if (point.gapLink) {
                            Path2D gap = new Path2D.Double();
                            gap.moveTo(prevX, prevY);
                            gap.lineTo(px, py);
                            gapSegments.add(gap);
                        }
                    }
                    prevX = px;
                    prevY = py;
                }
                paths.add(path);
            }
            if (darkBackground && !paths.isEmpty()) {
                Graphics2D halo = (Graphics2D) g.create();
                try {
                    halo.setComposite(AlphaComposite.getInstance(
                            AlphaComposite.SRC_OVER, 0.55f));
                    halo.setStroke(new BasicStroke(2.5f,
                            BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    halo.setColor(Color.WHITE);
                    for (Path2D path : paths) {
                        halo.draw(path);
                    }
                } finally {
                    halo.dispose();
                }
            }
            Graphics2D layer = (Graphics2D) g.create();
            try {
                layer.setComposite(AlphaComposite.getInstance(
                        AlphaComposite.SRC_OVER,
                        darkBackground ? 0.95f : 0.75f));
                layer.setStroke(new BasicStroke(1.0f,
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < paths.size(); i++) {
                    layer.setColor(colors.get(i));
                    layer.draw(paths.get(i));
                }
            } finally {
                layer.dispose();
            }
            if (!gapSegments.isEmpty()) {
                Graphics2D gaps = (Graphics2D) g.create();
                try {
                    gaps.setColor(darkBackground
                            ? new Color(0xFFD84A) : new Color(0xB88600));
                    gaps.setStroke(new BasicStroke(1.8f,
                            BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                            1.0f, new float[]{4.0f, 3.0f}, 0.0f));
                    for (Path2D gap : gapSegments) {
                        gaps.draw(gap);
                    }
                } finally {
                    gaps.dispose();
                }
            }
            drawTrajColorBar(g, drawX + drawW + 10, drawY, drawH,
                    mode, minLen, maxLen, minLogD, maxLogD, lum);
        }

        private Color trackPanelColor(Track track, int mode,
                                      int minLen, int maxLen,
                                      double minLogD, double maxLogD,
                                      Map<Integer, ReportChartData.DiffusionFit> fits,
                                      double lum) {
            if (mode == 0) {
                double t = (track.size() - minLen)
                        / (double) Math.max(1, maxLen - minLen);
                return lengthColor(t, lum);
            }
            ReportChartData.DiffusionFit fit = fits.get(Integer.valueOf(track.id()));
            if (fit == null) {
                return shortTrackColor(lum);
            }
            if (mode == 1) {
                if (!fit.dReliable || !(fit.d > 0.0)) {
                    return shortTrackColor(lum);
                }
                double t = (Math.log(fit.d) - minLogD)
                        / Math.max(1e-9, maxLogD - minLogD);
                return lengthColor(t, lum);
            }
            if (!fit.alphaReliable) {
                return shortTrackColor(lum);
            }
            return divergingColor(fit.alpha / 2.0, lum);
        }

        private void drawTrajColorBar(Graphics2D g, int barX, int barY,
                                      int barH, int mode,
                                      int minLen, int maxLen,
                                      double minLogD, double maxLogD,
                                      double lum) {
            int barW = 18;
            g.setFont(SMALL);
            for (int i = 0; i < barH; i++) {
                double t = 1.0 - i / (double) Math.max(1, barH - 1);
                g.setColor(mode == 2 ? divergingColor(t, lum)
                        : lengthColor(t, lum));
                g.fillRect(barX, barY + i, barW, 1);
            }
            g.setColor(TEXT);
            g.drawRect(barX, barY, barW, barH);
            if (mode == 2) {
                drawAlphaBarLabels(g, barX, barY, barH, barW);
            } else {
                String hi = mode == 0 ? String.valueOf(maxLen)
                        : String.format(Locale.US, "%.2f",
                                Double.valueOf(Math.exp(maxLogD)));
                String lo = mode == 0 ? String.valueOf(minLen)
                        : String.format(Locale.US, "%.2f",
                                Double.valueOf(Math.exp(minLogD)));
                g.drawString(hi, barX + barW + 3, barY + 10);
                g.drawString(lo, barX + barW + 3, barY + barH);
            }
        }

        private void drawAlphaBarLabels(Graphics2D g, int barX, int barY,
                                        int barH, int barW) {
            String[] labels = {"2 directed", "1 brownian", "0 confined"};
            int[] ys = {barY + 10, barY + barH / 2 + 4, barY + barH};
            for (int i = 0; i < labels.length; i++) {
                g.drawString(labels[i], barX + barW + 3, ys[i]);
            }
        }

        private void drawDirectionRose(Graphics2D g, int x, int y,
                                       int w, int h) {
            double[] angles = ReportChartData.stepDirections(data.tracks);
            String pattern = ReportChartData.stepDirectionPattern(angles);
            drawMiniFrame(g, x, y, w, h,
                    "Step direction rose (0°=+X, CCW)", pattern);
            int sectors = 16;
            int[] counts = new int[sectors];
            for (double angle : angles) {
                int index = (int) Math.floor(
                        ((angle + Math.PI) / (2.0 * Math.PI)) * sectors);
                if (index < 0) {
                    index = 0;
                } else if (index >= sectors) {
                    index = sectors - 1;
                }
                counts[index]++;
            }
            int maxCount = 1;
            for (int count : counts) {
                maxCount = Math.max(maxCount, count);
            }
            int cx = x + w / 2;
            int cy = y + 26 + (h - 44) / 2;
            int radius = Math.max(20, (h - 52) / 2);
            g.setColor(miniPalette.border);
            g.drawOval(cx - radius, cy - radius, 2 * radius, 2 * radius);
            g.setFont(SMALL);
            g.setColor(miniPalette.text);
            g.drawString("0°", cx + radius - 14, cy + 12);
            g.drawString("90°", cx - 8, cy - radius - 3);
            g.setColor(diagnosticAccent());
            for (int i = 0; i < sectors; i++) {
                if (counts[i] == 0) {
                    continue;
                }
                double mid = -Math.PI + (i + 0.5) * (2.0 * Math.PI / sectors);
                int barH = (int) Math.round(radius * counts[i] / (double) maxCount);
                g.drawLine(cx, cy,
                        cx + (int) Math.round(Math.cos(mid) * barH),
                        cy + (int) Math.round(Math.sin(mid) * barH));
            }
        }

        private void drawActivityChart(Graphics2D g, int x, int y,
                                       int w, int h,
                                       int minFrame, int maxFrame) {
            int[] activity = ReportChartData.activeTracksPerFrame(
                    data.tracks, minFrame, maxFrame);
            String pattern = ReportChartData.activeTrackPattern(activity);
            drawMiniFrame(g, x, y, w, h,
                    "Active tracks per frame", pattern);
            int px = x + 44;
            int py = y + 24;
            int pw = w - 56;
            int ph = h - 62;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            int maxActivity = 1;
            for (int count : activity) {
                maxActivity = Math.max(maxActivity, count);
            }
            drawCountAxis(g, px, py, pw, ph, maxActivity);
            if (activity.length > 0) {
                double step = activity.length > 1
                        ? pw / (double) (activity.length - 1) : 0.0;
                g.setColor(diagnosticAccent());
                g.setStroke(new BasicStroke(1.6f,
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int previousX = 0;
                int previousY = 0;
                for (int i = 0; i < activity.length; i++) {
                    int currentX = px + (int) Math.round(i * step);
                    int currentY = py + ph - (int) Math.round(
                            ph * activity[i] / (double) maxActivity);
                    if (i > 0) {
                        g.drawLine(previousX, previousY, currentX, currentY);
                    }
                    previousX = currentX;
                    previousY = currentY;
                }
                g.setStroke(new BasicStroke(1.0f));
            }
            drawHorizontalAxis(g, px, py + ph, pw, minFrame, maxFrame, false);
            drawAxisTitles(g, px, py, pw, ph, "Frame", "Active tracks");
        }

        private void drawLengthHistogram(Graphics2D g, int x, int y,
                                         int w, int h, int minLen, int maxLen) {
            drawMiniFrame(g, x, y, w, h, "Length distribution",
                    ReportChartData.trackLengthPattern(data.tracks));
            int[] counts = ReportChartData.lengthHistogram(data.tracks, 10);
            drawMiniBars(g, x, y, w, h, counts, null,
                    minLen, maxLen, false);
            drawAxisTitles(g, x + 30, y + 22, w - 38, h - 60,
                    "Track length (points)", "Count");
        }

        private void drawTrackTimeline(Graphics2D g, int x, int y,
                                       int w, int h, int minLen, int maxLen,
                                       int minFrame, int maxFrame) {
            drawMiniFrame(g, x, y, w, h, "Track timeline",
                    ReportChartData.gapCoveragePattern(
                            ReportChartData.gapLinksPerTrack(data.tracks)));
            int px = x + 30;
            int py = y + 26;
            int pw = w - 38;
            int ph = h - 60;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            List<Track> sorted = new ArrayList<Track>();
            for (Track track : data.tracks) {
                if (track != null && !track.points().isEmpty()) {
                    sorted.add(track);
                }
            }
            Collections.sort(sorted, new Comparator<Track>() {
                @Override
                public int compare(Track a, Track b) {
                    return Integer.compare(b.size(), a.size());
                }
            });
            int shown = Math.min(sorted.size(), 10);
            int frameSpan = Math.max(1, maxFrame - minFrame);
            int lenSpan = Math.max(1, maxLen - minLen);
            int rowH = Math.max(3, ph / Math.max(1, shown));
            for (int i = 0; i < shown; i++) {
                Track track = sorted.get(i);
                double t = (track.size() - minLen) / (double) lenSpan;
                g.setColor(lengthColor(t, data.trajectoryBackgroundLuminance));
                int start = px + (int) Math.round(
                        (track.firstFrame() - minFrame) * pw / (double) frameSpan);
                int end = px + (int) Math.round(
                        (track.lastFrame() - minFrame) * pw / (double) frameSpan);
                g.fillRect(start, py + 2 + i * rowH,
                        Math.max(2, end - start), Math.max(2, rowH - 1));
            }
            drawHorizontalAxis(g, px, py + ph, pw, minFrame, maxFrame, false);
            drawAxisTitles(g, px, py, pw, ph, "Frame", "Tracks");
        }

        private void drawStepSizeHistogram(Graphics2D g, int x, int y,
                                           int w, int h) {
            double[] steps = ReportChartData.stepDistances(data.tracks);
            double threshold = data.maxDisplacementPx;
            drawMiniFrame(g, x, y, w, h, "Step size (px/frame)",
                    ReportChartData.stepSizePattern(steps, threshold));
            double maxStep = 0.0;
            for (double step : steps) {
                maxStep = Math.max(maxStep, step);
            }
            boolean hasThreshold = Double.isFinite(threshold) && threshold > 0.0;
            double axisMax = hasThreshold
                    ? Math.max(maxStep, threshold * 1.15) : maxStep;
            int[] counts = ReportChartData.valueHistogram(
                    steps, 0.0, axisMax, 10);
            drawMiniBars(g, x, y, w, h, counts, miniPalette.fixedBar,
                    0.0, axisMax, true);
            if (hasThreshold) {
                int px = x + 30;
                int py = y + 22;
                int pw = w - 38;
                int ph = h - 60;
                int tx = px + (int) Math.round(threshold / axisMax * pw);
                g.setColor(darkPalette() ? new Color(0xFF8A8A) : BAD);
                g.setStroke(new BasicStroke(1.4f,
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                        1.0f, new float[]{5.0f, 3.0f}, 0.0f));
                g.drawLine(tx, py, tx, py + ph);
                g.setStroke(new BasicStroke(1.0f));
                g.setFont(SMALL);
                String label = "maxDisp";
                int labelW = g.getFontMetrics().stringWidth(label);
                int labelX = tx + 3 + labelW > px + pw ? tx - 3 - labelW : tx + 3;
                g.drawString(label, labelX, py + 12);
            }
            drawAxisTitles(g, x + 30, y + 22, w - 38, h - 60,
                    "Step (px/frame)", "Count");
        }

        private void drawMsdChart(Graphics2D g, int x, int y,
                                  int w, int h, int minLen, int maxLen) {
            List<ReportChartData.MsdCurve> curves =
                    new ArrayList<ReportChartData.MsdCurve>();
            List<Double> msdAlphas = new ArrayList<Double>();
            int maxLag = 0;
            double maxMsd = 0.0;
            for (Track track : data.tracks) {
                ReportChartData.MsdCurve curve = ReportChartData.msdCurve(track);
                if (curve == null) {
                    continue;
                }
                curves.add(curve);
                ReportChartData.DiffusionFit fit =
                        ReportChartData.fitDiffusionFromMsd(
                                curve.id, curve.length, curve.msd);
                if (fit != null && fit.alphaReliable) {
                    msdAlphas.add(Double.valueOf(fit.alpha));
                }
                maxLag = Math.max(maxLag, curve.msd.length - 1);
                for (double value : curve.msd) {
                    maxMsd = Math.max(maxMsd, value);
                }
            }
            drawMiniFrame(g, x, y, w, h, "MSD vs lag (all tracks)",
                    ReportChartData.msdPattern(toDoubleArray(msdAlphas)));
            int px = x + 44;
            int py = y + 22;
            int pw = w - 52;
            int ph = h - 60;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            drawAxisTitles(g, px, py, pw, ph, "Lag (frames)", "MSD (px²)");
            if (curves.isEmpty()) {
                g.setColor(miniPalette.unavailable);
                g.drawString("no track", px + 8, py + ph / 2);
                return;
            }
            drawHorizontalAxis(g, px, py + ph, pw, 0, maxLag, false);
            drawValueAxis(g, px, py, pw, ph, 0.0, maxMsd);
            Graphics2D layer = (Graphics2D) g.create();
            try {
                layer.setComposite(AlphaComposite.getInstance(
                        AlphaComposite.SRC_OVER, 0.7f));
                layer.setStroke(new BasicStroke(1.0f,
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int lenSpan = Math.max(1, maxLen - minLen);
                for (ReportChartData.MsdCurve curve : curves) {
                    double t = (curve.length - minLen) / (double) lenSpan;
                    layer.setColor(lengthColor(t,
                            data.trajectoryBackgroundLuminance));
                    int previousX = 0;
                    int previousY = 0;
                    for (int lag = 1; lag < curve.msd.length; lag++) {
                        int currentX = px + (int) Math.round(
                                lag * pw / (double) maxLag);
                        int currentY = py + ph - (int) Math.round(
                                curve.msd[lag] / maxMsd * ph);
                        if (lag > 1) {
                            layer.drawLine(previousX, previousY,
                                    currentX, currentY);
                        }
                        previousX = currentX;
                        previousY = currentY;
                    }
                }
            } finally {
                layer.dispose();
            }
        }
    }

    private static final class DiagnosticsPanel extends ChartCanvas {
        DiagnosticsPanel(ReportChartData data, LayoutAudit audit) {
            super(data, audit);
        }

        @Override
        int contentHeight() {
            return CONTENT_TOP_PAD + 160 + 12 + 160 + 12 + 8;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            paintCanvas(graphics, g -> drawDiagnostics(g, CONTENT_TOP_PAD));
        }

        private void drawDiagnostics(Graphics2D g, int y) {
            int halfGap = 12;
            int halfW = (PANEL_WIDTH - 56 - halfGap) / 2;

            int[] gapCounts = ReportChartData.gapLinksPerTrack(data.tracks);
            double[] gapValues = toDoubles(gapCounts);
            int maxGapCount = 1;
            for (int count : gapCounts) {
                maxGapCount = Math.max(maxGapCount, count);
            }
            drawMiniFrame(g, 28, y, halfW, 160, "Gap links per track",
                    ReportChartData.gapCoveragePattern(gapCounts));
            drawMiniBars(g, 28, y, halfW, 160,
                    ReportChartData.valueHistogram(
                            gapValues, 0.0, maxGapCount, 8),
                    miniPalette.fixedBar, 0.0, maxGapCount, false);
            drawAxisTitles(g, 58, y + 22, halfW - 38, 100,
                    "Gap links / track", "Count");

            double[] gapLengths = ReportChartData.gapLengths(data.tracks);
            int maxGap = Math.max(1, ReportChartData.maxGapLength(data.tracks));
            drawMiniFrame(g, 28 + halfW + halfGap, y, halfW, 160,
                    "Bridged gap length (frames)",
                    ReportChartData.gapLengthPattern(gapLengths));
            drawMiniBars(g, 28 + halfW + halfGap, y, halfW, 160,
                    ReportChartData.valueHistogram(
                            gapLengths, 0.0, maxGap, 8),
                    miniPalette.fixedBar, 0.0, maxGap, false);
            drawAxisTitles(g, 58 + halfW + halfGap, y + 22, halfW - 38, 100,
                    "Gap length (frames)", "Count");
            y += 160 + 12;

            double[] nn = ReportChartData.nearestNeighborDistances(
                    data.detectionSpots);
            double maxNn = 1.0;
            for (double value : nn) {
                maxNn = Math.max(maxNn, value);
            }
            drawMiniFrame(g, 28, y, halfW, 160,
                    "Nearest-neighbour distance (px)",
                    ReportChartData.nearestNeighborPattern(
                            nn, data.maxDisplacementPx));
            drawMiniBars(g, 28, y, halfW, 160,
                    ReportChartData.valueHistogram(nn, 0.0, maxNn, 8),
                    miniPalette.fixedBar, 0.0, maxNn, true);
            drawAxisTitles(g, 58, y + 22, halfW - 38, 100,
                    "Distance (px)", "Count");
            if (!data.detectionSpotsAvailable || nn.length == 0) {
                g.setColor(miniPalette.unavailable);
                g.setFont(SMALL);
                g.drawString("detection CSV unavailable", 36, y + 44);
            }

            int[] frame = frameRange();
            drawDualLineChart(g, 28 + halfW + halfGap, y, halfW, 160,
                    ReportChartData.spotsPerFrame(
                            data.detectionSpots, frame[0], frame[1]),
                    ReportChartData.activeTracksPerFrame(
                            data.tracks, frame[0], frame[1]),
                    frame[0], frame[1]);
            y += 160 + 12;
        }
    }

    private static final class EventsPanel extends ChartCanvas {
        private final List<Rectangle> eventRows = new ArrayList<Rectangle>();
        private int selectedEvent = -1;

        EventsPanel(ReportChartData data, LayoutAudit audit) {
            super(data, audit);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent event) {
                    for (int i = 0; i < eventRows.size(); i++) {
                        if (eventRows.get(i).contains(event.getPoint())) {
                            selectedEvent = i;
                            repaint();
                            return;
                        }
                    }
                }
            });
        }

        @Override
        int contentHeight() {
            int rows = Math.min(data.trackingEvents.size(), 12);
            return CONTENT_TOP_PAD + 200 + 12 + 160 + 12 + 24
                    + Math.max(1, rows) * 22 + 8 + 8;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            paintCanvas(graphics, g -> {
                eventRows.clear();
                int y = CONTENT_TOP_PAD;
                drawErrorEventChart(g, 28, y, PANEL_WIDTH - 56, 200);
                y += 200 + 12;
                int[] frame = frameRange();
                int[] switches = ReportChartData.switchesPerFrame(
                        data.trackingEvents, frame[0], frame[1]);
                drawMiniFrame(g, 28, y, PANEL_WIDTH - 56, 160,
                        "Identity switches per frame",
                        ReportChartData.switchTimelinePattern(switches));
                drawMiniBars(g, 28, y, PANEL_WIDTH - 56, 160, switches, BAD,
                        frame[0], frame[1], false);
                drawAxisTitles(g, 58, y + 22, PANEL_WIDTH - 56 - 38, 100,
                        "Frame", "Switches");
                y += 160 + 12;
                drawEventTable(g, y);
            });
        }

        private void drawErrorEventChart(Graphics2D g, int x, int y,
                                         int w, int h) {
            drawMiniFrame(g, x, y, w, h, "Error events",
                    ReportChartData.eventPattern(data.trackingEvents));
            int px = x + 30;
            int py = y + 24;
            int pw = w - 38;
            int ph = h - 58;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            Image background = data.trajectoryBackground;
            if (background != null) {
                g.drawImage(background, px, py, pw, ph, null);
            }
            drawAxisTitles(g, px, py, pw, ph, "X (px)", "Y (px)");
            if (data.trackingEvents.isEmpty()) {
                g.setColor(miniPalette.unavailable);
                g.setFont(SMALL);
                g.drawString("no events detected", px + 12, py + ph / 2);
                return;
            }

            double minX = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            for (Track track : data.tracks) {
                if (track == null) {
                    continue;
                }
                for (Track.Point point : track.points()) {
                    minX = Math.min(minX, point.spot.x);
                    maxX = Math.max(maxX, point.spot.x);
                    minY = Math.min(minY, point.spot.y);
                    maxY = Math.max(maxY, point.spot.y);
                }
            }
            for (TrackingErrorEvents.Event event : data.trackingEvents) {
                minX = Math.min(minX, event.x);
                maxX = Math.max(maxX, event.x);
                minY = Math.min(minY, event.y);
                maxY = Math.max(maxY, event.y);
            }
            double originX = 0.0;
            double originY = 0.0;
            double worldW = 1.0;
            double worldH = 1.0;
            if (background != null && background.getWidth(null) > 0
                    && background.getHeight(null) > 0) {
                worldW = background.getWidth(null);
                worldH = background.getHeight(null);
            } else if (Double.isFinite(minX) && Double.isFinite(maxX)) {
                originX = minX;
                originY = minY;
                worldW = Math.max(1.0, maxX - minX);
                worldH = Math.max(1.0, maxY - minY);
            }
            double scale = Math.min(pw / worldW, ph / worldH);
            for (int i = 0; i < data.trackingEvents.size(); i++) {
                TrackingErrorEvents.Event event = data.trackingEvents.get(i);
                int eventX = px + (int) Math.round((event.x - originX) * scale);
                int eventY = py + (int) Math.round((event.y - originY) * scale);
                g.setColor(event.type == TrackingErrorEvents.Type.SWITCH
                        ? new Color(0xD73027)
                        : event.type == TrackingErrorEvents.Type.FRAGMENTATION
                                ? new Color(0xE0820C) : new Color(0x888888));
                g.setStroke(new BasicStroke(1.4f));
                if (event.type == TrackingErrorEvents.Type.SWITCH) {
                    g.drawLine(eventX - 4, eventY - 4,
                            eventX + 4, eventY + 4);
                    g.drawLine(eventX + 4, eventY - 4,
                            eventX - 4, eventY + 4);
                } else if (event.type == TrackingErrorEvents.Type.FRAGMENTATION) {
                    g.drawRect(eventX - 4, eventY - 4, 8, 8);
                } else {
                    g.drawOval(eventX - 4, eventY - 4, 8, 8);
                }
                if (i == selectedEvent) {
                    g.setColor(INFO);
                    g.setStroke(new BasicStroke(2.0f));
                    g.drawOval(eventX - 10, eventY - 10, 20, 20);
                }
            }
            g.setStroke(new BasicStroke(1.0f));
        }

        private void drawEventTable(Graphics2D g, int y) {
            int[] colX = {28, 96, 150, 220, 286, 470};
            String[] headers = {"Type", "Frame", "Particle", "Track",
                    "X / Y", "Distance"};
            int shown = Math.min(data.trackingEvents.size(), 12);
            drawMiniFrame(g, 28, y, PANEL_WIDTH - 56,
                    24 + Math.max(1, shown) * 22 + 8,
                    "Error events (click a row to highlight)");
            g.setFont(SMALL);
            g.setColor(TEXT);
            for (int i = 0; i < headers.length; i++) {
                g.drawString(headers[i], colX[i], y + 38);
            }
            int rowY = y + 48;
            for (int i = 0; i < shown; i++) {
                TrackingErrorEvents.Event event = data.trackingEvents.get(i);
                Rectangle row = new Rectangle(28, rowY - 14, 944, 22);
                eventRows.add(row);
                if (i == selectedEvent) {
                    g.setColor(tint(INFO));
                    g.fillRect(row.x, row.y, row.width, row.height);
                }
                g.setColor(TEXT);
                String[] cells = {
                        event.type.name(),
                        String.valueOf(event.frame),
                        String.valueOf(event.particleId),
                        String.valueOf(event.trackId),
                        String.format(Locale.US, "%.1f, %.1f",
                                Double.valueOf(event.x), Double.valueOf(event.y)),
                        Double.isFinite(event.distancePx)
                                ? String.format(Locale.US, "%.2f",
                                        Double.valueOf(event.distancePx))
                                : "n/a"
                };
                for (int c = 0; c < cells.length; c++) {
                    g.drawString(cells[c], colX[c], rowY);
                }
                rowY += 22;
            }
            if (data.trackingEvents.isEmpty()) {
                g.setColor(miniPalette.unavailable);
                g.drawString("no events detected", colX[0], rowY);
            }
        }
    }

}
