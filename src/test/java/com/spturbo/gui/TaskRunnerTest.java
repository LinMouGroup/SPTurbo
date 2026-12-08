package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.swing.JButton;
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

    private static void awaitCompletion(CountDownLatch latch) throws Exception {
        assertTrue("Task did not finish", latch.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { });
    }
}
