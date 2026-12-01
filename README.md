# 项目：SPTurbo

> **⚠ 强制阅读（AI 会话）**：读完本 README 后，**必须立即继续阅读并严格遵守** [`VERIFICATION.md`](./VERIFICATION.md)（验证分层、强制机械化测试、领域规则由人确认）。凡改动 `com.spturbo.*` 前，须先读完本文件与 `VERIFICATION.md` 并遵守其全部约定；**不得仅凭本 README 开工**。

SPTurbo 是一个基于 Maven 标准目录结构的小型 Java 项目，主要源码位于 `src/main/java`，构建结果输出到 `target/`。
它是一个 ImageJ 1.x 插件，菜单入口为 `Plugins > SPTurbo`。当前已实现 **Simulated Data**、**Denoise**、**Detection** 与 **Tracking** 四个面板；
Analysis 仍为占位面板。

## 目录结构

```
spt/
├── VERIFICATION.md              # 验证规范（与 linhua_imj 对齐，改动前必读）
├── pom.xml                      # Maven 项目描述文件（ij 1.53t + junit 4.13.2）
├── README.md
├── run.bat / run.sh             # 本地编译并运行
└── src/
    ├── main/
    │   ├── java/com/spturbo/
    │   │   ├── SPTurbo_.java             # IJ1 插件入口
    │   │   ├── gui/
    │   │   │   ├── SPTFrame.java         # 五面板主窗口
    │   │   │   ├── SimulatedDataPanel.java
    │   │   │   ├── DenoisePanel.java     # Rolling ball + Gaussian blur
    │   │   │   ├── DetectionPanel.java   # LoG/DoG + Gaussian fit
    │   │   │   └── TrackingPanel.java    # NN/Hungarian + gap closing
    │   │   └── model/
    │   │       ├── MotionModel.java
    │   │       ├── ParticleConfig.java
    │   │       ├── SimulationConfig.java
    │   │       ├── TrajectoryGenerator.java + 各运动模型子类
    │   │       ├── ImageGenerator.java
    │   │       ├── TrajectoryExporter.java
    │   │       ├── DenoiseProcessor.java # 可测试的纯处理核心
    │   │       ├── SpotDetector.java     # LoG/DoG + Gaussian fit 核心
    │   │       ├── TrackingSpot.java / Track.java
    │   │       ├── TrackingProcessor.java # NN/Hungarian + gap closing
    │   │       ├── TrackingCsv.java
    │   │       └── TrackingMetrics.java
    │   └── resources/plugins.config      # IJ1 菜单注册
    └── test/java/com/spturbo/model/
        ├── DenoiseProcessorTest.java
        ├── TrajectoryGeneratorTest.java
        ├── SpotDetectorTest.java
        ├── TrackingProcessorTest.java
        ├── TrackingCsvTest.java
        └── TrackingMetricsTest.java
```

Detection 运行后会在当前目录生成 `detected_spots.csv`，并在图像副本上用黄色圆圈标出检测点。
Tracking 读取 `detected_spots.csv`，输出 `tracked_trajectories.csv` 与 `tracking_metrics.csv`；若同目录存在
`simulated_trajectory.csv`，指标会自动包含基于真值的 RMSE / completeness / purity。

> **Tracking V1 范围**：当前只实现 NN / Hungarian/LAP + max displacement + gap closing + min track length。
> Kalman Filter 与 HMM **尚未加入**，明确保留为后续增强层；加入时必须同步更新 `VERIFICATION.md`、
> 补充对应合成数据测试，并与 V1 baseline 做 RMSE / identity switch 对比。

## 快速开始

1. 克隆或下载仓库到本地。
2. 使用命令行进入项目根目录。
3. 使用 Maven 编译并运行测试：

```bash
mvn test
mvn compile
```

4. 运行项目：

```bash
mvn exec:java
```

或者使用项目内脚本：

macOS/Linux:

```bash
./run.sh
```

Windows:

```powershell
.\run.bat
```

## 依赖与环境

- 使用 JDK 8 目标（`--release 8`）编译和运行
- 运行依赖：`net.imagej:ij:1.53t`（ImageJ 1.x API）
- 测试依赖：`junit:4.13.2`，由 Maven surefire 执行
- 依赖在 `pom.xml` 中声明，Maven 会自动下载

## 自我验证

> **必读** [`VERIFICATION.md`](./VERIFICATION.md)。以下只是入口摘要，完整分层、强制项与领域规则以该文件为准。

机械化验证（AI 必须做）：

```bash
mvn test
mvn clean package
```

- 非平凡计算（轨迹生成、去噪、检测、追踪）必须有合成数据单测
- 静态检查 / lint 必须 0 error
- `mvn test` 必须通过后才能提交 / 部署
- 关键算法用闭式解或独立复现对拍

人工确认（AI 不能替你做）：

- PSF sigma / SNR / 定位误差模型是否符合你的实验设定
- Denoise 是否保持了粒子中心和亮度，没有把噪声“洗”成假粒子
- Detection 的中心 / sigma 是否与模拟真值一致，NMS 半径是否合适
- Tracking 的 max displacement / max gap 是否符合真实运动速度；identity switch 是否可接受
- 真实 SPT 图像栈上，去噪后的轨迹连续性是否可信

## 构建与部署（标准方法）

> 以后说「部署」即按此流程执行：先 `mvn clean package`（含测试）→ 复制 JAR → 重启 ImageJ。

**关键路径（固定）**

- 项目根目录：`C:\Users\hual\spt`
- 构建产物：`C:\Users\hual\spt\target\SPTurbo_VyyMMdd.jar`
- ImageJ 根目录：`C:\Users\hual\ij154-win-java8\ImageJ`
- `ij.jar`：`C:\Users\hual\ij154-win-java8\ImageJ\ij.jar`
- 部署目标：`C:\Users\hual\ij154-win-java8\ImageJ\plugins`

**步骤**

1. 在项目根目录执行：

```powershell
mvn clean package
```

2. 确认 `target\SPTurbo_VyyMMdd.jar` 生成且包含 `plugins.config`。
3. 如果 ImageJ 正在运行，先退出，避免 JAR 被占用。
4. 将 JAR 复制到 `C:\Users\hual\ij154-win-java8\ImageJ\plugins`（同名覆盖即可，不会产生重复菜单）。
5. 重启 ImageJ，菜单 `Plugins > SPTurbo` 即加载新版本。

> 当前 SPT 没有独立 `deploy.ps1`；部署由上述 Maven 打包 + 复制流程完成。AI 会话中可直接执行。

## IDE 使用

将 `pom.xml` 导入到 IntelliJ IDEA、Eclipse、VS Code 等 IDE 中，即可直接构建和运行。
但改动前请先阅读 `VERIFICATION.md`，IDE 索引未刷新时以 `mvn test` 的结果为准。

## 贡献

欢迎提交 issue 或 pull request。请保持修改粒度小、描述清晰。
**改动 `com.spturbo.*` 前先读 `VERIFICATION.md`；改完 `mvn test` 必须通过。**

## 许可证

本项目当前未指定许可证。若计划公开发布，请添加合适的 `LICENSE` 文件。
