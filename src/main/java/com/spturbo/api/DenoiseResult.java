package com.spturbo.api;

import ij.ImagePlus;

import java.nio.file.Path;

/**
 * Denoise Service 执行结果。
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class DenoiseResult {

    public final ImagePlus image;
    public final Path outputPath;
    public final String summary;

    public DenoiseResult(ImagePlus image, Path outputPath, String summary) {
        this.image = image;
        this.outputPath = outputPath;
        this.summary = summary;
    }
}
