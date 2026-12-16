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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
                height += 20 + 16 + 250 + 22 + 130 + 12 + 200 + 12 + 130 + 8;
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
            g.drawString("Track paths in XY, coloured by length / D / α "
                    + "(grey = too short to fit)",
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
                    }
                }
            }
            if (!Double.isFinite(minLogD)) {
                minLogD = 0.0;
                maxLogD = 1.0;
            }

            int panelGap = 12;
            int panelW = (1000 - 56 - 2 * panelGap) / 3;
            int panelH = 232;
            int panelY = y + 18;
            drawTrajPanel(g, 28, panelY, panelW, panelH, 0,
                    originX, originY, worldW, worldH, background,
                    minLen, maxLen, minLogD, maxLogD, fits, "Length (frames)");
            drawTrajPanel(g, 28 + panelW + panelGap, panelY, panelW, panelH, 1,
                    originX, originY, worldW, worldH, background,
                    minLen, maxLen, minLogD, maxLogD, fits, "D (px²/frame, log)");
            drawTrajPanel(g, 28 + 2 * (panelW + panelGap), panelY,
                    panelW, panelH, 2,
                    originX, originY, worldW, worldH, background,
                    minLen, maxLen, minLogD, maxLogD, fits, "α (motion type)");

            int miniY = panelY + panelH + 22;
            int miniGap = 12;
            int miniW = (1000 - 56 - 3 * miniGap) / 4;
            int miniH = 130;
            drawLengthHistogram(g, 28, miniY, miniW, miniH,
                    minLen, maxLen);
            drawTrackTimeline(g, 28 + miniW + miniGap, miniY, miniW, miniH,
                    minLen, maxLen, minFrame, maxFrame);
            drawStepSizeHistogram(g, 28 + 2 * (miniW + miniGap),
                    miniY, miniW, miniH);
            drawMsdChart(g, 28 + 3 * (miniW + miniGap),
                    miniY, miniW, miniH, minLen, maxLen);
            int errorY = miniY + miniH + 12;
            drawErrorEventChart(g, 28, errorY, 1000 - 56, 200,
                    originX, originY, worldW, worldH, background);
            int bottomY = errorY + 200 + 12;
            int halfW = (1000 - 56 - miniGap) / 2;
            drawDirectionRose(g, 28, bottomY, halfW, 130);
            drawActivityChart(g, 28 + halfW + miniGap, bottomY,
                    halfW, 130, minFrame, maxFrame);
            return bottomY + 130 + 8;
        }

        /** mode: 0=length, 1=diffusion D, 2=anomalous exponent α. */
        private void drawTrajPanel(Graphics2D g, int plotX, int plotY,
                                   int plotW, int plotH, int mode,
                                   double originX, double originY,
                                   double worldW, double worldH,
                                   Image background,
                                   int minLen, int maxLen,
                                   double minLogD, double maxLogD,
                                   Map<Integer, ReportChartData.DiffusionFit> fits,
                                   String title) {
            g.setColor(TEXT);
            g.setFont(SUBSECTION);
            g.drawString(title, plotX, plotY - 6);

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

        /** 16 扇区极坐标柱状图：位移方向分布。 */
        private void drawDirectionRose(Graphics2D g, int x, int y,
                                       int w, int h) {
            drawMiniFrame(g, x, y, w, h, "Step direction rose (0°=+X, CCW)");
            double[] angles = ReportChartData.stepDirections(data.tracks);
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
            g.setColor(darkPalette() ? new Color(0x56B4E9) : INFO);
            for (int i = 0; i < sectors; i++) {
                if (counts[i] == 0) {
                    continue;
                }
                double mid = -Math.PI + (i + 0.5) * (2.0 * Math.PI / sectors);
                int barH = (int) Math.round(radius * counts[i] / (double) maxCount);
                int tipX = cx + (int) Math.round(Math.cos(mid) * barH);
                int tipY = cy + (int) Math.round(Math.sin(mid) * barH);
                g.drawLine(cx, cy, tipX, tipY);
            }
        }

        private void drawErrorEventChart(Graphics2D g, int x, int y,
                                         int w, int h,
                                         double originX, double originY,
                                         double worldW, double worldH,
                                         Image background) {
            String title = data.trackingEvents.isEmpty()
                    ? "Error events (no ground truth / no events)"
                    : "Error events (red × switch, orange □ fragment, grey ○ unmatched)";
            drawMiniFrame(g, x, y, w, h, title);
            int px = x + 8;
            int py = y + 24;
            int pw = w - 16;
            int ph = h - 32;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            if (background != null) {
                g.drawImage(background, px, py, pw, ph, null);
            }
            if (data.trackingEvents.isEmpty()) {
                g.setColor(miniPalette.unavailable);
                g.setFont(SMALL);
                g.drawString("no ground truth available", px + 12, py + ph / 2);
                return;
            }
            double scale = Math.min(pw / worldW, ph / worldH);
            for (TrackingErrorEvents.Event event : data.trackingEvents) {
                int ex = px + (int) Math.round(
                        (event.x - originX) * scale);
                int ey = py + (int) Math.round(
                        (event.y - originY) * scale);
                g.setColor(event.type == TrackingErrorEvents.Type.SWITCH
                        ? new Color(0xD73027)
                        : event.type == TrackingErrorEvents.Type.FRAGMENTATION
                                ? new Color(0xE0820C) : new Color(0x888888));
                g.setStroke(new BasicStroke(1.4f));
                if (event.type == TrackingErrorEvents.Type.SWITCH) {
                    g.drawLine(ex - 4, ey - 4, ex + 4, ey + 4);
                    g.drawLine(ex + 4, ey - 4, ex - 4, ey + 4);
                } else if (event.type == TrackingErrorEvents.Type.FRAGMENTATION) {
                    g.drawRect(ex - 4, ey - 4, 8, 8);
                } else {
                    g.drawOval(ex - 4, ey - 4, 8, 8);
                }
            }
            g.setStroke(new BasicStroke(1.0f));
        }

        private void drawActivityChart(Graphics2D g, int x, int y,
                                       int w, int h,
                                       int minFrame, int maxFrame) {
            drawMiniFrame(g, x, y, w, h,
                    "Active tracks per frame (detections / tracking coverage)");
            int px = x + 44;
            int py = y + 24;
            int pw = w - 56;
            int ph = h - 50;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);
            int[] activity = ReportChartData.activeTracksPerFrame(
                    data.tracks, minFrame, maxFrame);
            int maxActivity = 1;
            for (int count : activity) {
                maxActivity = Math.max(maxActivity, count);
            }
            drawCountAxis(g, px, py, pw, ph, maxActivity);
            if (activity.length > 0) {
                double step = activity.length > 1
                        ? pw / (double) (activity.length - 1) : 0.0;
                g.setColor(darkPalette() ? new Color(0x56B4E9) : INFO);
                g.setStroke(new BasicStroke(1.6f,
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int prevX = 0;
                int prevY = 0;
                for (int i = 0; i < activity.length; i++) {
                    int cx = px + (int) Math.round(i * step);
                    int cy = py + ph - (int) Math.round(
                            ph * activity[i] / (double) maxActivity);
                    if (i > 0) {
                        g.drawLine(prevX, prevY, cx, cy);
                    }
                    prevX = cx;
                    prevY = cy;
                }
                g.setStroke(new BasicStroke(1.0f));
            }
            drawHorizontalAxis(g, px, py + ph, pw, minFrame, maxFrame, false);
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
            double threshold = data.maxDisplacementPx;
            boolean hasThreshold = Double.isFinite(threshold) && threshold > 0.0;
            double axisMax = hasThreshold
                    ? Math.max(maxStep, threshold * 1.15) : maxStep;
            int bins = 10;
            int[] counts = ReportChartData.valueHistogram(
                    steps, 0.0, axisMax, bins);
            drawMiniBars(g, x, y, w, h, counts, miniPalette.fixedBar,
                    0.0, axisMax, true);
            if (hasThreshold) {
                int px = x + 30;
                int py = y + 22;
                int pw = w - 38;
                int ph = h - 48;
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
        }

        private boolean darkPalette() {
            return data.trajectoryBackgroundLuminance < 0.4;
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

        private void drawMsdChart(Graphics2D g, int x, int y,
                                  int w, int h, int minLen, int maxLen) {
            drawMiniFrame(g, x, y, w, h, "MSD vs lag (all tracks)");
            int px = x + 44;
            int py = y + 22;
            int pw = w - 52;
            int ph = h - 48;
            g.setColor(miniPalette.plotBackground);
            g.fillRect(px, py, pw, ph);

            List<ReportChartData.MsdCurve> curves =
                    new ArrayList<ReportChartData.MsdCurve>();
            int maxLag = 0;
            double maxMsd = 0.0;
            for (Track track : data.tracks) {
                ReportChartData.MsdCurve curve = ReportChartData.msdCurve(track);
                if (curve == null) {
                    continue;
                }
                curves.add(curve);
                maxLag = Math.max(maxLag, curve.msd.length - 1);
                for (double value : curve.msd) {
                    maxMsd = Math.max(maxMsd, value);
                }
            }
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
                    int prevX = 0;
                    int prevY = 0;
                    for (int lag = 1; lag < curve.msd.length; lag++) {
                        int cx = px + (int) Math.round(lag * pw / (double) maxLag);
                        int cy = py + ph - (int) Math.round(
                                curve.msd[lag] / maxMsd * ph);
                        if (lag > 1) {
                            layer.drawLine(prevX, prevY, cx, cy);
                        }
                        prevX = cx;
                        prevY = cy;
                    }
                }
            } finally {
                layer.dispose();
            }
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

        private static Color divergingColor(double t, double backgroundLuminance) {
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

        private static Color shortTrackColor(double backgroundLuminance) {
            return backgroundLuminance < 0.4
                    ? new Color(0x777777) : new Color(0x9E9E9E);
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
