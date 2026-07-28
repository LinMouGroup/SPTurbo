package com.spturbo.gui;

import java.awt.BorderLayout;
import java.awt.GridLayout;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.border.TitledBorder;

/**
 * SPTurbo 主窗口。
 *
 * <p>将五个功能面板水平排列在一行中：</p>
 * <ol>
 *   <li>{@link SimulatedDataPanel} —— 模拟数据生成</li>
 *   <li>Denoise —— 去噪（占位）</li>
 *   <li>Detection —— 检测（占位）</li>
 *   <li>Tracking —— 追踪（占位）</li>
 *   <li>Analysis —— 分析（占位）</li>
 * </ol>
 * <p>除模拟数据面板外，其余面板目前为带标题边框的空白占位面板。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class SPTFrame extends JFrame {

    /**
     * 构造 SPTurbo 主窗口并完成所有子面板的布局。
     */
    public SPTFrame() {
        JPanel panelCanvas = new JPanel(new GridLayout(1, 5));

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

        add(panelCanvas, BorderLayout.CENTER);
    }
}
