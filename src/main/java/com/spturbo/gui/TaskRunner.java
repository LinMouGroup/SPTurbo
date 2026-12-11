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
                               String module,
                               Callable<T> task,
                               Callback<T> callback) {
        button.setEnabled(false);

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
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    handleError(parent, logger, null, module, ex);
                } catch (ExecutionException ex) {
                    handleError(parent, logger, null, module,
                            ex.getCause() == null ? ex : ex.getCause());
                }
            }
        }.execute();
    }

    public static <T> void run(Component parent,
                               JButton button,
                               SptLogger logger,
                               String module,
                               ProgressHandle progress,
                               ProgressTask<T> task,
                               Callback<T> callback) {
        button.setEnabled(false);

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
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    handleError(parent, logger, progress, module, ex);
                } catch (ExecutionException ex) {
                    handleError(parent, logger, progress, module,
                            ex.getCause() == null ? ex : ex.getCause());
                }
            }
        }.execute();
    }

    private static void handleError(Component parent, SptLogger logger,
                                    ProgressHandle progress, String module,
                                    Throwable error) {
        String message = formatError(module, error);
        String logMessage = "ERROR: " + message;
        if (progress != null) {
            progress.fail(logMessage);
        } else {
            logger.log(logMessage);
        }
        JOptionPane.showMessageDialog(parent, message, module + " Error",
                JOptionPane.ERROR_MESSAGE);
    }

    static String formatError(String module, Throwable error) {
        String name = module == null || module.trim().isEmpty()
                ? "Task" : module.trim();
        return name + ": " + error.getClass().getSimpleName() + ": "
                + error.getMessage();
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
