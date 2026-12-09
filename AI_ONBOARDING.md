# AI 上手说明（SPTurbo）

> 本文只记录**从代码里读不出来**的内容：产品意图、决策历史、故意不做的范围、当前缺口与待确认项。
> 实现细节看源码与测试，规则正文看 `VERIFICATION.md`。本文不替代那两份文件。

## 1. 这个插件是做什么的

SPTurbo 是 ImageJ 1.x 的单粒子追踪（SPT）工作台，菜单入口 `Plugins > SPTurbo`，代码入口 `com.spturbo.SPTurbo_`。
它把一条完整实验链路放进一个 `JTabbedPane`：**Simulated Data → Denoise → Detection → Tracking → Analysis**。
前四个面板已可用，**Analysis 目前只是占位面板**。

它的核心不是“跑一次看结果”，而是建立一套**可控数据 → 分层量化 → 误差归因 → 真实校准 → 自动回归**的闭环：
所有模拟参数可固定 seed 复现，每一步输出都写带 `#` 参数头的 CSV，评估结果写 `<base>-evaluation.csv`，
并用固定种子的基准集做回归。

## 2. 新 AI 对话的阅读顺序

1. `README.md`：目录结构、命名/单位约定、架构、部署流程。**它的第一行强制链式指向 `VERIFICATION.md`**。
2. `VERIFICATION.md`：规则正文。重点关注 §3 固化领域规则、§4 人工验收、§8 自动加载、§10 Kalman/HMM 边界。
3. 本文：意图、历史、缺口、待你确认项。
4. 按改动范围读测试：`src/test/java/com/spturbo/{model,api,service,evaluation,benchmark,gui}/`。
   测试是“规则被写成断言”的地方，比实现代码更能说明哪些行为是故意的。
5. 最后才读具体实现。不要反过来：先读实现容易把现状误认成设计。

## 3. 用户工作流（数据怎么流动）

- **Simulated Data**：用户显式选 `Output Directory`，设置 seed 与物理参数，`SIMULATE` 生成
  `sim_<runId>_data.tif` 和 `sim_<runId>_groundtruth.csv`。同一 seed 必须逐字节复现。
- **Denoise**：用户用面板内 `Select File...` 显式选 TIFF，输出 `<base>-denoised.tif`。
- **Detection**：显式选输入图像，输出 `<base>-detection.csv`，并在图像副本上叠加黄色圆圈。
- **Tracking**：显式选 detection CSV，输出 `<base>-tracks.csv` / `<base>-metrics.csv`；
  `Show Tracks` 从该 CSV 推导轨迹，在 TIFF 副本上叠加彩色尾迹。
- **Working Set** 只显示状态；`Use ... Output` 必须由用户显式点击，插件启动时不读取活动图像。
- 所有长任务走 `TaskRunner`（`SwingWorker`），日志进底部 `LogPanel`；逐帧进度格式固定为 `frame N of M`。

下游文件名以输入 base 为基准加后缀，不层层累积。GUI 细节不在本文重复，见 `README.md` 与 `VERIFICATION.md`。

## 4. 已固化的决策与“不要做”清单

| 主题 | 结论 | 原因 / 出处 |
|---|---|---|
| 输入来源 | Denoise / Detection 不读 ImageJ 活动图像，必须面板内显式选文件；插件启动不自动读图 | `VERIFICATION.md` §6 案例复盘：早期自动读活动图像导致耦合，已视为破坏约定 |
| 单位 | GUI 用 µm，配置边界乘 1000 转内部 nm；CSV 保留 `*_nm` 且同时记录 µm 注释用 ASCII `um` | 历史兼容 + 非 UTF-8 环境乱码 |
| GUI 文本 | 所有用户可见文本必须英文；中文只允许在注释和文档 | 固化规则 |
| GUI 布局 | 主窗口默认 1100×800，主要按钮必须免拉伸可达；`GuiLayoutTest` 做结构自检 | 固化规则 |
| 进度/日志 | 禁止百分比；`TaskRunner` 不打通用起止日志；错误格式 `ERROR: <模块>: <原因>` | 固化规则 |
| Tracking V1 | 只允许 NN / Hungarian(LAP) + max displacement + gap closing + min track length | `VERIFICATION.md` §10；Kalman / HMM 明确不属于 V1 |
| Kalman / HMM | 加入前必须先更新 `VERIFICATION.md`、补合成数据测试、与 V1 baseline 做 RMSE / identity switch 对比 | 固化规则，不得静默启用 |
| Analysis / P2 | Analysis 占位；Kalman linker、HMM/Viterbi、更完整评估、Analysis 面板均未实现 | README「后续规划（P2）」 |
| Phase 4 分级 | L0–L3 是**数据集难度**，与 `ErrorAttribution` 的 L0/L1/L2 **消融层不是同一概念** | 历史上同名易混淆 |
| 留出集 | `holdout=true` 场景只用于最终验收，**不得用于调参** | 防过拟合模拟器 |
| 门槛 | `BenchmarkThresholds` 的 L0–L3 是工程回归基线，不是物理真相 | PSF/SNR/密度/运动速度必须由人确认 |
| 真实校准 | `RealDataCalibrator` 只有 API，**没有 GUI 入口，也不会自动落盘**；结果只是模拟器参数起点 | Phase 4 实现范围 |
| seed 可复现 | `SimulationConfig.seed` → `SimulationEngine` 单一 `Random` → 同 seed 的 GT CSV 逐字节一致 | 所有量化对比的地基 |

## 5. 当前已知缺口与待你确认

- **Analysis 面板仍是占位**，P2 尚未实现。
- **身份互换率偏高**：L1_holdout 0.80、L2_crowded 0.667、L2_holdout 0.60、L3_holdout 0.571。
  它们在暂定门槛内，但按 `VERIFICATION.md` §4 必须由你用真实运动速度确认是否可接受。
- **真实数据校准没有 GUI 入口**：想在 ImageJ 里点按钮校准、写 CSV、回填参数，需要另外补面板与日志。
- `GroundTruthCsv` 按列名读取，旧窄列文件缺 `visible` 时按不可见处理；目前**没有专门的旧 8 列格式测试**。
- 真实 SPT 图像的人工抽检（`VERIFICATION.md` §4 六项）无法自动化，仍需你确认。

## 6. 路线图与跨仓库资料（容易漏）

Phase 0–4 的五阶段计划和讨论过程**不在本仓库**，在：

- `C:\Users\hual\linhua_ai\工作_仿真数据迭代_SPTurbo.md`（Phase 0 可复现地基 → Phase 4 基准集，思考记录型）
- `C:\Users\hual\linhua_ai\03_INDEX.md`（索引）

这次实施 Phase 4 时，README / VERIFICATION 里都没有 Phase 4 的定义，就是靠这份外部文档找到范围的。
如果新 AI 只挂在 `spt` 工作区，会看不到它——这是本文存在的主要原因之一。

## 7. 基线、快照与部署约定

- 能力矩阵登记版本：`1.7.0-phase4`，见 `src/test/resources/benchmarks/capability-matrix.csv`。
- 有意改算法后，重新生成黄金数据 / 快照 / 矩阵：

  ```powershell
  mvn -q exec:java '-Dexec.mainClass=com.spturbo.benchmark.BenchmarkArtifacts' '-Dexec.args=all'
  ```

  **PowerShell 下这两个 `-D` 参数必须加引号**，否则 Maven 会把参数误判为 lifecycle phase。
- 一键基准回归：`run-benchmarks.bat`（或 `run-benchmarks.sh`）。
  黄金真值必须逐字节一致，指标相对快照偏差不超过 `1e-4`。
- 改动 `com.spturbo.*` 后：`mvn test` / `mvn clean package` 必须通过、静态检查 0 error，
  然后确认 ImageJ 未运行，覆盖复制到 `C:\Users\hual\ij154-win-java8\ImageJ\plugins\`，
  并核对 JAR 大小 / 时间戳 / SHA256 已更新。
- 更新快照、门槛或基线版本必须在提交/记录中写明理由；不得为了让测试变绿而静默改断言。

## 8. 让本文真正生效

`VERIFICATION.md` §8 已指出：**文件不会自己被读**。光有本文不够，建议在 CodeBuddy 里配置 workspace rule：

> 改动 `com.spturbo.*` 前，先读 `README.md`、`VERIFICATION.md` 与 `AI_ONBOARDING.md`，遵守其中的验证约定与领域规则。

没有这条规则时，新对话仍可能只凭代码现状开工，从而违背已固化的约定。
