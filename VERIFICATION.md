# 验证规范（Verification Spec）

本文件定义 SPTurbo 仓库代码的**验证分工与强制要求**，重点针对 AI 辅助生成的科学计算 / 数值类代码。
目标是：把“依赖人肉逐图审查”转化为“可自动执行的测试 + 人只确认少量领域规则”，
降低对人的验证依赖，同时诚实承认 AI 无法自己验证的部分。

---

## 1. 验证分层（谁来验证什么）

| 层 | 内容 | 验证者 | 是否需要真实数据 |
|---|---|---|---|
| 第 1 层 | 纯逻辑 / 数据管道：轨迹生成、去噪处理、粒子检测、帧间关联、CSV 导出、图像栈生成、UI 布线 | **AI 自验**（合成数据单测） | 否 |
| 第 2 层 | 有标准答案的数学子程序：定向漂移闭式解、静止原点、Gaussian 平滑、背景扣除、LoG/DoG 检测、高斯拟合、Hungarian/NN 关联、数组结构不变式 | **AI 自验**（闭式解 / 独立复现 / 合成数据断言） | 否 |
| 第 3 层 | 算法是否符合**物理 / 领域真相**与**用户意图**（PSF、SNR、定位误差、去噪是否保中心、检测是否漏检/误检、NMS 半径、max displacement / gap 是否符合运动速度） | **必须由人确认 oracle**，必要时真实数据验收 | 是（最终验收） |

> 关键认知：AI 写错代码分两类——**实现错误**（可自动化抓）与**意图 / 算法错误**（例如把“去噪”理解成“把图变好看”而破坏了粒子中心）。
> 编译、运行、甚至单测都发现不了第 2 类，因为它完美执行了一个错误的设计。本规范通过把领域规则写成断言来尽量把第 2 类也自动化。

---

## 2. 强制的机械化要求（AI 必须做，不依赖人）

1. **凡含非平凡计算的子程序（模型 / 数学 / IO 核心）必须有合成数据单测**，断言已知正确答案（闭式 / 解析 / 独立复现）。强度分级与豁免见 §7。
2. **不变式断言清单**（现有测试见 `src/test/java/com/spturbo/{model,api,service}/`）：
   - 轨迹数组必须是 `double[2][frames]`，且第一个点必须是原点 `(0, 0)`；
   - `STATIONARY` 真实轨迹必须恒为 `0`；定位误差由调用方叠加，生成器不得私自叠加；
   - `DIRECTED` 在 `directedD=0` 时位移必须严格等于 `v * dt * 1000 * frame`，`0°` 指向 x 正方向；
   - 所有运动模型生成的坐标必须有限（`Double.isFinite`），不得出现 `NaN/Infinity`；
   - `DenoiseProcessor.denoise()` 必须返回**新图像**，不得修改输入对象；
   - 去噪后图像的宽、高、帧数必须与输入一致；
   - Gaussian blur 必须降低孤立亮点峰值并向邻域扩散能量；
   - Rolling ball 必须降低常量背景；
   - `SpotDetector.detect()` 对单个亚像素高斯点必须返回 1 个检测，中心误差 < 0.5 px、sigma 误差 < 0.5 px；
   - LoG 与 DoG 都必须能检出同一合成点；均匀背景图必须返回 0 个检测；
   - NMS 必须合并同一 PSF 的邻近候选，但保留间距大于 `nmsRadius` 的两个真实粒子；
   - Detection 帧号从 1 开始，输入图像不得被修改；
   - Tracking 必须把同一粒子在相邻帧连成一条轨迹；Hungarian/LAP 在简单冲突场景中必须优于贪心 NN；代价矩阵必须正确处理活跃轨迹数与当前帧点数不等的情况（轨迹哑列从 `s` 开始、点哑行从 `t` 开始），并覆盖 `t > s` 与 `t < s` 两种场景；
   - max displacement 必须阻止超距离连接；max gap 只允许跨越指定数量的缺失帧（`maxGap=1` 跨 1 个缺失帧）；
   - 低于 min track length 的短轨迹必须被过滤，输出 track id 必须从 1 连续编号；
   - `track_rejection_rate = filtered_tracks / (filtered_tracks + accepted_tracks)` 衡量被长度阈值滤掉的候选轨迹比例，方向与"越高越好"的指标相反：**滤掉越少越好**，颜色分级必须为 `Direction.LOWER`（good ≤ 0.15、warn ≤ 0.40，超过为 BAD），不得复用越高越好的百分比默认；
   - 若输入 base 含 SPTurbo run ID 且同目录存在 `sim_<runId>_groundtruth.csv`，或非 run 数据存在 `<base>-groundtruth.csv`，指标评估必须能匹配真值粒子并输出 RMSE / completeness / purity；
   - 非法参数（无方法、非正半径 / sigma、null 输入、非法 sigma 范围、非正 max displacement、负 max gap）必须抛出 `IllegalArgumentException`；
   - `com.spturbo.api` 的 Config builder 必须在构建时拒绝非法参数，Service 不得重复散落校验；
   - 带 `#` 参数头的 CSV 必须能被 `TrackingCsv.readSpots()` 正确跳过注释并读回数据；模拟真值 CSV 同样带有 `#` 参数头，`TrackingMetrics` 读取时必须跳过注释头后再解析列名；`TrackingCsv.readTracks()` 必须能从带 `#` 参数头的 tracks CSV 恢复 track id、定位点坐标与 gap link 标记（写→读→断言一致）；
   - Service 写出的 CSV 必须包含模块名、算法参数和源文件等参数头。
3. **静态检查 / lint 必须 0 error**（`read_lints` 或 IDE 检查）后才能部署。
4. **关键算法做独立复现对拍**：定向漂移用闭式解对拍（`TrajectoryGeneratorTest`）；新增复杂算法须同样处理。
5. **`mvn test` 必须通过**后才能提交 / 部署。
6. **Phase 4 基准回归必须通过**：改动 `com.spturbo.*` 后运行
   `mvn test -Dtest=BenchmarkRegressionTest,BenchmarkHoldoutTest`；黄金真值、回归快照与能力矩阵
   不得在未记录理由的情况下更新。

---

## 3. AI 测试盲区与人工把关（最重要的一条）

> **AI 写的测试可能共享其概念盲区。** 若 AI 对物理过程的心智模型就错了，它写的测试可能按错误预期断言，于是测试 PASS、bug 照埋。

因此约定：

- 凡涉及“期望值”的断言，**必须由领域负责人（开发者）审阅确认**该期望是否符合物理 / SPT 意图。
- 本仓库已确立、AI **不得违背**的领域规则（固化进代码与测试）：
  - 轨迹单位为 nm，起始于原点；定位误差是观测层叠加，不属于真实轨迹生成器；
  - GUI 长度输入使用 µm（`Pixel Size (µm/pixel)`、`Localization Error (µm)`），在配置边界乘以 1000 转成内部 nm；内部算法与轨迹 CSV 仍使用 nm，CSV 头同时记录 µm 与 nm；CSV 参数注释只用 ASCII `um` / `um^2/s`，避免 `µ`/`μ` 乱码；
  - `STATIONARY` 的真实轨迹恒为 `0`；`DIRECTED` 的 `0°` 为 x 正方向，`D=0` 时无随机项；
  - Denoise 必须在输入图像的副本上处理，**禁止原地修改**；
  - Denoise 必须逐帧处理整个 stack，禁止只处理第一帧；
  - Denoise 输入必须由面板内的 `Select File...` 按钮显式选择，**不得依赖 ImageJ 当前活动图像，也不得在插件启动时要求打开图片**；
  - rolling ball 仅支持荧光暗背景输入，固定按 ImageJ `lightBackground=false`、传统 rolling ball 处理；亮背景图像必须先显式反相为暗背景后再处理，并人工确认结果；
  - Detection 输入必须由面板内的 `Select File...` 按钮显式选择，同 Denoise 一样不得依赖活动图像；
  - 高斯拟合使用 2D 对称模型，坐标单位为像素、frame 从 1 开始；NMS 半径是去重的工具参数，不是定位精度；
  - 定量拟合应在原始图或轻度背景扣除图上进行，不得在强去噪图上拟合；
  - Tracking 输入必须由面板内的 `Select CSV...` 按钮显式选择 detection CSV（source-centric 命名为 `<base>-detection.csv`），不得依赖 ImageJ 当前活动图像；
  - Denoise / Detection / Tracking 统一使用 `Evaluation` 作为评估 section 与 XLSX sheet，并在评估 section 中写入 `evaluation.ground_truth_available`；三模块的 `Evaluation` sheet 必须使用 `Group | Metric | Value` 三列，并按 `Ground truth → Evaluation → Supporting` 分组排序（CSV / metadata 的指标写入顺序与之一致）；Tracking 的 `Ablation` sheet 同样使用 `Group | Metric | Value` 三列，并按 `Baseline (L0) → Tracking stage (L1) → Full pipeline (L2) → Total delta` 分组排序（CSV ablation 顺序与之一致）；Denoise 评估写入 TIFF `Info` metadata，Detection / Tracking 评估写入 CSV `#` 注释头（Tracking 另保留独立 `ablation` section），不得再生成 `-evaluation.csv` / `-metrics.csv` / `-ablation.csv`；`Open XLSX Report` 按需导出并打开，不自动落盘；
  - Tracking 也接受显式选择的 ground truth CSV（`<base>-groundtruth.csv`）作为 **perfect-detection ablation** 输入：`TrackingCsv.readSpots()` 把 `obs_x_px/obs_y_px` 映射为 `x_px/y_px`，只保留 `visible=1` 的观测，sigma 取 `psf_sigma_px`，method 标记为 `GroundTruth`；此输入只能用于消融/诊断，不得当作真实检测性能，也不得改变 Tracking V1 linker 范围；输出命名按 source-centric 统一反推原始数据源 base（`L1_moderate-groundtruth.csv` → `L1_moderate-tracks.csv`，`sim_<runId>_groundtruth.csv` → `sim_<runId>_data-*`），从而让自动真值查找找到同目录的 GT 文件；
  - Tracking 只写出一个 `<base>-tracks.csv`：evaluation / ablation 必须以 `section=evaluation` / `section=ablation` 与 `<section>.<metric>=<value>` 的 `#` 注释头嵌入；Evaluation 合并 V1 与 identity 指标并只使用 canonical 唯一 key（`gt_particles_visible`、`gt_particles_matched`、`gt_particles_fragmented`、`gt_frames_covered`、`gt_frames_visible`、`matched_track_points`，无 `tracks` 别名），Ablation 使用 `gt_particles_l0`；不再存在 `metrics` section 或 `Metrics` XLSX sheet，不得生成 `-metrics.csv` / `-evaluation.csv` / `-ablation.csv`；`TrackingCsv.readTracks()` 必须继续跳过注释头，XLSX 报告由 `Open XLSX Report` 按需导出，不自动落盘；
  - 三个面板的 `Open XLSX Report` 必须由 `XlsxReportOpener` 统一实现：报告缺失、为空或旧于源结果文件时先在 `TaskRunner` 后台重建，再用系统默认程序打开；日志始终记录报告路径，打开失败只写 `WARNING: <模块>: ...`，不得改变导出成功状态；
  - 三个面板的 `View Report Charts` 必须由 `ReportChartData` + `ReportChartsDialog` 统一实现，从与 XLSX 报告相同的权威来源读取指标；图表只显示真实存在的指标；数值型指标无真值时显示 `n/a`，没有好坏阈值的项显示 `Info`，不得伪造判定；**任何依赖 GT 的图表或卡片在无 GT 时必须完全不显示，不得以 `n/a` 占位**；`Parameter snapshot` 的 `Detection points` 卡片优先使用 detection CSV 点数；GT-as-detection 流程中若 detection CSV 缺失，可回退为 GT `visible=1` 点数，并在 detail 标注 `GT visible`，不得误标为真实检测输出；两者都不可用时才显示 `not available`；报告窗口必须按可折叠的 `Overview / Trajectories / Diagnostics / Events` 分组，卡片与图形分区展示，不全平铺；报告窗口顶层容器必须是 `JPanel`，布局必须是 `BoxLayout(Y_AXIS)`；每个折叠分组必须是独立 panel，自带 `preferredSize`，由布局管理器统一排列，不得在单一 `paintComponent` 中手工累加 `y` 坐标排版；`Dashboard` 必须实现 `Scrollable` 且 `getScrollableTracksViewportHeight()` 返回 `false`，避免 `JScrollPane` 视口把折叠后的内容拉伸出大片空白，折叠后相邻分组只保留固定间距；`View Report Charts` 必须打开独立顶级 `JFrame`，不得使用模态或绑定 owner 的 `JDialog`，不得调用 `setAlwaysOnTop(true)`；窗口必须提供标准最小化 / 最大化 / 关闭按钮，与 ImageJ 主窗口和 SPTurbo 工作台窗口平级，由用户自行切换，不抢焦点、不常驻置顶；所有坐标图必须显示 X/Y 轴标题并标注单位，避免无法判断数据含义；凡是有可解释模式（方向、时间、空间、分布、长度、运动类型等）或阈值的报告图表与指标卡片，图表标题后或卡片状态行必须追加算法给出的简短初判短语；卡片不得显示 `Good` / `Bad` / `Warn` / `Info` 字样，颜色仅作辅助；凡是以百分比显示的卡片原则上必须定义固定风险色带并加入阈值色，方向（越高越好 / 越低越好）和绿 / 黄 / 红边界必须明确，颜色不代表 GT 判定，也不得显示 `Good` / `Bad` / `Warn` / `Info` 字样；图例统一使用美式拼写 `color`；没有可靠阈值依据的指标不得包装成百分比卡片；`Diagnostic summary` 四张百分比卡片使用固定风险色带（绿/黄/红）：`Tracks with gap links` 为 `<20%` / `20–50%` / `>50%`，`Steps >= 0.8 x maxDisp` 为 `<5%` / `5–20%` / `>20%`，`Reliable D fits` 与 `Reliable alpha fits` 为 `>=50%` / `25–50%` / `<25%`，颜色不代表 GT 判定；所有 rate / ratio / fraction 类指标必须以百分数显示，计数、距离、时间和倍数保持原单位；短语使用固定枚举、单行展示、不显示统计数字，并使用统一诊断强调色（暗背景 `#56B4E9`、亮背景 `INFO` 蓝），不得使用 Good/Bad 的红绿语义；初判必须由 `ReportChartData` 中的纯计算产生，仅作 `Info` 诊断，不得伪造 GT 或给出 Good/Bad 判定，数据不足时输出 `insufficient data` / `inconclusive`，且每个初判必须有合成数据单测；报告图表必须提供可执行的布局审计：在测试中记录标题栏、文字、坐标轴标题、刻度标签和图表框的绘制区域，断言无非法重叠、无轴标题溢出图表框，不得只依赖人工肉眼检查；颜色分级限定为 `Good / Warn / Bad / Info / Unavailable`，其中 L0/L1 工程边界只是回归参考，图表左下固定小字必须提示 `* Color bands are regression guides; final judgment requires human review.`；图表标题统一使用 `Key evaluation metrics` / `Supporting evaluation metrics`，Tracking 另有 `Ground truth` 与 `Ablation: error attribution`；条形图使用各自独立尺度，底部固定小字提示 `* Each bar uses its own range; bar lengths are not directly comparable across metrics.`，并包含 GT 粒子、身份切换/断裂、平均轨迹长度及 Ablation total delta；
  - Tracking 的轨迹总览固定为三栏（轨迹长度 / 扩散系数 D / 异常指数 α），共用同一几何路径、只换着色语义：D 由 `MSD = 4·D·τ + c` 线性拟合，α 由 log-log 拟合；长度不足（D < 8、α < 16 个点）视为拟合不可靠并灰显，不得伪造数值；α 用蓝（confined / 低）→ 白（Brownian / 中性）→ 红（directed / 高）的 diverging 色标，颜色只作人工筛查提示，不是物理真相；
  - 三栏轨迹图用黄色虚线标出 `gapLink` 推断连接；step-size 直方图在读到 `max_displacement_px` 注释参数时叠加红色阈值虚线，读不到则不画；图表还包含 per-frame activity、16 扇区 step direction rose 与 GT 误差事件空间图（仅 GT 可重建时绘制），用于发现检测失败 / drift / 光漂白、方向各向异性与身份互换；
  - GT 误差事件（SWITCH / FRAGMENTATION / UNMATCHED）在报告层由 tracks CSV + 同目录 GT CSV + `maxDisplacement` 半径 + `FrameMatcher.particleTrackMap` 重建，**不得改动 evaluator 或 CSV schema**；无 GT、GT 不可解析或半径无效时 `Events` 组完全不显示，不绘制事件图和互换时间线，不得伪造事件；有 GT 且可重建时提供空间事件图、每帧互换时间线和可点击事件表（frame / particle / track / distance），点击行高亮图中事件，零事件显示 `no events detected`；`Diagnostics` 组的 gap 分布、近阈值步长、最近邻距离、检测点数 vs 活跃轨迹与 D/α 可靠拟合数只作 `Info` 诊断，不得给出 Good/Bad 判定；相关纯计算须有合成数据单测（`ReportChartDataTest` / `TrackingErrorEventsTest`）；
  - Tracking V1 只允许 Hungarian/LAP 与 NN 两种 linker，Kalman / HMM 属于后续增强，不得在未验证前静默启用；
  - `maxGap` 表示允许跨越的缺失帧数，不是帧号差；`maxGap=1` 表示可跨过 1 个没有检测的帧；
  - 真值评估使用 `obs_x_px/obs_y_px`，不使用 nm 坐标或 `true_x_nm/true_y_nm`；
  - GUI 启动时不自动读取活动图像；`WorkingSet` 中的上一步结果必须由用户点击 `Use ... Output` 显式选用；
  - Working Set 状态必须逐行显示，每个字段一行；长文件名必须自动换行，不得用单行分隔符拼接导致溢出；
  - Working Set 状态变化必须由 `WorkingSet` 事件立即触发 GUI 刷新；2 秒定时器仅作兜底，不再提供 `Refresh` 手动按钮；事件刷新与定时刷新都只更新显示，不得自动从磁盘或活动图像推断结果替代显式选择；
  - Detection / Denoise / Tracking 的输入区必须使用单行 `SourcePanel`；文件名过长时允许截断，但完整路径必须通过 tooltip 可查，不得用多行 `JTextArea` 抬高输入区；`Select File...` / `Select CSV...` 与 `Use ... Output` 必须放在路径显示正下方紧邻、左对齐，不得移到整个面板底部或与路径框分居两侧。选择按钮属于输入动作而不是输出动作，必须贴近所操作的路径框，以减少视线和鼠标移动；执行/导出按钮仍留在右侧或右下操作区；
  - Denoise / Detection 的 `Input Image` 与 Tracking 的 `Input CSV` 必须支持拖放单个本地文件作为显式输入，且须满足：`SourcePanel` 只接收 `DataFlavor.javaFileListFlavor`，拒绝文本、多文件、目录与非文件项；Image 由 ImageJ `Opener` 校验，CSV 必须校验 `.csv` 后缀；拖放必须复用按钮选择的同一 `setInput(...)` 路径，不得读取活动图像、不得改变 Working Set / 日志 / GT 消融语义；`Select ...` 按钮必须保留，英文 tooltip 不得新增组件或抬高布局；校验失败按 `ERROR: <模块名>: <原因>` 记录，由 `SourcePanelDropTest` 做结构与行为自检；
  - Input 区与固定参数区必须使用 `FixedHeightPanel` 限制最大高度，多余垂直空间由主面板底部 `Box.createVerticalGlue()` 吸收；`Radius` / `sigma` 输入框和 `Linker` 下拉框必须保持单倍行高；
  - 任何 GUI 改动后，主要操作按钮必须在默认窗口尺寸下可达，不得要求用户先手动拉伸窗口；主内容区必须使用 `JScrollPane` 或固定底栏保证按钮不遮挡，并由 `GuiLayoutTest` 做结构自检；
  - GUI 所有用户可见文本（标签、按钮、菜单、Tab、提示、日志、对话框标题与错误信息）必须使用英文；中文只允许出现在源码注释和项目文档中，不得出现在运行时界面；
  - 所有长任务必须通过 `TaskRunner`（SwingWorker）在后台执行，不得阻塞 EDT；可耗时超过数秒的任务必须通过 `ProgressSink` 发布分阶段进度，并在 `LogPanel` 以滚动文字显示；图像栈处理阶段必须**每帧**输出进度；
  - 进度文本统一采用 `<动作>: frame N of M`（帧号 / 总帧数），**不得使用百分比数字**；Simulated Data、Denoise、Detection 以及后续新增的任何 tab / 长任务都必须遵从同一格式；
  - `TaskRunner` 不得输出 `Task started.` / `Task finished.` 等通用起止日志；每个任务必须由 service / panel 输出带模块名与结果的具体起止信息，避免同一事件重复记录；
  - 所有错误日志必须带模块名，格式为 `ERROR: <模块名>: <原因>`；`TaskRunner` 的异常路径与各面板的校验失败日志都必须遵守，确保共享 `LogPanel` 中能定位来源；同一错误只能输出一条日志，禁止重复 `ERROR:` 前缀；
  - GUI 日志只记录用户关心的事件：用户操作确认、任务开始与结果、错误/警告、长任务逐帧进度；除固定启动日志 `SPTurbo workbench ready.` 外，Working Set 内部状态、CSV/metadata 写入说明、其他插件启动说明、preset 选择、中间产物与重复摘要都属于噪音，不得输出。逐帧进度 `frame N of M` 是长任务用户反馈的例外，必须保留；GT CSV 作为 perfect-detection 输入的消融警告也是领域安全提示，必须保留。日志降噪的目的是让用户只看到“发生了什么、结果是什么、哪里出错”，避免实现细节被误读为用户事件；
  - GUI 只做参数收集与结果展示；算法调度、CSV 写出与日志必须由 `service` 层完成。
  - Detection 的 `Suggest Parameters` 只根据当前显式选择的输入图像给出 5 个数值参数的推荐值；必须采用高置信候选 + 高斯拟合质量筛选 + 背景响应分布的两层策略，`SNR Threshold` 不得低于 `5.0`；可信亮点不足或背景无法分离时必须保留原参数并写日志；不得自动启动 Detection、不得修改 `Method`。
  - Tracking 的 `Suggest Parameters` 根据当前显式选择的 detection CSV，或按上一条规则解释后的 GT CSV（perfect detection）输出诊断与保守起始值：先记录相邻帧近邻位移分位数、点间距和缺帧重现阶段；样本不足或位移与点间距重叠时只写诊断、不填字段。建议值只能作为 `maxDisplacement`（可选弱提示 `maxGap`）的起始值，不得修改 linker / `minTrackLength`、不得自动启动 Tracking，必须由用户结合真实运动速度确认；GT CSV 得到的建议只反映理想检测上限，不得直接当作真实检测下的参数。
  - 面板若提供 preset 和/或数据驱动的起始值估计，必须统一放在标题为 `Parameter Setup` 的同一组内，具体数值参数放在独立参数组；这些按钮必须位于可滚动内容区，并由 `GuiLayoutTest` 做结构自检。Detection 与 Tracking 均须遵守该布局。
  - 只有当输入中存在可靠可观测量时才提供 `Suggest Parameters`，不得为了对齐而伪造估计。`Suggest Parameters` 只输出诊断日志与保守起始值，不得自动执行模块、不得修改无关参数（method / linker / min track length 等），必须由用户结合领域知识确认；数据不足或存在歧义时只写诊断、不填字段。
  - Detection 的 `DETECT` 与 Tracking 的 `TRACK` 成功后不得自动显示结果叠加；用户点击 `Show Overlay` / `Show Tracks` 才在图像副本上显示检测点或轨迹，关闭后可再次点击重新显示。手动 `Show ...` 找不到文件时必须报错，不得改变主任务日志中的成功状态。
  - Tracking 的 `Show Tracks` 只能从用户显式选择的 detection CSV 或 GT CSV 推导同目录的 `<base>-tracks.csv` 与 TIFF（优先 `<base>-denoised.tif`，其次 `<base>.tif`），不得读取 ImageJ 活动图像；`<base>` 统一由 `sourceBaseForTrackingInput()` 解析，GT CSV 反推为原始数据源 base（`L1_moderate-groundtruth.csv` → `L1_moderate`，`sim_<runId>_groundtruth.csv` → `sim_<runId>_data`）；轨迹叠加必须在 TIFF 副本上进行，尾迹必须按帧累积、只绘制截至当前帧的轨迹线，不叠加十字/点标记以避免视觉杂乱，不得提前显示未来帧，gap link 必须与真实轨迹线在视觉上区分。
- 任何改动若与上述规则冲突，视为破坏验证约定，必须先在本文档与对应测试上达成一致。

---

## 4. 真实数据验收（无法自动化，明确写下来）

最终“算法是否贴合真实实验”仍需**真实 SPT 图像栈抽看**：

- Denoise 前后粒子中心是否发生系统性偏移；
- 弱粒子是否被抹掉、噪声点是否被误增强为粒子；
- 粒子数 / 亮度是否保持可定量；
- Detection 是否有系统性漏检 / 误检，NMS 半径是否把相邻真实粒子合并；
- Tracking 结果的轨迹连续性是否符合预期；
- max displacement / max gap 是否与真实运动速度匹配，是否出现系统性身份互换或轨迹碎片化。

这一步无法被测试替代，但已被前几条大幅缩小范围：机械化错误由测试拦截，人只需确认领域规则与抽看结果。

### Phase 4 校准与抽检记录

- `RealDataCalibrator.estimate(ImagePlus)` 从真实图像估计背景、噪声、PSF sigma 与峰值强度，
  `RealDataCalibrator.applyTo(SimulationConfig, Result)` 只把这些值回填为模拟器参数起点；
  AI 不得把校准结果直接当作领域真相，必须由人确认后写入默认范围。
- 每次真实数据抽检须记录：图像栈名称 / 采集日期、使用的校准 CSV、Denoise / Detection / Tracking
  参数、上面六条人工检查项的结论与确认人。抽检清单与各模块 `Open XLSX Report` 导出的指标
  并列保存；指标通过不等于人工抽检通过。
- `BenchmarkThresholds` 的 L0–L3 门槛是工程回归基线，不替代真实实验判据。修改门槛必须在
  `capability-matrix.csv` 重新生成并记录理由；PSF / SNR / 密度 / 运动速度相关的门槛必须由人确认。
- 留出集（`holdout=true`）只用于最终验收，不得用于选择算法参数；调参只能在 tuning 场景上进行。

---

## 5. 现有测试位置

- `src/test/java/com/spturbo/model/DenoiseProcessorTest.java`：去噪核心合成数据自验证
  （Gaussian 峰值平滑与能量扩散、Rolling ball 背景降低、副本 / 尺寸 / 帧数不变式、非法参数拒绝）。
- `src/test/java/com/spturbo/model/TrajectoryGeneratorTest.java`：轨迹生成核心自验证
  （静止闭式解、定向漂移闭式解、布朗增量闭式方差、FPS→dt 换算、固定 D 工厂、全部模型 `double[2][frames]` 与有限值不变式）。
- `src/test/java/com/spturbo/model/TrajectoryExporterTest.java`：轨迹 CSV IO 自验证
  （ASCII `um` / `um^2/s` 参数注释、µm/nm 参数与数据往返、写失败传播、非法像素尺寸与负定位误差拒绝）。
- `src/test/java/com/spturbo/model/SimulationOutputPathsTest.java`：按日结果目录与文件命名自验证
  （Windows 注册表桌面解析、XDG 本地化桌面解析、环境变量展开、桌面相对路径存取、`SPTurbo_results_yyyyMMdd` 命名、旧目录与旧日期目录迁移、run ID、模拟文件名、source base 后缀剥离、下游后缀文件名、真值文件名、重名避让、非法参数拒绝）。
- `src/test/java/com/spturbo/model/ImageGeneratorTest.java`：图像栈生成与逐帧进度回调自验证。
- `src/test/java/com/spturbo/model/SpotDetectorTest.java`：检测核心自验证
  （LoG / DoG 亚像素中心与 sigma、NMS 分离、均匀背景零检测、帧号从 1 开始、参数校验）。
- `src/test/java/com/spturbo/model/DetectionAutoEstimatorTest.java`：Suggest Parameters 参数建议合成数据自验证
  （高置信拟合点 sigma 范围、steps / SNR / NMS 保守推荐值、含噪声背景不误降阈值、均匀背景与亮点不足返回无估计、背景 null 分布尾部阈值）。
- `src/test/java/com/spturbo/model/TrackingAutoEstimatorTest.java`：Tracking 起始值诊断自验证
  （定向位移、固定种子随机游走、blinking 缺帧提示、高密度与无关点不给建议、样本不足返回 null）。
- `src/test/java/com/spturbo/model/TrackingProcessorTest.java`：帧间关联自验证
  （Hungarian 优于贪心 NN、活跃轨迹数与点数不等时的矩阵索引、两粒子连续关联、gap closing、max displacement、min track length、参数校验）。
- `src/test/java/com/spturbo/model/TrackingCsvTest.java`：CSV IO 自验证（检测点读取、tracks 写→读往返与 gap link 恢复、轨迹写出、指标写出）。
- `src/test/java/com/spturbo/model/TrackingMetricsTest.java`：真值指标自验证（带 `#` 注释头的真值 CSV 解析、matched tracks、RMSE、completeness、purity）。
- `src/test/java/com/spturbo/api/ConfigTest.java`：Config builder 默认值、非法参数与 WorkingSet 路径 / run ID / 逐行状态显示自验证。
- `src/test/java/com/spturbo/gui/GuiLayoutTest.java`：GUI 结构自检，验证 Detection / Denoise / Tracking 的主要按钮位于可滚动内容区，Input 区使用紧凑 `SourcePanel` 而非多行 `JTextArea`，且 Input 区与固定参数区均使用 `FixedHeightPanel`，不得被 `BoxLayout` 垂直拉伸，`Open XLSX Report` 与 `View Report Charts` 位于各模块操作行，Detection / Tracking 的 `Parameter Setup` 组与操作按钮顺序（`DETECT` → `Show Overlay` → `Open XLSX Report` → `View Report Charts`；`TRACK` → `Show Tracks` → `Open XLSX Report` → `View Report Charts`），Simulated Data 保留滚动区与 SIMULATE 按钮，并断言 α diverging 色标低端为蓝、高端为红。
- `src/test/java/com/spturbo/gui/XlsxReportOpenerTest.java`：报告新鲜度合成数据自验证（当前/过期/缺失/空报告与缺失源文件均不得误复用）。
- `src/test/java/com/spturbo/gui/ReportChartDataTest.java`：报告图表分级、来源解析与 Tracking 图表计算自验证（高低方向边界、`Info` 与 `UNAVAILABLE` 区分、Tracking 注释头读回、D/α 拟合与短轨迹不可靠标记、`max_displacement_px` 读取、`activeTracksPerFrame`、`stepDirections`）。
- `src/test/java/com/spturbo/gui/TrackingErrorEventsTest.java`：GT 误差事件重建自验证（可见粒子未匹配、不可见粒子忽略、track 换粒子触发 SWITCH、null 输入返回空）。
- `src/test/java/com/spturbo/gui/SourcePanelDropTest.java`：输入区拖放结构 / 行为自检，验证 `TransferHandler` 仅接受文件列表、拖入文件只转发一次、空列表不触发处理、单文件 / `.csv` 后缀 / 目录 / 多文件校验与英文错误日志格式。
- `src/test/java/com/spturbo/gui/RoiEnablerTest.java`：轨迹叠加结构自检，验证尾迹按帧累积、不提前显示未来帧、不绘制十字点标记、gap link 使用虚线。
- `src/test/java/com/spturbo/service/ServiceCsvTest.java`：CSV 参数头、注释行跳过、Denoise/Detection/Tracking Service 集成、Denoise TIFF metadata 往返、Detection/Tracking 注释头指标回读、无 sidecar 文件、三模块 XLSX 报告 sheet 结构与 source-centric 文件名自验证。
- `src/test/java/com/spturbo/evaluation/RealDataCalibratorTest.java`：真实数据校准合成数据自验证（背景 / 噪声 / PSF sigma / 峰值估计、模拟器参数回填、CSV 格式、非法输入）。
- `src/test/java/com/spturbo/benchmark/BenchmarkCatalogTest.java`：场景目录结构、固定 seed、留出标记与资源可读性自验证。
- `src/test/java/com/spturbo/benchmark/BenchmarkRunnerTest.java`：黄金真值逐字节一致、重复运行确定性与产物存在性自验证。
- `src/test/java/com/spturbo/benchmark/BenchmarkRegressionTest.java`：全套场景对回归快照、L0–L3 门槛与能力矩阵的一致性自验证。
- `src/test/java/com/spturbo/benchmark/BenchmarkHoldoutTest.java`：留出场景最终验收自验证。
- 运行方式：`mvn test`（JUnit 4 + surefire）；基准专项用 `mvn test -Dtest=BenchmarkRegressionTest,BenchmarkHoldoutTest` 或 `run-benchmarks.bat`。

---

## 6. 案例复盘：Denoise 输入来源

现象：早期 Denoise 面板在构造时自动读取 `IJ.getImage()`，并在执行时回退到活动图像；这导致插件一打开就与 ImageJ 当前状态耦合，用户也被迫先准备一幅活动图像。

根因：UI 输入契约未固化——“显式选择文件”这一领域 / 交互规则没有被写成约定。

护栏：本规范 §3 已固化“Denoise 输入必须来自面板内文件选择按钮，不依赖活动图像，不在插件启动时要求打开图片”。
对应代码位于 `src/main/java/com/spturbo/gui/DenoisePanel.java`，改动时须保持该契约。

---

## 7. 适用范围与强度分级（避免过度测试，也避免漏测）

本规范的原则（分离纯逻辑、数学必测、领域规则由人确认、`mvn test` 必须绿）适用于本库一切改动；
但机械化测试的强度按代码类型分级，不要求对每段代码都写测试：

| 代码类型 | 单测强度 | 落地方式 |
|---|---|---|
| 数值 / 模型核心（`com.spturbo.model` 的轨迹生成、去噪、检测、追踪） | **强制，强强度** | 合成数据断言闭式 / 解析答案；关键算法独立复现对拍 |
| Config / Result（`com.spturbo.api`） | **强制** | 默认值、非法参数、状态流转断言 |
| Service 编排（`com.spturbo.service`） | **强制** | 输出文件存在、CSV 参数头、关键日志摘要断言 |
| IO（`TrajectoryExporter`、`ImageGenerator` + `FileSaver`、`TrackingCsv`） | **强制** | 往返测试（写 → 读 → 断言一致）、边界 / 帧数用例 |
| 含非平凡计算的任何新方法 | **强制** | 抽成纯函数 + 合成数据单测 |
| 渲染 / UI（`SPTFrame`、各 `*Panel`、`LogPanel`、`TaskRunner`、`RoiEnabler`） | **视觉豁免，结构自检强制** | 视觉靠人眼验收；计算须抽成可测纯函数；`GuiLayoutTest` 必须验证主要按钮位于 `JScrollPane` 或固定底栏 |
| 纯格式化 / 样板（getter、日志包装） | **豁免** | 不强制 |

> 强度成比例：小 helper 一个 5 行测试很便宜；强行给按钮回调、纯格式代码写测试是浪费。

---

## 8. 约束力与跨会话生效（重要：文件不会自己被读）

### 8.1 AI 协作协议（最高优先级）

- 用户提出问题时，AI **先回答问题或给出专业判断**，不得借机直接改代码、文档或配置。
- 涉及任何改动时，必须先讨论清楚目标、方案、影响与风险；**动手前必须得到用户明确确认**。
- 用户说“确认”“动手吧”“按方案做”或等价表达才视为确认；只提出需求但尚未确认方案时，AI 只能给出分析与建议。
- 改动完成后按项目流程验证；SPTurbo 代码改动还必须打包并部署到 ImageJ `plugins` 目录。打包、部署、自动启动、启动标签推断与过期 JAR 清理的正文见 `README.md`「构建与部署（标准方法）」及其子小节，本文不重复。
- 理由：先回答能保证 AI 理解意图，先讨论能暴露设计分歧，先确认能避免 AI 把未确认的解释当成用户指令；这比事后回滚更可靠。

> **仅把约定写进本文件，新开的 AI 对话并不会自动看见并遵守。** 要让约定跨会话生效，必须借助“自动加载”机制：

1. **README 强制链式指针（低摩擦、推荐）**：`README.md` 顶部已写明“读完 README 后必须立即继续读 `VERIFICATION.md`，不得仅凭 README 开工”。
   因此新对话只要说“**读 README.md**”，AI 会被文字指令链式加载本文件。
2. **工作区规则（最可靠）**：在 CodeBuddy 中把“改动 `com.spturbo.*` 前必须先阅读并遵守 `VERIFICATION.md`”设为规则，规则在会话开始时自动加载。
3. **本文件自述约束**：任何 AI 会话 / 开发者在开始改动前，应先阅读本文件并遵守其分层、强制项与领域规则。

**标准开场白（未配置 workspace rule 时，每次新对话照抄）**：

> 读 README.md 和 VERIFICATION.md；先回答问题、讨论清楚后再动手，任何改动前必须得到我的明确确认。今后改动 com.spturbo.* 必须遵守里面的验证约定（模型 / IO 核心须有合成数据单测、领域规则不可违背、改完 mvn test 必须过）。

**生效检查**：新会话启动后，若对方未主动提及 `VERIFICATION.md` / 验证分层，或没先读本文就动手，应提醒其先读 README 与本文，再开工。

---

## 9. 旧代码存量

本规范为**向前约束**：适用于今后所有新改动，不强制回溯为现有全部类补测试。
但凡旧代码被**改动**或**出现 bug**，须顺带补上对应的合成数据测试（尤其是 `com.spturbo.model` 这类领域真相高风险区）。

---

## 10. 后续增强层：Kalman / HMM

Tracking V1 的范围已固化为：**NN / Hungarian/LAP + max displacement + gap closing + min track length**。
Kalman Filter 与 HMM **不属于 V1**，保留为后续增强层；不得在未完成本节要求前静默启用。

**加入 Kalman 前必须：**

- 明确运动预测模型、过程噪声 \(Q\)、观测噪声 \(R\) 和 gate 策略；
- 为 Directed / Confined 等有明确运动规律的模型补充合成数据测试；
- 与 V1 baseline 做 RMSE、identity switch、轨迹碎片数对比；
- 保持 Hungarian/LAP 作为分配内核，不把 Kalman 写成不受约束的独立 tracker。

**加入 HMM / Viterbi 前必须：**

- 明确状态集合（如 on/off、free/bound、diffusive/directed）、转移矩阵和发射概率；
- blinking 率、状态切换率等领域参数必须由人确认，不得由 AI 凭空设定；
- 与模拟真值状态做一致性测试；
- 保留 V1 baseline 作为对照，避免状态模型错误时无法定位回归来源。

**架构约束：**

- Kalman / HMM 应作为 `TrackingProcessor` 之上的可选增强层，V1 linker 与输出 CSV 格式保持稳定；
- 任何增强层都必须先在 `VERIFICATION.md` 登记领域规则和测试要求，再进入实现。
