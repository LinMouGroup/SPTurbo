package com.spturbo.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.TransferHandler;

import org.junit.Test;

import com.spturbo.api.SptLogger;

/** 输入区文件拖放的结构与合成数据自验证。 */
public class SourcePanelDropTest {

    @Test
    public void acceptsOnlyFileListFlavorWhenHandlerIsRegistered() {
        SourcePanel source = newSourcePanel();
        TransferHandler handler = source.getTransferHandler();
        assertNotNull(handler);

        TransferHandler.TransferSupport files = support(source,
                new FileTransferable(Collections.<File>emptyList()));
        assertFalse("No handler means no drop target behavior",
                handler.canImport(files));

        source.setFileDropHandler(dropped -> { });
        assertTrue(handler.canImport(files));

        TransferHandler.TransferSupport text = support(source,
                new StringTransferable());
        assertFalse("Arbitrary text must not be treated as a file drop",
                handler.canImport(text));
    }

    @Test
    public void dropHintStaysOnPanelWhilePathTooltipRemainsOnLabel() {
        SourcePanel source = newSourcePanel();
        source.setDropHint("Drop CSV file here");
        source.setText("spot-data-detection.csv");

        assertEquals("Drop CSV file here", source.getToolTipText());
        assertTrue(source.getComponent(0) instanceof JLabel);
        assertEquals("spot-data-detection.csv",
                ((JLabel) source.getComponent(0)).getToolTipText());
    }

    @Test
    public void importDataForwardsDroppedFilesOnce() {
        SourcePanel source = newSourcePanel();
        List<File> files = Collections.singletonList(new File("image.tif"));
        AtomicReference<List<File>> received = new AtomicReference<>();
        source.setFileDropHandler(received::set);

        assertTrue(source.getTransferHandler().importData(
                support(source, new FileTransferable(files))));
        assertEquals(files, received.get());
    }

    @Test
    public void emptyDropIsRejectedWithoutCallingHandler() {
        SourcePanel source = newSourcePanel();
        AtomicReference<List<File>> received = new AtomicReference<>();
        source.setFileDropHandler(received::set);

        assertFalse(source.getTransferHandler().importData(
                support(source, new FileTransferable(Collections.<File>emptyList()))));
        assertNull(received.get());
    }

    @Test
    public void helperRejectsMultipleFilesAndDirectories() {
        StringBuilder log = new StringBuilder();
        SptLogger logger = log::append;

        assertNull(SourcePanel.singleDroppedPath(
                Arrays.asList(new File("a.tif"), new File("b.tif")),
                "Denoise", logger, null));
        assertTrue(log.toString().contains("ERROR: Denoise: Drop exactly one file."));

        log.setLength(0);
        assertNull(SourcePanel.singleDroppedPath(
                Collections.singletonList(new File(System.getProperty("java.io.tmpdir"))),
                "Detection", logger, null));
        assertTrue(log.toString().contains("ERROR: Detection: Dropped item is not a file."));
    }

    @Test
    public void helperValidatesExtensionAndReturnsAbsolutePath() throws IOException {
        File csv = File.createTempFile("spt-drop-", ".csv");
        try {
            StringBuilder log = new StringBuilder();
            SptLogger logger = log::append;
            Path result = SourcePanel.singleDroppedPath(
                    Collections.singletonList(csv), "Tracking", logger, "csv");
            assertEquals(csv.toPath().toAbsolutePath(), result);
            assertEquals("", log.toString());

            File text = File.createTempFile("spt-drop-", ".txt");
            try {
                assertNull(SourcePanel.singleDroppedPath(
                        Collections.singletonList(text), "Tracking", logger, "csv"));
                assertTrue(log.toString().contains(
                        "ERROR: Tracking: Dropped file must be a CSV file."));
            } finally {
                text.delete();
            }
        } finally {
            csv.delete();
        }
    }

    private static SourcePanel newSourcePanel() {
        return new SourcePanel("Input CSV", "No file selected",
                new JButton("Select CSV..."), new JButton("Use Detection Output"));
    }

    private static TransferHandler.TransferSupport support(
            SourcePanel source, Transferable transferable) {
        return new TransferHandler.TransferSupport(source, transferable);
    }

    private static final class FileTransferable implements Transferable {

        private final List<File> files;

        FileTransferable(List<File> files) {
            this.files = files;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.javaFileListFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.javaFileListFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor)
                throws UnsupportedFlavorException, IOException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return files;
        }
    }

    private static final class StringTransferable implements Transferable {

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.stringFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.stringFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor)
                throws UnsupportedFlavorException, IOException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return "not a file";
        }
    }
}
