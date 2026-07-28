# BedrockPlayerSupport Fabric 26.1.2

BedrockPlayerSupport 的 Fabric 26.1.2 服务端版本。

## 依赖

- Java 25
- Minecraft 26.1.2
- Fabric Loader 0.19.3 或更高版本
- Fabric API 0.154.2+26.1.2
- Geyser-Velocity 群组服：后端安装 Floodgate-Fabric，用于识别玩家并转发表单
- 单后端服：后端安装 Geyser-Fabric，也可直接发送表单
- 可选：HuskHomes Fabric 4.11（检测到后自动接管 Home、公共 Home、Warp 和 TPA）

Minecraft 26.1.2 的 Fabric 开发环境使用 Loom 默认 Mojang 官方映射构建。
本项目编译使用 `preview-feature-26.2-SNAPSHOT` Geyser API，但运行时不强制依赖 `geyser-fabric`。
表单发送优先通过 Floodgate 转发给代理端 Geyser；后端存在 Geyser API 时会作为回退通道。

## 功能

- `/tpgui`：内置 TPA / TPAHere 请求与基岩版表单
- `/homegui`：设置、传送、删除 Home；安装 HuskHomes 时读取其数据库
- `/phomegui`：访问公开 Home；安装 HuskHomes 时支持其跨服公开 Home
- `/warpgui`：服务器 Warp 表单；安装 HuskHomes 时读取其 Warp
- `/msggui`：私聊表单
- `/kitgui`：按配置执行礼包命令
- `/paygui`、`/pointsgui`：经济与点券命令桥接
- 死亡重生后返回死亡位置
- 基岩玩家加入、退出和认证命令桥接

检测到 HuskHomes Fabric 后，`/tpgui` 会读取 HuskHomes 的跨服玩家列表并执行其
`/tpa`、`/tpahere` 命令；收到 HuskHomes 传送请求时会向基岩玩家弹出接受/拒绝表单。
未安装 HuskHomes 时，模组继续使用内置 Home、Warp 和传送请求实现。

EssentialsX、CMI、AdvancedTeleport、SunLight、AuthMe 等原版对接目标属于 Bukkit 插件，
不能加载到纯 Fabric 服务端。消息、礼包、经济、点券和登录流程可通过 `config.json`
中的命令模板继续对接 Fabric 侧的替代模组。

## 构建

```powershell
.\gradlew.bat clean build
```

构建产物位于 `build/libs/`。
