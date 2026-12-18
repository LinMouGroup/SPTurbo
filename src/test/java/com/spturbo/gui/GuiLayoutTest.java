package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.border.TitledBorder;

import org.junit.Assume;
import org.junit.Test;

import com.spturbo.api.WorkingSet;

/**
 * GUI 结构自检：确保主要操作按钮位于可滚动区域或固定底栏，
 * 不因窗口高度不足而被永久遮挡。
 */
public class GuiLayoutTest {

    @Test
    public void detectionButtonsAreInScrollableContent() {
        assertScrollableButtons(new DetectionPanel(),
                "Suggest Parameters", "Show Overlay", "DETECT",
                "Open XLSX Report", "View Report Charts");
    }

    @Test
    public void detectionParameterSetupGroupHoldsSuggestParameters() {
        JPanel setup = findPanelWithTitle(
                new DetectionPanel(), "Parameter Setup");
        assertNotNull("Expected Parameter Setup panel", setup);
        Set<String> buttons = new HashSet<String>();
        collectButtons(setup, buttons);
        assertTrue("Suggest Parameters must sit with Parameter Setup",
                buttons.contains("Suggest Parameters"));
        assertFalse("DETECT must stay in the action row",
                buttons.contains("DETECT"));
    }

    @Test
    public void detectionActionsFollowWorkflowOrder() {
        JPanel actions = findPanelWithDirectButtons(new DetectionPanel(),
                "DETECT", "Show Overlay", "Open XLSX Report",
                "View Report Charts");
        assertNotNull("Expected Detection action row", actions);
        assertEquals(Arrays.asList(
                "DETECT", "Show Overlay", "Open XLSX Report",
                "View Report Charts"),
                buttonTexts(actions));
    }

    @Test
    public void denoiseButtonsAreInScrollableContent() {
        assertScrollableButtons(new DenoisePanel(),
                "DENOISE", "Open XLSX Report", "View Report Charts");
    }

    @Test
    public void denoiseActionsFollowWorkflowOrder() {
        JPanel actions = findPanelWithDirectButtons(new DenoisePanel(),
                "DENOISE", "Open XLSX Report", "View Report Charts");
        assertNotNull("Expected Denoise action row", actions);
        assertEquals(Arrays.asList("DENOISE", "Open XLSX Report",
                "View Report Charts"), buttonTexts(actions));
    }

    @Test
    public void inputAreasUseCompactSourcePanels() {
        assertCompactSourcePanel(new DetectionPanel(), "Input Image");
        assertCompactSourcePanel(new DenoisePanel(), "Input Image");
        assertCompactSourcePanel(new TrackingPanel(), "Input CSV");
    }

    @Test
    public void parameterPanelsDoNotStretchVertically() {
        assertFixedHeight(findPanelWithTitle(
                new DenoisePanel(), "Rolling Ball Background"));
        assertFixedHeight(findPanelWithTitle(
                new DenoisePanel(), "Gaussian Blur"));
        assertFixedHeight(findPanelWithTitle(
                new DetectionPanel(), "Parameter Setup"));
        assertFixedHeight(findPanelWithTitle(
                new DetectionPanel(), "Blob Detection"));
        assertFixedHeight(findPanelWithTitle(
                new TrackingPanel(), "Parameter Setup"));
        assertFixedHeight(findPanelWithTitle(
                new TrackingPanel(), "Frame Linking"));
    }

    @Test
    public void sourcePanelDoesNotStretchVertically() {
        JPanel host = new JPanel();
        host.setLayout(new BoxLayout(host, BoxLayout.Y_AXIS));
        SourcePanel source = new SourcePanel("Input CSV", "No file selected",
                new JButton("Select CSV..."),
                new JButton("Use Detection Output"));
        JPanel filler = new JPanel();
        host.add(source);
        host.add(filler);
        host.setSize(800, 400);
        host.doLayout();

        assertTrue("Input area should stay at preferred height, got "
                + source.getBounds().height,
                source.getBounds().height <= source.getPreferredSize().height + 2);
        assertTrue("Extra space should go to the filler",
                filler.getBounds().height > 300);
    }

    @Test
    public void sourceButtonsSitBelowPath() {
        SourcePanel source = new SourcePanel("Input CSV", "No file selected",
                new JButton("Select CSV..."),
                new JButton("Use Detection Output"));
        source.setSize(600, 120);
        source.doLayout();
        assertEquals("Expected path row and button row", 2,
                source.getComponentCount());
        Component path = source.getComponent(0);
        Component buttonRow = source.getComponent(1);

        assertTrue("Path should sit above source buttons", path instanceof JLabel);
        assertTrue("Buttons should use a panel row", buttonRow instanceof JPanel);
        assertEquals(Arrays.asList("Select CSV...", "Use Detection Output"),
                buttonTexts((JPanel) buttonRow));
        assertTrue("Buttons should sit immediately below the path",
                buttonRow.getY() >= path.getY() + path.getHeight());
    }

    @Test
    public void workingSetPanelHasNoManualRefreshButton() {
        Assume.assumeFalse("SPTFrame requires a display",
                GraphicsEnvironment.isHeadless());
        SPTFrame frame = new SPTFrame();
        try {
            Set<String> buttons = new HashSet<String>();
            collectButtons(frame, buttons);
            assertFalse("Working Set should refresh from change events",
                    buttons.contains("Refresh"));
        } finally {
            frame.dispose();
        }
    }

    @Test
    public void reportChartsWindowIsStandaloneFrame() {
        assertEquals("Report charts must offer standard window controls",
                JFrame.class, ReportChartsDialog.class.getSuperclass());
    }

    @Test
    public void reportChartsDashboardUsesCollapsibleSectionPanels() throws Exception {
        Class<?> dashboard =
                Class.forName("com.spturbo.gui.ReportChartsDialog$Dashboard");
        java.lang.reflect.Field sections =
                dashboard.getDeclaredField("sections");
        assertEquals(List.class, sections.getType());
        Class<?> sectionPanel =
                Class.forName("com.spturbo.gui.ReportChartsDialog$SectionPanel");
        assertNotNull(sectionPanel.getDeclaredMethod(
                "setExpanded", boolean.class));
        assertEquals(JButton.class,
                sectionPanel.getDeclaredField("header").getType());
        Class<?> canvas =
                Class.forName("com.spturbo.gui.ReportChartsDialog$ChartCanvas");
        assertNotNull(canvas.getDeclaredMethod("drawAxisTitles",
                java.awt.Graphics2D.class, int.class, int.class, int.class,
                int.class, String.class, String.class));
    }

    @Test
    public void alphaDivergingPaletteHasDistinctEnds() throws Exception {
        java.lang.reflect.Field bright = ReportChartsDialog.class
                .getDeclaredField("ALPHA_COLORS_BRIGHT_BG");
        bright.setAccessible(true);
        java.awt.Color[] palette = (java.awt.Color[]) bright.get(null);
        assertEquals(3, palette.length);
        assertTrue("low end must be blue", palette[0].getBlue() > palette[0].getRed());
        assertTrue("high end must be red",
                palette[2].getRed() > palette[2].getBlue()
                        && palette[2].getRed() > palette[2].getGreen());
    }

    @Test
    public void initialTabArgumentSelectsRequestedTab() {
        Assume.assumeFalse("SPTFrame requires a display",
                GraphicsEnvironment.isHeadless());
        SPTFrame frame = new SPTFrame("tab=Tracking");
        try {
            JTabbedPane tabs = findTabbedPane(frame, 5);
            assertNotNull("Expected five workbench tabs", tabs);
            assertEquals("Tracking", tabs.getTitleAt(tabs.getSelectedIndex()));
        } finally {
            frame.dispose();
        }
    }

    @Test
    public void workbenchStartupLogIsPresent() {
        Assume.assumeFalse("SPTFrame requires a display",
                GraphicsEnvironment.isHeadless());
        SPTFrame frame = new SPTFrame();
        try {
            JPanel logPanel = findPanelWithTitle(frame, "Log");
            assertNotNull("Expected Log panel", logPanel);
            JTextArea logText = findTextArea(logPanel);
            assertNotNull("Expected Log text area", logText);
            assertTrue("Workbench startup log should be kept",
                    logText.getText().contains("SPTurbo workbench ready."));
        } finally {
            frame.dispose();
        }
    }

    @Test
    public void workingSetChangesRefreshFrameImmediately() throws Exception {
        Assume.assumeFalse("SPTFrame requires a display",
                GraphicsEnvironment.isHeadless());
        WorkingSet workingSet = new WorkingSet();
        SPTFrame frame = new SPTFrame(workingSet);
        try {
            JPanel panel = findPanelWithTitle(frame, "Working Set");
            assertNotNull("Expected Working Set panel", panel);
            JTextArea text = findTextArea(panel);
            assertNotNull("Expected Working Set text area", text);
            assertFalse(text.getText().contains("cell_stack"));

            workingSet.setSource("cell_stack");
            SwingUtilities.invokeAndWait(() -> { });

            assertTrue("Working Set should refresh from state change event",
                    text.getText().contains("cell_stack"));
        } finally {
            frame.dispose();
        }
    }

    @Test
    public void trackingButtonsAreInScrollableContent() {
        JPanel panel = new TrackingPanel();
        assertScrollableButtons(panel, "Suggest Parameters", "TRACK",
                "Show Tracks", "Open XLSX Report", "View Report Charts");
        Set<String> buttons = new HashSet<String>();
        collectButtons(panel, buttons);
        assertFalse("Open Tracks CSV button should be removed",
                buttons.contains("Open Tracks CSV"));
    }

    @Test
    public void trackingActionsFollowWorkflowOrder() {
        JPanel actions = findPanelWithDirectButtons(new TrackingPanel(),
                "TRACK", "Show Tracks", "Open XLSX Report",
                "View Report Charts");
        assertNotNull("Expected Tracking action row", actions);
        assertEquals(Arrays.asList(
                "TRACK", "Show Tracks", "Open XLSX Report",
                "View Report Charts"),
                buttonTexts(actions));
    }

    @Test
    public void trackingParameterSetupGroupHoldsSuggestParameters() {
        JPanel setup = findPanelWithTitle(
                new TrackingPanel(), "Parameter Setup");
        assertNotNull("Expected Parameter Setup panel", setup);
        Set<String> buttons = new HashSet<String>();
        collectButtons(setup, buttons);
        assertTrue("Suggest Parameters must sit with Parameter Setup",
                buttons.contains("Suggest Parameters"));
        assertFalse("TRACK must stay in the action row",
                buttons.contains("TRACK"));
    }

    @Test
    public void simulatedDataPanelKeepsScrollAndSimulateButton() {
        JPanel panel = new SimulatedDataPanel();
        assertTrue("Expected a JScrollPane in Simulated Data panel",
                findScrollPane(panel) != null);
        Set<String> buttons = new HashSet<String>();
        collectButtons(panel, buttons);
        assertTrue("Missing SIMULATE button", buttons.contains("SIMULATE"));
        assertTrue("Missing Preview button",
                buttons.contains("Preview 1 Frame"));
        assertTrue("Missing BATCH SWEEP button",
                buttons.contains("BATCH SWEEP"));
    }

    @Test
    public void simulatedDataHasThreeTopLevelTabs() {
        JTabbedPane tabs = findTabbedPane(new SimulatedDataPanel(), 3);
        assertNotNull("Expected three top-level tabs", tabs);
        assertEquals("Generate", tabs.getTitleAt(0));
        assertEquals("Batch Sweep", tabs.getTitleAt(1));
        assertEquals("Presets", tabs.getTitleAt(2));
    }

    @Test
    public void simulatedDataGenerateHasThreeSubTabs() {
        JTabbedPane main = findTabbedPane(new SimulatedDataPanel(), 3);
        JTabbedPane sub = findTabbedPane(main.getComponentAt(0), 3);
        assertNotNull("Expected three sub-tabs in Generate", sub);
        assertEquals("Basic", sub.getTitleAt(0));
        assertEquals("Imaging Physics", sub.getTitleAt(1));
        assertEquals("Motion Models", sub.getTitleAt(2));
    }

    private static void assertScrollableButtons(JPanel panel, String... labels) {
        Component center = ((BorderLayout) panel.getLayout())
                .getLayoutComponent(BorderLayout.CENTER);
        assertTrue("Center component must be a JScrollPane",
                center instanceof JScrollPane);
        Set<String> buttons = new HashSet<String>();
        collectButtons(((JScrollPane) center).getViewport().getView(), buttons);
        for (String label : labels) {
            assertTrue("Missing scrollable button: " + label,
                    buttons.contains(label));
        }
    }

    private static List<String> buttonTexts(JPanel panel) {
        List<String> texts = new ArrayList<String>();
        for (Component child : panel.getComponents()) {
            if (child instanceof JButton) {
                texts.add(((JButton) child).getText());
            }
        }
        return texts;
    }

    private static JTextArea findTextArea(Component component) {
        if (component instanceof JTextArea) {
            return (JTextArea) component;
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                JTextArea found = findTextArea(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JPanel findPanelWithTitle(Component component, String title) {
        if (component instanceof JPanel) {
            JPanel panel = (JPanel) component;
            if (panel.getBorder() instanceof TitledBorder
                    && title.equals(((TitledBorder) panel.getBorder()).getTitle())) {
                return panel;
            }
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                JPanel found = findPanelWithTitle(child, title);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JPanel findPanelWithDirectButtons(
            Component component, String... labels) {
        if (component instanceof JPanel) {
            JPanel panel = (JPanel) component;
            Set<String> direct = new HashSet<String>();
            for (Component child : panel.getComponents()) {
                if (child instanceof JButton) {
                    direct.add(((JButton) child).getText());
                }
            }
            boolean matches = true;
            for (String label : labels) {
                if (!direct.contains(label)) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return panel;
            }
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                JPanel found = findPanelWithDirectButtons(child, labels);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JTabbedPane findTabbedPane(Component component,
            int expectedTabCount) {
        if (component instanceof JTabbedPane) {
            JTabbedPane tabs = (JTabbedPane) component;
            if (tabs.getTabCount() == expectedTabCount) {
                return tabs;
            }
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                JTabbedPane found = findTabbedPane(child, expectedTabCount);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JScrollPane findScrollPane(Component component) {
        if (component instanceof JScrollPane) {
            return (JScrollPane) component;
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                JScrollPane found = findScrollPane(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void assertFixedHeight(JPanel panel) {
        assertNotNull("Expected fixed-height panel", panel);
        assertEquals("Panel maximum height should equal preferred height",
                panel.getPreferredSize().height,
                panel.getMaximumSize().height);
    }

    private static void assertCompactSourcePanel(JPanel panel, String title) {
        JPanel source = findPanelWithTitle(panel, title);
        assertNotNull("Expected compact source panel: " + title, source);
        assertTrue("Expected SourcePanel instance", source instanceof SourcePanel);
        assertFalse("Source area should not use a tall JTextArea",
                containsTextArea(source));
    }

    private static boolean containsTextArea(Component component) {
        if (component instanceof JTextArea) {
            return true;
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                if (containsTextArea(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void collectButtons(Component component, Set<String> found) {
        if (component instanceof JButton) {
            found.add(((JButton) component).getText());
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                collectButtons(child, found);
            }
        }
    }
}
