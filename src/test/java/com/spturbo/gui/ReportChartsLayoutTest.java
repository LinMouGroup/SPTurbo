package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.spturbo.gui.ReportChartsDialog.LayoutAudit;
import com.spturbo.gui.ReportChartsDialog.Region;
import com.spturbo.model.GroundTruth;
import com.spturbo.model.GroundTruthCsv;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import javax.swing.JPanel;
import javax.swing.JScrollPane;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Geometry audit for report-chart text, headers and axis labels. */
public class ReportChartsLayoutTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void layoutHasNoTextOrAxisOverlapWithGroundTruth() throws Exception {
        Path tracks = write("layout-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# max_displacement_px=3.5",
                "# evaluation.ground_truth_available=1.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0",
                "1,2,11,10,0"));
        write("layout-detection.csv", Arrays.asList(
                "frame,x_px,y_px,sigma_px,amplitude,snr,method",
                "1,10,10,1,1,10,LoG",
                "2,11,10,1,1,10,LoG"));
        writeGroundTruth("layout-groundtruth.csv");

        LayoutAudit audit = audit(ReportChartData.forTracking(tracks));
        assertNoOverlaps(audit);
        assertEquals(4, audit.headers.size());
    }

    @Test
    public void layoutHasNoTextOrAxisOverlapWithoutGroundTruth()
            throws Exception {
        Path tracks = write("layout-nogt-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# max_displacement_px=3.5",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0",
                "1,2,11,10,0"));
        write("layout-nogt-detection.csv", Arrays.asList(
                "frame,x_px,y_px,sigma_px,amplitude,snr,method",
                "1,10,10,1,1,10,LoG",
                "2,11,10,1,1,10,LoG"));

        LayoutAudit audit = audit(ReportChartData.forTracking(tracks));
        assertNoOverlaps(audit);
        assertEquals(3, audit.headers.size());
    }

    @Test
    public void collapsedSectionsDoNotGetStretched() throws Exception {
        Path tracks = write("collapsed-tracks.csv", Arrays.asList(
                "# module=Tracking",
                "# evaluation.ground_truth_available=0.000000",
                "track_id,frame,x_px,y_px,gap_link",
                "1,1,10,10,0"));

        Class<?> dashboardClass =
                Class.forName("com.spturbo.gui.ReportChartsDialog$Dashboard");
        Constructor<?> constructor =
                dashboardClass.getDeclaredConstructor(ReportChartData.class);
        constructor.setAccessible(true);
        JPanel dashboard = (JPanel) constructor.newInstance(
                ReportChartData.forTracking(tracks));
        JScrollPane scrollPane = new JScrollPane(dashboard);
        scrollPane.setSize(new Dimension(1000, 700));
        scrollPane.doLayout();

        java.lang.reflect.Field sectionsField =
                dashboardClass.getDeclaredField("sections");
        sectionsField.setAccessible(true);
        List<?> sections = (List<?>) sectionsField.get(dashboard);
        Class<?> sectionClass =
                Class.forName("com.spturbo.gui.ReportChartsDialog$SectionPanel");
        Method setExpanded =
                sectionClass.getDeclaredMethod("setExpanded", boolean.class);
        setExpanded.setAccessible(true);
        for (Object section : sections) {
            setExpanded.invoke(section, Boolean.FALSE);
        }
        scrollPane.doLayout();

        int previousBottom = -1;
        for (Object item : sections) {
            JPanel section = (JPanel) item;
            assertTrue("collapsed section was stretched: " + section.getHeight()
                            + " > " + section.getPreferredSize().height,
                    section.getHeight() <= section.getPreferredSize().height + 1);
            if (previousBottom >= 0) {
                int gap = section.getY() - previousBottom;
                assertTrue("collapsed section gap too large: " + gap,
                        gap <= 9);
            }
            previousBottom = section.getY() + section.getHeight();
        }
    }

    private void assertNoOverlaps(LayoutAudit audit) {
        assertFalse("expected recorded section texts", audit.texts.isEmpty());
        assertFalse("expected recorded axis titles", audit.axes.isEmpty());
        assertFalse("expected recorded tick labels", audit.ticks.isEmpty());
        assertFalse("expected recorded panels", audit.panels.isEmpty());
        assertFalse("expected recorded chart frames", audit.frames.isEmpty());
        assertFalse("expected recorded chart titles", audit.titles.isEmpty());

        for (Region text : audit.texts) {
            for (Region header : audit.headers) {
                assertFalse("text overlaps section header: " + text.label
                                + " / " + header.label,
                        text.rect.intersects(header.rect));
            }
            for (Region other : audit.texts) {
                if (other == text || text.label.equals(other.label)) {
                    continue;
                }
                assertFalse("texts overlap: " + text.label + " / "
                                + other.label,
                        text.rect.intersects(other.rect));
            }
        }

        for (Region title : audit.titles) {
            boolean contained = false;
            for (Region frame : audit.frames) {
                if (frame.rect.contains(title.rect)) {
                    contained = true;
                    break;
                }
            }
            assertTrue("chart title outside its frame: " + title.label,
                    contained);
        }

        for (Region axis : audit.axes) {
            boolean contained = false;
            for (Region frame : audit.frames) {
                if (frame.rect.contains(axis.rect)) {
                    contained = true;
                    break;
                }
            }
            assertTrue("axis title outside its chart frame: " + axis.label,
                    contained);
            for (Region tick : audit.ticks) {
                assertFalse("axis title overlaps tick label: " + axis.label
                                + " / " + tick.label,
                        axis.rect.intersects(tick.rect));
            }
        }
    }

    private LayoutAudit audit(ReportChartData data) throws Exception {
        Class<?> dashboardClass =
                Class.forName("com.spturbo.gui.ReportChartsDialog$Dashboard");
        Constructor<?> constructor =
                dashboardClass.getDeclaredConstructor(ReportChartData.class);
        constructor.setAccessible(true);
        JPanel dashboard = (JPanel) constructor.newInstance(data);

        Method enable = dashboardClass.getDeclaredMethod("enableLayoutAudit");
        enable.setAccessible(true);
        enable.invoke(dashboard);

        dashboard.setDoubleBuffered(false);
        dashboard.setSize(dashboard.getPreferredSize());
        dashboard.doLayout();
        java.lang.reflect.Field sectionsField =
                dashboardClass.getDeclaredField("sections");
        sectionsField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<JPanel> sections = (List<JPanel>) sectionsField.get(dashboard);
        for (JPanel section : sections) {
            section.doLayout();
        }

        Method record =
                dashboardClass.getDeclaredMethod("recordLayoutRegions");
        record.setAccessible(true);
        record.invoke(dashboard);

        BufferedImage image = new BufferedImage(
                dashboard.getWidth(), dashboard.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        Method paintAudit =
                dashboardClass.getDeclaredMethod("paintAudit", Graphics2D.class);
        paintAudit.setAccessible(true);
        Graphics2D g = image.createGraphics();
        try {
            paintAudit.invoke(dashboard, g);
        } finally {
            g.dispose();
        }

        Method auditMethod =
                dashboardClass.getDeclaredMethod("layoutAudit");
        auditMethod.setAccessible(true);
        return (LayoutAudit) auditMethod.invoke(dashboard);
    }

    private void writeGroundTruth(String name) throws Exception {
        GroundTruth truth = GroundTruth.builder()
                .frames(2)
                .particleCount(1)
                .resolution(64)
                .pixelSizeNm(100.0)
                .locErrorNm(10.0)
                .observations(Arrays.asList(
                        observation(1, 10.0, 10.0),
                        observation(2, 11.0, 10.0)))
                .build();
        GroundTruthCsv.write(folder.getRoot().toPath().resolve(name), truth);
    }

    private static GroundTruth.Observation observation(int frame,
                                                      double x, double y) {
        return GroundTruth.Observation.builder()
                .particleIndex(1).frame(frame)
                .obsXpx(x).obsYpx(y).visible(true).build();
    }

    private Path write(String name, List<String> lines) throws Exception {
        Path path = folder.newFile(name).toPath();
        Files.write(path, lines, StandardCharsets.UTF_8);
        return path;
    }
}
