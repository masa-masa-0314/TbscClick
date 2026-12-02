# TbscClick (1.12.2 Enhanced Fork)

基于 [Tbsc/TbscClick](https://github.com/Tbsc/TbscClick) `1.12.2` 分支定制增强的纯客户端 Forge 自动攻击模组。

## 主要增强功能
- **随机点击频率抖动**：支持普通连点对称随机抖动（`clickJitterMaxTicks`）与智能攻击满冷却随机延迟（`smartAttackJitterTicks`）。
- **智能攻击生物过滤**：默认仅在准星瞄准存活生物时挥剑，避免空挥。
- **低血量自动吃副手食物**：血量低于阈值且副手有食物时自动暂停攻击与瞄准并进食（打开 GUI 时不进食）。
- **拟人化自动瞄准怪物**：仅在失去目标超过一定时间（`autoAimSearchDelayMs`）后搜寻新目标，支持刷怪塔半砖/缝隙视线判定、碰撞箱中环下半身随机落点与平滑 S 曲线转向。
- **有界视角微抖动 & 服务器调视角回正**：不锁定玩家手动鼠标移动；检测到服务端 `SPacketPlayerPosLook` 调视角后，延迟 1–3 秒带细微偏差平滑回正。
- **GUI 暂停与随机延迟恢复**：打开背包/箱子/菜单时自动暂停，关闭后随机延迟恢复。
- **现代分页配置界面**：在 **Mods → TbscClick → Config** 中提供 4 个分类标签页、可滚动作视口、滑块 + 精确数值输入框及中文提示（零外部前置依赖）。

## 构建说明
需要 **JDK 8**：
```bash
JAVA_HOME=/usr/lib/jvm/java-8-openjdk-amd64 ./gradlew build --no-daemon
```
产物位于 `build/libs/TbscClick-2.4.0.jar`。

> 开发者或 AI Agent 接手请先阅读 [AGENTS.md](AGENTS.md)。
