package com.spturbo.model;

/**
 * 图像栈逐帧生成进度回调。
 *
 * @author SPTurbo 开发组
 * @since 1.6.2
 */
public interface FrameProgressSink {
    void frame(int frame, int total);

    FrameProgressSink NO_OP = (frame, total) -> { };
}
