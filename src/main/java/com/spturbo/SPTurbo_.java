package com.spturbo;

import javax.swing.JFrame;

import com.spturbo.gui.SPTFrame;

import ij.plugin.PlugIn;

/**
 * SPTurbo —— 单粒子追踪 ImageJ 插件入口。
 *
 * <p>该类实现 {@link ij.plugin.PlugIn} 接口，供 ImageJ 在 {@code Plugins} 菜单中
 * 自动发现并启动。运行后弹出主窗口，包含模拟数据生成、去噪、检测、追踪、分析五个功能面板。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.0.0
 */
public class SPTurbo_ implements PlugIn {

    /**
     * 独立运行入口，用于在 ImageJ 外部测试。
     *
     * @param args 命令行参数（未使用）
     */
    public static void main(String[] args) {
        new SPTurbo_().run("");
    }

    /**
     * ImageJ 插件入口。
     *
     * <p>创建并显示 SPTurbo Tabbed 工作台，初始 1100×720，居中显示。</p>
     *
     * @param arg ImageJ 传入的可选参数（未使用）
     */
    @Override
    public void run(String arg) {
        JFrame frame = new SPTFrame();
        frame.setTitle("SPTurbo");
        frame.setSize(1100, 720);
        frame.setMinimumSize(new java.awt.Dimension(900, 600));
        frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setVisible(true);
    }
}
