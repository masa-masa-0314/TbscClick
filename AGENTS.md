# AGENTS.md — TbscClick (1.12.2 Fork) 接手与开发指南

本文档面向后续接手本仓库的 AI Agent 或开发者，说明 `TbscClick` `1.12.2` 分支的构建环境、代码架构、状态机优先级、配置项规范及已解决的关键边界问题。

---

## 1. 仓库与分支信息

- **上游仓库**：`https://github.com/Tbsc/TbscClick.git`（`upstream`）
- **当前 Fork**：`https://github.com/masa-masa-0314/TbscClick.git`（`origin`）
- **当前开发分支**：`1.12.2`
- **Mod 元数据**：
  - `modid`: `tbscclick`
  - `version`: `2.4.0`
  - `Minecraft`: `1.12.2`
  - `Forge`: `1.12.2-14.23.5.2855`（Mappings: `snapshot_20171003-1.12`）
  - 纯客户端 Mod（`clientSideOnly = true`），不可放入独立服务端。

---

## 2. 构建与测试环境（必读）

1. **JDK 版本要求**：ForgeGradle 3 + Gradle 4.10.3 **必须使用 JDK 8**（例如 `/usr/lib/jvm/java-8-openjdk-amd64`），使用 JDK 11/17/21 会直接报错。
2. **代理设置**：Java/Gradle 不会自动读取环境变量 `http_proxy`/`https_proxy`，若当前环境需走本地代理，请通过 `GRADLE_OPTS` 显式传递：
   ```bash
   JAVA_HOME=/usr/lib/jvm/java-8-openjdk-amd64 \
   GRADLE_OPTS="-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=10808 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=10808" \
   ./gradlew build --no-daemon
   ```
3. **构建产物**：
   - `./gradlew build` 会自动触发 `:reobfJar`，输出已重映射为 SRG 生产环境名称的 Jar：
     `build/libs/TbscClick-2.4.0.jar`
   - `build.gradle` 已将失效的 `files.minecraftforge.net/maven` 与 `jcenter()` 替换为 `https://maven.minecraftforge.net/` 与 `mavenCentral()`。
4. **纯逻辑离线验证**：
   - `Compat`（抖动、角度环绕、平滑轨迹、随机区间）和 `AutoAimHelper`（碰撞箱采样、角度计算）的静态方法可直接针对 `~/.gradle/caches/forge_gradle/minecraft_user_repo/net/minecraftforge/forge/1.12.2-14.23.5.2855_mapped_snapshot_20171003-1.12/forge-*.jar` 用 JDK 8 编译运行临时测试类验证。

---

## 3. 代码架构与文件职责

```
src/main/java/tbsc/clickmod/
├── IClick.java                    # 主类能力抽象接口
├── IKeyBind.java                  # 按键抽象接口
├── IRayTrace.java                 # 射线检测抽象接口（含 isLookingAtLivingEntity）
├── Compat.java                    # 核心 Tick 调度器、状态机、轨迹与抖动算法
└── impl/
    ├── TbscClick.java             # @Mod 入口、Forge 事件监听、Netty PosLook 监听、Config 读写
    ├── AutoAimHelper.java         # 怪物索敌、半砖/缝隙视线判定、碰撞箱中环下半身采样、平滑转向
    ├── RayTrace.java              # 1.12.2 RayTraceResult 封装（含 null 安全防护）
    ├── KeyBind.java               # KeyBinding 封装
    ├── TbscGuiFactory.java        # IModGuiFactory 入口，返回自定义 TbscConfigScreen
    └── TbscConfigScreen.java      # 自定义分页配置界面（滚动裁剪 + 滑块 + 精确数值框 + Tooltip）
```

---

## 4. 核心状态机与优先级设计（修改前必读）

`Compat.onTick()` 在每个客户端 Tick 按以下优先级运行，修改任何模块时**务必保持这些不变量**：

1. **GUI 暂停与随机恢复延迟**
   - 当 `pauseAutoAttackInGui = true` 且 `!mod.isInGame()` 时，暂停自动左键与智能攻击；关闭 GUI 后等待 `[guiResumeMinDelayMs, guiResumeMaxDelayMs]` 随机毫秒数才恢复。
   - **打开 GUI 时严禁触发自动进食**；若正在自动进食期间打开 GUI，必须立刻释放右键（`setHoldButton(useKey, false)`）。
2. **低血量自动吃副手食物 > 自动攻击 & 自动瞄准**
   - 仅在自动左键或智能攻击开启、处于游戏画面内（`inGame`）、未处于手动持续右键（`!holdingRightButton`）、`health <= autoEatHealthThreshold` 且副手为可食用食物（普通食物需饥饿值未满，金苹果可随时吃）时触发。
   - 进食期间（`autoEating || (pauseAttackWhileEating && isPlayerUsingItem())`）**暂停自动左键、智能攻击与自动瞄准**，防止挥剑打断进食或乱甩视角。
3. **攻击判定与频率抖动**
   - **普通自动左键/右键**：使用对称三角分布随机抖动 `nextCooldownTicks(clickTickInterval, clickJitterMaxTicks, rnd)`。
   - **智能攻击（Smart Attack）**：
     - 当 `smartAttackRequireLivingEntity = true` 时，必须 `isEntityTrace() && isLookingAtLivingEntity()` 才允许攻击，瞄准空气/方块/掉落物时不空挥。
     - 武器冷却满 `1.0F` 后，再随机等待 `0..smartAttackJitterTicks` Tick 才挥剑。
4. **视角控制优先级（从高到低，严禁互相抢视角）**
   1. **服务器强行调视角回正（`pendingServerRestore`）**：
      - `TbscClick.onClientConnected` 在 Netty pipeline 中监听 `SPacketPlayerPosLook` 并调用 `compat.onServerPosLook()`。
      - 当角度变化 `>= serverViewRestoreThresholdDeg` 时，先记录当前服务器角度为 `lastAppliedYaw/Pitch`（防止被误判为玩家手动移动鼠标），随机等待 `[serverViewRestoreMinDelayMs, serverViewRestoreMaxDelayMs]`（默认 1–3 秒）。
      - 若等待期间玩家手动移动鼠标，立即取消回正并跟随玩家新视角。
      - 回正目标不是精确的 `(anchorYaw, anchorPitch)`，而是由 `sampleImpreciseTarget()` 在 `serverViewRestoreOffsetDeg`（默认 `1.5°`）内采样一个带细微误差的目标点，再用 `stepHumanRestore()`（Smoothstep S 曲线 + 正弦弧度 + 微小噪声，按 Yaw 360° 最短路径）平滑转回；回正结束后更新 `anchorYaw/anchorPitch` 并交由 AutoAim 微调。
   2. **玩家手动移动鼠标让位（`hasManualLookChange`）**：
      - 若当前视角与上一次脚本写入的 `lastAppliedYaw/Pitch` 偏差 `> 0.05°`，视为玩家手动转头：立即更新 `anchorYaw/Pitch` 为当前视角并重置 `autoAim` 与 `viewJitterCooldown`，**绝不把玩家拉回旧锚点**。
   3. **自动瞄准怪物（`AutoAimHelper.tickAutoAim`）**：
      - 只要准星当前已经落在有效存活目标上，立刻重置 `noTargetSinceMs` 并**不搜索、不移动视角**。
      - 若当前锁定的目标仍然存活有效（只是准星轻微滑出或目标走动），直接平滑跟上，**不重新等待 `autoAimSearchDelayMs`**。
      - 只有当前目标死亡/消失/超出范围后，才等待 `autoAimSearchDelayMs ± 25%` 后再索敌；未找到目标时每 `200ms` 复查一次。
      - **视线判定（`hasLineOfSight`）**：原版 `canEntityBeSeen()` 只检测眼对眼，在刷怪塔半砖/活板门/楼梯杀怪口（只露腿部）会返回 `false`。因此必须同时对怪物碰撞箱下半身（`0.28h`）与躯干（`0.50h`）做 `world.rayTraceBlocks(..., false, true, false)` 检测。
      - **落点分布（`sampleOffsetFractions`）**：水平方向按极坐标中环 `[0.35*f, 0.80*f]` 采样（不锁正中心，也不贴边缘角落），垂直方向在怪物**下半身 `[0.18, 0.42]`** 采样，每 25–60 Tick 重新采样一次。
   4. **有界视角微抖动（`stepView`）**：
      - 仅当 `AutoAim` 本 Tick 未移动视角时运行；按 `viewJitterIntervalTicks ± 25%` 周期与 `viewJitterChance` 概率执行，并受 `[anchor - maxDrift, anchor + maxDrift]` 均值回归约束。

---

## 5. 全量配置项清单（`config/tbscclick.cfg` & 游戏内 UI）

> 若新增或修改配置项，需**同时更新** `TbscClick.java`（字段、默认值、`processConfig()`、getter）与 `TbscConfigScreen.java`（`initEntries()`）。

### Tab 0：点击与频率
| 配置键 | 类型 | 默认值 | 范围 | 说明 |
| --- | --- | --- | --- | --- |
| `minTicksBetweenClicks` | int | `1` | `1–200`（cfg 上限 `9999999`） | N 键切换的最小 Tick 间隔 |
| `maxTicksBetweenClicks` | int | `10` | `1–200`（cfg 上限 `9999999`） | N 键切换的最大 Tick 间隔 |
| `ticksStepBetweenClicks` | int | `1` | `1–20`（cfg 上限 `9999999`） | N 键每次步进 Tick 数 |
| `clickJitterMaxTicks` | int | `2` | `0–40`（cfg 上限 `100`） | 自动左/右键对称随机抖动（±Tick） |
| `smartAttackJitterTicks` | int | `4` | `0–40`（cfg 上限 `100`） | 智能攻击满冷却后额外随机等待 `0..N` Tick |
| `smartAttackRequireLivingEntity` | boolean | `true` | — | 智能攻击仅在瞄准存活生物时挥剑 |
| `pauseAttackWhileEating` | boolean | `true` | — | 进食/使用物品时暂停攻击与自动瞄准 |
| `autoEatLowHealth` | boolean | `true` | — | 低血量自动吃副手食物 |
| `autoEatHealthThreshold` | double | `12.0` | `1.0–20.0` | 触发自动进食的血量阈值（半心，12=6 颗心） |
| `autoEatLowHunger` | boolean | `true` | — | 低饥饿值自动吃副手食物（GUI/攻击时不吃） |
| `autoEatHungerThreshold` | int | `14` | `1–20` | 触发自动进食的饥饿值阈值（14=7 格鸡腿） |
| `eatResumeMinDelayMs` | int | `500` | `0–5000`（cfg 上限 `10000`） | 进食/使用物品结束后恢复攻击的最小延迟（ms） |
| `eatResumeMaxDelayMs` | int | `1000` | `0–5000`（cfg 上限 `10000`） | 进食/使用物品结束后恢复攻击的最大延迟（ms） |

### Tab 1：视角微抖动
| 配置键 | 类型 | 默认值 | 范围 | 说明 |
| --- | --- | --- | --- | --- |
| `enableViewJitter` | boolean | `true` | — | 是否启用有界视角微抖动 |
| `viewJitterChance` | double | `0.35` | `0.0–1.0` | 每次检查触发微抖动的概率 |
| `viewJitterIntervalTicks` | int | `40` | `5–200`（cfg 上限 `1200`） | 检查周期（Tick，带 ±25% 随机） |
| `viewJitterMaxYawDeg` | double | `0.6` | `0.0–10.0`（cfg 上限 `15.0`） | 相对锚点最大 Yaw 偏移（度） |
| `viewJitterMaxPitchDeg` | double | `0.4` | `0.0–10.0`（cfg 上限 `15.0`） | 相对锚点最大 Pitch 偏移（度） |
| `viewJitterStepDeg` | double | `0.18` | `0.01–2.0`（cfg 上限 `5.0`） | 单步最大微调角度（度） |

### Tab 2：自动瞄准
| 配置键 | 类型 | 默认值 | 范围 | 说明 |
| --- | --- | --- | --- | --- |
| `enableAutoAim` | boolean | `true` | — | 是否启用自动瞄准怪物 |
| `autoAimRange` | double | `4.5` | `1.0–6.0` | 索敌最大距离（格） |
| `autoAimFovDeg` | double | `90.0` | `10.0–360.0` | 索敌视野角度（度） |
| `autoAimDurationTicks` | int | `8` | `2–30`（cfg 上限 `40`） | 平滑转向目标的基础耗时（Tick） |
| `autoAimSearchDelayMs` | int | `1200` | `0–10000` | 失去目标且空靶超过该时间才搜寻新怪物（±25%） |
| `autoAimOffsetFactor` | double | `0.28` | `0.0–0.40` | 碰撞箱中环极坐标偏移幅度 |
| `autoAimMinPitchDeg` | double | `-35.0` | `-90.0–90.0` | 最小俯仰角（负值抬头，防止越瞄越高） |
| `autoAimMaxPitchDeg` | double | `45.0` | `-90.0–90.0` | 最大俯仰角（正值低头，限制低头上限） |
| `autoAimHostileOnly` | boolean | `true` | — | 仅索敌敌对生物（`IMob`） |
| `autoAimIgnoreWalls` | boolean | `false` | — | 是否穿墙索敌 |

### Tab 3：GUI 与防拉回
| 配置键 | 类型 | 默认值 | 范围 | 说明 |
| --- | --- | --- | --- | --- |
| `pauseAutoAttackInGui` | boolean | `true` | — | 打开 GUI 时暂停自动左键和智能攻击 |
| `guiResumeMinDelayMs` | int | `800` | `0–5000`（cfg 上限 `10000`） | 关闭 GUI 后最小恢复延迟（ms） |
| `guiResumeMaxDelayMs` | int | `1500` | `0–5000`（cfg 上限 `10000`） | 关闭 GUI 后最大恢复延迟（ms） |
| `restoreServerView` | boolean | `true` | — | 服务器强行旋转视角后自动平滑回正 |
| `serverViewRestoreMinDelayMs` | int | `1000` | `0–5000`（cfg 上限 `10000`） | 回正前最小反应延迟（ms） |
| `serverViewRestoreMaxDelayMs` | int | `3000` | `0–5000`（cfg 上限 `10000`） | 回正前最大反应延迟（ms） |
| `serverViewRestoreThresholdDeg` | double | `1.5` | `0.0–45.0`（cfg 上限 `90.0`） | 触发回正的角度阈值（度） |
| `serverViewRestoreDurationTicks` | int | `10` | `1–40`（cfg 上限 `60`） | 回正平滑轨迹基础耗时（Tick） |
| `serverViewRestoreOffsetDeg` | double | `1.5` | `0.0–10.0` | 回正时的细微随机误差（度） |

---

## 6. 自定义配置界面注意事项（`TbscConfigScreen.java`）

- 界面零外部依赖，使用 `GL11.glScissor`（配合 `ScaledResolution.getScaleFactor()`）做视口裁剪，支持滚轮与右侧滚动条拖动。
- 每个数值行右侧同时包含**可拖动滑块**和 **`GuiTextField` 精确数值输入框**；点击 `保存并返回` 时会先执行 `commitAllTextFields()`，再写入 `TbscClick.config` 并调用 `TbscClick.INSTANCE.processConfig()` 立即热生效。
- 注意 `TbscClick.config.get(..., def)` 的默认值是旧配置不存在时的回退值，若用户本地已有 `config/tbscclick.cfg`，修改代码默认值后老配置文件仍保留旧值，需在 UI 点 `重置当前页` 或手动修改。
