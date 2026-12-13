# 工程模块

在本目录打开 Gradle 工程。当前只有一个模组 `mceft`，入口位于 [Mceft.java](src/main/java/io/github/nanamimanatsu/mceft/Mceft.java)。加载时输出 `MCEFT initialized`，不改标题画面、背包或玩家数据。玩法范围见[子项目边界](../docs/decisions/002-subproject.md)。

## 构建

使用 JDK 21，将当前终端的 `JAVA_HOME` 或 IDE 的 Gradle JVM 指向该 JDK。项目使用 Gradle 8.14、NeoGradle UserDev 7.1.39 和 [Minecraft 1.21.1](../docs/decisions/001-minecraft-neoforge.md) 对应的 NeoForge 21.1.265。构建版本由 [gradle.properties](gradle.properties) 中的 `neoForgeVersion` 指定，打包时同步生成运行时版本范围 `[21.1.265,21.2)`。首次构建需要联网下载 Gradle、游戏文件和依赖。

从仓库根目录在 PowerShell 执行以下命令。Linux 和 macOS 使用 `./gradlew`。

```powershell
Set-Location modules
.\gradlew.bat --version
.\gradlew.bat build
```

查看 `build/libs/mceft-0.1.0-SNAPSHOT.jar`。构建时 `verifyModJar` 检查入口类、模组描述文件、ID 和版本。它只检查打包结果，玩法测试尚未实现。

## 本地运行

在 `modules/` 下按需执行，分别使用独立终端。

| 命令 | 用途 |
| --- | --- |
| `.\gradlew.bat runServer` | 启动开发服务端，检查控制台中的模组加载信息 |
| `.\gradlew.bat runClient` | 启动开发客户端，检查模组列表及标题画面 |

开发服使用离线模式。首次执行 `runServer` 时，若没有 `runs/server/server.properties`，会默认绑定本机 `127.0.0.1`。已有配置不会被覆盖，请检查监听地址。看到 `Done` 后可以从本机连接，输入 `stop` 正常退出。开发世界和运行配置保留在本地，不要指向主项目的生产存档。
