package com.spturbo.gui;

import java.util.Locale;

/**
 * 启动标签解析：把 ImageJ 宏传入的 {@code tab=...} 参数映射到工作台标签。
 *
 * <p>本类只做纯字符串解析，不依赖 AWT/Swing，因此可在无显示环境下单测。
 * 支持按标签名（忽略大小写）或按从 0 开始的索引指定初始标签；无法解析时返回
 * {@code null}/{@code -1}，由调用方回退到默认标签。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class StartupTab {

    /** 工作台标签的规范名称与顺序，需与 {@code SPTFrame} 中的 addTab 顺序一致。 */
    public static final String[] TAB_TITLES = {
            "Simulated Data", "Denoise", "Detection", "Tracking", "Analysis"
    };

    private static final String PREFIX = "tab=";

    private StartupTab() {
    }

    /**
     * 选出实际用于解析标签的参数。
     *
     * <p>ImageJ 1.x 的 {@code run("SPTurbo", "tab=Tracking")} 不会把第二个参数
     * 传进插件的 {@code run(String arg)}：宏参数被存进全局 {@code Macro.getOptions()}，
     * 而 {@code arg} 只来自 {@code plugins.config} 的注册参数（本插件为空串）。
     * 因此优先用 {@code arg}，为空时回退到宏 options。</p>
     *
     * @param arg        插件 {@code run(String)} 收到的参数
     * @param macroOptions ImageJ 全局宏 options，即 {@code ij.Macro.getOptions()}
     * @return 非空的候选参数；两者都为空时返回 {@code null}
     */
    public static String effectiveTabArg(String arg, String macroOptions) {
        if (arg != null && !arg.trim().isEmpty()) {
            return arg;
        }
        if (macroOptions != null && !macroOptions.trim().isEmpty()) {
            return macroOptions;
        }
        return null;
    }

    /**
     * 解析参数对应的标签名。
     *
     * @param arg ImageJ 传入的参数，例如 {@code "tab=Tracking"}
     * @return 命中的规范标签名；无法解析或未知时返回 {@code null}
     */
    public static String resolveTitle(String arg) {
        int index = resolveIndex(arg);
        return index < 0 ? null : TAB_TITLES[index];
    }

    /**
     * 解析参数对应的标签索引。
     *
     * @param arg ImageJ 传入的参数，例如 {@code "tab=Tracking"} 或 {@code "tab=3"}
     * @return {@link #TAB_TITLES} 中的索引；无法解析或越界时返回 {@code -1}
     */
    public static int resolveIndex(String arg) {
        if (arg == null) {
            return -1;
        }
        String raw = stripQuotes(arg.trim());
        for (int i = 0; i < TAB_TITLES.length; i++) {
            if (raw.equalsIgnoreCase(PREFIX + TAB_TITLES[i])) {
                return i;
            }
        }
        int at = indexOfIgnoreCase(raw, PREFIX);
        if (at >= 0) {
            String value = raw.substring(at + PREFIX.length()).trim();
            try {
                int index = Integer.parseInt(value);
                if (index >= 0 && index < TAB_TITLES.length) {
                    return index;
                }
            } catch (NumberFormatException ignored) {
                // 非数字则交由上面的名称匹配处理
            }
        }
        return -1;
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1).trim();
            }
        }
        return value;
    }

    private static int indexOfIgnoreCase(String text, String needle) {
        return text.toLowerCase(Locale.ROOT).indexOf(needle.toLowerCase(Locale.ROOT));
    }
}
