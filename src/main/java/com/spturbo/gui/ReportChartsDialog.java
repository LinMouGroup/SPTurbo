package com.spturbo.gui;

import com.spturbo.gui.ReportChartData.Grade;
import com.spturbo.gui.ReportChartData.Metric;
import com.spturbo.gui.ReportChartData.MetricGroup;
import com.spturbo.model.Track;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
    private static final Color[] LENGTH_COLORS_BRIGHT_BG = {
            new Color(0x9ECAE1), new Color(0x3182BD),
            new Color(0x08519C)
    };
    private static final Color[] LENGTH_COLORS_DARK_BG = {
            new Color(0xD55E00), new Color(0xF0E442),
            new Color(0xFFFFFF)
    };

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
        private final MiniChartPalette miniPalette;

        Dashboard(ReportChartData data) {
            this.data = data;
            this.miniPalette = MiniChartPalette.forLuminance(
                    data.trajectoryBackgroundLuminance);
            setBackground(Color.WHITE);
            int primaryHeight = 20;
            for (MetricGroup group : data.primaryGroups) {
                int rows = Math.max(1,
                        (group.metrics.size() + group.columns - 1) / group.columns);
                primaryHeight += 18 + rows * 124 + 8;
            }
            int height = 176 + primaryHeight;
            if (!data.tracks.isEmpty()) {
                height += 20 + 16 + 250 + 22 + 130 + 8;
            }
            if (!data.supporting.isEmpty()) {
                height += 34 + data.supporting.size() * 36;
            }
            if (!data.groundTruth.isEmpty()) {
                height += 34 + data.groundTruth.size() * 36;
            }
            for (MetricGroup group : data.ablationGroups) {
                int rows = Math.max(1,
                        (group.metrics.size() + group.columns - 1) / group.columns);
                height += 20 + rows * 124 + 8;
            }
            setPreferredSize(new Dimension(1000, Math.max(700, height + 30)));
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
                if (!data.tracks.isEmpty()) {
                    y = drawTrajectoryOverview(g, y);
                }
                if (!data.groundTruth.isEmpty()) {
                    y = drawBarSection(g, "Ground truth",
                            data.groundTruth, y);
                }
                if (!data.supporting.isEmpty()) {
                    y = drawBarSection(g, "Supporting evaluation metrics",
                            data.supporting, y);
                }
                if (!data.ablationGroups.isEmpty()) {
                    y = drawCardGroups(g, y, data.ablationGroups, true);
                }
            } finally {
                g.dispose();
            }
        }

        private int drawPrimary(Graphics2D g, int y) {
            g.setColor(TEXT);
            g.setFont(SECTION);
            g.drawString("Evaluation Metrics", 28, y);
            y += 20;
            return drawCardGroups(g, y, data.primaryGroups);
        }

        private int drawCardGroups(Graphics2D g, int y,
                                   List<MetricGroup> groups) {
            return drawCardGroups(g, y, groups, false);
        }

        private int drawCardGroups(Graphics2D g, int y,
                                   List<MetricGroup> groups,
                                   boolean majorTitles) {
            int gap = 16;
            for (MetricGroup group : groups) {
                g.setColor(TEXT);
                g.setFont(majorTitles ? SECTION : SUBSECTION);
                g.drawString(group.title, 28, y);
                y += majorTitles ? 20 : 18;
                int cardWidth = (1000 - 56 - (group.columns - 1) * gap)
                        / group.columns;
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

        private int drawTrajectoryOverview(Graphics2D g, int y) {
            g.setColor(TEXT);
            g.setFont(SECTION);
            g.drawString("Trajectory overview", 28, y);
            y += 20;
            g.setColor(UNAVAILABLE);
            g.setFont(SMALL);
            g.drawString("Track paths in XY; colour = track length (frames)",
                    28, y);
            y += 16;

            double minX = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            int minLen = Integer.MAX_VALUE;
            int maxLen = 0;
            int minFrame = Integer.MAX_VALUE;
            int maxFrame = 0;
            Track longestTrack = null;
            for (Track track : data.tracks) {
                if (track == null || track.points().isEmpty()) {
                    continue;
                }
                minLen = Math.min(minLen, track.size());
                maxLen = Math.max(maxLen, track.size());
                if (longestTrack == null || track.size() > longestTrack.size()) {
                    longestTrack = track;
                }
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
            int plotX = 28;
            int plotY = y;
            int plotW = 660;
            int plotH = 250;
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
            double scale = Math.min((plotW - 8) / worldW,
                    (plotH - 8) / worldH);
            double offsetX = plotX + 36;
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
            List<Path2D> paths = new ArrayList<Path2D>();
            List<Color> colors = new ArrayList<Color>();
            for (Track track : data.tracks) {
                if (track == null || track.points().size() < 2) {
                    continue;
                }
                double t = (track.size() - minLen)
                        / (double) Math.max(1, maxLen - minLen);
                colors.add(lengthColor(
                        t, data.trajectoryBackgroundLuminance));
                Path2D path = new Path2D.Double();
                boolean first = true;
                for (Track.Point point : track.points()) {
                    double px = offsetX + (point.spot.x - originX) * scale;
                    double py = offsetY + (point.spot.y - originY) * scale;
                    if (first) {
                        path.moveTo(px, py);
                        first = false;
                    } else {
                        path.lineTo(px, py);
                    }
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

            g.setColor(TEXT);
            g.setFont(SMALL);
            int barX = drawX + drawW + 26;
            int barW = 18;
            for (int i = 0; i < drawH; i++) {
                g.setColor(lengthColor(
                        1.0 - i / (double) Math.max(1, drawH - 1),
                        data.trajectoryBackgroundLuminance));
                g.fillRect(barX, drawY + i, barW, 1);
            }
            g.setColor(TEXT);
            g.drawRect(barX, drawY, barW, drawH);
            g.drawString(String.valueOf(maxLen), barX + barW + 4, drawY + 10);
            g.drawString(String.valueOf(minLen),
                    barX + barW + 4, drawY + drawH);
            g.drawString("frames", barX, drawY + drawH + 14);

            int miniY = drawY + drawH + 22;
            int miniGap = 12;
            int miniW = (1000 - 56 - 3 * miniGap) / 4;
            int miniH = 130;
            drawLengthHistogram(g, 28, miniY, miniW, miniH,
                    minLen, maxLen);
            drawTrackTimeline(g, 28 + miniW + miniGap, miniY, miniW, miniH,
                    minLen, maxLen, minFrame, maxFrame);
            drawStepSizeHistogram(g, 28 + 2 * (miniW + miniGap),
                    miniY, miniW, miniH);
            drawTimePosition(g, 28 + 3 * (miniW + miniGap),
                    miniY, miniW, miniH, minFrame, maxFrame, longestTrack);
            return miniY + miniH + 8;
        }

        private void drawMiniFrame(Graphics2D g, int x, int y, int w, int h,
                                   String title) {
            g.setColor(miniPalette.frameBackground);
            g.fillRect(x, y, w, h);
            g.setColor(miniPalette.border);
            g.drawRect(x, y, w, h);
            g.setColor(miniPalette.text);
            g.setFont(SUBSECTION);
            g.drawString(title, x + 8, y + 16);
        }

        private void drawLengthHistogram(Graphics2D g, int x, int y,
                                         int w, int h, int minLen, int maxLen) {
            drawMiniFrame(g, x, y, w, h, "Length distribution");
            int bins = 10;
            int[] counts = ReportChartData.lengthHistogram(data.tracks, bins);
            drawMiniBars(g, x, y, w, h, counts, null,
                    minLen, maxLen, false);
        }

        private void drawTrackTimeline(Graphics2D g, int x, int y,
                                       int w, int h, int minLen, int maxLen,
                                       int minFrame, int maxFrame) {
            drawMiniFrame(g, x, y, w, h, "Track timeline");
            int px = x + 8;
            int py = y + 26;
            int pw = w - 16;
            int ph = h - 48;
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
        }

        private void drawStepSizeHistogram(Graphics2D g, int x, int y,
                                           int w, int h) {
            drawMiniFrame(g, x, y, w, h, "Step size (px/frame)");
            double[] steps = ReportChartData.stepDistances(data.tracks);
            double maxStep = 0.0;
            for (double step : steps) {
                maxStep = Math.max(maxStep, step);
            }
            int bins = 10;
            int[] counts = ReportChartData.valueHistogram(
                    steps, 0.0, maxStep, bins);
            drawMiniBars(g, x, y, w, h, counts, miniPalette.fixedBar,
                    0.0, maxStep, true);
        }

        private void drawMiniBars(Graphics2D g, int x, int y, int w, int h,
                                  int[] counts, Color fixedColor,
                                  double lo, double hi, boolean decimals) {
            int px = x + 30;
            int py = y + 22;
            int pw = w - 38;
            int ph = h - 48;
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

        /** 在绘图区底部画 5 个等距横轴刻度与竖直网格线。 */
        private void drawHorizontalAxis(Graphics2D g, int px, int py, int pw,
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
            }
        }

        private void drawCountAxis(Graphics2D g, int px, int py,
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
                g.drawString(label, px - 6 - g.getFontMetrics().stringWidth(label),
                        lineY + 4);
            }
        }

        private void drawTimePosition(Graphics2D g, int x, int y,
                                      int w, int h, int minFrame, int maxFrame,
                                      Track longestTrack) {
            drawMiniFrame(g, x, y, w, h, "Longest track: X/Y vs frame");
            int px = x + 44;
            int py = y + 22;
            int pw = w - 52;
            int ph = h - 48;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            drawHorizontalAxis(g, px, py + ph, pw, minFrame, maxFrame, false);
            if (longestTrack == null || longestTrack.points().size() < 2) {
                g.setColor(miniPalette.unavailable);
                g.drawString("no track", px + 8, py + ph / 2);
                return;
            }
            int frameSpan = Math.max(1, maxFrame - minFrame);
            double minPos = Double.POSITIVE_INFINITY;
            double maxPos = Double.NEGATIVE_INFINITY;
            for (Track.Point point : longestTrack.points()) {
                minPos = Math.min(minPos,
                        Math.min(point.spot.x, point.spot.y));
                maxPos = Math.max(maxPos,
                        Math.max(point.spot.x, point.spot.y));
            }
            double posSpan = Math.max(1.0, maxPos - minPos);
            drawValueAxis(g, px, py, pw, ph, minPos, maxPos);
            drawTimeSeries(g, longestTrack, px, py, pw, ph,
                    minFrame, frameSpan, minPos, posSpan, true,
                    miniPalette.seriesX);
            drawTimeSeries(g, longestTrack, px, py, pw, ph,
                    minFrame, frameSpan, minPos, posSpan, false,
                    miniPalette.seriesY);
            drawSeriesLegend(g, px + pw, py);
        }

        private void drawValueAxis(Graphics2D g, int px, int py,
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
                g.drawString(labels[i],
                        px - 6 - g.getFontMetrics().stringWidth(labels[i]),
                        ys[i] + (i == 0 ? 10 : 3));
            }
        }

        private void drawTimeSeries(Graphics2D g, Track track,
                                    int px, int py, int pw, int ph,
                                    int minFrame, int frameSpan,
                                    double minPos, double posSpan,
                                    boolean xCoordinate, Color color) {
            g.setColor(color);
            g.setStroke(new BasicStroke(1.2f,
                    BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int prevX = 0;
            int prevY = 0;
            boolean first = true;
            for (Track.Point point : track.points()) {
                int cx = px + (int) Math.round(
                        (point.spot.frame - minFrame) * pw / (double) frameSpan);
                double value = xCoordinate ? point.spot.x : point.spot.y;
                int cy = py + ph - (int) Math.round(
                        (value - minPos) / posSpan * ph);
                if (!first) {
                    g.drawLine(prevX, prevY, cx, cy);
                }
                prevX = cx;
                prevY = cy;
                first = false;
            }
            g.setStroke(new BasicStroke(1.0f));
        }

        private void drawSeriesLegend(Graphics2D g, int right, int py) {
            g.setFont(SMALL);
            int legendX = right - 40;
            int legendY = py + 4;
            g.setColor(miniPalette.seriesX);
            g.fillRect(legendX, legendY, 10, 3);
            g.setColor(miniPalette.text);
            g.drawString("X", legendX + 13, legendY + 5);
            g.setColor(miniPalette.seriesY);
            g.fillRect(legendX + 26, legendY, 10, 3);
            g.setColor(miniPalette.text);
            g.drawString("Y", legendX + 39, legendY + 5);
        }

        private static Color lengthColor(double t, double backgroundLuminance) {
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
                g.drawString(" " + metric.detail,
                        x + 14 + mainWidth, y + 66);
            }
            g.setFont(SMALL);
            g.setColor(color);
            String status = "not available";
            if (metric.available) {
                status = metric.grade() == Grade.INFO
                        ? "Info" : metric.grade().name();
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
            g.drawString(metric.label.split("\\n", -1)[0], 28, y + 18);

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
            g.drawString(metric.formattedValue() + suffix,
                    836, y + 18);
            g.setColor(UNAVAILABLE);
            g.setFont(SMALL);
            g.drawString(formatRange(metric, metric.min), barX, y + 33);
            g.drawString(formatRange(metric, metric.max),
                    barX + barWidth - 22, y + 33);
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
            g.setColor(UNAVAILABLE);
            g.setFont(SMALL);
            g.drawString(data.thresholdNote, cursor + 8, y);
        }

        private String formatRange(Metric metric, double value) {
            if (metric.percent) {
                return String.format(Locale.US, "%.0f%%",
                        Double.valueOf(value * 100.0));
            }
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
