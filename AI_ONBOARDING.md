# AI 上手说明（SPTurbo）

> 本文只记录**从代码里读不出来**的内容：产品意图、决策历史、故意不做的范围、当前缺口与待确认项。
> 实现细节看源码与测试，规则正文看 `VERIFICATION.md`。本文不替代那两份文件。
> Phase 0–4 的原始问答与实施计划已完整内嵌于本文 §9，SPTurbo 不再依赖仓库外的文档。

## 1. 这个插件是做什么的

SPTurbo 是 ImageJ 1.x 的单粒子追踪（SPT）工作台，菜单入口 `Plugins > SPTurbo`，代码入口 `com.spturbo.SPTurbo_`。
它把一条完整实验链路放进一个 `JTabbedPane`：**Simulated Data → Denoise → Detection → Tracking → Analysis**。
前四个面板已可用，**Analysis 目前只是占位面板**。

它的核心不是“跑一次看结果”，而是建立一套**可控数据 → 分层量化 → 误差归因 → 真实校准 → 自动回归**的闭环：
所有模拟参数可固定 seed 复现，每一步只保留一个主结果：Denoise 评估写入 TIFF `Info` metadata，Detection / Tracking 评估写入 CSV `#` 注释头；各面板的 `Open XLSX Report` 按需生成并用系统默认程序打开人工核验报告，`View Report Charts` 以图形化仪表盘展示关键指标，
并用固定种子的基准集做回归。

## 2. 新 AI 对话的阅读顺序

### 2.0 AI 协作协议（最高优先级）

- 协作协议正文见 `VERIFICATION.md` §8.1；部署流程正文见 `README.md`「构建与部署（标准方法）」及其子小节。本文不重复协议与部署细节。

1. `README.md`：目录结构、命名/单位约定、架构、部署流程。**它的第一行强制链式指向 `VERIFICATION.md`**。
2. `VERIFICATION.md`：规则正文。重点关注 §3 固化领域规则、§4 人工验收、§8 自动加载、§10 Kalman/HMM 边界。
3. 本文：意图、历史、缺口、待你确认项、§4.1 的 2026-12-16 Report Charts 改造交接，以及 §9 的 Phase 0–4 原始问答与实施计划。
4. 按改动范围读测试：`src/test/java/com/spturbo/{model,api,service,evaluation,benchmark,gui}/`。
   测试是“规则被写成断言”的地方，比实现代码更能说明哪些行为是故意的。
5. 最后才读具体实现。不要反过来：先读实现容易把现状误认成设计。

## 3. 用户工作流（数据怎么流动）

- **Simulated Data**：用户显式选 `Output Directory`，设置 seed 与物理参数，`SIMULATE` 生成
  `sim_<runId>_data.tif` 和 `sim_<runId>_groundtruth.csv`。同一 seed 必须逐字节复现。
- **Denoise**：用户用面板内 `Select File...` 显式选 TIFF，输出 `<base>-denoised.tif`；评估写入 TIFF `Info` metadata，`Open XLSX Report` 生成并打开 `<base>-denoise-report.xlsx`，`View Report Charts` 查看图形化报告。
- **Detection**：显式选输入图像，输出 `<base>-detection.csv`，评估写入 CSV `#` 注释头，成功后自动叠加黄色圆圈，`Show Overlay` 可手动重新显示；`Open XLSX Report` 生成并打开 `<base>-detection-report.xlsx`，`View Report Charts` 查看图形化报告。
- **Tracking**：显式选 detection CSV，只输出 `<base>-tracks.csv`；evaluation / ablation 作为 `#` 注释头嵌入（evaluation 已合并原 Metrics 与身份连续性指标，ablation 独立）；`Open XLSX Report` 按需生成并打开 `<base>-tracking-report.xlsx`（三模块 `Evaluation` sheet 统一 `Group | Metric | Value` 三列，按 `Ground truth → Evaluation → Supporting` 排序；Tracking 的 `Ablation` sheet 同样三列，按 `Baseline (L0) → Tracking stage (L1) → Full pipeline (L2) → Total delta` 排序），`View Report Charts` 查看含误差归因对比的图形化报告；
  成功后自动从该 CSV 推导轨迹并在 TIFF 副本上叠加彩色尾迹，`Show Tracks` 可手动重新显示。
- **输入拖放**：Denoise / Detection 的 `Input Image` 与 Tracking 的 `Input CSV` 也支持从文件管理器拖入单个本地文件；它走与 `Select ...` 相同的 `setInput(...)` 路径，Working Set、日志与 GT 消融警告不变，不读取 ImageJ 活动图像。
- **Working Set** 只显示主结果状态，不再显示 `Evaluation` 行；`Use ... Output` 必须由用户显式点击，插件启动时不读取活动图像；状态变化由事件立即刷新，2 秒定时器仅兜底，无手动 `Refresh` 按钮。
- 所有长任务走 `TaskRunner`（`SwingWorker`），日志进底部 `LogPanel`；逐帧进度格式固定为 `frame N of M`。

下游文件名以输入 base 为基准加后缀，不层层累积。GUI 细节不在本文重复，见 `README.md` 与 `VERIFICATION.md`。

## 4. 已固化的决策与“不要做”清单

| 主题 | 结论 | 原因 / 出处 |
|---|---|---|
| 输入来源 | Denoise / Detection 不读 ImageJ 活动图像，必须面板内显式选文件；插件启动不自动读图 | `VERIFICATION.md` §6 案例复盘：早期自动读活动图像导致耦合，已视为破坏约定 |
| 单位 | GUI 用 µm，配置边界乘 1000 转内部 nm；CSV 保留 `*_nm` 且同时记录 µm 注释用 ASCII `um` | 历史兼容 + 非 UTF-8 环境乱码 |
| GUI 文本 | 所有用户可见文本必须英文；中文只允许在注释和文档 | 固化规则 |
| GUI 布局 | 主窗口默认 1100×800，主要按钮必须免拉伸可达；`GuiLayoutTest` 做结构自检 | 固化规则 |
| 结果叠加一致性 | Detection / Tracking 成功后不自动显示结果叠加；按钮统一为 `Show Overlay` / `Show Tracks`，只在用户点击后显示，关闭后可再次点击重新显示 | 2026-12-18 用户确认，已写入 `VERIFICATION.md` §3 |
| 报告查看 | 三个面板统一为 `Open XLSX Report` + `View Report Charts`：前者确保 XLSX 最新后用系统默认程序打开，打开失败只警告；后者以 KPI 卡片、带尺度条形图和 Tracking 误差归因对比展示关键指标，颜色分级只作工程参考 | 2026-12-11 用户确认，已写入 `VERIFICATION.md` §3 |
| 输入按钮布局 | `Select File...` / `Select CSV...` 与 `Use ... Output` 放在路径显示正下方紧邻、左对齐；执行/导出按钮仍在右侧或右下 | 选择按钮属于输入动作，应贴近被操作的路径框；保持“输入在左、执行/输出在右”的总体分区，同时减少视线和鼠标移动 |
| 输入拖放 | Denoise / Detection 的 `Input Image`、Tracking 的 `Input CSV` 支持拖入单个本地文件；与 `Select ...` 共用 `setInput(...)`，Image 由 `Opener` 校验，CSV 必须 `.csv`；拒绝多文件 / 目录 / 文本，英文 tooltip 不新增组件 | 2026-12-11 用户确认并实现；减少一次文件对话框导航，同时保持“显式选择输入、不读活动图像”的契约 |
| Working Set 刷新 | 状态变化由 `WorkingSet` 事件立即触发 GUI 刷新；2 秒定时器只作兜底；无手动 `Refresh` 按钮 | 手动按钮与定时器执行同一刷新函数，且不扫描磁盘，功能重复、价值低；事件驱动更直接 |
| 日志降噪 | 只记录用户事件；保留固定启动日志、逐帧进度、GT perfect-detection 警告；同一错误一条日志、一个 `ERROR:` 前缀 | 实现细节、内部状态、重复摘要和 preset 选择会淹没用户真正关心的结果与错误；保留项都是用户反馈或领域安全提示 |
| 进度/日志 | 禁止百分比；`TaskRunner` 不打通用起止日志；错误格式 `ERROR: <模块>: <原因>` | 固化规则 |
| Tracking V1 | 只允许 NN / Hungarian(LAP) + max displacement + gap closing + min track length | `VERIFICATION.md` §10；Kalman / HMM 明确不属于 V1 |
| GT CSV 作为 Tracking 输入 | 显式选择的 GT CSV 映射 `obs_x_px/obs_y_px` 为完美检测，只保留 `visible=1`，仅用于消融/诊断；输出按原始数据源 base 命名，Show Tracks 与自动真值查找都使用该 base | 2026-12-10 用户确认，已写入 `VERIFICATION.md` §3 |
| GT 文件后缀 | 保留 `-groundtruth.csv` / `_groundtruth.csv` 作为规范后缀，不用 `-GT.csv` 替代；若日后支持 `-GT.csv`，只能作为可选输入别名，不改变输出命名 | 2026-12-11 用户确认；现有文档、测试、benchmark 产物与自动真值查找均依赖该后缀 |
| Kalman / HMM | 加入前必须先更新 `VERIFICATION.md`、补合成数据测试、与 V1 baseline 做 RMSE / identity switch 对比 | 固化规则，不得静默启用 |
| Analysis / P2 | Analysis 占位；Kalman linker、HMM/Viterbi、更完整评估、Analysis 面板均未实现 | README「后续规划（P2）」 |
| Phase 4 分级 | L0–L3 是**数据集难度**，与 `ErrorAttribution` 的 L0/L1/L2 **消融层不是同一概念** | 历史上同名易混淆 |
| 留出集 | `holdout=true` 场景只用于最终验收，**不得用于调参** | 防过拟合模拟器 |
| 门槛 | `BenchmarkThresholds` 的 L0–L3 是工程回归基线，不是物理真相 | PSF/SNR/密度/运动速度必须由人确认 |
| 真实校准 | `RealDataCalibrator` 只有 API，**没有 GUI 入口，也不会自动落盘**；结果只是模拟器参数起点 | Phase 4 实现范围 |
| seed 可复现 | `SimulationConfig.seed` → `SimulationEngine` 单一 `Random` → 同 seed 的 GT CSV 逐字节一致 | 所有量化对比的地基 |
| Report Charts 可视化 | Tracking 轨迹总览固定三栏（长度 / D / α）共用同一路径；蓝=受限/低 α、白=布朗、红=定向/高 α；不可靠短轨迹灰显；gap link 黄色虚线；step 直方图叠加 maxDisplacement 红虚线；另有 activity、direction rose、GT 误差事件图，共 10 图 | 2026-12-16 用户逐项确认；目的是人工快速查验，颜色仅作筛查提示而非物理真相 |

### 4.1 2026-12-16 Report Charts 改造交接

背景：用户要让人能快速人工查验 Tracking 结果，原 7 图不足以暴露关联错误与运动异常，本轮扩到 10 图，并把非平凡计算抽成可测纯函数。代码已提交 `bee06fd`（`feat: 增强 Trajectory overview 的可视化与人工查验能力`）并推送 `origin/main`。

决策与原因：

- **三栏轨迹总览**：轨迹长度 / 扩散系数 D / 异常指数 α 共用同一 XY 路径，只换着色语义。D 由 `MSD = 4·D·τ + c` 线性拟合，α 由 log-log 拟合；长度 < 8 判 D 不可靠、< 16 判 α 不可靠，灰显而非伪造数值。目的是把“轨迹看起来差不多”拆成可比较的扩散性指标。
- **α diverging 色标**：蓝（confined / 低 α）→ 白（Brownian / 中性）→ 红（directed / 高 α）。用户明确要求用红色替代原先蓝白黄中的黄色，理由是高 α 端红色对比更好。亮背景 `#3182BD → #D9D9D9 → #D73027`，暗背景 `#56B4E9 → #FFFFFF → #FF5A5A`。颜色只是人工筛查提示，不是物理真相；浅灰表示拟合不可靠。
- **gap link 黄色虚线**：从 `Track.Point.gapLink` 取段，叠加到三栏轨迹图上，提示跨缺失帧的推断连接，避免把推断段误读为观测段。
- **maxDisplacement 阈值线**：从 tracks CSV 顶部 `#` 注释读 `max_displacement_px`，在 step-size 直方图绘红色虚线；读不到参数就不画，不伪造阈值。
- **per-frame activity**：每帧活跃轨迹数，用于发现检测失败、drift、漂白或照明异常。
- **step direction rose**：16 扇区 `atan2(dy, dx)` 极坐标直方图，用于发现方向各向异性或系统漂移。
- **GT 误差事件空间图与事件表**：在报告层用 tracks CSV + 同目录 GT CSV + `maxDisplacement` 半径 + `FrameMatcher.particleTrackMap` 重建 SWITCH / FRAGMENTATION / UNMATCHED 三类事件。**故意不改 evaluator / CSV schema**，避免动评估链路与产物格式；无 GT、GT 不可解析或半径无效时 `Events` 组完全不显示，有 GT 时同时给出空间图、每帧互换时间线和可点击事件表（点击行高亮图中事件），零事件显示 `no events detected`，不伪造事件。
- **无 GT 诊断**：`Diagnostics` 组从 tracks CSV 与同目录 detection CSV 派生 gap 数量/长度分布、近阈值步长占比、最近邻距离、检测点数 vs 活跃轨迹、D/α 可靠拟合数，全部只作 `Info` 人工筛查提示，不替代真值判定。
- **GT 依赖元素隐藏规则**：任何依赖 GT 的图表或卡片（如 GT 事件图、互换时间线、事件表、Parameter snapshot 的 `GT events` 卡片、GT Comparison / Ablation）在无 GT 时必须完全不显示，不以 `n/a` 占位；只有数值型指标在无真值时才显示 `n/a`。`Detection points` 卡片优先使用 detection CSV 点数；GT-as-detection 流程中若 detection CSV 缺失，可回退为 GT `visible=1` 点数并在 detail 标注 `GT visible`，不得误标为真实检测输出。
- **报告窗口结构**：顶层容器为 `JPanel + BoxLayout(Y_AXIS)`，各分组为独立 panel、自带 `preferredSize`，由布局管理器排列，避免标题栏与内容重叠；`Dashboard` 实现 `Scrollable` 且纵向不跟随视口拉伸，避免折叠后出现大片空白；窗口为独立顶级 `JFrame`，非模态、不置顶，具备标准最小化 / 最大化 / 关闭按钮，与 ImageJ 主窗口和 SPTurbo 工作台窗口平级。
- **布局审计**：`ReportChartsLayoutTest` 在测试中记录标题栏、文字、坐标轴标题、刻度标签和图表框的绘制区域，断言无文字/标题栏重叠、无轴标题与刻度重叠、无轴标题溢出图表框；布局问题不应只靠人眼发现。
- **图表与卡片自动初判**：有可解释模式或阈值的图表在标题后、指标卡片在状态行追加固定枚举的简短判断短语，并用统一诊断强调色显示；卡片不得显示 `Good` / `Bad` / `Warn` / `Info` 字样，颜色仅作辅助；百分比卡片原则上必须定义固定风险色带并加入阈值色，方向（越高越好 / 越低越好）和绿 / 黄 / 红边界必须明确，颜色不代表 GT 判定，也不得显示 `Good` / `Bad` / `Warn` / `Info` 字样；图例统一使用美式拼写 `color`；没有可靠阈值依据的指标不得包装成百分比卡片；`Diagnostic summary` 四张百分比卡片使用固定风险色带（绿/黄/红）：`Tracks with gap links` 为 `<20%` / `20–50%` / `>50%`，`Steps >= 0.8 x maxDisp` 为 `<5%` / `5–20%` / `>20%`，`Reliable D fits` 与 `Reliable alpha fits` 为 `>=50%` / `25–50%` / `<25%`，颜色不代表 GT 判定；所有 rate / ratio / fraction 类指标以百分数显示，计数、距离、时间和倍数保持原单位；初判由 `ReportChartData` 纯计算产生，仅作人工筛查提示，不做 Good/Bad 判定；数据不足时输出 `insufficient data` / `inconclusive` / `not available`，每个初判必须有合成数据单测。

涉及文件：`ReportChartData.java`（拟合、gap/密度/近阈值纯计算、参数与事件读取）、`ReportChartsDialog.java`（`JPanel + BoxLayout` 分区、独立内容 panel、卡片/事件表/诊断图、色标、虚线叠加）、`EvaluationHeaderSupport.readParameters(...)`、`TrackingErrorEvents.java`（事件距离）。测试：`ReportChartDataTest`、`GuiLayoutTest`（α 色标、分组结构自检）、`TrackingErrorEventsTest`。

## 5. 当前已知缺口与待你确认

- **Analysis 面板仍是占位**，P2 尚未实现。
- **身份互换率偏高**：L1_holdout 0.80、L2_crowded 0.667、L2_holdout 0.60、L3_holdout 0.571。
  它们在暂定门槛内，但按 `VERIFICATION.md` §4 必须由你用真实运动速度确认是否可接受。
- **真实数据校准没有 GUI 入口**：想在 ImageJ 里点按钮校准、写 CSV、回填参数，需要另外补面板与日志。
- `GroundTruthCsv` 按列名读取，旧窄列文件缺 `visible` 时按不可见处理；目前**没有专门的旧 8 列格式测试**。
- 真实 SPT 图像的人工抽检（`VERIFICATION.md` §4 六项）无法自动化，仍需你确认。

## 6. 路线图资料（已内嵌）

Phase 0–4 的五阶段计划、讨论过程与 L0–L3 校验结果**已完整收录在本文 §9**：

- §9.3.1：Simulated Data 先行的迭代路线与补充建议（标尺、误差归因、多层 GT、难度阶梯、真实校准、GUI 建议）。
- §9.3.2：落到具体类与文件的 Phase 0–4 实施计划、执行约定与待拍板决策点。
- §9.3.3：Phase 4 实施后的 L0–L3 分级校验结果与能力矩阵。

最初实施 Phase 4 时，README / VERIFICATION 里都没有 Phase 4 的定义，就是靠这份问答找到范围的。
现在该内容已随本文进入仓库，不再依赖任何仓库外文件。

## 7. 基线、快照与部署约定

- 能力矩阵登记版本：`1.7.0-phase4`，见 `src/test/resources/benchmarks/capability-matrix.csv`。
- 有意改算法后，重新生成黄金数据 / 快照 / 矩阵：

  ```powershell
  mvn -q exec:java '-Dexec.mainClass=com.spturbo.benchmark.BenchmarkArtifacts' '-Dexec.args=all'
  ```

  **PowerShell 下这两个 `-D` 参数必须加引号**，否则 Maven 会把参数误判为 lifecycle phase。
- 一键基准回归：`run-benchmarks.bat`（或 `run-benchmarks.sh`）。
  黄金真值必须逐字节一致，指标相对快照偏差不超过 `1e-4`。
- 改动 `com.spturbo.*` 后的验证与部署：`mvn test` / `mvn clean package` 必须通过、静态检查 0 error；打包、复制、自动启动、启动标签推断与过期 JAR 清理按 `README.md`「构建与部署（标准方法）」及其子小节执行，本文不重复。
- 更新快照、门槛或基线版本必须在提交/记录中写明理由；不得为了让测试变绿而静默改断言。

## 8. 让本文真正生效

`VERIFICATION.md` §8 已指出：**文件不会自己被读**。光有本文不够，建议在 CodeBuddy 里配置 workspace rule：

> 改动 `com.spturbo.*` 前，先读 `README.md`、`VERIFICATION.md` 与 `AI_ONBOARDING.md`，遵守其中的验证约定与领域规则。

没有这条规则时，新对话仍可能只凭代码现状开工，从而违背已固化的约定。

---

## 9. 附录：仿真数据迭代问答存档（Phase 0–4 原始思考记录）

> 以下内容照录自 2026-12-09 定稿的思考记录，正文逐字保留，仅标题层级下移以适配本文结构。
> 文中提到的 `VERIFICATION.md`、`README.md`、Java 类与 `src/test/resources/benchmarks/` 均指本仓库内同名文件或类。

- 创建：2026-12-09，最近更新：2026-12-09（第3轮补充后定稿）｜定稿：2026-12-09 17:37:26
- 数据：2026-12-09 当前会话三轮问答（前两轮为 SPTurbo 仿真数据迭代路线与实施计划，第三轮为 Phase 4 分级校验结果），来自当前会话
- 进度：问 ✓ · 目 ✓ · 原文照录 ✓

### 一、问

怎样评价“先完善 Simulated Data 合成数据模块，再由易到难喂给下游、对比 Ground Truth 迭代算法与 GUI，最终做出 Robust、实用、准确度高的 SPTurbo”这条路线，还有哪些补充？具体实施计划怎么排？

### 二、目

把这些关于 SPTurbo 仿真数据迭代路线、实施计划与 Phase 4 校验结果的问答照录存档，日后开工或复核时可直接对照，不必从头推演。

### 三、问答原文

本轮照录当前会话三轮问答全文，逐字保留，未改写；切换目录、读 README 与落档指令属操作指令，不属讨论内容，未收录。第3轮为 Phase 4 实施完成后追加。

#### 第1轮：Simulated Data 先行的迭代路线是否成立

> 问：我想再完善一下"Simulated Data"，使得Simulated Data模块对于用户来说使用更加可控和全面。当该模块具有生成完善的SPT数据，包括不同模式，不同参数，不同亮度，不同信噪比，不同形状，不同大小等的数据，我再一步一步地，从易到难地把这些数据送给后续的流程，看得出分析的结果和Ground Truth的差异，然后不停修改完善相应算法和GUI界面。经过这样的完整的迭代后，应该可以得出很Robust，实用，准确度高的SPT分析软件：SPTurbo。你觉得我这样的思路对么？有什么补充？

答：你的思路方向是对的，而且是做 SPT 这类软件最扎实的路径之一：**有 Ground Truth → 能量化误差 → 能从易到难隔离问题 → 每次改动可回归**。这与项目 `VERIFICATION.md` 里已经确立的“机械化验证 + 领域规则由人确认”的分层思想是一致的。

但有几个关键补充，我觉得会决定这套迭代最终能走多远：

##### 1. 先建“标尺”，再扩“数据工厂”

你现在的计划是先把 Simulated Data 做全面，再送进下游看差异。但如果**评估器还没建立**，生成再多数据也只能靠肉眼对比。

建议把三件事一起做，且评估器优先：

- 可控模拟器（你说的 Simulated Data 完善）
- **分层评估器**（每个模块独立的指标与 GT 对齐）
- **固定数据集 + 版本管理**（黄金数据集，固定种子，可复现）

没有标尺，数据工厂生产出来的东西无法自动判定好坏；有了标尺，每次改算法才能一键跑出“哪项指标退化了”。

##### 2. 最重要的缺失：误差归因（ablation）

“从易到难喂数据”能发现“结果变差了”，但很难直接告诉你**是哪一层引入的误差**。建议加一个关键手段：**固定上游、只变下游**。

- 直接用 GT 生成“完美 detection CSV”喂给 Tracking → 测出 Tracking 自身的误差上限
- 用理想无噪声图喂 Detection → 测 Detection 本身的定位精度
- 逐层替换成真实模块，观察误差是哪一步跳上去的

这样你才能区分“跟踪差是因为检测漏了点”还是“关联算法本身有问题”。否则容易在错误的模块上反复调参。

##### 3. GT 需要是“多层”的，不只是轨迹

你提到亮度、SNR、形状、大小——这些主要影响**检测/定位层**，而现有 GT CSV 主要服务 Tracking 评估（`obs_x_px` + `true_x_nm`）。建议扩展 GT schema，至少覆盖：

- 真值轨迹（nm）
- 观测位置（px，含定位误差）
- 检测真值（该检出哪些点、中心与 sigma）
- 状态真值（on/off、free/bound、运动模式）
- 每帧每粒子的亮度

并且保持对历史 `*_nm` 列的兼容（README 已有约定）。这样每一层算法都能对接自己的 GT，而不是只有最终 Tracking 有得比。

##### 4. 参数空间会爆炸，要“梯度化”而不是“全面化”

模式 × D × fps × 密度 × 亮度 × SNR × PSF × 形状 × blinking × drift …… 穷举不现实，也没有意义。

建议做**固定难度阶梯**：

- **L0**：单粒子、无噪声、理想 PSF → 验证闭式解
- **L1**：少粒子、单一运动模式、中等噪声 → 检测/定位精度
- **L2**：多粒子、密度递增、blinking、亮度不均 → NMS、去噪保真
- **L3**：混合模式、低 SNR、背景梯度、光漂白、失焦、drift → 端到端压力测试

每个算法版本记录“通过到哪一级”，形成能力矩阵。另外要留**留出集（hold-out）**：一部分场景只用于最终验收，不参与调参，否则会过拟合到你的模拟数据上。

##### 5. 模拟器本身需要被校准——这是最大的风险

**你只能验证到模拟器的水平。** 如果 PSF、噪声模型、相机模型不符合真实实验，那么“模拟数据上完美”在真实数据上可能一塌糊涂。这正是 `VERIFICATION.md` §3 说的“概念盲区”的更深层版本——模拟器自己就可能有盲区。

建议建立真实数据闭环：

> 模拟 → 迭代 → 真实数据抽检 → 发现差异 → 反向校准模拟器参数 → 再迭代

具体做法：从真实图像里估计 PSF sigma、背景分布、噪声水平、典型亮度范围，反过来设定模拟器的参数范围。模拟数据是**放大器**，真实数据是**校准器**，两者缺一不可。所有领域参数范围必须由你（领域负责人）确认，不能由 AI 凭空设定。

##### 6. GUI/工程上的具体建议

结合 `VERIFICATION.md` 已有的 UI 约束（英文文本、按钮可达、`Parameter Setup` 分组）：

- **批量/梯度生成**：一次生成一整条 SNR 或密度梯度，而不是手动一个个点——这对“从易到难喂数据”效率提升巨大
- **预设难度**：`Easy / Medium / Hard / Realistic-mimic`，默认只露常用参数，高级参数折叠
- **可复现配置**：把本次全部参数 + 随机种子写入独立的配置头（现有 CSV `#` 参数头机制可以扩展），确保任何一次结果都能原样重跑
- **生成前预览**：只渲染 1 帧看效果，避免跑完 50 帧才发现 PSF 设错了
- **参数合法性即时校验**：沿用现有 µm→nm 边界转换与非法参数拒绝规则

##### 落到当前 SPTurbo 的建议顺序

1. **P1 补能力**：PSF 形状/大小、per-particle 亮度、显式 SNR 控制、blinking rate 显式化、背景/噪声模型；扩展多层 GT 输出。
2. **P2 建标尺**：分层评估器 + 误差归因（完美上游 ablation）+ 固定黄金数据集。
3. **P3 提效率**：批量梯度生成、难度预设、可复现配置、GUI 预览。
4. **P4 闭环**：真实数据抽检 → 校准模拟器 → 回归验证。

另外提醒一点：按 `VERIFICATION.md`，这些新增的非平凡计算（新 PSF 模型、噪声模型、GT 写出）都要补合成数据单测，并且不能违背已固化的领域规则（单位 nm、定位误差属于观测层、CSV 兼容、`JScrollPane` 按钮可达、GUI 全英文等）。改完必须 `mvn test` 通过，再按你定的流程打包部署。

一句话总结：你的迭代思路是对的，但真正让 SPTurbo 变 robust 的，不只是“生成更多数据”，而是**建立一套可控数据 → 分层量化 → 误差归因 → 真实校准 → 自动回归的基础设施**。这套设施一旦跑通，后续加 Kalman/HMM 这类增强层时也能直接和 V1 baseline 做量化对比，而不是凭感觉判断好坏。

如果你愿意，我下一步可以先帮你梳理一个具体的实施计划（比如先动哪些类、GT schema 怎么扩、评估器放在哪个包），然后再开始改代码。

#### 第2轮：具体到类与文件的实施计划

> 问：好的，你的建议很专业！给我梳理这个具体的实施计划吧。

答：已经摸清现状。下面是落到具体类和文件上的实施计划。

##### 先定架构决策（动工前锁定）

##### 表 1：架构决策

| 决策 | 结论 |
|---|---|
| 评估器放哪 | 新建 `com.spturbo.evaluation` 包，放 `DenoiseEvaluator` / `DetectionEvaluator` / `TrackingEvaluator` / `ErrorAttribution` |
| GT 读取放哪 | `com.spturbo.model.GroundTruthCsv` + `GroundTruth`（与 `TrackingCsv` 并列） |
| 兼容策略 | `TrackingMetrics` 保留为门面，内部委托 `TrackingEvaluator`；GT 旧 8 列必须能读 |
| 可复现基础 | 统一随机源 + seed 注入，这是所有后续评估的前提，必须最先做 |

现状关键事实：`SimulationConfig`/`ParticleConfig` 在 `model` 包且是可变 POJO；有三个未播种的独立 `Random`（`SimulatedDataPanel` / `TrajectoryGenerator` / `ImageGenerator`）；`ImageGenerator` 里 PSF 是各向同性 Gaussian、噪声固定 200、blink 硬编码 10%；`ParticleConfig` 已有 `psfSigma`、`brightness` 字段但不可控。

---

##### Phase 0：可复现地基（先做，无新功能）

**目标**：同样参数 + 同样 seed 必须逐像素复现，否则后面所有对比都不可信。

- `SimulationConfig`：加 `seed`（`Long`，null 表示随机）、集中 `validate()`
- `ParticleConfig`：加 `validate()`，暴露现有随机范围常量
- `TrajectoryGenerator` / `ImageGenerator`：把 `static RAND` 改为可注入实例
- `SimulatedDataPanel`：合并三处随机源为一个由 config 驱动的 `Random`
- 不改任何默认输出语义（未指定 seed 时行为与现在一致）

**验收**：同 seed 两次生成的 TIFF 与 GT CSV 字节一致；`mvn test` 全绿；现有 16 个测试不改断言。

---

##### Phase 1：多层 GT schema（先立标尺的数据格式）

**目标**：让 Denoise / Detection / Tracking 每层都有自己的真值可对齐。

- 新增 `GroundTruth`（不可变：每粒子每帧的 true/obs 位置、`visible`、`intensity`、`psfSigma`、`motionModel`、`state`）
- 新增 `GroundTruthCsv.read(Path)` / `write(...)`，**兼容旧 8 列文件**
- `TrajectoryExporter`：保留现有 8 列，追加 `visible,intensity,psf_sigma_px,noise_sigma,state,motion_model`；参数注释头补 `seed`、`snr`、`fps`、`noise_model`
- `TrackingMetrics.readGroundTruth` 改为委托 `GroundTruthCsv`（保持对外不变）
- `WorkingSet`：加 GT 路径字段与 `describeLines()` 显示
- 同步修 `TrackingMetricsTest`、`TrajectoryExporterTest`、`SimulationOutputPathsTest`

**验收**：写→读→断言一致；旧 GT CSV 仍能评估；Tracking 现有指标不退化。

---

##### Phase 2：Simulated Data 可控性（你最想要的主体）

**目标**：把硬编码变成参数，把单次生成变成批量梯度。

分两组推进，每组单独可验收：

**2a 物理参数可控**

- `SimulationConfig` 加：`psfShape`（GAUSSIAN / ANISOTROPIC）、`psfSigmaRange`、`brightnessRange`、`blinkProbability`、`noiseModel`（GAUSSIAN / POISSON_GAUSSIAN）、`backgroundLevel`、`drift`、`photobleaching`、`outOfFocusFraction`
- `ParticleConfig`：`blinkProbability`、`stateSwitchRate` 替代硬编码 10% / 5%
- `ImageGenerator`：消费上述字段，输出可见性 mask 写入 GT
- 三处需你确认的语义问题：`ConfinedGenerator` 硬编码 `D=1.0`、`CtrwGenerator` 等待期行为、Blinking 概率——按 `VERIFICATION.md` §3 领域规则不能由我单方面改，先确认是 bug 还是设计

**2b GUI 与效率**

- `SimulatedDataPanel`：参数分组折叠（`Basic` / `Advanced`），保持全英文与 `JScrollPane` 可达
- `Preview 1 Frame`：只渲染首帧，不等 50 帧跑完
- `Batch Sweep`：一次生成 SNR / 密度 / 亮度的梯度序列，写独立 manifest（含全部参数 + seed）
- 参数即时校验，沿用 µm→nm 边界转换约定

**验收**：每个新物理参数都有合成数据单测（PSF sigma 对高斯拟合、blink 比例统计、噪声分布、mask 与 GT 一致）；`GuiLayoutTest` 补按钮可达断言。

---

##### Phase 3：分层评估器 + 误差归因（核心增量）

**目标**：不是只看最终 RMSE，而是知道误差从哪一层来。

- `DenoiseEvaluator.evaluate(ImagePlus denoised, GroundTruth gt, SimulationConfig cfg)` → 粒子中心偏移、峰值保持率、SNR 提升、假阳性增强
- `DetectionEvaluator.evaluate(List<Spot> detected, GroundTruth gt, ...)` → precision / recall、定位误差、sigma 误差、按亮度分层的漏检率（可直接复用 `Spot` 已有的 `x/y/sigma/amplitude/snr` 与 `TrackingCsv.readDetectionSpots`）
- `TrackingEvaluator.evaluate(TrackingProcessor.Result, GroundTruth gt)` → 承接 `TrackingMetrics` 现有 RMSE / completeness / purity，并补 identity switch、track fragmentation；`TrackingMetrics` 委托给它
- `ErrorAttribution`：用 GT 直接生成“完美 detection CSV”喂 Tracking → 测 Tracking 自身误差上限；逐层替换为真实模块，算出每层引入的误差增量
- 三个 Service 加可选 GT 参数重载；评估写入各自主结果的注释头 / TIFF metadata，不再输出 `<base>-evaluation.csv`；各面板日志记录本层摘要
- `TrackingMetrics` 现有匹配逻辑有两个已知弱点（无空间门限、贪心一对一），在评估器升级时一并处理并保留旧行为对照

**验收**：每个 evaluator 有已知答案的合成数据单测；ablation 测试能复现“完美上游误差接近零”。

---

##### Phase 4：基准集 + 回归 + 真实校准

**目标**：把上面所有东西变成可持续迭代的闭环，而不是一次性工具。

- `src/test/resources/benchmarks/` 放固定种子的黄金数据集，按 L0（单粒子理想）→ L1（少粒子中等噪声）→ L2（高密度/blinking/亮度不均）→ L3（低 SNR/背景梯度/drift）分级
- 能力矩阵：每个算法版本记录通过到哪一级，形成回归快照
- 留出集：部分场景只用于最终验收，不参与调参，防过拟合模拟器
- 真实数据校准：从真实图像估 PSF sigma / 背景 / 噪声 / 亮度，回填模拟器默认范围；保留人工抽检清单（`VERIFICATION.md` §4）

**验收**：一键跑全套基准；指标退化即失败；真实数据抽检由你确认。

---

##### 执行约定

- 每个 Phase 完成后：`mvn test` 必须绿、`read_lints` 0 error，然后按既定流程打包并部署到 `C:\Users\hual\ij154-win-java8\ImageJ\plugins`
- 任何改动不得违背 `VERIFICATION.md` §3 已固化规则：单位 nm/µm 边界、定位误差属观测层、Denoise 不原地修改、显式输入选择、GUI 全英文、进度格式 `frame N of M`、GUI 计算抽成可测纯函数
- 新增非平凡计算必须补合成数据单测（§7 强度分级）

##### 需要你先拍板的决策点

1. 上面 Phase 2a 那三处硬编码（Confined `D=1.0`、CTRW 等待期、Blink 10%）是 bug 还是要保留的既有语义？
2. 噪声模型是否要在这一轮就上 Poisson + Gaussian read noise，还是先只把 Gaussian 噪声幅度做成可配置？
3. 批量梯度生成的输出规模：是每档一个 runId 独立文件，还是单文件多 series？

我建议从 **Phase 0** 开始——它不改变任何用户可见行为，却是后面所有量化对比的地基。你可以先回答上面三个问题，然后我就按 Phase 0 动手，改完直接打包部署。

#### 第3轮：L0–L3 分级校验结果（Phase 4 实施后）

> 问：你刚才从 L0,L1,L2,L3分级进行了校准，我想看看你校验的结果。

答：先澄清一点：**L0–L3 是固定种子合成基准的难度分级验证，不是真实数据校准**；真实校准没有运行（没有你的真实图像，也没有 GUI 入口）。你要的校验结果如下。

**能力矩阵**（`src/test/resources/benchmarks/capability-matrix.csv`）：

| 级别 | 通过 | 场景数 | 结论 |
|---|---|---|---|
| L0 单粒子理想 | 2 | 2 | 通过 |
| L1 少粒子中等噪声 | 2 | 2 | 通过 |
| L2 高密度/闪烁/亮度不均 | 2 | 2 | 通过 |
| L3 低 SNR/背景梯度/漂移 | 2 | 2 | 通过 |

**关键指标**（完整数据见 `src/test/resources/benchmarks/regression-snapshot.csv`）：

| 场景 | 峰值保持 | 检测 precision | 检测 recall | 定位误差(px) | 轨迹完整性 | 轨迹纯度 | 身份互换率 |
|---|---|---|---|---|---|---|---|
| L0_ideal | 0.841 | 1.000 | 1.000 | 0.108 | 1.000 | 1.000 | 0.000 |
| L0_holdout | 0.919 | 1.000 | 1.000 | 0.066 | 1.000 | 1.000 | 0.000 |
| L1_moderate | 0.658 | 1.000 | 0.729 | 0.292 | 0.729 | 1.000 | 0.000 |
| L1_holdout | 0.663 | 1.000 | 0.667 | 0.810 | 0.633 | 1.000 | 0.800 |
| L2_crowded | 0.668 | 1.000 | 0.764 | 0.497 | 0.716 | 1.000 | 0.667 |
| L2_holdout | 0.662 | 1.000 | 0.667 | 0.613 | 0.629 | 1.000 | 0.600 |
| L3_low_snr | 0.544 | 1.000 | 0.778 | 0.636 | 0.756 | 1.000 | 0.250 |
| L3_holdout | 0.508 | 0.986 | 0.724 | 0.965 | 0.735 | 1.000 | 0.571 |

**其他校验结果**

- 8 个场景的黄金真值与重新生成结果逐字节一致。
- `mvn clean package`：156 个测试全部通过；测试明细在 `target/surefire-reports/`。
- 所有指标与快照偏差不超过 `1e-4`，即无回归。

**需要你注意**：L1/L2/L3 留出场景的身份互换率偏高（0.57–0.80），目前落在工程门槛内，但按 `VERIFICATION.md` §4 这属于必须由你用真实运动速度确认的领域判据，不能仅凭“测试通过”认为可接受。

*本文件为思考记录。仅供林华个人使用。*
