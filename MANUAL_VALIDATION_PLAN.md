# SPTurbo Phase 4 后验证计划

> 目的：在机器回归通过之后，补上 `VERIFICATION.md` §3/§4 要求的人工确认与真实数据抽检。
> 本文件是执行清单，不替代 `README.md` / `VERIFICATION.md` / `AI_ONBOARDING.md`。
> 生成日期：2026-12-10。

## 0. 总原则

- L0–L3 是**合成基准难度分级**，不是真实数据校准；逐字节一致性和指标快照由机器保证。
- 人工要确认的是：合成设定是否符合你的真实实验，以及真实图像栈上的算法行为是否可信。
- 任何“结论 / 确认人”留空的项目都表示**尚未完成**，不能视为验收通过。

---

## 1. 机械回归（已完成）

- 命令（PowerShell，`-D` 参数必须加引号）：
  ```powershell
  Set-Location -LiteralPath 'c:/Users/hual/spt'; mvn test '-Dtest=BenchmarkRegressionTest,BenchmarkHoldoutTest'
  ```
- 最近执行时间：2026-12-11 10:04 +08:00（拖放改动后，含基准回归的完整套件）
- 结果：`BenchmarkRegressionTest` / `BenchmarkHoldoutTest` 均通过；显式执行
  `mvn test "-Dtest=BenchmarkRegressionTest,BenchmarkHoldoutTest"` → `Tests run: 2, Failures: 0, Errors: 0`。
  完整套件 `mvn test` → `Tests run: 180, Failures: 0, Errors: 0`，`BUILD SUCCESS`；新增
  `SourcePanelDropTest` 6 项全部通过。
- 打包部署：`mvn clean package` 生成 `SPTurbo_v20261211.jar`，已覆盖复制到
  `C:\Users\hual\ij154-win-java8\ImageJ\plugins\`；部署前后均确认 ImageJ 未运行，
  JAR 大小 `19,802,813`、时间戳 `2026-12-11 10:04:34` 与源文件一致；
  SHA256 与源文件一致：`62DA94DC30BC906B51EC372B1F58782A65727A8114BA7029F36F1E7A323AFF08`。
- 结论：黄金真值、回归快照、能力矩阵与最新场景代码一致，L0–L3 全部 `2/2` 通过，
  **实现层无回归**。
- 注意：此前 14:28:42 的 20 帧基线（L0_ideal 为 STATIONARY）已被本次重生成取代；
  L0_ideal 改 BROWNIAN 后曾出现 completeness 0.63 未过门槛，已通过仅调整该场景
  `maxDisplacement 3.0→8.0` 解决并记入 §2。此结果仍不能证明模拟参数符合真实实验，见步骤 2、3。

---

## 2. L0–L3 领域设定确认（待你逐项填写）

依据：`src/test/resources/benchmarks/scenarios.csv`、`capability-matrix.csv`、
`regression-snapshot.csv`。请对每个场景回答：
“PSF / SNR / 粒子密度 / 运动速度是否落在我的真实实验范围内？”

**2026-12-10 基线变更记录**：按人工确认，所有场景分辨率由 40/48 px 改为 **256×256**，
粒子数适度增加（保持各难度语义）。已修改 `BenchmarkCatalog`，重生成黄金真值、回归快照、
能力矩阵并重跑回归。原 40/48 px 下的指标记录保留在 `AI_ONBOARDING.md` §9.3.3 作为历史。

**2026-12-10 第二次变更**：按人工确认，全部场景帧数统一为 **20 帧**；粒子数统一为
L0=5、L1=10、L2=20、L3=15。已重生成全部基准产物并重跑回归。

**2026-12-10 第三次变更**：按人工确认，`L0_ideal` 的运动模型由 `STATIONARY` 改为
`BROWNIAN`；为保持 L0 门槛通过，仅该场景的 `maxDisplacement` 由 3.0 调整为 8.0
（`maxGap=0`、`minTrackLength=2` 不变），其他场景不变。已重生成并重跑回归。

**表 1：L0–L3 领域设定确认**

| 场景 | 级别 | 关键设定（来自 scenarios.csv） | 新基线风险指标 | 你的结论（符合 / 不符合 / 不适用） | 说明与真实实验对应值 | 确认人 | 日期 |
|---|---|---|---|---|---|---|---|
| L0_ideal | L0 | 256×256, 20帧, 5粒子, SNR 20, BROWNIAN, seed 41001 | 身份互换 0.000, precision 1.000, completeness 0.920 |  |  |  |  |
| L0_holdout | L0 | 256×256, 20帧, 5粒子, SNR 18, STATIONARY, seed 41002 | 身份互换 0.000, precision 1.000 |  |  |  |  |
| L1_moderate | L1 | 256×256, 20帧, 10粒子, SNR 8, 背景 20, 亮度 0.8–1.2, BROWNIAN+DIRECTED, seed 42001 | 身份互换 0.100, precision 0.734 |  |  |  |  |
| L1_holdout | L1 | 256×256, 20帧, 10粒子, SNR 9, 背景 25, 亮度 0.8–1.2, BROWNIAN+CONFINED, seed 42002 | 身份互换 0.000, precision 0.769 |  |  |  |  |
| L2_crowded | L2 | 256×256, 20帧, 20粒子, SNR 7, 背景 40, 亮度 0.4–2.0, BROWNIAN+BLINKING+MULTISTATE, seed 43001 | 身份互换 0.100, precision 0.705 |  |  |  |  |
| L2_holdout | L2 | 256×256, 20帧, 20粒子, SNR 7.5, 背景 35, 亮度 0.5–1.8, BROWNIAN+BLINKING+CTRW, seed 43002 | 身份互换 0.000, precision 0.557 |  |  |  |  |
| L3_low_snr | L3 | 256×256, 20帧, 15粒子, SNR 3.5, 背景 150, drift 0.15/0.10, 亮度 0.5–1.6, BROWNIAN+BLINKING, seed 44001 | 身份互换 0.067, precision 0.410 |  |  |  |  |
| L3_holdout | L3 | 256×256, 20帧, 15粒子, SNR 3.8, 背景 140, drift 0.20/0.05, 亮度 0.6–1.5, BROWNIAN+DIRECTED, seed 44002 | 身份互换 0.067, precision 0.496 |  |  |  |  |

重点拍板项：

1. **身份互换率**：本基线下最高为 L1_moderate 0.100、L2_crowded 0.100，
   L3 两场景均为 0.067；均低于旧基线（最高 0.80），但仍需按 `VERIFICATION.md` §4
   用**真实运动速度**判断是否可接受。
2. **检测 precision 下降**：L1/L2/L3 的 precision 为 0.410–0.769；虽仍在工程门槛内，
   但需确认误检率对真实实验是否可接受。
3. **留出集用途**：`holdout=true` 场景只用于最终验收，**不得用于调参**；调参只能在 tuning 场景上进行。
4. **门槛性质**：`capability-matrix.csv` 中的 L0–L3 阈值是工程回归基线，不是物理真相；
   修改门槛必须在矩阵中写明理由。

---

## 3. 真实 SPT 图像栈抽检（待执行）

按 `VERIFICATION.md` §4 六项逐条记录。每次抽检保存为与本计划同目录的独立记录，
并与对应模块 `Export XLSX Report` 导出的 `<base>-denoise-report.xlsx` /
`<base>-detection-report.xlsx` / `<base>-tracking-report.xlsx` 并列存放。Detection / Tracking 成功后会自动显示结果叠加；若关闭后需要复查，可用 `Show Overlay` / `Show Tracks` 重新显示，自动叠加失败以 `LogPanel` 警告为准。

### 3.1 元数据

- 图像栈名称：
- 采集日期：
- 使用的校准 CSV（`<base>-calibration.csv`）：
- Denoise 参数：
- Detection 参数：
- Tracking 参数（linker / maxDisplacement / maxGap / minTrackLength）：
- 抽检人：
- 抽检日期：

### 3.2 六项人工检查

**表 2：真实 SPT 图像栈六项人工检查**

| # | 检查项 | 结论（通过 / 不通过 / 不适用） | 证据（帧号、截图路径、备注） |
|---|---|---|---|
| 1 | Denoise 前后粒子中心是否发生系统性偏移 |  |  |
| 2 | 弱粒子是否被抹掉、噪声点是否被误增强为粒子 |  |  |
| 3 | 粒子数 / 亮度是否保持可定量 |  |  |
| 4 | Detection 是否系统性漏检 / 误检；NMS 半径是否合并相邻真实粒子 |  |  |
| 5 | Tracking 结果的轨迹连续性是否符合预期 |  |  |
| 6 | max displacement / max gap 是否匹配真实运动速度；是否出现系统性身份互换或轨迹碎片化 |  |  |

### 3.3 校准说明

- `RealDataCalibrator.estimate(ImagePlus)` 只有 API，**没有 GUI 入口，也不会自动落盘**。
- 校准输出只是模拟器参数起点，**必须由人确认后**才能写入默认范围。
- 指标通过不等于人工抽检通过；六项任一不通过都要记录并回到步骤 4。

### 3.4 GUI 文件拖放入口抽检

单元测试覆盖 `TransferHandler` 与校验逻辑，但操作系统级拖放需人工在真实 ImageJ 中确认：

- 从文件管理器拖一个 TIFF 到 Denoise / Detection 的 `Input Image`，拖一个 `.csv` 到 Tracking 的 `Input CSV`；
  确认文件名显示、路径 tooltip、Working Set 状态与日志和 `Select ...` 按钮选择一致。
- 拖入 GT CSV 时确认仍输出 perfect-detection 消融警告。
- 拖入多个文件、目录、非 `.csv` 文件时确认被拒绝，原输入不变，日志为 `ERROR: <模块名>: <原因>`。
- 确认 ImageJ 主窗口没有抢先截获拖放事件。

结论（通过 / 不通过）：

抽检人 / 日期：

---

## 4. 发现不符合时的处理流程

1. 判断是**实现 bug** 还是**模拟器参数不符合真实实验**。
2. 实现 bug：按 `VERIFICATION.md` §2 补合成数据单测，修完跑 `mvn test` 与全套基准。
3. 参数不符：从真实图像重新估计 PSF sigma / 背景 / 噪声 / 亮度，反向校准模拟器。
4. 校准后若需更新黄金数据 / 快照 / 能力矩阵：
   ```powershell
   mvn -q exec:java '-Dexec.mainClass=com.spturbo.benchmark.BenchmarkArtifacts' '-Dexec.args=all'
   ```
   必须写明理由，不得为了让测试变绿而静默改断言或门槛。
5. 重跑步骤 1 的回归命令，确认无回归后再继续真实数据抽检。

---

## 5. 已知缺口（不属于 L0–L3 回归失败）

- Analysis 面板仍是占位，P2 尚未实现。
- 真实数据校准没有 GUI 入口；想在 ImageJ 里点按钮校准 / 写 CSV / 回填参数，需另补面板与日志。
- `GroundTruthCsv` 按列名读取，旧窄列文件缺 `visible` 时按不可见处理；目前没有专门的旧 8 列格式测试。
- Kalman / HMM 属于后续增强层，V1 仍只允许 NN / Hungarian(LAP) + max displacement + gap closing + min track length。

---

## 6. 完成判定

- [x] 步骤 1 机械回归通过（已达成）
- [ ] 步骤 2 八个场景的领域设定逐项确认并签字
- [ ] 步骤 3 至少一幅真实图像栈完成六项抽检并记录
- [ ] 步骤 3.4 GUI 文件拖放入口已在真实 ImageJ 中抽验
- [ ] 步骤 4 所有不符合项已处理并重新回归
- [ ] 抽检记录与指标文件并列保存

全部勾选后才能说“Phase 4 后验证完成”。
