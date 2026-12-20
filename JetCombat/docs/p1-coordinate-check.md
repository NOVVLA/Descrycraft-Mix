# P1 姿态坐标与符号核对

本文档基于只读核对 `dev/Drone-Flight-Overhaul` 分支下的 `DroneController.java`、`ReconDroneEntity.java`、`DroneRenderer.java`（另附两处直接耦合的辅助引用 `ClientEvents.java`、`ModNetwork.java`），确认 Minecraft `yaw`/`pitch`、OBJ 模型局部坐标、相机滚转与 `getViewVector` 的准确数学关系，并给出五个具体姿态的向量/屏幕预期及 P1 接入映射注意事项。

> **核对方法与边界**：全文结论来自源码静态推导与 3×3 旋转矩阵验算，**未改动任何 Java 文件**，也**未在运行中的游戏客户端目视截屏复核** `ViewportEvent.ComputeCameraAngles` 的最终投影方向（源码注释本身也提示需实机确认 `CAMERA_ROLL_SIGN`）。

---

## 1. 源码路径索引

| 简称 | 完整路径 |
| --- | --- |
| `DroneController` | `src/main/java/dev/descrycraft/descrycraft/client/DroneController.java` |
| `ReconDroneEntity` | `src/main/java/dev/descrycraft/descrycraft/entity/ReconDroneEntity.java` |
| `DroneRenderer` | `src/main/java/dev/descrycraft/descrycraft/client/DroneRenderer.java` |
| `ClientEvents`（辅助） | `src/main/java/dev/descrycraft/descrycraft/client/ClientEvents.java` |
| `ModNetwork`（辅助） | `src/main/java/dev/descrycraft/descrycraft/network/ModNetwork.java` |

---

## 2. 四套坐标与旋转约定核对

### 2.1 Minecraft `yaw` / `pitch` 与鼠标转向

- **角度语义**：
  - `yRot`（yaw，单位 degrees）：`0°` 朝南（`+Z`），`+90°` 朝西（`-X`），`-90°` / `270°` 朝东（`+X`），`±180°` 朝北（`-Z`）；向右转 `yRot` 增大。见 `ReconDroneEntity.java:419-435`、`DroneController.java:1311-1317`。
  - `xRot`（pitch，单位 degrees）：**正值低头（朝 `-Y`），负值抬头（朝 `+Y`）**；范围钳制在 `[-90°, +90°]`。见 `ReconDroneEntity.java:419-420`、`DroneController.java:715-716`（注释显式写明「`xRot 正值是低头`」）、`DroneController.java:986`、`ReconDroneEntity.java:3260`。
- **鼠标增量来源**：`DroneController.java:934-942` 直接取 `player.getYRot() - lockedYaw` 与 `player.getXRot() - lockedPitch` 送入 `steerLook`。
- **喷气模式限制**：`DroneController.java:983-996` 中 `drone.jet()` 分支对 `lookDesiredPitch` 硬钳制 `[-90F, 90F]`，并对 `yaw` 加了随油门衰减的角速度上限 `cap = elapsed * (180 - 9 * drone.throttle())`（`deg/s`）；`pitch` 无角速度上限，仅做时间常数 `0.035 s` 指数平滑。
- **服务端写入**：`ModNetwork.java:409-412` 收到包后若 `drone.jet()`，只调用 `drone.steerJet(yRot, xRot, throttleInput)` 并直接 `return`（不写入 `DATA_ROLL`）。`ReconDroneEntity.java:3257-3262` 对 `yaw` 做 `wrapDegrees`，对 `pitch` 做 `clamp(-90, 90)`。

### 2.2 `getViewVector` 与 `viewVector`

- `ReconDroneEntity` **未覆写**原版 `Entity.getViewVector(float)`，在服务端喷气位移与冲刺触发处直接调用 `getViewVector(1)` / `getViewVector(1.0F)`（`ReconDroneEntity.java:1785`、`ReconDroneEntity.java:2233`），客户端 `fly()` 亦调用 `drone.getViewVector(1.0F)`（`DroneController.java:1316`）。
- 同一文件还提供了与原版 `Entity#calculateViewVector` 等价的静态方法 `ReconDroneEntity.viewVector(float yRot, float xRot)`（`ReconDroneEntity.java:422-430`）：
  ```text
  pitch = xRot * DEG_TO_RAD
  yaw   = -yRot * DEG_TO_RAD
  view  = (sin(yaw) * cos(pitch), -sin(pitch), cos(yaw) * cos(pitch))
  ```
- 其逆变换 `yawOf(Vec3)` 与 `pitchOf(Vec3)`（`ReconDroneEntity.java:433-440`）：
  ```text
  yawOf(d)   = deg(atan2(-d.x, d.z))
  pitchOf(d) = deg(-asin(clamp(d.y, -1, 1)))
  ```
  投掷弹道姿态亦用一致公式（`ReconDroneEntity.java:1934-1935`）。
- 水平左向基向量 `left`（`DroneController.java:1315-1317`）：
  ```text
  left = (cos(yRot * DEG_TO_RAD), 0, sin(yRot * DEG_TO_RAD))
  ```
- **关键局限**：`viewVector` 与 `getViewVector` **完全忽略滚转角 `roll`**，只由 `(yRot, xRot)` 唯一决定。

### 2.3 模型坐标与渲染矩阵顺序（`DroneRenderer`）

- **OBJ 网格局部坐标**（`DroneRenderer.java:28-31`、`DroneRenderer.java:47`）：
  - 单位 `blocks`，原点位于机体中心，抬高 `MODEL_Y = 0.2113F` 对齐碰撞盒中心；
  - `+Y` 向上（机背），**`-Z` 向前（机头）**，`+X` 向右（右翼，右手系 `(-Z) × (+Y) = +X`）；
  - 无 `1/16` 缩放，无 `scale(-1, -1, 1)` 翻转。
- **提取的渲染角**（`DroneRenderer.java:89-95`）：
  - `state.yaw = rotLerp(partialTick, yRotO, getYRot())`
  - `state.pitch = lerp(partialTick, xRotO, getXRot()) + flightPitch(partialTick)`
  - `state.bank = getBank(partialTick) + flightBank(partialTick)`
  - `state.roll = getRoll(partialTick)`（来自 `DATA_ROLL`，按 `[0, 360)` 折叠并 wrap-aware 插值，`ReconDroneEntity.java:541`、`1340-1368`）
- **变换顺序**（`DroneRenderer.java:127-134`）：
  ```text
  M = T(0, MODEL_Y, 0) · R_y(180° - state.yaw) · R_x(-state.pitch) · R_z(BANK_SIGN * (state.bank + state.roll))
  其中 BANK_SIGN = -1.0F  (DroneRenderer.java:57)
  ```
  对局部顶点从右向左作用：**先绕局部 Z 轴滚转，再绕局部 X 轴俯仰，最后绕世界 Y 轴偏航**。
- **局部基向量验算**：
  - `R_y(180° - yaw)`：把网格朝 `-Z` 的机头在 `yaw = 0°` 时旋至世界 `+Z`（南）。（与注释 `DroneRenderer.java:128` 一致）
  - `R_x(-pitch)`：右手系中绕 `+X` 正转会把 **`-Z`（机头）抬向 `+Y`**、`+Z`（机尾）压向 `-Y`。因 `xRot > 0` 为低头，取 `-state.pitch` 后机头确实下压。
    > 注：`DroneRenderer.java:130` 注释口误写成 *"rotating +Z towards +Y lifts the nose"*；实际上网格机头在 `-Z`，正 `Axis.XP` 旋转是把 `-Z` 转向 `+Y`（或 `+Z` 转向 `-Y`）。**代码符号本身是正确的。**
  - `R_z(BANK_SIGN * (bank + roll)) = R_z(-(bank + roll))`：右手系中绕 `+Z` 正转会把 `+X`（右翼）抬向 `+Y`、把 `+Y`（机背）倒向 `-X`（左）。因此乘以 `BANK_SIGN = -1.0F` 后，正的 `bank` / `roll` 使**右翼下压、机背倒向右侧（右滚）**。
- **牵引绳挂点辅助核对**：`DroneRenderer.java:107-110` 用 `Vec3.yRot(-state.yaw * DEG_TO_RAD)` 把局部横向偏移 `(±0.26, 0.12, 0)` 旋至世界系。
- **程序化视觉倾角符号一致性**：
  - `tickBank()`（`ReconDroneEntity.java:1689-1698`）：右转时 `yaw` 增大 → `yawRate > 0` → `bank > 0` → 模型 `R_z(-bank)` 右翼下压（压弯进弯），相机 `cameraRoll` 为正（向右倾）。
  - `tickAttitude()`（`ReconDroneEntity.java:1659-1680`）：`forward = -change.x * sin(yaw) + change.z * cos(yaw)`，`right = -change.x * cos(yaw) - change.z * sin(yaw)`。在 `yaw = 0°`（朝南 `+Z`、右为 `-X`）时，向南加速 `forward > 0` → `flightPitch > 0` → `R_x(-flightPitch)` 机头前倾压低；向西（右侧）加速 `right > 0` → `flightBank > 0` → `R_z(-flightBank)` 右翼下压。在 `yaw = 180°`（朝北 `-Z`、右为 `+X`）与 `yaw = -90°`（朝东 `+X`、右为 `+Z`）下同样自洽。

### 2.4 相机滚转（`DroneController` & `ClientEvents`）

- `DroneController.cameraRoll(double partialTick)`（`DroneController.java:739-750`）：
  ```text
  lean = drone.getBank(partialTick) * CAMERA_BANK_SHARE     // 默认 0.5D (line 282)
  if (!legacyFlight && !drone.isCharging())
      lean += drone.flightBank(partialTick) * 0.34D
  roll = CAMERA_ROLL_SIGN * (lean + 0.52 * lerp(lastTumble, tumble)
         + interpolatedRoll(partialTick) * ROLL_CAMERA_SHARE) * motionStrength
  ```
  其中 `CAMERA_ROLL_SIGN = 1.0F`（`DroneController.java:294`），`ROLL_CAMERA_SHARE = 1.0D`（`DroneController.java:190`）。
- **注入点**：`ClientEvents.java:255-259` 通过 `ViewportEvent.ComputeCameraAngles` 调用 `event.setRoll(event.getRoll() + roll * (1 / zoom))`；同处 `261-266` 叠加 `cameraPitch`（`DroneController.java:72-79`）。
- **喷气模式现状（重要）**：
  1. `DroneController.java:396-399` 与 `493-500` 在 `drone.jet()` 时强制第一人称视角，并**每 tick 调用 `drain(KeyMappings.ROLL)` 丢弃滚转键**，直接跳过 `updateRoller`；
  2. `DroneController.java:547` 仍发送 `rollAngle`（喷气模式下恒为 `0.0`），且服务端 `ModNetwork.java:409-412` 忽略 `payload.roll()`；
  3. 因此在当前 P0 喷气模式下，**仅 `bank` 与 `flightBank` 会产生有限小幅相机/模型滚转，无法执行右滚 90° 或倒飞**。
- **待实机确认提示**：`DroneController.java:285-294` 注释明确指出 `CAMERA_ROLL_SIGN` 与 `BANK_SIGN` 相反是为了匹配相机投影约定，若实机测试出现地平线倾斜方向与机翼相反，只需翻转该常量。

---

## 3. 五个具体姿态的向量与屏幕预期

下列计算均设 `state.bank = 0`、`state.flightBank = 0`、`state.flightPitch = 0`、`zoom = 1`、`motionStrength = 1`、`ROLL_CAMERA_SHARE = 1.0`。记模型变换后的世界系基向量为：
- **机头 `b_f`** = `M_3x3 · (0, 0, -1)`
- **机背 `b_u`** = `M_3x3 · (0, +1, 0)`
- **右翼 `b_r`** = `M_3x3 · (+1, 0, 0)`

| 姿态 | 输入 `(yRot, xRot, roll)` | `getViewVector` / `viewVector` | 模型变换角 `(Ry, Rx, Rz)` | 模型世界基向量 `(b_f, b_u, b_r)` | `cameraRoll` 与屏幕预期 |
| --- | --- | --- | --- | --- | --- |
| **1. 朝北** | `(180°, 0°, 0°)`<br>（或 `-180°`） | `(0, 0, -1)`<br>世界 `-Z`（北） | `(0°, 0°, 0°)` | `b_f = (0, 0, -1)` 北<br>`b_u = (0, +1, 0)` 上<br>`b_r = (+1, 0, 0)` 东 | `cameraRoll = 0°`；地平线水平，天在上、地在下的正常视角，左西 (`-X`) 右东 (`+X`)。`left = (-1, 0, 0)` 西。 |
| **2. 朝东** | `(-90°, 0°, 0°)`<br>（或 `270°`） | `(+1, 0, 0)`<br>世界 `+X`（东） | `(270° ≡ -90°, 0°, 0°)` | `b_f = (+1, 0, 0)` 东<br>`b_u = (0, +1, 0)` 上<br>`b_r = (0, 0, +1)` 南 | `cameraRoll = 0°`；地平线水平，左北 (`-Z`) 右南 (`+Z`)。`left = (0, 0, -1)` 北。 |
| **3. 正俯仰**<br>（MC `xRot > 0`，低头） | 例：朝北低头 `(180°, +30°, 0°)`<br>极限 `(180°, +90°, 0°)` | `+30°`：`(0, -0.5, -0.866)`<br>`+90°`：`(0, -1, 0)` | `(0°, -30°, 0°)`<br>极限 `(0°, -90°, 0°)` | `+30°`：<br>`b_f = (0, -0.5, -0.866)` 北偏下<br>`b_u = (0, +0.866, -0.5)` 上偏北<br>`b_r = (+1, 0, 0)` 东 | `cameraRoll = 0°`；**视角向地面低头俯视**，地平线上移至屏幕上方。若与 P1 物理模型（`pitch > 0` 为抬头）混用，将完全反向。 |
| **4. 右滚 90°** | 朝北 `(180°, 0°, +90°)`<br>（朝东时 `b_u=(0,0,+1)`） | `(0, 0, -1)`<br>（忽略 `roll`） | `(0°, 0°, -90°)` | `b_f = (0, 0, -1)` 北<br>`b_u = (+1, 0, 0)` 东（机背朝右）<br>`b_r = (0, -1, 0)` 下（右翼垂直向下） | `cameraRoll = +90°`；按右手第一人称右倾（头歪向右肩）投影验算：**地平线竖直（相对屏幕逆时针转 90°），天空（`+Y`）在屏幕左侧，地面（`-Y`）在屏幕右侧，东侧（右方）地平线在屏幕上方，西侧在下方**。<br>*(注：P0 喷气模式因丢弃滚转输入无法进入此态。)* |
| **5. 倒飞** | 朝北 `(180°, 0°, 180°)` | `(0, 0, -1)`<br>（忽略 `roll`） | `(0°, 0°, -180°)` | `b_f = (0, 0, -1)` 北<br>`b_u = (0, -1, 0)` 下（机背朝地）<br>`b_r = (-1, 0, 0)` 西（左右颠倒） | `cameraRoll = +180°`；**地平线完全上下颠倒**：天空（`+Y`）在屏幕下方，地面（`-Y`）在屏幕上方，东（`+X`）在屏幕左侧，西（`-X`）在屏幕右侧。<br>*(注：P0 喷气模式无法进入此态。)* |

> **右滚 90° 屏幕方位点积复核**（朝北、`cam_forward = (0, 0, -1)`、`cam_up = b_u = (+1, 0, 0)`、`cam_right = b_r = (0, -1, 0)`）：
> - 天空点 `(0, +100, -100)` → `dot(cam_right) = -100 < 0` → 位于**屏幕左侧**；
> - 地面点 `(0, -100, -100)` → `dot(cam_right) = +100 > 0` → 位于**屏幕右侧**；
> - 东侧地平线 `(+100, 0, -100)` → `dot(cam_up) = +100 > 0` → 位于**屏幕上方**。

### 关键行号汇总（对应上表）

- `yaw/pitch` 约定与 `viewVector`：`ReconDroneEntity.java:419-440`、`1785`、`1934-1935`、`2233`、`3257-3262`；`DroneController.java:715-716`、`934-942`、`983-996`、`1311-1317`
- 模型局部朝向与 `Y-X-Z` 旋转：`DroneRenderer.java:28-31`、`47`、`57`、`89-95`、`107-110`、`127-134`
- 滚转存储/插值与压弯：`ReconDroneEntity.java:541`、`1340-1368`、`1659-1698`
- 相机滚转与喷气模式禁用滚转：`DroneController.java:190`、`282-294`、`396-399`、`493-500`、`540-548`、`739-762`、`1188-1197`；`ClientEvents.java:249-274`；`ModNetwork.java:409-412`

---

## 4. 对 P1 接入的直接影响（与 `p1-replay-cases.md` 对齐）

1. **俯仰符号必须翻转映射**：[p1-replay-cases.md](p1-replay-cases.md) 中的纯 Java 右手系以 `pitch > 0`（绕 `+b_r`）为**抬头**，而 Minecraft `xRot > 0` 为**低头**。在适配层转换为 Minecraft `xRot` 或渲染 `Axis.XP` 时必须取反（即 `xRot_MC = -pitch_P1_deg`），否则抬头/俯冲会颠倒。
2. **禁止继续用欧拉角 + `getViewVector` 驱动倒飞**：
   - `ReconDroneEntity.java:422-430` 的 `viewVector` 不含 `roll`；
   - `DroneController.java:986` 与 `ReconDroneEntity.java:3260` 把 `xRot` 钳制在 `[-90°, 90°]`；
   - `ReconDroneEntity.java:1353-1356` 把 `DATA_ROLL` 折叠在 `[0, 360)`，且 `DroneRenderer.java:129-134` 是欧拉角 `Y-X-Z` 组合，穿过 `±90°` 俯仰或倒飞时会发生万向锁与奇异翻转。
   - **结论**：P1 必须以**单位四元数**作为唯一姿态真源，同时驱动物理机头/炮口方向、模型 `PoseStack.mulPose(q)`（对齐 OBJ `-Z` 前向与 `+Y` 机背）和第一人称相机姿态。
3. **关闭喷气路径中的旧视觉滚转与旧俯仰夹角**：若继续经过 `DroneRenderer.java:93-95` 与 `DroneController.java:744-749`，P0 的 `tickBank` / `flightBank` / `flightPitch` 会与 P1 物理姿态双重叠加。
4. **首轮实机核对清单**：P1 渲染与相机接通后，在独立实例中按本表逐项确认朝北、朝东、抬头/低头、右滚 90°、倒飞五态的模型机翼、天空位置、地平线倾斜方向与服务端炮口射线完全一致（同时核实 `ClientEvents.java:258` 下 `CAMERA_ROLL_SIGN` 的实际画面方向）。
