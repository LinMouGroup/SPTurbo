package com.spturbo;

import javax.swing.JFrame;

import com.spturbo.gui.SPTFrame;
import com.spturbo.gui.StartupTab;

import ij.Macro;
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
     * @param args 命令行参数；首个参数可作为插件参数（例如 {@code tab=Tracking}）
     */
    public static void main(String[] args) {
        new SPTurbo_().run(args.length > 0 ? args[0] : "");
    }

    /**
     * ImageJ 插件入口。
     *
     * <p>创建并显示 SPTurbo Tabbed 工作台，初始 1100×800，居中显示。
     * 传入 {@code tab=Tracking} 等参数时，工作台会直接打开对应标签。</p>
     *
     * @param arg 插件注册参数（本插件通常为空）；宏参数由 {@link ij.Macro#getOptions()} 提供
     */
    @Override
    public void run(String arg) {
        String tabArg = StartupTab.effectiveTabArg(arg, Macro.getOptions());
        JFrame frame = new SPTFrame(tabArg);
        frame.setTitle("SPTurbo");
        frame.setSize(1100, 800);
        frame.setMinimumSize(new java.awt.Dimension(900, 640));
        frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setVisible(true);
    }
}
