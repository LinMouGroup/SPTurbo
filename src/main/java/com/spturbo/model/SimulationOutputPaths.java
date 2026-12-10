package com.spturbo.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * SPTurbo run 文件的扁平输出规则。
 *
 * <p>所有结果平铺在 {@code <Desktop>/SPTurbo_results_yyyyMMdd} 下，不建子目录；
 * 每次运行分配一个 run ID，所有文件名都带同一个 run ID，避免覆盖并保留同一次运行的关联。</p>
 *
 * @author SPTurbo 开发组
 * @since 1.6.0
 */
public final class SimulationOutputPaths {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US);

    private static final DateTimeFormatter DATE_DIR_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US);

    private static final String RESULTS_PREFIX = "SPTurbo_results_";

    private static final Pattern DATED_RESULTS_DIR =
            Pattern.compile("^SPTurbo_results_\\d{8}$");

    private static final Pattern WIN_DESKTOP = Pattern.compile(
            "(?im)^\\s*Desktop\\s+REG_[A-Z_]+\\s+(.+?)\\s*$");

    private static final Pattern XDG_DESKTOP = Pattern.compile(
            "(?m)^XDG_DESKTOP_DIR=\"?([^\"\\r\\n]+)\"?\\s*$");

    private static final Pattern VARIABLE = Pattern.compile(
            "%([A-Za-z_][A-Za-z0-9_]*)%"
                    + "|\\$\\{([A-Za-z_][A-Za-z0-9_]*)\\}"
                    + "|\\$([A-Za-z_][A-Za-z0-9_]*)");

    private static final Pattern RUN_ID = Pattern.compile(
            "^sim_(\\d{8}_\\d{6}(?:-\\d+)?)_");

    private static final String DENOISED_SUFFIX = "-denoised";
    private static final String DETECTION_SUFFIX = "-detection";
    private static final String TRACKS_SUFFIX = "-tracks";

    private SimulationOutputPaths() {
    }

    /** 解析当前系统的桌面目录。 */
    public static Path resolveDesktopDirectory() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.US);
        String userHome = System.getProperty("user.home", "");

        if (os.contains("win")) {
            Path fromRegistry = parseWindowsDesktopRegistry(
                    queryWindowsDesktopRegistry(), System.getenv());
            if (fromRegistry != null && Files.isDirectory(fromRegistry)) {
                return fromRegistry;
            }
        } else {
            Path fromXdg = parseXdgDesktopDir(
                    readUserDirs(userHome),
                    Collections.singletonMap("HOME", userHome));
            if (fromXdg != null && Files.isDirectory(fromXdg)) {
                return fromXdg;
            }
        }

        Path standard = Paths.get(userHome, "Desktop");
        if (Files.isDirectory(standard)) {
            return standard;
        }
        return Paths.get(userHome);
    }

    /** 展开 {@code %VAR%}、{@code ${VAR}} 与 {@code $VAR} 形式的变量。 */
    public static String expandEnvironmentVariables(
            String value, Map<String, String> env) {
        if (value == null || env == null) {
            throw new IllegalArgumentException("Value and environment are required.");
        }
        Matcher matcher = VARIABLE.matcher(value);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1) != null ? matcher.group(1)
                    : matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
            String replacement = lookupEnv(env, key);
            if (replacement == null) {
                replacement = matcher.group();
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** 从 {@code reg query} 输出中解析 Windows 桌面路径。 */
    public static Path parseWindowsDesktopRegistry(
            String output, Map<String, String> env) {
        if (output == null || env == null) {
            return null;
        }
        Matcher matcher = WIN_DESKTOP.matcher(output);
        if (!matcher.find()) {
            return null;
        }
        return Paths.get(expandEnvironmentVariables(matcher.group(1).trim(), env));
    }

    /** 从 XDG {@code user-dirs.dirs} 内容中解析桌面路径。 */
    public static Path parseXdgDesktopDir(
            String content, Map<String, String> env) {
        if (content == null || content.trim().isEmpty()) {
            return null;
        }
        Matcher matcher = XDG_DESKTOP.matcher(content);
        if (!matcher.find()) {
            return null;
        }
        return Paths.get(expandEnvironmentVariables(matcher.group(1).trim(), env));
    }

    /** 返回当前机器桌面下、按当天日期命名的扁平输出根目录。 */
    public static Path defaultDirectory() {
        return defaultDirectory(resolveDesktopDirectory(), LocalDate.now());
    }

    /** 返回指定桌面下、按当天日期命名的扁平输出根目录。 */
    public static Path defaultDirectory(Path desktop) {
        return defaultDirectory(desktop, LocalDate.now());
    }

    /** 返回指定桌面与日期下的扁平输出根目录，便于测试。 */
    public static Path defaultDirectory(Path desktop, LocalDate date) {
        if (desktop == null || date == null) {
            throw new IllegalArgumentException("Desktop and date are required.");
        }
        return desktop.resolve(RESULTS_PREFIX + date.format(DATE_DIR_STAMP));
    }

    /** 把旧版结果目录偏好迁移到当天目录。 */
    public static Path normalizePreferencePath(Path desktop, Path path) {
        return normalizePreferencePath(desktop, path, LocalDate.now());
    }

    /** 把旧版 {@code SPTurbo}、{@code SPTurbo/simulations} 或旧日期目录迁移到指定日期目录。 */
    public static Path normalizePreferencePath(
            Path desktop, Path path, LocalDate date) {
        if (desktop == null || path == null || date == null) {
            throw new IllegalArgumentException("Desktop, path and date are required.");
        }
        Path normalized = path.toAbsolutePath().normalize();
        Path desktopAbs = desktop.toAbsolutePath().normalize();
        Path legacySimulations = desktopAbs.resolve("SPTurbo").resolve("simulations");
        Path legacyFlat = desktopAbs.resolve("SPTurbo");
        Path today = defaultDirectory(desktopAbs, date);

        boolean isOldOrDated = normalized.equals(legacySimulations)
                || normalized.equals(legacyFlat)
                || (normalized.getParent() != null
                    && normalized.getParent().equals(desktopAbs)
                    && DATED_RESULTS_DIR.matcher(
                            normalized.getFileName().toString()).matches());
        return isOldOrDated ? today : path;
    }

    /** 把输出目录转成适合记忆的字符串。 */
    public static String toPreferenceValue(Path desktop, Path directory) {
        if (desktop == null || directory == null) {
            throw new IllegalArgumentException("Desktop and directory are required.");
        }
        if (directory.startsWith(desktop)) {
            return slashPath(desktop.relativize(directory));
        }
        return directory.toString();
    }

    /** 把记忆的字符串还原为路径：相对路径按桌面解释，绝对路径原样返回。 */
    public static Path fromPreferenceValue(Path desktop, String value) {
        if (desktop == null || value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Desktop and value are required.");
        }
        Path stored = Paths.get(value.trim());
        return stored.isAbsolute() ? stored : desktop.resolve(stored);
    }

    /** 返回形如 {@code 20261203_142017} 的 run ID。 */
    public static String runId(LocalDateTime timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("Timestamp must not be null.");
        }
        return timestamp.format(STAMP);
    }

    /** 找一个当前目录下尚未被使用的 run ID，同秒冲突追加 {@code -2}、{@code -3}。 */
    public static String uniqueRunId(Path baseDirectory, LocalDateTime timestamp) {
        if (baseDirectory == null) {
            throw new IllegalArgumentException("Base directory is required.");
        }
        String base = runId(timestamp);
        String candidate = base;
        int suffix = 2;
        while (hasRunFiles(baseDirectory, candidate)) {
            candidate = base + "-" + suffix;
            suffix++;
        }
        return candidate;
    }

    /** 从文件名中解析 run ID，不是 SPTurbo run 文件时返回 null。 */
    public static String runIdFromFileName(String fileName) {
        if (fileName == null) {
            return null;
        }
        Matcher matcher = RUN_ID.matcher(fileName);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** 模拟数据源 base：{@code sim_<runId>_data}，与下游结果文件名对齐。 */
    public static String simulationSourceBase(String runId) {
        if (runId == null || runId.trim().isEmpty()) {
            throw new IllegalArgumentException("Run ID is required.");
        }
        return "sim_" + runId.trim() + "_data";
    }

    /** Denoise 输入 base：只去扩展名，不剥离 -denoised，避免覆盖输入。 */
    public static String sourceBaseForDenoise(Path path) {
        if (path == null || path.getFileName() == null) {
            throw new IllegalArgumentException("Input path is required.");
        }
        return sourceBaseForDenoise(path.getFileName().toString());
    }

    public static String sourceBaseForDenoise(String fileName) {
        return stripExtension(fileName);
    }

    /** Detection 输入 base：去扩展名并剥离上一步的 -denoised。 */
    public static String sourceBaseForDetection(Path path) {
        if (path == null || path.getFileName() == null) {
            throw new IllegalArgumentException("Input path is required.");
        }
        return sourceBaseForDetection(path.getFileName().toString());
    }

    public static String sourceBaseForDetection(String fileName) {
        return stripPreviousSuffix(fileName, DENOISED_SUFFIX);
    }

    /** Tracking 输入 base：去扩展名并剥离上一步的 -detection。 */
    public static String sourceBaseForTracking(Path path) {
        if (path == null || path.getFileName() == null) {
            throw new IllegalArgumentException("Input path is required.");
        }
        return sourceBaseForTracking(path.getFileName().toString());
    }

    public static String sourceBaseForTracking(String fileName) {
        return stripPreviousSuffix(fileName, DETECTION_SUFFIX);
    }

    /**
     * 从 GT CSV 文件名反推原始数据源 base，供 Show Tracks 查找 TIFF。
     *
     * <p>{@code sim_<runId>_groundtruth.csv} 还原为 {@code sim_<runId>_data}；
     * 其他 {@code <base>-groundtruth.csv} / {@code <base>_groundtruth.csv}
     * 还原为 {@code <base>}。</p>
     */
    public static String sourceBaseForGroundTruth(Path path) {
        if (path == null || path.getFileName() == null) {
            throw new IllegalArgumentException("Input path is required.");
        }
        return sourceBaseForGroundTruth(path.getFileName().toString());
    }

    public static String sourceBaseForGroundTruth(String fileName) {
        String base = stripExtension(fileName);
        String runId = runIdFromFileName(base);
        if (runId != null) {
            return simulationSourceBase(runId);
        }
        if (base.endsWith("-groundtruth")) {
            return requireBase(base.substring(0,
                    base.length() - "-groundtruth".length()));
        }
        if (base.endsWith("_groundtruth")) {
            return requireBase(base.substring(0,
                    base.length() - "_groundtruth".length()));
        }
        throw new IllegalArgumentException(
                "Not a ground truth CSV file name: " + fileName);
    }

    /**
     * Tracking 输入统一 base：GT CSV 反推原始数据源，detection CSV 剥离 -detection。
     *
     * <p>这样 {@code L1_moderate-groundtruth.csv} 与
     * {@code L1_moderate-detection.csv} 都得到 {@code L1_moderate}，
     * 两者输出到同一 source base 的 tracks / metrics 文件。</p>
     */
    public static String sourceBaseForTrackingInput(Path path) {
        if (path == null || path.getFileName() == null) {
            throw new IllegalArgumentException("Input path is required.");
        }
        return sourceBaseForTrackingInput(path.getFileName().toString());
    }

    public static String sourceBaseForTrackingInput(String fileName) {
        String base = stripExtension(fileName);
        if (base.endsWith("-groundtruth") || base.endsWith("_groundtruth")) {
            return sourceBaseForGroundTruth(fileName);
        }
        return sourceBaseForTracking(fileName);
    }

    /** Tracks 结果反推 source base：去扩展名并剥离 -tracks。 */
    public static String sourceBaseForTracks(Path path) {
        if (path == null || path.getFileName() == null) {
            throw new IllegalArgumentException("Input path is required.");
        }
        return sourceBaseForTracks(path.getFileName().toString());
    }

    public static String sourceBaseForTracks(String fileName) {
        return stripPreviousSuffix(fileName, TRACKS_SUFFIX);
    }

    /** 模拟数据 TIFF 文件名。 */
    public static String simulationTiffName(String runId) {
        return runFile(runId, "data.tif");
    }

    /** 模拟真值 CSV 文件名。 */
    public static String simulationCsvName(String runId) {
        return runFile(runId, "groundtruth.csv");
    }

    /**
     * 真值 CSV 文件名：SPTurbo run 用 {@code sim_<runId>_groundtruth.csv}，
     * 其他数据源用 {@code <base>-groundtruth.csv}。
     */
    public static String truthCsvName(String base) {
        String runId = runIdFromFileName(base);
        return runId == null
                ? requireBase(base) + "-groundtruth.csv"
                : simulationCsvName(runId);
    }

    /** 去噪 TIFF 文件名。 */
    public static String denoisedTiffName(String base) {
        return stepFileName(base, DENOISED_SUFFIX + ".tif");
    }

    /** 检测结果 CSV 文件名。 */
    public static String detectionCsvName(String base) {
        return stepFileName(base, DETECTION_SUFFIX + ".csv");
    }

    /** 追踪轨迹 CSV 文件名。 */
    public static String tracksCsvName(String base) {
        return stepFileName(base, TRACKS_SUFFIX + ".csv");
    }

    /** 追踪 XLSX 人工核验报告文件名。 */
    public static String trackingReportXlsxName(String base) {
        return stepFileName(base, "-tracking-report.xlsx");
    }

    /** 检测 XLSX 人工核验报告文件名。 */
    public static String detectionReportXlsxName(String base) {
        return stepFileName(base, "-detection-report.xlsx");
    }

    /** 去噪 XLSX 人工核验报告文件名。 */
    public static String denoiseReportXlsxName(String base) {
        return stepFileName(base, "-denoise-report.xlsx");
    }

    /** 追踪指标 CSV 文件名。 */
    public static String metricsCsvName(String base) {
        return stepFileName(base, "-metrics.csv");
    }

    /** 模块评估 CSV 文件名：{@code <base>-evaluation.csv}。 */
    public static String evaluationCsvName(String base) {
        return stepFileName(base, "-evaluation.csv");
    }

    /** 误差归因 CSV 文件名：{@code <base>-ablation.csv}。 */
    public static String ablationCsvName(String base) {
        return stepFileName(base, "-ablation.csv");
    }

    private static String runFile(String runId, String suffix) {
        if (runId == null || runId.trim().isEmpty()) {
            throw new IllegalArgumentException("Run ID is required.");
        }
        return "sim_" + runId.trim() + "_" + suffix;
    }

    private static String stripExtension(String fileName) {
        String base = requireBase(fileName);
        int dot = base.lastIndexOf('.');
        return dot > 0 ? base.substring(0, dot) : base;
    }

    private static String stripPreviousSuffix(String fileName, String suffix) {
        String base = stripExtension(fileName);
        return base.endsWith(suffix)
                ? base.substring(0, base.length() - suffix.length())
                : base;
    }

    private static String stepFileName(String base, String suffix) {
        return requireBase(base) + suffix;
    }

    private static String requireBase(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Source base is required.");
        }
        return value.trim();
    }

    private static boolean hasRunFiles(Path baseDirectory, String runId) {
        if (!Files.isDirectory(baseDirectory)) {
            return false;
        }
        String tiff = simulationTiffName(runId);
        String csv = simulationCsvName(runId);
        try (Stream<Path> entries = Files.list(baseDirectory)) {
            return entries.anyMatch(path -> {
                String name = path.getFileName().toString();
                return name.equals(tiff) || name.equals(csv);
            });
        } catch (IOException e) {
            return false;
        }
    }

    private static String lookupEnv(Map<String, String> env, String key) {
        String value = env.get(key);
        if (value != null) {
            return value;
        }
        for (Map.Entry<String, String> entry : env.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String queryWindowsDesktopRegistry() {
        try {
            ProcessBuilder builder = new ProcessBuilder("reg", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\User Shell Folders",
                    "/v", "Desktop");
            builder.redirectErrorStream(true);
            Process process = builder.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(),
                            Charset.defaultCharset()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                }
            }
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "";
            }
            return output.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String readUserDirs(String userHome) {
        if (userHome == null || userHome.trim().isEmpty()) {
            return "";
        }
        try {
            Path path = Paths.get(userHome, ".config", "user-dirs.dirs");
            return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static String slashPath(Path path) {
        StringBuilder out = new StringBuilder();
        for (Path part : path) {
            if (out.length() > 0) {
                out.append('/');
            }
            out.append(part.toString());
        }
        return out.toString();
    }
}
