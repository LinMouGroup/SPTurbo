package com.spturbo.gui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.TransferHandler;

import com.spturbo.api.SptLogger;

/** 紧凑型输入状态区：文件名在上，按钮紧随其下，避免挤压下方参数区。 */
final class SourcePanel extends FixedHeightPanel {

    private static final int MAX_VISIBLE_CHARS = 48;

    private final JLabel label;

    private Consumer<List<File>> fileDropHandler;

    SourcePanel(String title, String emptyText, JButton... buttons) {
        super(new BorderLayout(4, 2));
        setBorder(BorderFactory.createTitledBorder(title));

        label = new JLabel(emptyText);
        label.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        label.setToolTipText(emptyText);
        add(label, BorderLayout.NORTH);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        for (int i = 0; i < buttons.length; i++) {
            if (i > 0) {
                buttonPanel.add(Box.createHorizontalStrut(4));
            }
            buttonPanel.add(buttons[i]);
        }
        add(buttonPanel, BorderLayout.SOUTH);
        setTransferHandler(new FileListTransferHandler(this));
    }

    void setText(String text) {
        String value = text == null ? "" : text;
        label.setText(value.length() > MAX_VISIBLE_CHARS
                ? value.substring(0, MAX_VISIBLE_CHARS - 3) + "..."
                : value);
        label.setToolTipText(value);
    }

    void setDropHint(String hint) {
        setToolTipText(hint == null ? "" : hint);
    }

    void setFileDropHandler(Consumer<List<File>> handler) {
        this.fileDropHandler = handler;
    }

    static Path singleDroppedPath(List<File> files, String module,
                                  SptLogger logger, String requiredExtension) {
        if (files == null || files.size() != 1) {
            logger.log("ERROR: " + module + ": Drop exactly one file.");
            return null;
        }
        File file = files.get(0);
        if (file == null || !file.isFile()) {
            logger.log("ERROR: " + module + ": Dropped item is not a file.");
            return null;
        }
        Path path = file.toPath().toAbsolutePath();
        if (requiredExtension != null) {
            String suffix = "." + requiredExtension.toLowerCase(Locale.ROOT);
            if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(suffix)) {
                logger.log("ERROR: " + module + ": Dropped file must be a "
                        + requiredExtension.toUpperCase(Locale.ROOT) + " file.");
                return null;
            }
        }
        return path;
    }

    private static final class FileListTransferHandler extends TransferHandler {

        private static final long serialVersionUID = 1L;

        private final SourcePanel owner;

        FileListTransferHandler(SourcePanel owner) {
            this.owner = owner;
        }

        @Override
        public boolean canImport(TransferSupport support) {
            return owner.fileDropHandler != null
                    && support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
        }

        @Override
        public boolean importData(TransferSupport support) {
            if (!canImport(support)) {
                return false;
            }
            try {
                @SuppressWarnings("unchecked")
                List<File> files = (List<File>) support.getTransferable()
                        .getTransferData(DataFlavor.javaFileListFlavor);
                if (files == null || files.isEmpty()) {
                    return false;
                }
                owner.fileDropHandler.accept(files);
                return true;
            } catch (UnsupportedFlavorException | IOException ex) {
                return false;
            }
        }
    }
}
