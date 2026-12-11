package com.spturbo.gui;

import java.awt.Dimension;
import java.awt.LayoutManager;

import javax.swing.JPanel;

/** 防止 BoxLayout 把固定内容区拉高；多余空间留给底部 vertical glue。 */
class FixedHeightPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    FixedHeightPanel(LayoutManager layout) {
        super(layout);
    }

    @Override
    public Dimension getMaximumSize() {
        Dimension preferred = getPreferredSize();
        return new Dimension(Integer.MAX_VALUE, preferred.height);
    }
}
