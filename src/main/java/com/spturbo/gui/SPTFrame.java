package com.spturbo.gui;

import java.awt.BorderLayout;
import java.awt.GridLayout;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.border.TitledBorder;

/**
 * SPTurbo 主窗口。
 *
 * <p>将五个功能面板水平排列在一行中，并包裹在水平可滚动的面板中。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class SPTFrame extends JFrame {

    /**
     * 构造 SPTurbo 主窗口并完成所有子面板的布局。
     */
    public SPTFrame() {
        JPanel panelCanvas = new JPanel(new GridLayout(1, 5, 8, 0));

        JPanel panelSimulatedData = new SimulatedDataPanel();

        JPanel panelDenoise = new JPanel(new GridLayout(1, 5));
        TitledBorder titleDenoise = BorderFactory.createTitledBorder("Denoise");
        panelDenoise.setBorder(titleDenoise);

        JPanel panelDetection = new JPanel(new GridLayout(1, 5));
        TitledBorder titleDetection = BorderFactory.createTitledBorder("Detection");
        panelDetection.setBorder(titleDetection);

        JPanel panelTracking = new JPanel(new GridLayout(1, 5));
        TitledBorder titleTracking = BorderFactory.createTitledBorder("Tracking");
        panelTracking.setBorder(titleTracking);

        JPanel panelAnalysis = new JPanel(new GridLayout(1, 5));
        TitledBorder titleAnalysis = BorderFactory.createTitledBorder("Analysis");
        panelAnalysis.setBorder(titleAnalysis);

        panelCanvas.add(panelSimulatedData);
        panelCanvas.add(panelDenoise);
        panelCanvas.add(panelDetection);
        panelCanvas.add(panelTracking);
        panelCanvas.add(panelAnalysis);

        JScrollPane scrollPane = new JScrollPane(panelCanvas,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setBorder(null);

        add(scrollPane, BorderLayout.CENTER);
    }
}
