package com.spturbo.gui;

import com.spturbo.api.SptLogger;

import java.awt.Component;
import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

import javax.swing.JButton;

/**
 * Opens an on-demand XLSX report with the system default application.
 * A report is regenerated only when it is missing, empty, or older than
 * the result file it was derived from.
 */
public final class XlsxReportOpener {

    private static final String REPORT_LOG_PREFIX = "XLSX report → ";

    private XlsxReportOpener() {
    }

    /**
     * Shows the report: reuses it when current, otherwise generates it first.
     * The report path is always logged; opening failures are warnings only and
     * never change the export outcome.
     */
    public static void show(Component parent,
                            JButton button,
                            SptLogger logger,
                            String module,
                            Path source,
                            Path report,
                            Callable<Path> exporter) {
        if (isCurrent(report, source)) {
            logger.log(REPORT_LOG_PREFIX + report);
            open(report, logger, module);
            return;
        }
        TaskRunner.run(parent, button, logger, module, exporter, path -> {
            logger.log(REPORT_LOG_PREFIX + path);
            open(path, logger, module);
        });
    }

    /** Returns true when the report exists, is non-empty, and is not stale. */
    public static boolean isCurrent(Path report, Path source) {
        if (report == null || source == null) {
            return false;
        }
        try {
            if (!Files.isRegularFile(report) || !Files.isRegularFile(source)) {
                return false;
            }
            if (Files.size(report) == 0L) {
                return false;
            }
            return Files.getLastModifiedTime(report)
                    .compareTo(Files.getLastModifiedTime(source)) >= 0;
        } catch (IOException ex) {
            return false;
        }
    }

    /** Opens the report; failures are logged as warnings and do not fail the task. */
    static void open(Path report, SptLogger logger, String module) {
        try {
            if (!Desktop.isDesktopSupported()
                    || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                throw new UnsupportedOperationException("Desktop OPEN is not supported");
            }
            Desktop.getDesktop().open(report.toFile());
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            logger.log("WARNING: " + module + ": Could not open report automatically: "
                    + report + " (" + ex.getMessage() + ")");
        }
    }
}
