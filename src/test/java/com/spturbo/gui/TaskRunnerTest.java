package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.swing.JButton;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.junit.Test;

/**
 * {@link TaskRunner} 日志行为自验证。
 */
public class TaskRunnerTest {

    @Test
    public void simpleTaskDoesNotLogGenericStatus() throws Exception {
        List<String> messages = Collections.synchronizedList(
                new ArrayList<String>());
        CountDownLatch done = new CountDownLatch(1);

        TaskRunner.run(null, new JButton(), message -> messages.add(message),
                "Test", () -> "ok", value -> done.countDown());

        awaitCompletion(done);
        assertEquals(0, messages.size());
    }

    @Test
    public void progressTaskDoesNotLogGenericStatus() throws Exception {
        List<String> messages = Collections.synchronizedList(
                new ArrayList<String>());
        CountDownLatch done = new CountDownLatch(1);

        TaskRunner.run(null, new JButton(), message -> messages.add(message),
                "Test", null, sink -> "ok", value -> done.countDown());

        awaitCompletion(done);
        assertEquals(0, messages.size());
    }

    @Test
    public void errorMessageIncludesModuleName() {
        assertEquals("Denoise: IllegalStateException: save failed",
                TaskRunner.formatError("Denoise",
                        new IllegalStateException("save failed")));
    }

    @Test
    public void progressFailureLogsSingleErrorPrefix() {
        LogPanel panel = new LogPanel();
        panel.fail("ERROR: Denoise: IllegalStateException: save failed");

        String text = findTextArea(panel).getText();
        assertTrue(text, text.contains("ERROR: Denoise: IllegalStateException"));
        assertFalse(text, text.contains("ERROR: ERROR:"));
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
        throw new AssertionError("Expected a JTextArea in LogPanel");
    }

    private static void awaitCompletion(CountDownLatch latch) throws Exception {
        assertTrue("Task did not finish", latch.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { });
    }
}
