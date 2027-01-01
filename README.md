# Descrycraft Mix

[English](#english) · [简体中文](#simplified-chinese) · [繁體中文](#traditional-chinese) · [Français](#français) · [Русский](#русский)

<a id="english"></a>
## English

**Minecraft: Java Edition 26.3 · NeoForge · Java 25**


Send a reconnaissance drone down the canyon to find cave entrances, hover beside a cliff, or turn its gimbal to inspect a distant chest. Put on the Flight Goggles and watch a dark cave emerge in blue and violet contours. Press **V** to return to your own view while the drone stays deployed; press **R** to bring it back.

[Download the Mix 1.0.0 mod JAR](https://github.com/NOVVLA/Descrycraft-Mix/releases/download/1.0.0/Descrycraft-1.0.0.jar) · [All crafting recipes](docs/recipes.md) · [Controls](#en-default-controls) · [Module guide](#en-module-guide) · [FAQ](#en-faq) · [Quick reference (Simplified Chinese)](docs/quick-reference.zh-Hans.md)

<p align="center">
  <img src="docs/drone-preview-blue.png" width="48%" alt="Reconnaissance drone with cyan lights">
  <img src="docs/drone-preview-red.png" width="48%" alt="Explosive drone with red lights">
</p>

<a id="en-installation"></a>
### Installation

Put `Descrycraft-1.0.0.jar` in the `mods` folder of a **Minecraft 26.3 NeoForge instance**. For multiplayer, install the same JAR on the server and every player's client. Some older test builds also used the 1.0.0 version number; replace those files and do not load both at once.

This guide covers the [Mix 1.0.0 release](https://github.com/NOVVLA/Descrycraft-Mix/releases/tag/1.0.0), built with NeoForge 26.3.0.115. See the [release source](https://github.com/NOVVLA/Descrycraft-Mix/tree/1.0.0) and the [26.3 development branch](https://github.com/NOVVLA/Descrycraft-Mix/tree/dev/Drone-Flight-Overhaul). The game code on `main` is still the older 1.21.1 version. To play, download the JAR above, not the source archive.

<a id="en-your-first-flight"></a>
### Your first flight

Start with a **reconnaissance drone** and a **copper battery**. A controller, goggles, and modules are optional.

1. **Craft the frame.** Put a redstone block in the center of the crafting grid and an iron ingot above, below, left, and right of it. Craft a propeller by placing an iron ingot between two iron nuggets; make four.
2. **Assemble the drone.** Put the frame in the center and one propeller in each corner. For a copper battery, put three gold ingots across the top row; in the middle and bottom rows, place copper ingot, redstone dust, copper ingot.
3. **Install the battery.** Hold the drone in your main hand and the battery in your offhand, then sneak-right-click the air. Check the drone's tooltip to confirm it has charge.
4. **Deploy.** Right-click the side of a regular block to place the drone hovering beside it, or right-click the air to throw it forward. For your first flight, place it nearby.
5. **Pilot.** Press **V** to connect. Steer with the mouse, use Space to climb, and tap **W** to move forward. The drone coasts briefly after you release a key, so slow down before entering a cave.
6. **Recall.** Press **R** and wait about three seconds to return the drone, its attachments, and remaining charge to your inventory. Alternatively, stand beside it with empty hands and sneak-right-click.

**Secure your surroundings first.** In ordinary remote flight, your player remains where they were. The drone can see ahead, but may not see a mob approaching you from behind.

<a id="en-default-controls"></a>
### Default controls

Resolve key conflicts under **Options → Controls → Key Binds → Drone**. Movement, sneak, and sprint use your existing Minecraft bindings.

| Key | When | Action |
| --- | --- | --- |
| **V** | Not connected or while piloting | Connect to the nearest available owned drone, or exit piloting. An exited drone stays deployed and continues using power. |
| **G** | Quick deploy | Throws the selected drone first, otherwise searches your inventory. Select a drone first if carrying several. |
| **R** | Remote recall | Recalls the drone you are piloting, otherwise the nearest eligible drone. Recalls its formation together. |
| **H** | Follow module installed | Toggle follow/hover without connecting; manual piloting takes priority. |
| **Mouse, W / S, A / D** | Normal flight | Steer, move forward/backward, and strafe. Looking down while pressing W makes the drone descend. |
| **Space / Left Shift** | Normal flight | Rise / descend. In jet mode these increase / decrease throttle. |
| **C** | Normal flight | Tap to perform a roll; hold to keep rolling and release to level out. Hold C and press Sprint to roll faster. |
| **Left Alt / mouse wheel** | Normal flight with optical gimbal | Hold Left Alt and move the mouse to aim the camera independently; release to recenter. The wheel selects 1×, 2×, 4×, or 8× zoom. |
| **Right-click** | While piloting | Manually open/close doors, trapdoors, and fence gates within about five blocks in front of the drone. It cannot open chests remotely. |
| **B** | Explosive drone in main hand, not connected | Open the loadout wheel. Select with the mouse or wheel, left-click to confirm, right-click to cancel. |
| **Left Ctrl** | Explosive drone, normal flight | Tap Sprint to start a dash. Does not trigger while carrying a player, in jet mode, or rolling faster. |
| **X** | Piloting an explosive drone | Detonate manually. Unavailable while carrying a player or dashing. |

<a id="en-choose-a-drone"></a>
### Choose a drone

**Reconnaissance drone (cyan light).** Includes entity marking and terrain mapping. It scans up to 48 blocks forward by default and checks nearby side/rear areas. Use it to navigate, inspect terrain, mark containers, and build point clouds. The flight display shows direction, speed, height above ground, condition, signal, and battery.

**Explosive drone (red light).** Add a redstone block to the center of the top row in the reconnaissance recipe. It cruises faster, but has no reconnaissance or mapping and its video fades sooner. Its default airburst briefly affects nearby creatures with shrapnel and suppression; high-explosive and smoke payloads are mutually exclusive alternatives. The drone is consumed on detonation and cannot be recovered.

Changing the explosive drone's payload with **B** takes about 10 seconds. Keep the main-hand item unchanged; switching hotbar slots cancels the process. In Survival, the required attachment must be in your inventory, and the replaced attachment is returned.

<a id="en-module-guide"></a>
### Module guide

**Install modules at the bench; toggle them from the handheld interface.** Craft a module-loading bench with eight iron ingots around one redstone dust. Keep the drone and attachments in your inventory, open the bench, and use the mouse wheel to select a drone. Left-click to install and right-click to remove. To toggle an individual feature, hold the drone and keep the offhand empty (no battery), then sneak-right-click to open its customization screen. Left-click to toggle, right-click to remove, and drag the model to rotate it.

<a id="en-shared-modules"></a>
#### Shared modules

| Module | What it does |
| --- | --- |
| Signal Module I | Increases the default 64-block control range to 96. |
| Signal Module II | Requires I. With both enabled, range reaches 128 blocks; remove II first. |
| Speed Limiter Removal | Raises normal cruising speed by at least 20%; release the controls earlier before turns. |
| Follow Module | Press H while exploring on foot to have the drone follow your route; press again to stop. |
| Broadcast Control | Sets the control radius to 1,024 blocks instead of stacking with normal signal range. Video color and refresh rate gradually degrade beyond 32 blocks. |
| Jet Module | Includes broadcast control. After installing a battery, right-click while holding the drone to deploy and connect automatically. Mouse to steer, Space to add throttle, Shift to reduce it to a hover. The gimbal cannot move independently in jet mode. The module has separate durability and a hard collision may destroy the drone. |
| Single-Person Harness | The owner right-clicks a deployed, powered drone to board and pilot it; leave headroom. Press V to disconnect, then sneak to dismount; you descend slowly for about five seconds. Remote recall is unavailable while carrying a player. |

<a id="en-reconnaissance-only-modules"></a>
#### Reconnaissance-only modules

| Module | What it does |
| --- | --- |
| Recon Enhancement | Increases default entity scan range from 48 to 72 blocks and field of view from 110° to 165°; also expands container scanning. |
| Container Marker | Marks eligible visible containers such as chests and barrels. Does not require Recon Enhancement. |
| Threat Radar | Searches a 32-block radius around **the player**, with stronger warnings inside 24 blocks. Orange indicates mobs; red indicates other players. Useful on solo expeditions. |
| Optical Gimbal | Lets the camera look sideways while the drone faces forward. On a basic link, delays video interference from about 32 to 48 blocks. |
| Elevation Mapping | Extends downward mapping depth from 32 to 64 blocks and records elevation. With Flight Goggles, shows surface samples from the last five seconds. |
| Gaussian Splatting | Requires Elevation Mapping. Prolonged observation builds false-color contours, but distant ordinary video loses most of its depth. |

<a id="en-explosive-drone-payloads"></a>
#### Explosive-drone payloads

| Payload | Difference from the default airburst |
| --- | --- |
| High-Explosive Warhead | Concentrates the effect in a smaller area and can destroy more blocks. Actual terrain damage is subject to world rules and claim protection. |
| Smoke Warhead | Leaves dense smoke for about 15 seconds and causes no direct damage. Smoke spreads through gaps and is blocked by walls. |

Disabling a prerequisite also disables dependent modules. Re-enable the prerequisite first, then turn the dependent module back on. In old saves, craft the old Customization Board or Attack Board by itself to recover a drone frame; neither is required anymore.

<a id="en-suggested-loadouts"></a>
#### Suggested loadouts

- **First mining trip:** Optical Gimbal + Container Marker. Stop at a junction and hold Left Alt to inspect both sides without turning the whole drone.
- **Map a cave:** Elevation Mapping + Gaussian Splatting + Flight Goggles. Wear the goggles before takeoff, or the video will appear dim.
- **Explore solo:** Follow Module + Threat Radar. Let the drone follow while you travel, then keep an eye on nearby threats after disconnecting.

<a id="en-read-terrain-with-the-flight-goggles"></a>
### Read terrain with the Flight Goggles

Wear the **Flight Goggles** in the head slot. While piloting, the minimap on the left follows the current reconnaissance drone; on the ground, it shows the nearest reconnaissance drone that is transmitting. Marked creatures have a direction arrow and a trail lasting about 1.5 seconds.

- **Elevation Mapping only:** Samples below your line of sight are cyan; samples above it are amber. Useful for judging steps, roofs, and drops while flying.
- **With Gaussian Splatting:** Samples cover 24 blocks around the drone and up to 64 blocks in front of the camera. Nearby points are denser; a surface inside the view accumulates three times faster than one at the edge. Slowly scan a cave entrance, then pause facing a wall to connect points into colored surfaces and edges.
- **Not a live map:** Only the first surface actually seen by the drone is sampled. Previously scanned contours remain visible after turning away, but unscanned rooms behind a wall are never revealed. Formed contours last up to about three minutes; orange creature echoes last about 1.5 seconds. Removing the goggles clears these records.

**Why did the video turn gray?** While Gaussian Splatting is active, the image stays colored within three blocks of the camera; beyond four blocks only three grayscale levels remain. Removing the goggles only hides the point cloud. To restore normal video, recall the drone and disable Gaussian Splatting in its customization screen.

<a id="en-controller-and-formations"></a>
### Controller and formations

With multiple drones, right-click the **Drone Controller** to choose one directly instead of relying on V. Select a drone on the left and view its charge, position, and attachments on the right. North is at the top of the map; use the wheel to zoom and click to move the map center. A blank map means the area has not been sampled. Normal mapping keeps the latest 512 surface cells, even after recall and redeployment.

**Deploy several at once:** Each launch box holds four drones, and one owner can stack two boxes vertically. Right-click a box with a drone to store it; right-click with empty hands to retrieve one. Charge each drone and leave the top of the box clear. Within 128 blocks, face your launch box with an unobstructed line of sight, open the controller, and choose one or all. Drones that cannot launch because they have no charge, a blocked exit, or a reached limit stay in the box.

Drones launched from the same box group form a formation automatically; the default limit is eight deployed drones per player. Selecting a formation member pilots its leader. Choose tight, standard, or loose spacing below the map. Each drone uses power and can hit obstacles independently. If the leader leaves the formation, connect to its replacement.

<a id="en-faq"></a>
### FAQ

**Why does a new copper battery show only 25%?** That is full. A copper battery lasts about 2.5 minutes; a graphite battery lasts about 10 minutes. Hovering also uses power. During normal flight, an empty battery starts an automatic recall. These are default settings.

**How do I change a battery?** With a drone in your hand, sneak-right-click the air while holding a new battery in the other hand; the new battery is installed and the old one returned. For a deployed drone, sneak-right-click it while holding a battery: an installed battery is removed first, and a new one is installed only into an empty slot.

**I can connect, but the screen is static and the drone will not fly.** Check the battery first. If nearby video is clear but becomes blurry or controls lag at a distance, you are probably near the link limit. Move closer or install a Signal Module next time. Broadcast Control extends the link but cannot guarantee distant chunks stay loaded.

**What if the drone crashes?** Find the wreckage; its owner can recover it by sneak-right-clicking. A manually detonated drone does not leave a recoverable intact body. Recall drones before changing dimensions, especially if they are far away and may have unloaded.

**Motion sickness?** Open **Descrycraft Settings** in the game options. Try Comfort Mode, then reduce camera motion and video interference. You can also switch to legacy flight controls or disable the instruments and key prompts separately.

<details>
<summary>Commands and multiplayer troubleshooting</summary>

- `/descrycraft shake false` disables camera shake for you. Set it to `true` to restore it; omit the argument to check the current state.
- `/descrycraft doorinteract false` disables drone door interaction in this world. Set it to `true` to restore it; omit the argument to check the current state.
- `/descrycraft dimension` shows the current dimension, last recorded dimension, and drone status.
- If joining reports a version mismatch: this release uses network protocol 9. Ensure everyone installed the same official release JAR, not merely files with matching names.

</details>

---

**NKVDS** leads development and maintenance of Descrycraft Mix, based on [Descrycraft](https://github.com/WHEVEN1924/Descrycraft) by Dr0wse486 and WHEVEN1924. The mod code is licensed under [AGPL-3.0-only](LICENSE).

The base drone model was generated with **Tripo AI**, edited in Blender by WHEVEN1924 and integrated by Dr0wse486. See the [model credits and CC BY 4.0 notice](src/main/resources/META-INF/THIRD_PARTY_NOTICES.md).

---

<a id="simplified-chinese"></a>
## 简体中文

**Minecraft Java 版 26.3 · NeoForge · Java 25**

站在峡谷边，先把侦查无人机放下去。你可以沿着岩壁找洞口，悬停后转动云台看清远处的箱子，也可以戴上飞控眼镜，看一片黑暗的洞穴逐渐浮出青紫色的轮廓。按 **V** 回到自己的视角，无人机留在原地；按 **R**，才是把它收回来。

[下载 1.0.0 模组 JAR](https://github.com/NOVVLA/Descrycraft-Mix/releases/download/1.0.0/Descrycraft-1.0.0.jar) · [全部合成配方](docs/recipes.md) · [默认按键](#zh-hans-默认按键) · [模块图鉴](#zh-hans-模块图鉴) · [常见问题](#zh-hans-常见问题)

<p align="center">
  <img src="docs/drone-preview-blue.png" width="48%" alt="青色灯光的侦查无人机">
  <img src="docs/drone-preview-red.png" width="48%" alt="红色灯光的自爆无人机">
</p>

<a id="zh-hans-安装"></a>
### 安装

把下载的 `Descrycraft-1.0.0.jar` 放进 **26.3 NeoForge 实例**的 `mods` 文件夹。联机时，服务器和每位玩家都要安装同一份文件。部分旧测试包也叫 1.0.0，更新时请替换旧包，不要同时加载两份。

本页对应 [Mix 1.0.0 正式版](https://github.com/NOVVLA/Descrycraft-Mix/releases/tag/1.0.0)，构建使用 NeoForge 26.3.0.115。[本版源码](https://github.com/NOVVLA/Descrycraft-Mix/tree/1.0.0) 与 [26.3 开发分支](https://github.com/NOVVLA/Descrycraft-Mix/tree/dev/Drone-Flight-Overhaul) 都在这里；`main` 中的游戏代码仍是旧版 1.21.1。玩游戏请下载上面的 JAR，不要下载源码压缩包。

<a id="zh-hans-第一次起飞"></a>
### 第一次起飞

先做一架**侦查无人机**和一块**铜电池**就够了。遥控器、眼镜和模块都不是起飞的前提。

1. **做机体。** 工作台中心放红石块，上下左右各放一个铁锭。再用一个铁锭上下各配一颗铁粒，做出一个旋桨，重复四次。
2. **组装。** 机体放正中，四角各放一个旋桨。铜电池的上排放三个金锭，中、下两排都按「铜锭、红石粉、铜锭」摆放。
3. **装电池。** 主手拿无人机，副手拿电池，对空气按住潜行再右键。看一眼无人机的物品提示，确认已有电量。
4. **放飞。** 右键普通方块的表面，让无人机悬停在旁边；右键空气则会向前投出。第一次建议先放在眼前。
5. **驾驶。** 按 **V** 接入，用鼠标转向，空格升高，轻按 **W** 前进。松开按键后还会滑行一小段，进洞前记得提前减速。
6. **收回。** 按 **R** 等约 3 秒，机体、配件和剩余电量一起回到背包。走到机体旁边，双手空着潜行右键也能直接收起。

**先把自己安顿好。** 普通遥控时，你的人物留在原地。无人机看得见前面的路，却不一定看得见你身后走来的怪物。

<a id="zh-hans-默认按键"></a>
### 默认按键

按键冲突时，到游戏的「选项 → 控制 → 按键绑定 → 无人机」修改。移动、潜行和疾跑沿用你的原版键位。

| 按键 | 什么时候用 | 会发生什么 |
| --- | --- | --- |
| **V** | 未接入或驾驶中 | 接入最近可用的自有无人机，或退出驾驶。退出后机体仍在外面耗电 |
| **G** | 快速放飞 | 优先投出当前选中的无人机，否则从背包中寻找。带了多架时建议先选好 |
| **R** | 远程回收 | 优先收回正在驾驶的机体，否则选最近的可回收目标。编队会一起召回 |
| **H** | 已装跟随模块 | 切换跟随和悬停，不必先接入；手动驾驶优先 |
| **鼠标、W / S、A / D** | 普通飞行 | 转向、沿机头方向前后飞、水平侧移。低头按 W 会向下飞 |
| **空格 / 左 Shift** | 普通飞行 | 垂直上升 / 下降。喷气模式下改为增加 / 减少油门 |
| **C** | 普通飞行 | 点按滚筒，按住连续旋转，松开回正。按住 C 再按疾跑键可滚筒加速 |
| **左 Alt / 滚轮** | 普通飞行，装有光学云台 | 按住左 Alt 移动鼠标，单独转动镜头，松开回中。滚轮切换 1×、2×、4×、8× |
| **右键** | 驾驶中 | 操作机头前方约 5 格内可手动开关的门、活板门和栅栏门，不能隔空翻箱子 |
| **B** | 主手拿着自爆无人机，未接入 | 打开换装轮盘。鼠标或滚轮选择，左键确认，右键取消 |
| **左 Ctrl** | 自爆型普通飞行 | 单按疾跑键发起冲刺。载人、喷气或滚筒加速时不会触发 |
| **X** | 驾驶自爆型 | 手动引爆。载人或已进入冲刺时不可用 |

<a id="zh-hans-选哪种机型"></a>
### 选哪种机型

**侦查无人机，青灯。** 自带生物标记和地表测绘。默认向前扫描 48 格，近处还会检查侧后方。找路、观察地形、标记容器、绘制点云都选它。飞行画面会显示方向、速度、离地高度、机体状况、信号和电量。

**自爆无人机，红灯。** 合成时在侦查机配方的上排中间多放一个红石块。普通巡航更快，但没有侦查和测绘能力，画面也更早褪色。默认空爆会让附近生物短暂受到破片和压制效果，无需额外配件；高爆和烟雾是两种互斥的替代选项。引爆后机体会消耗，不能回收。

用 **B** 换装约需 10 秒。期间保持主手物品不变，切换快捷栏会中断。生存模式需要背包里有相应配件，换下的配件会退回。

<a id="zh-hans-模块图鉴"></a>
### 模块图鉴

**安装用工作台，开关用手持界面。** 用 8 个铁锭围住 1 份红石粉，做出模块装载工作台。把机体和配件放在背包里，打开工作台，滚轮切换机体，左键安装、右键拆回。想只关掉一个功能，手持无人机、另一只手不拿电池，潜行右键打开改装界面。左键切换，右键拆下，拖动中央模型可旋转查看。

<a id="zh-hans-两种机型通用"></a>
#### 两种机型通用

| 模块 | 适合什么时候装 |
| --- | --- |
| 信号模块 I | 经常飞到信号边缘时，默认控制距离从 64 格增加到 96 格 |
| 信号模块 II | 需要先装 I。两级都开时可达 128 格，拆卸时先拆 II |
| 速度解限模块 | 长距离赶路，提高普通巡航上限至少 20%。转弯前要更早松键 |
| 跟随模块 | 徒步探索时按 H，让无人机沿你经过的路线跟上；再按一次让它停下 |
| 广播控制模块 | 将控制半径改为 1024 格，不再叠加普通信号距离。32 格外画面颜色和刷新率逐渐降低 |
| 喷气模块 | 自带广播控制。装电池后手持右键投出会自动接入。鼠标转向，空格加油，Shift 减油至悬停。喷气时不能独立转动云台。模块有独立耐久，撞硬物可能毁机 |
| 单人吊挂组件 | 机主右键已部署的带电机体，挂上自己并驾驶。头顶要有空间。先按 V 退出，再潜行脱离，有约 5 秒缓降。载人时不能远程回收 |

<a id="zh-hans-侦查型专用"></a>
#### 侦查型专用

| 模块 | 你会看到什么 |
| --- | --- |
| 侦查加强模块 | 生物扫描范围默认从 48 格扩大到 72 格，视角从 110° 扩至 165°，也能扩大容器扫描范围 |
| 容器标记模块 | 标出符合可见条件的箱子、木桶等容器。无需先装侦查加强模块 |
| 预警雷达模块 | 以**玩家本体**为中心搜索 32 格内的威胁，进入 24 格后警示逐渐增强。橙色提示怪物，红色提示其他玩家，适合独自远飞 |
| 光学云台插件 | 机头朝前也能向侧面观察。基础链路下，画面开始受干扰的距离从约 32 格推迟到 48 格 |
| 高程测绘插件 | 向下测绘深度由 32 格增至 64 格，记录高度。戴飞控眼镜还能看到最近 5 秒的表面采样点 |
| 高斯泼溅模块 | 需要先启用高程测绘。持续观察会形成伪彩轮廓，代价是远处的普通画面几乎失去层次 |

<a id="zh-hans-自爆型专用"></a>
#### 自爆型专用

| 配件 | 和默认空爆有什么不同 |
| --- | --- |
| 高爆弹头 | 效果集中在较小范围内，能破坏更多方块。实际地形破坏受世界规则和领地保护限制 |
| 烟雾弹头 | 留下约 15 秒的浓烟，不造成直接伤害。烟雾会沿空隙扩散，遇墙受阻 |

关闭前置模块会连带关闭依赖它的配件。重新打开前置后，再单独打开后一级。旧存档里的「旧客制化板」和「旧攻击板」各自单独放入合成格就能回收成机体，不再是必装配件。

<a id="zh-hans-不知道先做哪块"></a>
#### 不知道先做哪块？

- **第一次下矿：** 光学云台 + 容器标记。停在岔路口，按住左 Alt 看两侧，不用把整架飞机转过去。
- **想把洞穴画出来：** 高程测绘 + 高斯泼溅 + 飞控眼镜。先戴眼镜再起飞，否则只会看到灰暗的图传。
- **一个人跑图：** 跟随 + 预警雷达。赶路时让无人机跟着你，退出驾驶后也能留意附近的威胁。

<a id="zh-hans-用眼镜看懂地形"></a>
### 用眼镜看懂地形

把**飞控眼镜**戴在头部槽。驾驶时，左边的小地图跟随当前侦查机；回到地面后，地图显示最近一架正在回传的侦查机。已标记的生物带有方向箭头和约 1.5 秒的轨迹。

- **只装高程测绘：** 低于视线的点是青色，高于视线的点是琥珀色。适合一边飞一边判断台阶、屋顶和落差。
- **再装高斯泼溅：** 无人机周围 24 格都会采样，镜头前方最远 64 格。近处的点更密，镜头内同一表面的累计速度是外围的 3 倍。先慢慢扫过洞口，再对着岩壁停一会儿，散点就会连成带颜色的面和边线。
- **记住画面不是实时地图。** 只采无人机实际看见的第一层表面。转到墙后仍能看见以前扫过的轮廓，但不会凭空显示墙后没扫过的房间。成形轮廓最多保留约 3 分钟，橙色生物回波约 1.5 秒。摘下眼镜会清空这些记录。

**为什么画面突然灰了？** 高斯泼溅运行时，镜头 3 格内保留彩色，4 格外只剩三档灰度。摘眼镜只会失去点云。想恢复普通图传，收回无人机，在改装界面关掉高斯泼溅即可。

<a id="zh-hans-遥控器与编队"></a>
### 遥控器与编队

有多架无人机时，右键**无人机遥控器**就能指定机体，不必靠 V 猜。左边选机体，右边看电量、位置和配件。地图上方是北，滚轮缩放，点击地图移动中心。地图空白表示还没采到数据。普通测绘会保留最近 512 个地表格，收回再放飞也能接着看。

**一次放飞多架：** 每个放飞箱装 4 架，同一位机主可以上下叠两层。拿机体右键存入，空手右键取出。给各机装好电池，留空箱顶，在 128 格内看向自己的放飞箱，确保视线无遮挡，再打开遥控器，选择放飞一架或全部放飞。没电、出口被挡或达到上限时，没飞出的机体仍在箱里。

同一箱组放出的机体自动编队，默认每人最多部署 8 架。选中编队成员时实际驾驶领机，地图下方可切换紧密、标准、松散三档间距。各机独立耗电，也会各自碰到障碍物。领机离队后，重新接入接替它的机体即可。

<a id="zh-hans-常见问题"></a>
### 常见问题

**新铜电池怎么只有 25%？** 这是满的。铜电池约能用 2 分半，石墨电池约 10 分钟。悬停也耗电，普通飞行时耗尽会自动开始回收。以上均为默认设置。

**怎样换电池？** 手持无人机时，另一手拿新电池潜行右键，会换上新电池并退回旧的。对已放出的无人机则不同：手拿电池潜行右键，有电池就先拆下，空槽才会装入。

**能接入但满屏雪花，飞不动？** 先检查电池。近处正常、飞远后才开始模糊或操作迟缓，通常是接近链路边缘。飞近一点，或下次换信号模块。广播控制能延长链路，但不保证远处区块始终加载。

**撞坏了怎么办？** 找到残骸后，由机主潜行右键拾回。主动引爆不会留下可回收的整机。换维度前建议先收机，尤其是远处可能已经卸载的机体。

**容易晕怎么办？** 在游戏选项里打开「Descrycraft 设置」，先试舒适模式，再调低镜头动感和图传干扰。也能切回旧版飞行操控，或单独关闭仪表和按键提示。

<details>
<summary>常用命令与联机排查</summary>

- `/descrycraft shake false`：关闭本机的镜头震动。改成 `true` 恢复，不带参数查看状态。
- `/descrycraft doorinteract false`：关闭这个世界的无人机开门功能。改成 `true` 恢复，不带参数查看状态。
- `/descrycraft dimension`：查看当前维度、上次记录和无人机状态。
- 进服时提示版本不匹配：本版使用网络协议 9。请确认双方都换成同一份正式版 JAR，而不只是文件名一致。

</details>

---

**NKVDS** 主导开发和维护 Descrycraft Mix。原项目 [Descrycraft](https://github.com/WHEVEN1924/Descrycraft) 由 Dr0wse486 和 WHEVEN1924 开发。模组代码采用 [AGPL-3.0-only](LICENSE)。

无人机基础模型由 **Tripo AI** 生成，WHEVEN1924 在 Blender 中编辑，Dr0wse486 完成模型接入。详见[模型署名与 CC BY 4.0 声明](src/main/resources/META-INF/THIRD_PARTY_NOTICES.md)。

---

<a id="traditional-chinese"></a>
## 繁體中文

**Minecraft Java 版 26.3 · NeoForge · Java 25**


把偵查無人機放進峽谷，尋找洞穴入口；讓它懸停在峭壁旁，再轉動雲台查看遠處的箱子。戴上飛控眼鏡，黑暗的洞穴便會浮現青紫色輪廓。按 **V** 回到自己的視角，無人機仍留在原地；按 **R** 才會把它收回。

[下載 Mix 1.0.0 模組 JAR](https://github.com/NOVVLA/Descrycraft-Mix/releases/download/1.0.0/Descrycraft-1.0.0.jar) · [全部合成配方](docs/recipes.md) · [預設按鍵](#zh-hant-預設按鍵) · [模組圖鑑](#zh-hant-模組圖鑑) · [常見問題](#zh-hant-常見問題)

<p align="center">
  <img src="docs/drone-preview-blue.png" width="48%" alt="青色燈光的偵查無人機">
  <img src="docs/drone-preview-red.png" width="48%" alt="紅色燈光的自爆無人機">
</p>

<a id="zh-hant-安裝"></a>
### 安裝

將 `Descrycraft-1.0.0.jar` 放進 **Minecraft 26.3 NeoForge 執行個體**的 `mods` 資料夾。多人遊戲時，伺服器和每位玩家都必須安裝相同的 JAR。部分舊測試版也使用 1.0.0 版本號；更新時請替換舊檔，不要同時載入兩個版本。

本指南對應 [Mix 1.0.0 正式版](https://github.com/NOVVLA/Descrycraft-Mix/releases/tag/1.0.0)，使用 NeoForge 26.3.0.115 建置。請參閱[本版原始碼](https://github.com/NOVVLA/Descrycraft-Mix/tree/1.0.0)與 [26.3 開發分支](https://github.com/NOVVLA/Descrycraft-Mix/tree/dev/Drone-Flight-Overhaul)。`main` 分支中的遊戲程式仍是舊版 1.21.1。遊玩請下載上方的 JAR，不要下載原始碼壓縮檔。

<a id="zh-hant-第一次起飛"></a>
### 第一次起飛

先準備一架**偵查無人機**和一塊**銅電池**即可。遙控器、眼鏡和模組都不是起飛的必要條件。

1. **製作機體。** 工作台中央放紅石磚，上下左右各放一個鐵錠。螺旋槳由鐵粒、鐵錠、鐵粒排成一列，製作四個。
2. **組裝無人機。** 機體放中央，四角各放一個螺旋槳。銅電池上排放三個金錠；中、下兩排均放「銅錠、紅石粉、銅錠」。
3. **裝入電池。** 主手拿無人機、副手拿電池，潛行並對空氣按右鍵。查看無人機物品提示，確認已有電量。
4. **放飛。** 右鍵普通方塊側面，讓無人機懸停在旁；右鍵空氣則會向前投出。第一次建議放在身邊。
5. **駕駛。** 按 **V** 接入，以滑鼠轉向，空白鍵上升，輕按 **W** 前進。放開按鍵後仍會滑行一小段，進洞前請提早減速。
6. **收回。** 按 **R** 等候約三秒，機體、配件和剩餘電量會一併回到背包。也可走到機體旁，雙手空著並潛行右鍵收起。

**先安頓好自己。** 一般遙控時，你的角色會留在原地。無人機看得到前方，卻未必看得到從你身後靠近的怪物。

<a id="zh-hant-預設按鍵"></a>
### 預設按鍵

按鍵衝突時，前往 **選項 → 控制 → 按鍵綁定 → 無人機** 修改。移動、潛行和疾跑沿用原版按鍵。

| 按鍵 | 使用時機 | 效果 |
| --- | --- | --- |
| **V** | 未接入或駕駛中 | 接入最近可用的自有無人機，或退出駕駛。退出後無人機仍在外面耗電。 |
| **G** | 快速放飛 | 優先投出目前選取的無人機，否則從背包尋找。帶多架時建議先選好。 |
| **R** | 遠端收回 | 優先收回正在駕駛的機體，否則選最近可收回的目標；編隊會一起召回。 |
| **H** | 已安裝跟隨模組 | 切換跟隨與懸停，不必先接入；手動駕駛優先。 |
| **滑鼠、W / S、A / D** | 一般飛行 | 轉向、前後飛行與水平側移。低頭按 W 會向下飛。 |
| **空白鍵 / 左 Shift** | 一般飛行 | 垂直上升 / 下降；噴射模式下改為增加 / 減少油門。 |
| **C** | 一般飛行 | 點按滾轉，按住持續旋轉，放開後回正。按住 C 再按疾跑可加速滾轉。 |
| **左 Alt / 滾輪** | 一般飛行且裝有光學雲台 | 按住左 Alt 移動滑鼠以獨立轉動鏡頭，放開後回中。滾輪切換 1×、2×、4×、8×。 |
| **右鍵** | 駕駛中 | 操作機頭前方約五格內可手動開關的門、活板門和柵欄門；不能隔空開箱。 |
| **B** | 主手拿自爆無人機且未接入 | 開啟換裝輪盤。用滑鼠或滾輪選取，左鍵確認、右鍵取消。 |
| **左 Ctrl** | 自爆型一般飛行 | 按疾跑鍵發動衝刺。載人、噴射或加速滾轉時不會觸發。 |
| **X** | 駕駛自爆型 | 手動引爆；載人或衝刺中無法使用。 |

<a id="zh-hant-選擇機型"></a>
### 選擇機型

**偵查無人機（青燈）。** 內建生物標記和地表測繪，預設向前掃描 48 格，近處也會檢查側後方。適合探路、觀察地形、標記容器和繪製點雲。飛行介面會顯示方向、速度、離地高度、機體狀況、訊號和電量。

**自爆無人機（紅燈）。** 在偵查機配方上排中央多放一個紅石磚。一般巡航速度較快，但沒有偵查及測繪功能，影像也較早褪色。預設空爆會使附近生物短暫受到破片與壓制效果；高爆和煙霧彈頭互斥。引爆後機體會消耗，無法回收。

按 **B** 更換彈頭約需 10 秒。期間主手物品須保持不變；切換快捷列會中斷。生存模式須在背包備妥配件，拆下的配件會退回。

<a id="zh-hant-模組圖鑑"></a>
### 模組圖鑑

**在工作台安裝，以手持介面開關。** 用八個鐵錠圍住一份紅石粉，製作模組裝載工作台。機體與配件放在背包即可；開啟工作台後用滾輪切換機體，左鍵安裝、右鍵拆回。若要單獨切換功能，主手拿無人機、副手不拿電池，潛行右鍵開啟改裝介面。左鍵切換、右鍵拆除，拖曳模型可旋轉查看。

<a id="zh-hant-通用模組"></a>
#### 通用模組

| 模組 | 效果 |
| --- | --- |
| 訊號模組 I | 將預設 64 格控制距離提升至 96 格。 |
| 訊號模組 II | 須先安裝 I；兩級同時啟用可達 128 格，拆卸時先拆 II。 |
| 速度解限模組 | 一般巡航上限至少提高 20%；轉彎前要更早放開按鍵。 |
| 跟隨模組 | 徒步探索時按 H，無人機會沿你的路線跟隨；再按一次停止。 |
| 廣播控制模組 | 控制半徑改為 1024 格，不與一般訊號距離疊加。32 格外影像色彩與更新率會逐漸降低。 |
| 噴射模組 | 內建廣播控制。裝好電池後手持右鍵投出會自動接入。滑鼠轉向、空白鍵加油、Shift 減油至懸停。噴射時不能獨立轉動雲台。模組有獨立耐久，撞上硬物可能毀機。 |
| 單人吊掛組件 | 機主對已部署且有電的機體按右鍵即可乘坐駕駛，頭頂須有空間。先按 V 退出，再潛行脫離，約五秒緩降。載人時不能遠端收回。 |

<a id="zh-hant-偵查型專用模組"></a>
#### 偵查型專用模組

| 模組 | 效果 |
| --- | --- |
| 偵查強化模組 | 生物掃描距離由 48 格增至 72 格，視角由 110° 增至 165°，也會擴大容器掃描範圍。 |
| 容器標記模組 | 標記符合可見條件的箱子、木桶等容器，不需要先裝偵查強化。 |
| 預警雷達模組 | 以**玩家本體**為中心搜尋 32 格內威脅，進入 24 格後警示增強。橙色代表怪物，紅色代表其他玩家。 |
| 光學雲台插件 | 機頭朝前時仍可側看。基礎鏈路下，影像干擾距離由約 32 格延後至 48 格。 |
| 高程測繪插件 | 向下測繪深度由 32 格增至 64 格，並記錄高度。戴飛控眼鏡可查看最近五秒的表面採樣點。 |
| 高斯潑濺模組 | 須先啟用高程測繪。持續觀察可形成偽彩輪廓，但遠處一般影像會幾乎失去層次。 |

<a id="zh-hant-自爆型彈頭"></a>
#### 自爆型彈頭

| 配件 | 與預設空爆的差異 |
| --- | --- |
| 高爆彈頭 | 效果集中在較小範圍，可破壞更多方塊。實際地形破壞受世界規則與領地保護限制。 |
| 煙霧彈頭 | 留下約 15 秒濃煙，不造成直接傷害。煙霧會沿空隙擴散，遇牆受阻。 |

關閉前置模組也會關閉依賴它的模組；重新啟用前置後，需再單獨啟用後級。舊存檔中的「舊客製化板」和「舊攻擊板」可各自單獨放入合成格，回收成機體，現在不再是必裝配件。

**搭配建議：** 第一次下礦可用光學雲台＋容器標記；繪製洞穴可用高程測繪＋高斯潑濺＋飛控眼鏡；獨自探索可用跟隨＋預警雷達。

<a id="zh-hant-用飛控眼鏡看懂地形"></a>
### 用飛控眼鏡看懂地形

將**飛控眼鏡**戴在頭部欄位。駕駛時左側小地圖跟隨目前的偵查無人機；回到地面後，顯示最近一架正在回傳的偵查機。已標記生物會顯示方向箭頭和約 1.5 秒的軌跡。

- **只裝高程測繪：** 視線以下的點呈青色，以上呈琥珀色，方便判斷階梯、屋頂和落差。
- **再裝高斯潑濺：** 無人機周圍 24 格和鏡頭前方最遠 64 格都會採樣。近處點較密；鏡頭內同一表面的累積速度是周邊的三倍。慢慢掃過洞口，再對著岩壁停留，散點便會連成彩色表面與邊線。
- **這不是即時地圖：** 只採集無人機實際看見的第一層表面。轉向牆後仍看得到已掃描輪廓，但不會顯示未掃過的牆後空間。成形輪廓最多保留約三分鐘，橙色生物回波約 1.5 秒；摘下眼鏡會清除記錄。

**為什麼影像突然變灰？** 高斯潑濺運作時，鏡頭三格內保留彩色，四格外只剩三階灰階。摘下眼鏡只會隱藏點雲。若要恢復一般影像，先收回無人機，再於改裝介面關閉高斯潑濺。

<a id="zh-hant-遙控器與編隊"></a>
### 遙控器與編隊

有多架無人機時，右鍵**無人機遙控器**即可指定機體，不必靠 V 猜測。左側選機體，右側查看電量、位置與配件。地圖上方為北，滾輪縮放，點擊地圖可移動中心。空白地圖代表尚未採集資料；一般測繪會保留最近 512 個地表格，收回再放飛仍可接續查看。

**一次放飛多架：** 每個放飛箱可裝四架，同一機主可上下堆疊兩層。拿機體右鍵存入，空手右鍵取出。替每架裝好電池並保持箱頂暢通；在 128 格內面向自己的放飛箱，確認視線無阻，再開啟遙控器選擇放飛一架或全部放飛。沒電、出口受阻或達到上限時，機體仍留在箱內。

同一箱組放出的機體會自動編隊，每位玩家預設最多部署八架。選取編隊成員時實際駕駛領機；可在地圖下方切換緊密、標準、寬鬆三種間距。各機獨立耗電，也會各自撞上障礙物。領機離隊後，重新接入接替的機體即可。

<a id="zh-hant-常見問題"></a>
### 常見問題

**新銅電池為什麼只有 25%？** 這就是滿電。銅電池約可使用 2.5 分鐘，石墨電池約 10 分鐘；懸停也會耗電。一般飛行時電量耗盡會自動開始回收。

**如何更換電池？** 手持無人機，另一手拿新電池，對空氣潛行右鍵即可換上並退回舊電池。已部署機體則不同：手拿電池潛行右鍵，有電池時會先拆下，空槽才會裝入。

**能接入但滿屏雜訊，無法飛行？** 先檢查電池。近處正常、飛遠才模糊或操作遲緩，通常是接近鏈路邊緣。飛近一點，或下次安裝訊號模組。廣播控制可延長鏈路，但不保證遠方區塊持續載入。

**撞壞了怎麼辦？** 找到殘骸後由機主潛行右鍵拾回。主動引爆不會留下可回收的完整機體。切換維度前建議先收機。

**容易暈嗎？** 在遊戲選項開啟 **Descrycraft 設定**，先試舒適模式，再降低鏡頭動感與影像干擾。也可切回舊版飛行操控，或分別關閉儀表和按鍵提示。

<details>
<summary>常用指令與多人連線排查</summary>

- `/descrycraft shake false`：關閉本機鏡頭震動。改為 `true` 可恢復；不帶參數可查看狀態。
- `/descrycraft doorinteract false`：關閉此世界的無人機開門功能。改為 `true` 可恢復；不帶參數可查看狀態。
- `/descrycraft dimension`：查看目前維度、上次記錄維度和無人機狀態。
- 加入伺服器時版本不符：本版使用網路協定 9。請確認所有人安裝同一份正式版 JAR，而非只有檔名相同。

</details>

---

**NKVDS** 主導開發並維護 Descrycraft Mix。原專案 [Descrycraft](https://github.com/WHEVEN1924/Descrycraft) 由 Dr0wse486 和 WHEVEN1924 開發。模組程式碼採用 [AGPL-3.0-only](LICENSE) 授權。

無人機基礎模型由 **Tripo AI** 生成，WHEVEN1924 在 Blender 中編輯，Dr0wse486 將模型整合至模組。詳見[模型署名與 CC BY 4.0 聲明](src/main/resources/META-INF/THIRD_PARTY_NOTICES.md)。

---

<a id="français"></a>
## Français

**Minecraft: Java Edition 26.3 · NeoForge · Java 25**


Envoyez un drone de reconnaissance dans un canyon pour repérer une entrée de grotte, stationnez-le près d'une falaise et orientez sa caméra vers un coffre lointain. Avec les lunettes de pilotage, une grotte sombre révèle des contours bleus et violets. Appuyez sur **V** pour reprendre votre vue : le drone reste déployé. Appuyez sur **R** pour le récupérer.

[Télécharger le JAR Mix 1.0.0](https://github.com/NOVVLA/Descrycraft-Mix/releases/download/1.0.0/Descrycraft-1.0.0.jar) · [Toutes les recettes](docs/recipes.md) · [Commandes](#fr-commandes-par-défaut) · [Modules](#fr-guide-des-modules) · [FAQ](#fr-faq)

<p align="center">
  <img src="docs/drone-preview-blue.png" width="48%" alt="Drone de reconnaissance à lumières cyan">
  <img src="docs/drone-preview-red.png" width="48%" alt="Drone explosif à lumières rouges">
</p>

<a id="fr-installation"></a>
### Installation

Placez `Descrycraft-1.0.0.jar` dans le dossier `mods` d'une instance **Minecraft 26.3 avec NeoForge**. En multijoueur, installez le même JAR sur le serveur et chez chaque joueur. Certains anciens builds de test portaient aussi le numéro 1.0.0 : remplacez-les et ne chargez pas les deux versions en même temps.

Ce guide concerne la [version Mix 1.0.0](https://github.com/NOVVLA/Descrycraft-Mix/releases/tag/1.0.0), compilée avec NeoForge 26.3.0.115. Consultez le [code source de cette version](https://github.com/NOVVLA/Descrycraft-Mix/tree/1.0.0) et la [branche de développement 26.3](https://github.com/NOVVLA/Descrycraft-Mix/tree/dev/Drone-Flight-Overhaul). Le code de jeu sur `main` correspond encore à l'ancienne version 1.21.1. Pour jouer, téléchargez le JAR, pas l'archive des sources.

<a id="fr-premier-vol"></a>
### Premier vol

Commencez par un **drone de reconnaissance** et une **batterie en cuivre**. La télécommande, les lunettes et les modules ne sont pas indispensables au décollage.

1. **Fabriquez le châssis.** Placez un bloc de redstone au centre de la grille et un lingot de fer au-dessus, en dessous, à gauche et à droite. Pour une hélice, placez un lingot de fer entre deux pépites de fer ; fabriquez-en quatre.
2. **Assemblez le drone.** Placez le châssis au centre et une hélice dans chaque coin. Pour une batterie en cuivre, mettez trois lingots d'or sur la rangée du haut, puis cuivre, poudre de redstone, cuivre sur les deux rangées suivantes.
3. **Installez la batterie.** Tenez le drone dans la main principale et la batterie dans l'autre, puis faites Maj-clic droit dans l'air. Vérifiez la charge dans l'infobulle du drone.
4. **Déployez-le.** Clic droit sur le côté d'un bloc ordinaire pour le placer en vol stationnaire, ou clic droit dans l'air pour le lancer vers l'avant. Pour un premier essai, placez-le près de vous.
5. **Pilotez.** Appuyez sur **V** pour vous connecter. Orientez avec la souris, montez avec Espace et avancez avec **W**. Le drone continue brièvement sur sa lancée après le relâchement ; ralentissez avant une grotte.
6. **Récupérez-le.** Appuyez sur **R** et attendez environ trois secondes : le drone, ses accessoires et sa charge restante reviennent dans l'inventaire. Vous pouvez aussi vous approcher, libérer vos deux mains et faire Maj-clic droit.

**Sécurisez d'abord votre position.** En pilotage à distance, votre personnage reste sur place. Le drone voit devant lui, pas forcément les créatures qui approchent derrière vous.

<a id="fr-commandes-par-défaut"></a>
### Commandes par défaut

Modifiez les conflits dans **Options → Contrôles → Raccourcis → Drone**. Les déplacements, la furtivité et le sprint utilisent vos raccourcis Minecraft habituels.

| Touche | Utilisation | Action |
| --- | --- | --- |
| **V** | Déconnecté ou en pilotage | Se connecter au drone disponible le plus proche ou quitter le pilotage. Un drone déconnecté reste déployé et consomme de l'énergie. |
| **G** | Déploiement rapide | Lance d'abord le drone sélectionné, sinon en cherche un dans l'inventaire. Sélectionnez-en un si vous en portez plusieurs. |
| **R** | Rappel à distance | Rappelle le drone piloté ou, sinon, la cible récupérable la plus proche. La formation revient ensemble. |
| **H** | Module Suivi installé | Active/désactive le suivi sans connexion ; le pilotage manuel reste prioritaire. |
| **Souris, W / S, A / D** | Vol normal | Orienter, avancer/reculer et se déplacer latéralement. Regarder vers le bas en appuyant sur W fait descendre le drone. |
| **Espace / Maj gauche** | Vol normal | Monter / descendre. En mode réacteur, augmenter / réduire les gaz. |
| **C** | Vol normal | Appui bref : tonneau ; maintenir : rotation continue ; relâcher : remise à plat. Maintenez C et appuyez sur Sprint pour accélérer le tonneau. |
| **Alt gauche / molette** | Vol normal avec nacelle optique | Maintenez Alt et bougez la souris pour orienter la caméra indépendamment ; relâchez pour la recentrer. La molette choisit 1×, 2×, 4× ou 8×. |
| **Clic droit** | En pilotage | Ouvre/ferme manuellement portes, trappes et barrières à environ 5 blocs devant le drone. Impossible d'ouvrir un coffre à distance. |
| **B** | Drone explosif en main principale, non connecté | Ouvre la roue d'équipement. Choisissez avec la souris ou la molette, clic gauche pour confirmer, clic droit pour annuler. |
| **Ctrl gauche** | Drone explosif en vol normal | Appuyez sur Sprint pour lancer une accélération. Indisponible avec passager, en mode réacteur ou pendant un tonneau accéléré. |
| **X** | Pilotage d'un drone explosif | Détonation manuelle. Indisponible avec passager ou pendant une accélération. |

<a id="fr-choisir-un-drone"></a>
### Choisir un drone

**Drone de reconnaissance (lumière cyan).** Marquage des créatures et cartographie du terrain intégrés. Portée de scan vers l'avant de 48 blocs par défaut, avec vérification des côtés et de l'arrière à courte portée. Idéal pour s'orienter, observer le terrain, repérer les conteneurs et créer des nuages de points. L'affichage indique direction, vitesse, hauteur, état, signal et batterie.

**Drone explosif (lumière rouge).** Ajoutez un bloc de redstone au milieu de la rangée supérieure de la recette du drone de reconnaissance. Il croise plus vite, mais ne dispose ni du scan ni de la cartographie et son image s'estompe plus tôt. L'explosion aérienne par défaut inflige brièvement des effets d'éclats et de suppression aux créatures proches. Les charges explosives et fumigènes sont deux options incompatibles. Le drone est consommé à la détonation et ne peut pas être récupéré.

Changer la charge avec **B** prend environ 10 secondes. Gardez le même objet dans la main principale : changer de raccourci d'inventaire annule l'opération. En Survie, l'accessoire demandé doit être dans l'inventaire ; celui qui est remplacé est rendu.

<a id="fr-guide-des-modules"></a>
### Guide des modules

**Installation sur l'établi, activation dans l'interface portative.** Entourez une poudre de redstone de huit lingots de fer pour fabriquer l'établi de modules. Gardez drone et accessoires dans l'inventaire, ouvrez l'établi et choisissez le drone avec la molette. Clic gauche pour installer, clic droit pour retirer. Pour activer un module individuellement, tenez le drone sans batterie dans l'autre main et faites Maj-clic droit. Clic gauche pour activer/désactiver, clic droit pour retirer ; faites glisser le modèle pour le faire pivoter.

<a id="fr-modules-communs"></a>
#### Modules communs

| Module | Effet |
| --- | --- |
| Module de signal I | Porte la portée de commande par défaut de 64 à 96 blocs. |
| Module de signal II | Nécessite I. Les deux actifs, la portée atteint 128 blocs ; retirez II en premier. |
| Débridage de vitesse | Augmente d'au moins 20 % la vitesse de croisière normale ; relâchez plus tôt avant les virages. |
| Module de suivi | Appuyez sur H à pied pour suivre votre itinéraire ; appuyez de nouveau pour arrêter. |
| Contrôle longue portée | Porte la portée de commande à 1 024 blocs, sans cumul avec la portée de signal normale. Au-delà de 32 blocs, couleurs et fréquence d'image diminuent progressivement. |
| Module réacteur | Inclut le contrôle longue portée. Après installation d'une batterie, clic droit en tenant le drone pour le déployer et s'y connecter automatiquement. Souris pour orienter, Espace pour accélérer, Maj pour ralentir jusqu'au vol stationnaire. La nacelle ne bouge pas indépendamment en mode réacteur. Durabilité séparée ; une collision violente peut détruire le drone. |
| Harnais monoplace | Le propriétaire fait clic droit sur le drone déployé et alimenté pour monter à bord ; prévoyez de l'espace au-dessus. Appuyez sur V pour quitter, puis accroupissez-vous pour descendre lentement pendant environ cinq secondes. Rappel à distance impossible avec un passager. |

<a id="fr-modules-de-reconnaissance"></a>
#### Modules de reconnaissance

| Module | Effet |
| --- | --- |
| Renforcement de reconnaissance | Portée de scan des créatures de 48 à 72 blocs et champ de vision de 110° à 165° ; augmente aussi la portée de scan des conteneurs. |
| Marqueur de conteneurs | Marque les conteneurs visibles admissibles, comme coffres et tonneaux. Le renforcement n'est pas nécessaire. |
| Radar de menace | Recherche les menaces dans un rayon de 32 blocs autour du **joueur** ; l'alerte augmente à moins de 24 blocs. Orange : créatures ; rouge : autres joueurs. |
| Nacelle optique | Permet de regarder sur le côté sans tourner le drone. Sur une liaison standard, repousse les interférences vidéo d'environ 32 à 48 blocs. |
| Cartographie d'altitude | Profondeur vers le bas portée de 32 à 64 blocs et enregistrement de l'altitude. Les lunettes affichent aussi les échantillons de surface des cinq dernières secondes. |
| Gaussian Splatting | Nécessite la cartographie d'altitude. Une observation prolongée forme des contours en fausses couleurs, mais réduit fortement le relief de l'image vidéo lointaine. |

<a id="fr-charges-du-drone-explosif"></a>
#### Charges du drone explosif

| Charge | Différence avec l'explosion par défaut |
| --- | --- |
| Ogive explosive | Effet plus concentré, dans une zone plus petite, et davantage de blocs détruits. Les dégâts au terrain dépendent des règles du monde et de la protection des claims. |
| Ogive fumigène | Produit une fumée dense pendant environ 15 secondes, sans dégâts directs. Elle passe par les ouvertures et est bloquée par les murs. |

Désactiver un module prérequis désactive aussi ses dépendances. Réactivez-le d'abord, puis réactivez séparément le module dépendant. Dans les anciennes sauvegardes, placez seul l'ancien panneau de personnalisation ou panneau d'attaque dans la grille pour récupérer un châssis ; ils ne sont plus requis.

**Suggestions :** pour une première mine, combinez Nacelle optique et Marqueur de conteneurs ; pour cartographier une grotte, Cartographie d'altitude, Gaussian Splatting et lunettes ; pour explorer seul, Suivi et Radar de menace.

<a id="fr-comprendre-le-terrain-avec-les-lunettes"></a>
### Comprendre le terrain avec les lunettes

Portez les **lunettes de pilotage** dans l'emplacement de tête. En vol, la mini-carte suit le drone de reconnaissance piloté ; au sol, elle affiche le drone de reconnaissance qui transmet le plus proche. Les créatures marquées ont une flèche de direction et une trace d'environ 1,5 seconde.

- **Cartographie d'altitude seule :** échantillons sous la ligne de vue en cyan, au-dessus en ambre. Pratique pour repérer marches, toits et dénivelés.
- **Avec Gaussian Splatting :** échantillonne à 24 blocs autour du drone et jusqu'à 64 blocs devant la caméra. Les points proches sont plus denses ; une surface dans le champ s'accumule trois fois plus vite qu'en périphérie. Balayez lentement l'entrée, puis observez un mur pour relier les points en surfaces colorées et arêtes.
- **Ce n'est pas une carte en temps réel :** seule la première surface réellement vue est échantillonnée. Les contours déjà scannés restent visibles après avoir tourné, mais les pièces non observées derrière un mur n'apparaissent pas. Les contours durent environ trois minutes au maximum ; les échos orange, 1,5 seconde. Retirer les lunettes efface ces données.

**Pourquoi l'image devient-elle grise ?** Avec Gaussian Splatting, l'image reste colorée à moins de trois blocs de la caméra ; au-delà de quatre blocs, seules trois nuances de gris subsistent. Retirer les lunettes masque seulement le nuage de points. Pour retrouver la vidéo normale, récupérez le drone et désactivez Gaussian Splatting dans son interface.

<a id="fr-télécommande-et-formations"></a>
### Télécommande et formations

Avec plusieurs drones, faites clic droit sur la **télécommande** pour en choisir un directement. La liste de gauche permet de sélectionner un drone ; à droite figurent charge, position et accessoires. Le nord est en haut ; molette pour zoomer, clic sur la carte pour déplacer son centre. Une carte vide signifie qu'aucune donnée n'a encore été relevée. La cartographie normale conserve les 512 dernières cellules de surface, même après récupération et redéploiement.

**Déployer plusieurs drones :** chaque caisse de lancement contient quatre drones ; un propriétaire peut empiler deux caisses. Clic droit avec un drone pour le ranger, mains vides pour en sortir un. Chargez chaque drone et laissez le dessus libre. À moins de 128 blocs, regardez la caisse avec une ligne de vue dégagée, ouvrez la télécommande et choisissez un drone ou tous. Un drone sans charge, bloqué à la sortie ou au-delà de la limite reste dans la caisse.

Les drones lancés depuis une même caisse forment automatiquement un groupe ; la limite par défaut est de huit drones déployés par joueur. Sélectionner un membre fait piloter le chef de groupe. Réglez l'écartement sur serré, normal ou large sous la carte. Chaque drone consomme sa propre énergie et peut heurter des obstacles. Si le chef quitte le groupe, connectez-vous à son remplaçant.

<a id="fr-faq"></a>
### FAQ

**Pourquoi une batterie en cuivre neuve affiche-t-elle 25 % ?** C'est sa charge maximale. Elle dure environ 2 min 30 ; une batterie au graphite environ 10 minutes. Le vol stationnaire consomme aussi de l'énergie. En vol normal, une batterie vide déclenche le rappel automatique.

**Comment changer la batterie ?** Drone en main, batterie neuve dans l'autre : Maj-clic droit dans l'air remplace la batterie et rend l'ancienne. Pour un drone déployé, Maj-clic droit avec une batterie retire d'abord celle déjà installée ; une batterie neuve n'est installée que si l'emplacement est vide.

**Connexion établie, mais écran brouillé et drone immobile ?** Vérifiez d'abord la batterie. Une image nette à proximité qui devient floue avec des commandes lentes indique généralement la limite de liaison. Rapprochez-vous ou installez un module de signal. Le contrôle longue portée prolonge la liaison sans garantir le chargement des chunks lointains.

**Le drone est détruit : que faire ?** Retrouvez l'épave ; son propriétaire peut la récupérer avec Maj-clic droit. Une détonation volontaire ne laisse pas de drone intact récupérable. Rappelez vos drones avant de changer de dimension.

**Mal des transports ?** Dans les options, ouvrez **Descrycraft Settings**. Essayez le mode confort, puis réduisez les mouvements de caméra et les interférences vidéo. Vous pouvez revenir aux commandes de vol classiques ou désactiver séparément instruments et rappels de touches.

<details>
<summary>Commandes et dépannage multijoueur</summary>

- `/descrycraft shake false` désactive les secousses pour vous. `true` les réactive ; sans argument, affiche l'état.
- `/descrycraft doorinteract false` désactive l'interaction avec les portes dans ce monde. `true` la réactive ; sans argument, affiche l'état.
- `/descrycraft dimension` affiche la dimension actuelle, la dernière enregistrée et l'état des drones.
- En cas d'incompatibilité à la connexion : cette version utilise le protocole réseau 9. Tous les joueurs doivent installer le même JAR officiel, pas seulement des fichiers portant le même nom.

</details>

---

**NKVDS** dirige le développement et assure la maintenance de Descrycraft Mix, basé sur [Descrycraft](https://github.com/WHEVEN1924/Descrycraft) de Dr0wse486 et WHEVEN1924. Le code du mod est sous licence [AGPL-3.0-only](LICENSE).

Le modèle de base du drone a été généré avec **Tripo AI**, puis modifié dans Blender par WHEVEN1924 et intégré au mod par Dr0wse486. Voir les [crédits du modèle et la mention CC BY 4.0](src/main/resources/META-INF/THIRD_PARTY_NOTICES.md).

---

<a id="русский"></a>
## Русский

**Minecraft: Java Edition 26.3 · NeoForge · Java 25**


Отправьте разведывательный дрон в каньон, чтобы найти вход в пещеру, зависните у скалы и поверните камеру к далёкому сундуку. Наденьте очки пилота, чтобы увидеть сине-фиолетовые контуры в тёмной пещере. Нажмите **V**, чтобы вернуться к своему виду, оставив дрон снаружи; нажмите **R**, чтобы вернуть его.

[Скачать JAR Mix 1.0.0](https://github.com/NOVVLA/Descrycraft-Mix/releases/download/1.0.0/Descrycraft-1.0.0.jar) · [Все рецепты](docs/recipes.md) · [Управление](#ru-управление-по-умолчанию) · [Модули](#ru-справочник-по-модулям) · [Частые вопросы](#ru-частые-вопросы)

<p align="center">
  <img src="docs/drone-preview-blue.png" width="48%" alt="Разведывательный дрон с голубой подсветкой">
  <img src="docs/drone-preview-red.png" width="48%" alt="Взрывной дрон с красной подсветкой">
</p>

<a id="ru-установка"></a>
### Установка

Поместите `Descrycraft-1.0.0.jar` в папку `mods` экземпляра **Minecraft 26.3 с NeoForge**. Для сетевой игры тот же JAR должен быть установлен на сервере и у каждого игрока. Некоторые старые тестовые сборки также назывались 1.0.0: замените их и не загружайте обе версии одновременно.

Это руководство относится к [релизу Mix 1.0.0](https://github.com/NOVVLA/Descrycraft-Mix/releases/tag/1.0.0), собранному с NeoForge 26.3.0.115. См. [исходный код релиза](https://github.com/NOVVLA/Descrycraft-Mix/tree/1.0.0) и [ветку разработки для 26.3](https://github.com/NOVVLA/Descrycraft-Mix/tree/dev/Drone-Flight-Overhaul). Игровой код в `main` всё ещё относится к старой версии 1.21.1. Для игры скачайте JAR, а не архив исходников.

<a id="ru-первый-полёт"></a>
### Первый полёт

Для начала достаточно **разведывательного дрона** и **медной батареи**. Пульт, очки и модули для первого взлёта не нужны.

1. **Создайте корпус.** Положите блок редстоуна в центр верстака, а железные слитки — сверху, снизу, слева и справа. Для пропеллера расположите железный слиток между двумя железными самородками; сделайте четыре штуки.
2. **Соберите дрон.** Поместите корпус в центр, пропеллеры — по углам. Для медной батареи заполните верхний ряд золотыми слитками, а средний и нижний ряды — медный слиток, редстоуновая пыль, медный слиток.
3. **Установите батарею.** Возьмите дрон в основную руку, батарею — во вторую и присядьте, щёлкнув правой кнопкой по воздуху. Убедитесь по подсказке предмета, что заряд есть.
4. **Запустите дрон.** Щёлкните правой кнопкой по боку обычного блока, чтобы оставить дрон зависшим рядом, либо по воздуху, чтобы бросить его вперёд. Для первого раза разместите его поблизости.
5. **Управляйте.** Нажмите **V**, чтобы подключиться. Поворачивайте мышью, поднимайтесь Пробелом и слегка нажимайте **W** для движения вперёд. После отпускания клавиш дрон ещё немного скользит — сбросьте скорость до входа в пещеру.
6. **Верните дрон.** Нажмите **R** и подождите около трёх секунд: дрон, модули и остаток заряда вернутся в инвентарь. Можно подойти к нему с пустыми руками и щёлкнуть правой кнопкой, присев.

**Сначала обезопасьте себя.** При обычном дистанционном управлении персонаж остаётся на месте. Дрон видит перед собой, но может не заметить моба, который подкрадывается сзади к вам.

<a id="ru-управление-по-умолчанию"></a>
### Управление по умолчанию

Конфликты клавиш настраиваются в **Настройки → Управление → Назначение клавиш → Дрон**. Перемещение, приседание и бег используют обычные назначения Minecraft.

| Клавиша | Когда | Действие |
| --- | --- | --- |
| **V** | Не подключён или во время пилотирования | Подключиться к ближайшему доступному своему дрону или выйти из режима пилотирования. Отключённый дрон остаётся снаружи и расходует заряд. |
| **G** | Быстрый запуск | Сначала запускает выбранный дрон, иначе ищет его в инвентаре. Если дронов несколько, сначала выберите нужный. |
| **R** | Дистанционный возврат | Возвращает пилотируемый дрон или ближайший доступный; строй возвращается вместе. |
| **H** | Установлен модуль следования | Переключает следование и зависание без подключения; ручное управление имеет приоритет. |
| **Мышь, W / S, A / D** | Обычный полёт | Поворот, движение вперёд/назад и боковое перемещение. Если смотреть вниз и нажать W, дрон опустится. |
| **Пробел / левый Shift** | Обычный полёт | Подъём / снижение. В реактивном режиме увеличивает / уменьшает тягу. |
| **C** | Обычный полёт | Короткое нажатие — переворот; удержание — непрерывное вращение; отпускание — выравнивание. Удерживайте C и нажмите бег для ускоренного переворота. |
| **Левый Alt / колёсико мыши** | Обычный полёт с оптическим подвесом | Удерживайте Alt и двигайте мышью, чтобы независимо поворачивать камеру; отпустите для центрирования. Колёсико выбирает увеличение 1×, 2×, 4× или 8×. |
| **Правая кнопка мыши** | Во время пилотирования | Вручную открывает и закрывает двери, люки и калитки примерно в пяти блоках перед дроном. Сундуки удалённо не открываются. |
| **B** | Взрывной дрон в основной руке, не подключён | Открывает меню боевой нагрузки. Выбор мышью или колёсиком, левая кнопка — подтвердить, правая — отменить. |
| **Левый Ctrl** | Взрывной дрон, обычный полёт | Нажмите клавишу бега, чтобы начать рывок. Недоступно с пассажиром, в реактивном режиме или при ускоренном перевороте. |
| **X** | Пилотирование взрывного дрона | Ручной подрыв. Недоступен с пассажиром или во время рывка. |

<a id="ru-выбор-дрона"></a>
### Выбор дрона

**Разведывательный дрон (голубая подсветка).** Встроены отметки существ и картографирование местности. По умолчанию сканирует до 48 блоков вперёд и проверяет близкие области сбоку и сзади. Подходит для навигации, изучения рельефа, отметки контейнеров и создания облаков точек. На экране отображаются направление, скорость, высота над землёй, состояние, сигнал и заряд.

**Взрывной дрон (красная подсветка).** Добавьте блок редстоуна в середину верхнего ряда рецепта разведывательного дрона. Он быстрее летит в обычном режиме, но не умеет сканировать и строить карту; изображение быстрее теряет чёткость. Стандартный воздушный подрыв ненадолго поражает существ поблизости осколками и подавляющим эффектом. Фугасная и дымовая боеголовки взаимоисключающие. После подрыва дрон уничтожается и не возвращается.

Смена боеголовки клавишей **B** занимает около 10 секунд. Не меняйте предмет в основной руке: переключение панели быстрого доступа отменяет операцию. В режиме выживания нужный модуль должен быть в инвентаре, а снятый модуль возвращается.

<a id="ru-справочник-по-модулям"></a>
### Справочник по модулям

**Устанавливайте модули на верстаке, переключайте в ручном интерфейсе.** Для верстака модулей окружите одну редстоуновую пыль восемью железными слитками. Держите дрон и детали в инвентаре, откройте верстак и выберите дрон колёсиком. Левая кнопка устанавливает, правая снимает. Чтобы переключить отдельную функцию, держите дрон в руке, а вторую оставьте пустой (без батареи), затем присядьте и щёлкните правой кнопкой. Левая кнопка включает/выключает, правая снимает; перетаскивайте модель для вращения.

<a id="ru-общие-модули"></a>
#### Общие модули

| Модуль | Эффект |
| --- | --- |
| Модуль сигнала I | Увеличивает стандартную дальность управления с 64 до 96 блоков. |
| Модуль сигнала II | Требует I. С обоими включёнными модулями дальность — 128 блоков; снимайте II первым. |
| Снятие ограничения скорости | Повышает максимальную обычную скорость не менее чем на 20 %; перед поворотом отпускайте управление заранее. |
| Модуль следования | Нажмите H во время пешего исследования, чтобы дрон следовал по вашему маршруту; повторное нажатие останавливает его. |
| Дальнее управление | Устанавливает радиус управления 1 024 блока вместо сложения с обычной дальностью сигнала. Дальше 32 блоков цвет и частота кадров видео постепенно ухудшаются. |
| Реактивный модуль | Включает дальнее управление. Установив батарею, щёлкните правой кнопкой, держа дрон, — он запустится и подключится автоматически. Мышь — поворот, Пробел — добавить тягу, Shift — снизить до зависания. В реактивном режиме камера не поворачивается независимо. У модуля отдельная прочность; сильное столкновение может уничтожить дрон. |
| Одноместная подвеска | Владелец щёлкает правой кнопкой по развёрнутому заряженному дрону, чтобы сесть и управлять им; над головой нужно место. Нажмите V, чтобы выйти, затем присядьте для медленного спуска длительностью около пяти секунд. Дистанционный возврат с пассажиром невозможен. |

<a id="ru-модули-разведывательного-дрона"></a>
#### Модули разведывательного дрона

| Модуль | Эффект |
| --- | --- |
| Усиление разведки | Дальность сканирования существ увеличивается с 48 до 72 блоков, угол обзора — со 110° до 165°; также расширяется сканирование контейнеров. |
| Отметка контейнеров | Отмечает доступные видимые контейнеры, например сундуки и бочки. Усиление разведки не требуется. |
| Радар угроз | Ищет угрозы в радиусе 32 блоков вокруг **игрока**; предупреждение усиливается в пределах 24 блоков. Оранжевый — мобы, красный — другие игроки. |
| Оптический подвес | Позволяет смотреть в стороны, не поворачивая дрон. При обычном соединении помехи начинаются примерно на 48, а не на 32 блоках. |
| Картографирование высот | Увеличивает глубину сканирования вниз с 32 до 64 блоков и записывает высоту. Очки показывают образцы поверхности за последние пять секунд. |
| Гауссово сплаттинг-картирование | Требует картографирования высот. Длительное наблюдение создаёт ложные цветовые контуры, но вдали обычное изображение почти теряет глубину. |

<a id="ru-боеголовки-взрывного-дрона"></a>
#### Боеголовки взрывного дрона

| Боеголовка | Отличие от стандартного подрыва |
| --- | --- |
| Фугасная | Эффект сосредоточен в меньшей области и разрушает больше блоков. Разрушение зависит от правил мира и защиты территории. |
| Дымовая | Оставляет густой дым примерно на 15 секунд и не наносит прямого урона. Дым проходит через щели и задерживается стенами. |

Отключение необходимого модуля также отключает зависимые модули. Сначала включите необходимый модуль, затем зависимый. В старых мирах старую плату настройки или плату атаки можно положить в сетку крафта отдельно, чтобы получить корпус дрона; теперь они не обязательны.

**Рекомендуемые сборки:** для первой шахты — Оптический подвес + Отметка контейнеров; для карты пещеры — Картографирование высот + Гауссово сплаттинг-картирование + очки; для одиночного путешествия — Следование + Радар угроз.

<a id="ru-изучение-местности-в-очках"></a>
### Изучение местности в очках

Наденьте **очки пилота** в слот головы. Во время пилотирования мини-карта слева следует за текущим разведывательным дроном; на земле показывает ближайший передающий сигнал дрон. У отмеченных существ есть стрелка направления и след примерно на 1,5 секунды.

- **Только картографирование высот:** точки ниже линии взгляда голубые, выше — янтарные. Так проще оценивать ступени, крыши и перепады высот.
- **С Гауссовым сплаттинг-картированием:** сканируются 24 блока вокруг дрона и до 64 блоков перед камерой. Рядом точки плотнее; поверхность в кадре накапливается в три раза быстрее, чем на краю. Медленно осмотрите вход в пещеру, затем задержитесь у стены, чтобы точки соединились в цветные поверхности и линии.
- **Это не карта в реальном времени:** сканируется только первая поверхность, которую действительно видит дрон. Ранее полученные контуры сохраняются при повороте камеры, но комнаты за непросканированной стеной не отображаются. Сформированные контуры хранятся около трёх минут, оранжевые следы существ — около 1,5 секунды. Снятие очков очищает эти данные.

**Почему изображение стало серым?** При активном Гауссовом сплаттинг-картировании изображение цветное в пределах трёх блоков от камеры; дальше четырёх блоков остаются только три оттенка серого. Снятие очков скрывает лишь облако точек. Чтобы вернуть обычное видео, верните дрон и отключите модуль в интерфейсе настройки.

<a id="ru-пульт-и-построения"></a>
### Пульт и построения

Если дронов несколько, щёлкните правой кнопкой по **пульту управления дроном**, чтобы выбрать нужный. Слева выбирается дрон, справа отображаются заряд, координаты и модули. Север находится сверху; колёсико меняет масштаб, щелчок по карте перемещает её центр. Пустая карта означает, что данные ещё не собраны. Обычная карта хранит последние 512 ячеек поверхности даже после возврата и повторного запуска.

**Запуск нескольких дронов:** в контейнер запуска помещаются четыре дрона; владелец может поставить два контейнера друг на друга. Щёлкните правой кнопкой с дроном в руке, чтобы положить его, или с пустыми руками, чтобы забрать. Зарядите дроны и не закрывайте верх контейнера. В пределах 128 блоков смотрите на свой контейнер при открытом обзоре, затем откройте пульт и выберите запуск одного или всех дронов. Дроны без заряда, с заблокированным выходом или сверх лимита останутся внутри.

Дроны из одного контейнера автоматически образуют строй; стандартный предел — восемь развёрнутых дронов на игрока. Выбор участника позволяет управлять ведущим дроном. Под картой можно выбрать плотный, стандартный или свободный интервал. Каждый дрон расходует заряд отдельно и самостоятельно сталкивается с препятствиями. Если ведущий покинет строй, подключитесь к заменившему его дрону.

<a id="ru-частые-вопросы"></a>
### Частые вопросы

**Почему у новой медной батареи только 25 %?** Это полный заряд. Медная батарея работает около 2,5 минуты, графитовая — около 10 минут. Зависание тоже расходует энергию. В обычном полёте разряженный дрон начинает автоматический возврат.

**Как поменять батарею?** Дрон в одной руке, новая батарея в другой: присядьте и щёлкните правой кнопкой по воздуху — батарея заменится, старая вернётся. Для развёрнутого дрона щелчок с батареей сначала снимает установленную; новая ставится только в пустой слот.

**Подключиться удалось, но экран в помехах и дрон не летит.** Сначала проверьте батарею. Если рядом изображение нормальное, а вдали оно размывается и управление запаздывает, вы близко к пределу связи. Подлетите ближе или установите модуль сигнала. Дальнее управление продлевает связь, но не гарантирует загрузку удалённых чанков.

**Дрон разбился. Что делать?** Найдите обломки; владелец может присесть и щёлкнуть по ним правой кнопкой, чтобы забрать. После ручного подрыва целого дрона не остаётся. Возвращайте дроны перед сменой измерения.

**Укачивает?** В настройках игры откройте **Descrycraft Settings**. Включите режим комфорта, затем уменьшите движение камеры и помехи видеосвязи. Можно также вернуть старое управление полётом или отдельно выключить индикаторы и подсказки клавиш.

<details>
<summary>Команды и диагностика сетевой игры</summary>

- `/descrycraft shake false` отключает тряску камеры для вас. `true` включает её; без параметра показывает состояние.
- `/descrycraft doorinteract false` отключает взаимодействие дронов с дверями в этом мире. `true` включает его; без параметра показывает состояние.
- `/descrycraft dimension` показывает текущее и последнее измерения, а также состояние дронов.
- Если при входе появляется несовпадение версий: в этом релизе используется сетевой протокол 9. У всех должен быть установлен один и тот же официальный JAR, а не просто файлы с одинаковым названием.

</details>

---

**NKVDS** руководит разработкой и поддерживает Descrycraft Mix. В основе проекта лежит [Descrycraft](https://github.com/WHEVEN1924/Descrycraft) авторов Dr0wse486 и WHEVEN1924. Код мода распространяется по лицензии [AGPL-3.0-only](LICENSE).

Исходная модель дрона создана с помощью **Tripo AI**. WHEVEN1924 отредактировал её в Blender, а Dr0wse486 добавил в мод. Подробнее в [сведениях об авторах модели и лицензии CC BY 4.0](src/main/resources/META-INF/THIRD_PARTY_NOTICES.md).
