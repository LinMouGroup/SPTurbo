package com.spturbo.api;

/**
 * GUI 进度显示回调，由 EDT 线程调用。
 *
 * @author SPTurbo 开发组
 * @since 1.6.1
 */
public interface ProgressHandle {
    void begin(String message);

    void update(int percent, String message);

    void finish(String message);

    void fail(String message);
}
