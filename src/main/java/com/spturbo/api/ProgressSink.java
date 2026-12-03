package com.spturbo.api;

/**
 * 后台任务发布进度用回调。
 *
 * @author SPTurbo 开发组
 * @since 1.6.1
 */
public interface ProgressSink {
    void publish(int percent, String message);
}
