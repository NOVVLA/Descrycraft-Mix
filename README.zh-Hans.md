# Descrycraft

![Minecraft](https://img.shields.io/badge/Minecraft-26.3-62b47a?style=flat-square)
![NeoForge](https://img.shields.io/badge/NeoForge-26.3.0.115-e8a33d?style=flat-square)

## 导航

- [README.md](README.md) — English
- [README.zh-Hans.md](README.zh-Hans.md) — 简体中文

针对 Minecraft 26.3 + NeoForge 的监视工具集 —— 可部署的远程摄像与模块化侦查无人机。此 README 以侦查无人机（参考实现）为主。

![无人机预览](docs/drone-preview.png)

侦查型使用青色灯光，自爆型使用红色灯光。

<p align="center">
  <img src="docs/drone-preview-blue.png" alt="巡航灯，青色" width="49%">
  <img src="docs/drone-preview-red.png" alt="冲刺与自爆，红色" width="49%">
</p>

## 快速概览

- **侦查无人机** — 可驾驶的远程相机，带链距约束（已发布）。
- **计划中** — 针孔摄像机、观看终端、运动传感器、追踪标签。
- **设计要点** — 统一的链距/信号模型、统一 HUD（"visor"）、模块化工作台、服务端权威、资产由 `tools/` 生成。

## 功能（无人机）

- 默认每名玩家最多部署 8 架无人机。
- 远程驾驶：第一人称相机，HUD 显示位置、距离、机体生命值与按键提示。
- 信号模型：画面随距离劣化；默认链距 64 方块，可通过信号模块扩展。
- 标记：锥形视野内且有直视的生物由服务端标记，客户端负责渲染。
- 模块：通过 Module Workbench 安装（Recon Boost、Container Marker、Alert Radar、Signal 等）。
- 电池：**没装电池就没有可用画面**——画面全糊、方向无法操控，模块也一律不生效。电量附着在物品上。
- 侦查型与自爆型分别合成，不能通过插件切换机型。
- 客户端视觉：信号模糊、HUD；着色器位于 `assets/descrycraft/shaders/`。

## 喷气飞行与广播控制

两种机体都可以在模块工作台安装广播控制模块或喷气模块。喷气模块的配方会消耗一个广播控制模块，成品自带广播能力。单独安装广播控制模块可以保留原有飞行方式。

装好电池并启用喷气模块后，右键直接沿视线投出并切换到第一人称。初始油门为 40%。用鼠标控制机头，按空格加油，按 Shift 收油，松手保持当前油门。降到零即可悬停。WASD、翻滚和云台自由观察在喷气飞行时停用。机体可以穿过树叶，撞到实体方块会损毁。

满油门可用 6000 游戏刻（正常约 5 分钟）。低油门按比例消耗耐久，悬停不耗喷气耐久，电池仍照常放电。耐久耗尽后喷气模块消失，超出剩余控制范围时自动召回。

广播控制半径为 1024 格。32 格内画面清晰，之后逐渐降低色深与刷新率，128 格起保持 256 色、每秒约 8 幅隔行画面。仪表和操控独立更新。

## 默认按键（可重绑定）

- 右键方块 — 在该面上部署无人机
- 右键空中 / G — 投掷无人机
- 潜行 + 右键无人机 — 收回无人机
- 潜行 + 右键（持电池）— 装/卸电池
- V — 链接 / 解除链接（进入/退出无人机视图）
- R — 召回无人机
- W A S D / 空格 / Shift — 飞行控制
- C — 翻滚（点按：一圈；长按：连续旋转）
- 侦查型安装光学云台后，按住左 Alt 自由观察，松开回正。滚轮切换 1×、2×、4×、8×。

按键可在 Options → Controls → Drones 中修改。

## 命令

- `/descrycraft doorinteract [true|false]` — 切换驾驶时是否能开门
- `/descrycraft dimension` — 显示记录的/当前维度及召回守护状态

## 模块（概要）

工作台直接读取背包和副手。用滚轮或左右箭头选择无人机，左键安装，右键拆下。同类配件优先使用耐久最高的一件。遥控器在地图上方显示机载模块，鼠标悬停可查看电池、模块开关和喷气耐久。

- **光学云台** — 改善侦查图传，支持独立观察和变焦
- **Recon Boost Module** — 扩大扫描锥与距离
- **Container Marker Module** — 标记附近容器
- **Alert Radar Module** — 在拥有者周围警告生物与玩家
- **Signal Module I / II** — 扩展链距（每级 +32）
- **跟随插件** — 无人驾驶时跟随玩家
- **Governor Removal Module** — 提高巡航上限

两种机型都自带插槽。手持无人机、另一只手不拿电池时，潜行右键打开改装界面。左键开关，右键拆回背包。信号 II 需要信号 I。详见[机型与飞行仪表](docs/flight-overhaul.md)。

## 飞控眼镜

装备到头部后画面变暗。驾驶时左侧显示当前侦察机的测绘图，退出驾驶后显示最近一架回传中的侦察机。高程测绘插件额外回传可见表面的位置，最多保留 5 秒。青色点低于视线，琥珀色点高于视线。玩家与采样点之间有墙也能看见这些点。已标记的生物会显示运动方向和最近 1.5 秒的轨迹。

合成时第一行放三张皮革，第二行依次放遮光玻璃、望远镜、遮光玻璃，第三行中间放红石粉。

侦察机先启用高程测绘插件，再装**高斯泼溅模块**。戴上飞控眼镜，保持镜头朝向同一表面，散点会逐渐连成伪彩轮廓，最多保留约 3 分钟。代价是无人机镜头仅近处保留彩色，4 格以外只剩三档灰度。详见[合成与扫描规则](docs/flight-overhaul.md#高斯泼溅模块)。

## 电池

- **Copper Battery** — 25%（约 2.5 分钟）
- **Graphite Battery** — 100%（约 10 分钟）
- 消耗速率：每 120 tick 消耗 1%（服务端计时）。将 `battery.drainRate` 设为 1 可恢复旧版续航。

电量保存在 ItemStack 上：部署、收回、被击落后都随物品返回。

## 网络与服务端权威

- 运动由客户端驱动，但服务端做校验（所有权、每 tick 步进上限、链距、碰撞检测）。
- 标记、容器扫描、门交互、冲锋攻击与伤害由服务端决定；客户端只发送意图请求，服务端决定结果并下发给拥有者。
- 模块行为与传感器结果由服务端生成并发送给相应玩家，客户端只负责渲染。

## 资源与生成

- 大部分模型与纹理由 `tools/` 下的 Python 脚本生成（仅使用标准库）。
- 着色器为手写文件，位于 `assets/descrycraft/shaders/`（post 链与 fragment 程序）。
- 常用脚本：
  - `tools/generate_drone_mesh.py` — 生成 OBJ/MTL 与清单
  - `tools/prepare_drone_model.py` — 把 Blender 导出的模型转成项目资产；见
    [`docs/model-pipeline.md`](docs/model-pipeline.md)
  - `tools/generate_textures.py` — 生成 PNG（实体纹理、图标、GUI）
  - `tools/verify_mesh.py`、`tools/verify_shaders.py` — 验证器
  - `tools/preview_*` — 离线渲染预览

修改着色器或模型后请运行验证脚本。

## 构建与开发

要求：JDK 25。

```bash
./gradlew build         # 生成 build/libs/Descrycraft-<version>.jar
./gradlew runClient     # 启动开发客户端
./gradlew runServer     # 启动开发服务端
```

资产流水线：

```bash
python tools/verify_mesh.py
python tools/verify_shaders.py
python tools/preview_mesh.py    # 生成 build/preview/drone-preview.png
```

模型与纹理更新：

```bash
python tools/prepare_drone_model.py <源目录> --install
python tools/generate_textures.py
```

## 项目结构（重要路径）

- `src/main/java/dev/descrycraft/descrycraft/`
  - `entity/` — `ReconDroneEntity`、`DroneControlState`
  - `client/` — `DroneController`、`DroneHud`、`DroneSignal`、渲染与事件
  - `item/` — `ReconDroneItem`、`DroneModuleItem`、`BatteryItem`
  - `block/`、`menu/`、`network/`、`command/`、`server/`、`registry/`
- `src/main/resources/assets/descrycraft/`
  - `models/entity/`、`shaders/post/`、`shaders/program/`、`textures/`、`lang/`
- `tools/` — 资产生成脚本（Python）
- `docs/` — 设计说明

## 可调参数位置

主要常量集中在 `entity/ReconDroneEntity.java` 与 `client/` 下的类。

常见可调项：

- `LINK_RANGE`、`SIGNAL_RANGE_PER_TIER`
- `SCAN_RANGE`、`SCAN_FOV`、`PING_RADIUS`
- `FLIGHT_SPEED`、`BATTERY_*`、`RECALL_TICKS`
- `MAX_HEALTH`、`CHARGE_*`（速度、伤害、爆炸半径、冷却）
- 客户端视觉常量位于 `client/DroneSignal` 与 `client/DroneHud`

添加新模块时请务必在 `DroneModules.ALL` 中添加标记位，否则会在部署时被剥离。

## 文档

- [`docs/model-pipeline.md`](docs/model-pipeline.md) — Blender 导出如何变成这架机体
- [`docs/recipes.md`](docs/recipes.md) — 玩家向的配方与物品说明
- `docs/drone-preview.png`、`docs/drone-preview-blue.png`、`docs/drone-preview-red.png` — 棚拍四视图与两种发光状态
- `docs/drone-uv-layout.png` — 纹理图集

## 安装

需要 **Minecraft 26.3** 并安装 **NeoForge** 加载器（26.3.x，构建基准为 26.3.0.115）。
从 [Releases](https://github.com/WHEVEN1924/Descrycraft/releases) 下载
`Descrycraft-<version>.jar` 放入 `mods` 文件夹即可。客户端与服务端都需要安装 NeoForge。

## 许可证

本项目以 **GNU Affero 通用公共许可证第 3 版**（`AGPL-3.0-only`）授权，全文见 [LICENSE](LICENSE)。
简而言之：可以自由使用、修改与再分发，但分发或通过网络提供服务的修改版本必须以相同许可证公开完整源码。
