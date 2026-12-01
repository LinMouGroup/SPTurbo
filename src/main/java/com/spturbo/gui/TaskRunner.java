package com.spturbo.gui;

import com.spturbo.api.SptLogger;

import java.awt.Component;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;

import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

/**
 * GUI 后台任务执行器，避免长计算阻塞 EDT。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class TaskRunner {

    private TaskRunner() {
    }

    public static <T> void run(Component parent,
                               JButton button,
                               SptLogger logger,
                               Callable<T> task,
                               Callback<T> callback) {
        button.setEnabled(false);
        logger.log("Task started.");

        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                button.setEnabled(true);
                try {
                    T value = get();
                    if (callback != null) {
                        callback.onSuccess(value);
                    }
                    logger.log("Task finished.");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    handleError(parent, logger, ex);
                } catch (ExecutionException ex) {
                    handleError(parent, logger,
                            ex.getCause() == null ? ex : ex.getCause());
                }
            }
        }.execute();
    }

    private static void handleError(Component parent, SptLogger logger,
                                    Throwable error) {
        String message = error.getClass().getSimpleName() + ": "
                + error.getMessage();
        logger.log("ERROR: " + message);
        JOptionPane.showMessageDialog(parent, message, "Error",
                JOptionPane.ERROR_MESSAGE);
    }

    /** 成功回调。 */
    public interface Callback<T> {
        void onSuccess(T value);
    }
}
