# 项目：SPTurbo

> **⚠ 强制阅读（AI 会话）**：读完本 README 后，**必须立即继续阅读并严格遵守** [`VERIFICATION.md`](./VERIFICATION.md)（验证分层、强制机械化测试、领域规则由人确认）。凡改动 `com.spturbo.*` 前，须先读完本文件与 `VERIFICATION.md` 并遵守其全部约定；**不得仅凭本 README 开工**。
>
> 读完上述两份文件后，继续阅读 [`AI_ONBOARDING.md`](./AI_ONBOARDING.md)：它记录仅靠代码读不出来的产品意图、决策历史、当前缺口与待确认项。
>
> **AI 会话协作协议**：先回答问题、讨论清楚后再动手，改动前须经明确确认；正文见 [`VERIFICATION.md`](./VERIFICATION.md) §8.1。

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
    │   │   ├── benchmark/                # Phase 4 基准集、回归快照、能力矩阵
    │   │   ├── evaluation/               # Phase 3 分层评估与 Phase 4 真实数据校准
    │   │   ├── api/
    │   │   │   ├── DenoiseConfig.java / DetectionConfig.java / TrackingConfig.java
    │   │   │   ├── DenoiseResult.java / DetectionResult.java / TrackingResult.java
    │   │   │   ├── WorkingSet.java       # 显式工作流状态
    │   │   │   └── SptLogger.java        # Service → GUI 日志回调
    │   │   ├── service/
    │   │   │   ├── DenoiseService.java
    │   │   │   ├── DetectionService.java
    │   │   │   └── TrackingService.java
    │   │   ├── gui/
    │   │   │   ├── SPTFrame.java         # Tabbed 工作台
    │   │   │   ├── LogPanel.java         # 全局日志
    │   │   │   ├── TaskRunner.java       # SwingWorker 后台执行
    │   │   │   ├── RoiEnabler.java       # Detection 结果叠加
    │   │   │   ├── XlsxReportOpener.java # XLSX 报告新鲜度判断与打开
    │   │   │   ├── ReportChartData.java  # 图表指标与分级
    │   │   │   ├── ReportChartsDialog.java # 图形化报告仪表盘
    │   │   │   ├── SimulatedDataPanel.java
    │   │   │   ├── DenoisePanel.java
    │   │   │   ├── DetectionPanel.java
    │   │   │   └── TrackingPanel.java
    │   │   └── model/
    │   │       ├── MotionModel.java
    │   │       ├── ParticleConfig.java
    │   │       ├── SimulationConfig.java
    │   │       ├── TrajectoryGenerator.java + 各运动模型子类
    │   │       ├── ImageGenerator.java
    │   │       ├── TrajectoryExporter.java
    │   │       ├── DenoiseProcessor.java
    │   │       ├── SpotDetector.java
    │   │       ├── TrackingSpot.java / Track.java
    │   │       ├── TrackingProcessor.java
    │   │       ├── TrackingCsv.java
    │   │       ├── TrackingMetrics.java
    │   │       └── TrackingAutoEstimator.java   # Tracking 起始值诊断与保守建议
    │   └── resources/plugins.config      # IJ1 菜单注册
    └── test/java/com/spturbo/
        ├── api/ConfigTest.java
        ├── benchmark/                    # 基准回归、留出集与黄金数据自检
        ├── evaluation/                   # 分层评估与真实数据校准
        ├── service/ServiceCsvTest.java
        ├── gui/                          # GUI 结构与报告图表自检
        │   ├── GuiLayoutTest.java
        │   ├── XlsxReportOpenerTest.java
        │   └── ReportChartDataTest.java
        └── model/
            ├── DenoiseProcessorTest.java
            ├── ImageGeneratorTest.java
            ├── SimulationOutputPathsTest.java
            ├── TrajectoryExporterTest.java
            ├── TrajectoryGeneratorTest.java
            ├── SpotDetectorTest.java
            ├── TrackingAutoEstimatorTest.java
            ├── TrackingProcessorTest.java
            ├── TrackingCsvTest.java
            └── TrackingMetricsTest.java
```

Simulated Data 的输出目录由面板里的 `Output Directory` 显式选择并记忆，首次默认用系统桌面下的 `SPTurbo_results_yyyyMMdd`（按当天日期）。桌面位置按平台解析：Windows 查用户 Shell Folder 注册表（因此 OneDrive 重定向只有真的生效时才会跟随），macOS/Linux 优先读 XDG `user-dirs.dirs`，否则用 `~/Desktop`，都没有时退回用户主目录。记忆时优先保存相对桌面的路径，换电脑后按当前桌面重新解析；桌面外的目录仍保存绝对路径。旧版 `SPTurbo/simulations`、`SPTurbo` 以及旧的 `SPTurbo_results_yyyyMMdd` 偏好都会自动迁移到当天目录。
所有结果平铺在同一目录，**不建子目录**。每次运行分配一个 `yyyyMMdd_HHmmss` run ID，同秒冲突追加 `-2`、`-3`。模拟数据文件为 `sim_<runId>_data.tif` 与 `sim_<runId>_groundtruth.csv`；后续模块统一采用 source-centric 后缀命名，以当前输入文件名去扩展名后的 base 为基准，输出 `<base>-denoised.tif`、`<base>-detection.csv`、`<base>-tracks.csv`：三个模块统一使用 `Evaluation` 作为评估 section / XLSX sheet；Denoise 评估写入 TIFF `Info` metadata，Detection 与 Tracking 的 evaluation 写入 CSV `#` 注释头，Tracking 另以独立 `ablation` section 写入误差归因（不再有 `Metrics` section/sheet）；XLSX 人工核验报告按需导出为 `<base>-denoise-report.xlsx`、`<base>-detection-report.xlsx`、`<base>-tracking-report.xlsx`；三模块的 `Evaluation` sheet 统一为 `Group | Metric | Value` 三列，并按 `Ground truth → Evaluation → Supporting` 三段排序；Tracking 的 `Ablation` sheet 同样使用三列，按 `Baseline (L0) → Tracking stage (L1) → Full pipeline (L2) → Total delta` 四段排序。Detection 会从 `<base>-denoised.tif` 恢复同一个 base，Tracking 会从 `<base>-detection.csv` 恢复同一个 base，因此后缀不会层层累积。TIFF 或 CSV 写失败都会作为错误上报，不会静默跳过。
Simulated Data 默认粒子数 `50`、帧数 `50`；`Motion Combination` 默认只勾选 `Brownian`。暴露的 `Frame Rate (fps)` 与 `Brownian D (µm²/s)` 中，fps 必须大于 0，内部换算 `dt = 1 / fps`。`Randomize D` 默认勾选，保持每个粒子在典型范围随机 D；取消勾选后，BROWNIAN、BLINKING 与 CONFINED 的布朗扩散分量使用固定 D，CTRW 与 MULTISTATE 的其余参数仍按原范围随机。
界面长度单位采用 microscopy 习惯：`Pixel Size (µm/pixel)` 默认 `0.1`，`Localization Error (µm)` 默认 `0.01`；在配置边界乘以 1000 转成内部 nm。模型与轨迹 CSV 仍保留 `*_nm` 列以兼容历史数据，CSV 头同时写入 `pixel_size_um`、`loc_error_um` 及对应 nm 值。CSV 参数注释统一用 ASCII 的 `um` 与 `um^2/s`，避免 `µ`/`μ` 在非 UTF-8 环境乱码；界面仍显示 `µm`。
Denoise 和 Detection 的输出写到输入文件所在目录，未选择输入文件时使用当前工作目录。所有下游输出统一使用 source-centric 后缀命名，不再根据模拟/真实数据或 `WorkingSet.runId()` 切换规则；`WorkingSet` 仅保存各步骤结果路径并供 `Use ... Output` 显式选用。
Detection 在图像副本上用黄色圆圈标出检测点，仅在用户点击 `Show Overlay` 后显示；`DETECT` 成功后不自动弹出叠加。Detection 面板的 `Suggest Parameters` 采用两层策略：先用高阈值 LoG 候选与 2D Gaussian 拟合筛出可信亮点，再由背景响应分布估计 SNR 阈值；sigma 与 NMS 来自拟合结果而非粗糙响应尺度。推荐值有保守下限：`SNR Threshold` 不低于 `5.0`，可信亮点不足或背景无法分离时保留当前参数并写日志。它只填 `Sigma Min`、`Sigma Max`、`Sigma Steps`、`SNR Threshold`、`NMS Radius`，不启动检测，也不修改 `Method`。Tracking 面板的 `Suggest Parameters` 基于当前显式选择的 detection CSV 输出相邻帧近邻位移分位数、点间距和缺帧重现阶段；只有诊断可靠时才给出 `Max Displacement`（可选弱提示 `Max Gap`）的保守起始值，不修改 linker / `Min Track Length`、不启动 Tracking，且必须由用户按真实运动速度确认。显式选择的 ground truth CSV 也可作为 perfect-detection 输入：`obs_x_px/obs_y_px` 映射为检测坐标，只保留 `visible=1` 的观测；它只用于消融/诊断，不代表真实检测性能。`TRACK` 成功后不自动显示轨迹叠加；用户点击 `Show Tracks` 才从当前显式选择的 detection CSV 推导同目录的 `<base>-tracks.csv` 与 TIFF（优先 `<base>-denoised.tif`，其次 `<base>.tif`），把轨迹以彩色连线叠加到图像副本上，不绘制额外点标记；尾迹按帧累积，只显示截至当前帧的轨迹，不提前显示未来帧，gap link 用虚线区分；手动 `Show Tracks` 找不到文件时报错。GT CSV 作为 perfect-detection 输入时，输出名按原始数据源 base 生成（`L1_moderate-groundtruth.csv` → `L1_moderate-tracks.csv`），因此自动真值查找也能找到同目录 GT 文件并写入完整评估指标。Denoise / Detection / Tracking 面板的操作行均提供 `Open XLSX Report` 与 `View Report Charts`。`Open XLSX Report` 在报告缺失、为空或旧于源结果文件时后台重新生成，随后用系统默认程序打开，并始终在日志中记录报告路径；打开失败只写警告，不改变导出成功状态。`View Report Charts` 从与 XLSX 报告相同的权威来源读取指标，弹出图形化仪表盘：顶部 KPI 卡片、带明确尺度的条形图、Tracking 的误差归因对比，显示数值、方向箭头和颜色分级（Good / Warn / Bad / Info / Unavailable）。颜色分带使用 L0/L1 工程回归基线作参考，不替代真实实验判断；图表左下小字固定提示 `* Color bands are regression guides; final judgment requires human review.`。GUI 不再重复显示指标表。Tracking 若能从输入 base 解析出 SPTurbo run ID，并在同目录找到 `sim_<runId>_groundtruth.csv`，指标会自动包含基于真值的 RMSE / completeness / purity；非 run 数据使用 `<base>-groundtruth.csv`。

> **Tracking V1 范围**：当前只实现 NN / Hungarian/LAP + max displacement + gap closing + min track length。
> Kalman Filter 与 HMM **尚未加入**，明确保留为后续增强层；加入时必须同步更新 `VERIFICATION.md`、
> 补充对应合成数据测试，并与 V1 baseline 做 RMSE / identity switch 对比。

## GUI / API 架构

- 主窗口是 `JTabbedPane` 工作台：Simulated Data / Denoise / Detection / Tracking / Analysis。
- 所有长任务通过 `TaskRunner`（`SwingWorker`）在后台执行，日志统一进入底部 `LogPanel`。
- `LogPanel` 用滚动文字显示任务阶段；Simulated Data、Denoise 与 Detection 都会发布分阶段文字进度，逐帧进度统一为 `frame N of M` 格式（帧号 / 总帧数），不使用百分比。
- 图像栈渲染阶段每帧输出 `Rendering image stack: frame N of M`，避免长时间无反馈。
- `LogPanel` 只显示用户关心的事件：用户操作、任务开始与结果、错误/警告、逐帧进度和 GT 消融警告；固定启动日志 `SPTurbo workbench ready.` 是例外。Working Set 内部状态、CSV/metadata 写入说明、preset 选择、中间产物与重复摘要不写日志；同一错误只输出一条并只有一个 `ERROR:` 前缀。
- 各模块通过 immutable `Config` 对象传参，通过 `Result` 对象返回，避免长参数列表。
- GUI 只收集参数与展示结果；算法调度、CSV 写出和日志由 `com.spturbo.service` 完成。
- Detection / Tracking 成功后不自动显示结果叠加；用户点击 `Show Overlay` / `Show Tracks` 才在图像副本上显示检测点或轨迹，关闭后可再次点击重新显示。
- `Open XLSX Report` 由 `XlsxReportOpener` 统一实现：报告最新时直接打开，过期时通过 `TaskRunner` 后台重建；外部程序打开失败只记录 `WARNING: <模块>: ...`，不改变导出结果。
- `View Report Charts` 由 `ReportChartData` + `ReportChartsDialog` 统一实现，图表只展示真实存在的指标；数值型指标无真值时显示 `n/a`，没有好坏阈值的项显示 `Info`，不得伪造判定；任何依赖 GT 的图表或卡片在无 GT 时完全不显示，不以 `n/a` 占位；`Parameter snapshot` 的 `Detection points` 卡片优先使用 detection CSV 点数，GT-as-detection 流程中若 detection CSV 缺失则回退为 GT `visible=1` 点数并在 detail 标注 `GT visible`，两者都不可用时才显示 `not available`。报告窗口采用可折叠的 `Overview / Trajectories / Diagnostics / Events` 分组，卡片与图形分区展示，不全平铺；顶层容器为 `JPanel + BoxLayout(Y_AXIS)`，每个分组为独立 panel 并自带 `preferredSize`，由布局管理器统一排列，不在单个 `paintComponent` 里手工累加 `y` 坐标；`Dashboard` 实现 `Scrollable` 且纵向不跟随视口拉伸，避免折叠后出现大片空白。报告窗口是独立顶级 `JFrame`，非模态、不置顶，具备标准最小化 / 最大化 / 关闭按钮，与 ImageJ 主窗口和 SPTurbo 工作台窗口平级，由用户自行切换。`Events` 组仅在找到可解析 GT 且 `max_displacement_px` 有效时显示空间事件图、互换时间线和可点击的事件表；无 GT 时该组完全不显示。`Diagnostics` 组提供 gap 分布、近阈值步长占比、最近邻距离、检测点数 vs 活跃轨迹；`Overview` 的 `Diagnostic summary` 汇总 gap 轨迹占比、近阈值步占比与 D/α 可靠拟合数，全部为人工筛查提示，不冒充 GT 判定。报告图表提供可执行布局审计：测试记录标题栏、文字、坐标轴标题、刻度标签和图表框的绘制区域，自动断言无非法重叠、无轴标题溢出图表框。具有可解释模式或阈值的图表和指标卡片必须追加算法初判短语（如 `mostly Brownian`、`stable coverage`、`few tracks filtered`），卡片状态行不再显示 `Good` / `Bad` / `Warn` / `Info`，颜色仅作辅助；百分比卡片原则上必须定义固定风险色带并加入阈值色，方向（越高越好 / 越低越好）和绿 / 黄 / 红边界必须明确，颜色不代表 GT 判定，也不得显示 `Good` / `Bad` / `Warn` / `Info` 字样；图例统一使用美式拼写 `color`；没有可靠阈值依据的指标不得包装成百分比卡片；`Diagnostic summary` 四张百分比卡片使用固定风险色带（绿/黄/红）：`Tracks with gap links` 为 `<20%` / `20–50%` / `>50%`，`Steps >= 0.8 x maxDisp` 为 `<5%` / `5–20%` / `>20%`，`Reliable D fits` 与 `Reliable alpha fits` 为 `>=50%` / `25–50%` / `<25%`，颜色不代表 GT 判定；所有 rate / ratio / fraction 类指标以百分数显示，计数、距离、时间和倍数保持原单位；初判使用固定枚举和统一诊断强调色，只作人工筛查提示，不做 Good/Bad 判定，并由纯计算与合成数据单测覆盖。图表标题统一为 `Key evaluation metrics` / `Supporting evaluation metrics`，Tracking 另有 `Ground truth` 与 `Ablation: error attribution`；条形图使用各自独立尺度并在底部固定提示，不暗示跨指标可直接比较。
- `WorkingSet` 显式保存当前 run ID、最近一次显式选择的数据源 base 和上一步输出路径；面板里的 `Use ... Output` 按钮由用户显式点击，插件启动时不自动读取活动图像。
- Working Set 状态由 `WorkingSet` 状态变化事件立即触发刷新，2 秒定时器仅作为兜底安全网；不再提供 `Refresh` 手动按钮。状态按行显示，每个字段一行，长文件名自动换行；事件刷新与定时刷新都只更新显示，不会自动从磁盘或活动图像推断结果来替代显式选择。`Source` 行始终显示当前数据：模拟数据为 `sim_<runId>_data`，真实数据为显式选择的输入文件 base；若已登记结果的文件名 base 不一致，则显示 `mixed (check input selections)`，底层数据源仍取最近一次显式选择。
- Detection / Denoise / Tracking 的输入区使用单行 `SourcePanel`：文件名过长时截断显示，完整路径通过 tooltip 查看；Input 区与固定参数区使用 `FixedHeightPanel`，不会被 `BoxLayout` 垂直拉伸。
- Denoise / Detection 的 `Input Image` 与 Tracking 的 `Input CSV` 除 `Select ...` 按钮外，还支持从操作系统文件管理器拖入单个本地文件；拖放与按钮共用同一条输入设置路径，Working Set、日志与 GT 消融警告不变。Image 由 ImageJ `Opener` 校验，CSV 必须是 `.csv`；多文件、目录或非文件项会被拒绝并按 `ERROR: <模块名>: <原因>` 写日志。拖放入口只改英文 tooltip（`Drop image file here` / `Drop CSV file here`），不新增组件、不改变布局高度；`Select ...` 按钮始终保留。
- `Select File...` / `Select CSV...` 与对应的 `Use ... Output` 按钮统一放在路径显示正下方紧邻位置、左对齐；这样既保持“输入在左、执行/输出在右”的总体分区，又让选择按钮贴近它操作的路径框，减少视线与鼠标移动。
- 主窗口默认 `1100×800`；各主要面板主内容可滚动，操作按钮无需用户手动拉伸窗口即可到达。
- 所有输出 CSV 带 `#` 参数头，记录模块、算法、参数和源文件，便于复现。

## 后续规划（P2）

- Kalman linker：在 Hungarian 分配前加入运动预测与 gate。
- HMM / Viterbi smoother：处理 blinking 与状态切换。
- 更完整的 ground-truth 评估：identity switch、轨迹纯度/完整性的细粒度分析。
- Analysis 面板：基于已追踪轨迹做扩散系数、MSD、状态统计等分析。

P2 项目尚未实现；实现前必须先更新 `VERIFICATION.md` 并补充对应合成数据测试。

## Phase 4：基准集、回归与真实校准

Phase 4 已落地，基础设施位于 `com.spturbo.benchmark` 与 `src/test/resources/benchmarks/`：

- `scenarios.csv`：固定种子场景清单。每个难度有一个调参场景和一个 `holdout=true` 留出场景。
- `golden/<scenario>-groundtruth.csv`：固定种子的多层真值黄金数据。测试逐字节比对，防止模拟器漂移。
- `regression-snapshot.csv`：三段流水线（Denoise / Detection / Tracking）加消融层的指标快照，绝对容差 `1e-4`。
- `capability-matrix.csv`：算法版本 `1.7.0-phase4` 在 L0–L3 各级别的通过数。

**L0–L3 是数据集难度**（单粒子理想 → 少粒子中等噪声 → 高密度/闪烁/亮度不均 → 低 SNR/背景梯度/漂移），
与 `ErrorAttribution` 中 L0/L1/L2 的误差归因层不是同一概念。

一键跑全套基准（日常回归）：

```powershell
.\run-benchmarks.bat
```

或：

```bash
mvn test -Dtest=BenchmarkRegressionTest,BenchmarkHoldoutTest
```

`BenchmarkRegressionTest` 运行全部场景并同时检查快照、门槛与能力矩阵；`BenchmarkHoldoutTest`
只运行留出场景。留出场景只用于最终验收，**不得用于调参**。任何门槛都属于工程回归基线，
PSF / SNR / 密度 / 运动速度是否符合实验仍需人按 `VERIFICATION.md` §4 确认。

有意修改算法后，用 `BenchmarkArtifacts` 重新生成黄金数据与快照（会运行全部场景）：

```powershell
mvn -q exec:java '-Dexec.mainClass=com.spturbo.benchmark.BenchmarkArtifacts' '-Dexec.args=all'
```

真实数据校准由 `com.spturbo.evaluation.RealDataCalibrator` 完成：从图像栈估计背景、噪声、
PSF sigma 与峰值强度，输出 `EvaluationCsv` 格式的 `<base>-calibration.csv`；
`RealDataCalibrator.applyTo(config, result)` 把这些值回填为模拟器参数起点。
校准结果必须由用户在真实 SPT 图像上复核后才能作为默认范围。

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

Phase 4 改动还需运行全套基准：

```bash
mvn test -Dtest=BenchmarkRegressionTest,BenchmarkHoldoutTest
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

> 以后说「部署」即按此流程执行：先 `mvn clean package`（含测试）→ 复制 JAR → 自动启动 ImageJ 并通过宏打开 SPTurbo。

**关键路径（固定）**

- 项目根目录：`C:\Users\hual\spt`
- 构建产物：`C:\Users\hual\spt\target\SPTurbo_vyyyyMMdd.jar`
- ImageJ 根目录：`C:\Users\hual\ij154-win-java8\ImageJ`
- `ij.jar`：`C:\Users\hual\ij154-win-java8\ImageJ\ij.jar`
- 部署目标：`C:\Users\hual\ij154-win-java8\ImageJ\plugins`

**步骤**

1. 在项目根目录执行：

```powershell
mvn clean package
```

2. 确认 `target\SPTurbo_vyyyyMMdd.jar` 生成且包含 `plugins.config`。
3. 以进程名 `ImageJ` 或可执行文件路径判断 ImageJ 是否运行（不要用窗口标题匹配，避免误判其他编辑器）；若正在运行，先退出，避免 JAR 被占用。若 ImageJ 未响应正常关闭，用户已预先授权 AI 直接强制结束该进程（`Stop-Process -Force`），无需再次询问，随后继续部署并自动重启。
4. 将 JAR 复制到 `C:\Users\hual\ij154-win-java8\ImageJ\plugins`（同名覆盖即可，不会产生重复菜单），核对 JAR 大小 / 时间戳 / SHA256 已更新，随后按下面的「过期 JAR 自动清理」规则删除旧版本。
5. 自动启动：`Start-Process "C:\Users\hual\ij154-win-java8\ImageJ\ImageJ.exe" -ArgumentList "-macro", "C:\Users\hual\ij154-win-java8\ImageJ\macros\SPTurboLaunch.ijm"`。宏内容为 `run("SPTurbo", "tab=Tracking");`（`tab=` 值由 AI 按下面的推断规则更新），ImageJ 启动后直接打开 SPTurbo 工作台并选中对应标签。若 ImageJ 已在运行，先退出再部署，避免 JAR 被占用或重复启动。启动命令执行成功即视为部署完成，不再做进程或窗口确认。

> 当前 SPT 没有独立 `deploy.ps1`；部署由上述 Maven 打包 + 复制流程完成。AI 会话中可直接执行。

### 过期 JAR 自动清理

- **范围**：仅 `C:\Users\hual\ij154-win-java8\ImageJ\plugins\SPTurbo_v*.jar`，不碰其他插件或文件。
- **时机**：复制本次 JAR 之后、启动 ImageJ 之前。
- **判定**：保留本次部署的 JAR（按文件名精确匹配），删除其余所有 `SPTurbo_v*.jar`。
- 该步骤由 AI 每次部署自动执行，无需询问。

### 启动标签自动推断（`tab=` 参数）

宏 `SPTurboLaunch.ijm` 中的 `run("SPTurbo", "tab=<标签>");` 会在启动时直接选中对应 tab；合法值为
`Simulated Data`、`Denoise`、`Detection`、`Tracking`、`Analysis`（忽略大小写，也可用 0–4 索引）。
参数缺省或无法识别时保持默认标签，不影响启动。

AI 在每次部署时按本次改动的文件路径更新 `tab=` 值：

| 改动文件（类名前缀 / 目录） | 选中标签 |
| --- | --- |
| `SimulatedDataPanel`、`Simulation*`、`ImageGenerator*` | `Simulated Data` |
| `DenoisePanel`、`DenoiseProcessor*` | `Denoise` |
| `DetectionPanel`、`SpotDetector*`、`Detection*` | `Detection` |
| `TrackingPanel`、`TrackingProcessor*`、`Track*`、`Trajectory*` | `Tracking` |
| `Analysis*`、`Evaluation*`、`Report*` | `Analysis` |

**回退规则**：共享 / 跨 tab 文件（`SPTFrame`、`SPTurbo_`、`WorkingSet`、`RoiEnabler`、
`ReportChartData`、`ReportChartsDialog`、文档、构建脚本等）不单独决定标签；若本次改动
没有明确落到某个 tab，则沿用宏中上一次推断的 `tab=` 值（当前为 `Tracking`），避免误判
导致跳错标签。

## IDE 使用

将 `pom.xml` 导入到 IntelliJ IDEA、Eclipse、VS Code 等 IDE 中，即可直接构建和运行。
但改动前请先阅读 `VERIFICATION.md`，IDE 索引未刷新时以 `mvn test` 的结果为准。

## 贡献

欢迎提交 issue 或 pull request。请保持修改粒度小、描述清晰。
**改动 `com.spturbo.*` 前先读 `VERIFICATION.md`；改完 `mvn test` 必须通过。**

## 许可证

本项目当前未指定许可证。若计划公开发布，请添加合适的 `LICENSE` 文件。
