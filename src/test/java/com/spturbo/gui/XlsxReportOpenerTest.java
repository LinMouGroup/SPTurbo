package com.spturbo.gui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Synthetic tests for XLSX report freshness decisions. */
public class XlsxReportOpenerTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void currentReportIsReused() throws Exception {
        Path source = write("tracks.csv", "source");
        Path report = write("report.xlsx", "report");
        Files.setLastModifiedTime(source, FileTime.fromMillis(2000L));
        Files.setLastModifiedTime(report, FileTime.fromMillis(2000L));
        assertTrue(XlsxReportOpener.isCurrent(report, source));

        Files.setLastModifiedTime(report, FileTime.fromMillis(3000L));
        assertTrue(XlsxReportOpener.isCurrent(report, source));
    }

    @Test
    public void staleReportIsNotReused() throws Exception {
        Path source = write("tracks.csv", "source");
        Path report = write("report.xlsx", "report");
        Files.setLastModifiedTime(source, FileTime.fromMillis(2000L));
        Files.setLastModifiedTime(report, FileTime.fromMillis(1000L));
        assertFalse(XlsxReportOpener.isCurrent(report, source));
    }

    @Test
    public void missingOrEmptyReportIsNotCurrent() throws Exception {
        Path source = write("tracks.csv", "source");
        Path missing = folder.getRoot().toPath().resolve("missing.xlsx");
        assertFalse(XlsxReportOpener.isCurrent(missing, source));

        Path empty = folder.newFile("empty.xlsx").toPath();
        assertFalse(XlsxReportOpener.isCurrent(empty, source));
    }

    @Test
    public void missingSourceIsNotCurrent() throws Exception {
        Path report = write("report.xlsx", "report");
        Path missing = folder.getRoot().toPath().resolve("missing.csv");
        assertFalse(XlsxReportOpener.isCurrent(report, missing));
    }

    private Path write(String name, String content) throws Exception {
        Path path = folder.newFile(name).toPath();
        Files.write(path, content.getBytes(StandardCharsets.UTF_8));
        return path;
    }
}
