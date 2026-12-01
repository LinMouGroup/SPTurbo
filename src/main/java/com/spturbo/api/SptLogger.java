package com.spturbo.api;

/**
 * 简单日志回调，用于把 Service 层进度/结果传回 GUI。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public interface SptLogger {
    void log(String message);

    SptLogger NO_OP = message -> { };
}
