# Descrycraft Mix 变更日志

继续开发 Minecraft 26.3 请使用 `dev/Drone-Flight-Overhaul`。默认分支 `main` 的游戏代码仍为 1.21.1。

## 1.1.0（开发版，2026-12-12）

- 新增[铜版曝光相机与综合拍摄相机](README.md#观察相机)，支持自动取景、铜版叠印、独立照片、生物标注和实时热成像。[查看配方](docs/recipes.md)
- 铜版相机累计工作 10 个游戏日，运行期间保持十字形的 5 个区块加载。玩家击杀已拍摄的生物获得原掉落 15 倍的经验。
- 修复远程驾驶时本体脚下的区块移出客户端缓存后可能穿地的问题。撞毁、断联或主动退出后，等待本体所在区块恢复再继续移动。此修复需要更新客户端。
- 网络协议升至 11。服务端和客户端需同步更新。新增 CameraCheck 专用服务器测试，覆盖取景、取回、区块票、寿命、相册、经验和重启恢复。

## 1.0.2（开发版，2026-12-12）

- 新增战壕潜望镜、贴眼模型和诱饵模块。[查看操作](README.md#战壕潜望镜与共享标记)与[合成配方](docs/recipes.md)。
- 开镜时按 Q 向同维度所有玩家共享生物标记，显示发光轮廓和实时地图位置。原版地图、遥控器和飞控眼镜都不要求预先测绘。
- 按 M 共享地点，仅向佩戴飞控眼镜的玩家同步。遥控器增加标记派遣，支持侦察、红光诱敌与撞击。服务器验证视线、标记编号、机主、机体和模块状态。
- 网络协议升级为 10。客户端与服务端都需要更新到 1.0.2。新增 ScopeCheck 和 ScopeOrderCheck 专用服务端回归。

## 1.0.1（开发版，2026-12-12）

[功能提交 2d47530](https://github.com/NOVVLA/Descrycraft-Mix/commit/2d4753030ad52e4fb755310cf815352d52caf082) · [与 1.0.0 对比](https://github.com/NOVVLA/Descrycraft-Mix/compare/1.0.0...2d4753030ad52e4fb755310cf815352d52caf082)

### 烟雾对生物生效

- 玩家脚部或眼睛进入实际烟区，追击者立即丢失目标。玩家可以自由进出，离开后可以再次被发现。
- 烟雾扩散到生物所在位置时，该生物停止自主移动，无法锁定烟外玩家。外面的生物会绕行，无法绕行时停在边界。
- 两片烟重叠时，最后一片消散才解除限制。烟雾不提供伤害免疫，也不清除已经飞出的箭。
- 沿用约 15 秒的烟雾持续时间和网络协议 9。联机需要服务器加载新版才有新的 AI 行为。安装时移走旧 JAR，不要同时加载两个版本。

### 开发入口

| 从哪里看 | 负责什么 |
| --- | --- |
| [SmokeClouds.java](src/main/java/dev/descrycraft/descrycraft/server/SmokeClouds.java) | 按维度记录实际扩散到的空气格，判断脚部、眼睛及移动路径是否进入烟区 |
| [SmokeAi.java](src/main/java/dev/descrycraft/descrycraft/server/SmokeAi.java) | 玩家入烟和烟区扩张时清理目标、攻击记忆和导航；处理重叠烟区内的停驻 |
| [Smoke 系列 Mixin](src/main/java/dev/descrycraft/descrycraft/mixin) 与 [注册表](src/main/resources/descrycraft.mixins.json) | 拦截重新索敌、AI 记忆写入、寻路节点及实际移动，包含监守者和末影龙的特殊逻辑 |
| [SmokeAiCheck.java](tools/server-check/SmokeAiCheck.java) | 使用临时服务端世界验证目标清除、绕路、穿越拦截、分批扩散、重叠与过期 |

### 复现与待验证项

使用 Java 25、NeoForge 26.3.0.115。在仓库根目录执行：

```sh
./gradlew --no-daemon build
python tools/verify_resources.py
python tools/smoke_server.py
```

Windows 下第一行用 `.\gradlew.bat --no-daemon build`。正式包在 `build/libs/Descrycraft-1.0.1.jar`。服务端测试会启动两次，要求 `build/server-smoke` 不存在；如需重跑，先把上次测试目录改名保留。

已通过构建、资源检查和专用服务端回归，覆盖僵尸、猪灵、监守者及被动生物。尚未逐一实测末影龙、凋灵、第三方生物和多人高负载场景。

## 1.0.0（2026-12-12）

[首个正式版](https://github.com/NOVVLA/Descrycraft-Mix/releases/tag/1.0.0)包含 26.3 适配、飞行操控、机队与编队、飞控眼镜、高程测绘和高斯泼溅。此版本的烟雾影响画面，不含 1.0.1 的生物索敌和寻路改动。
