package com.spturbo.gui;

import com.spturbo.api.ProgressHandle;
import com.spturbo.api.ProgressSink;
import com.spturbo.api.SptLogger;

import java.awt.Component;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;

import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

/**
 * GUI 后台任务执行器，避免长计算阻塞 EDT，并支持进度回调。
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
                    handleError(parent, logger, null, ex);
                } catch (ExecutionException ex) {
                    handleError(parent, logger, null,
                            ex.getCause() == null ? ex : ex.getCause());
                }
            }
        }.execute();
    }

    public static <T> void run(Component parent,
                               JButton button,
                               SptLogger logger,
                               ProgressHandle progress,
                               ProgressTask<T> task,
                               Callback<T> callback) {
        button.setEnabled(false);
        if (progress != null) {
            progress.begin("Task started.");
        } else {
            logger.log("Task started.");
        }

        new SwingWorker<T, ProgressUpdate>() {
            @Override
            protected T doInBackground() throws Exception {
                ProgressSink sink = (percent, message) ->
                        publish(new ProgressUpdate(percent, message));
                return task.call(sink);
            }

            @Override
            protected void process(List<ProgressUpdate> updates) {
                for (ProgressUpdate update : updates) {
                    if (progress != null) {
                        progress.update(update.percent, update.message);
                    } else if (update.message != null && !update.message.isEmpty()) {
                        logger.log(update.message);
                    }
                }
            }

            @Override
            protected void done() {
                button.setEnabled(true);
                try {
                    T value = get();
                    if (callback != null) {
                        callback.onSuccess(value);
                    }
                    if (progress != null) {
                        progress.finish("Task finished.");
                    } else {
                        logger.log("Task finished.");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    handleError(parent, logger, progress, ex);
                } catch (ExecutionException ex) {
                    handleError(parent, logger, progress,
                            ex.getCause() == null ? ex : ex.getCause());
                }
            }
        }.execute();
    }

    private static void handleError(Component parent, SptLogger logger,
                                    ProgressHandle progress, Throwable error) {
        String message = error.getClass().getSimpleName() + ": "
                + error.getMessage();
        logger.log("ERROR: " + message);
        if (progress != null) {
            progress.fail(message);
        }
        JOptionPane.showMessageDialog(parent, message, "Error",
                JOptionPane.ERROR_MESSAGE);
    }

    /** 成功回调。 */
    public interface Callback<T> {
        void onSuccess(T value);
    }

    /** 支持进度发布的任务。 */
    public interface ProgressTask<T> {
        T call(ProgressSink sink) throws Exception;
    }

    private static final class ProgressUpdate {
        final int percent;
        final String message;

        ProgressUpdate(int percent, String message) {
            this.percent = percent;
            this.message = message;
        }
    }
}
