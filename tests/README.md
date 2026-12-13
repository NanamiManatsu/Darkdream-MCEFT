# 跨模块测试

存放集成测试与多人验收场景。使用合成数据，避免提交真实玩家档案。

## M1.5 双人原型复跑

2026-12-13 · [Issue #29](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/29) · 生产代码基线 `6749727` · Windows、JDK 21.0.1、Gradle 8.14、Minecraft 1.21.1、NeoForge 21.1.265。使用本地依赖缓存离线验证。新环境需按[工程说明](../modules/README.md)准备依赖。

从仓库根目录运行，查看 `modules/build/reports/tests/test/index.html`。第一条 Gradle 命令单跑六项，第二条跑完整测试与构建。

```powershell
Set-Location modules
.\gradlew.bat test --tests "*RecoveryTest" --rerun
.\gradlew.bat test --rerun build
```

[RecoveryTest](../modules/src/test/java/io/github/nanamimanatsu/mceft/storage/RecoveryTest.java) 使用临时目录和模拟档案。[子进程](../modules/src/test/java/io/github/nanamimanatsu/mceft/storage/SettlementProcess.java)在独立 JVM 运行结算，退出码 81 代表写完候选库存、尚未写入回执，82 代表已提交但尚未发送响应。父进程重新打开[正式检查点](../docs/decisions/004-checkpoint.md)，不读取内存副本。

| 场景与测试方法 | 本机结果 |
| --- | --- |
| 先撤离后掉线 disconnectAfterExtraction | 通过。甲重连提交旧操作被拒绝。乙仓库仅一个背包和一块电池，包内位置与电量 72% 不变 |
| 同时拾取 concurrentPickup | 通过。两个线程读取同一地面版本，仅一个请求成功，重开后地面为空 |
| 嵌套失败 rejectNestedMoves | 通过。小分区和父子循环均拒绝，内存快照与存档字节不变 |
| 丢失响应 lostResponse | 通过。同请求和新请求 ID 均指向首次结算，仓库版本为 1 |
| 提交前崩溃 crashBeforeCommit | 通过。残留临时文件中已撤离，正式记录仍为参局中，无结算。重试后仅入库一次 |
| 战局隔离 raidIsolation | 通过。同一布局和坐标绑定不同场次，跨局拾取失败，第一局清空后第二局物品和版本不变 |

六项均比较了相邻目录中的模拟主项目资产文件。断线以丢弃会话视图、重新打开存档并提交过期操作模拟。场次使用库存根与分区坐标模拟，未加载实际地图。尚待另一位协作者独立复跑并记录提交、环境和逐项结果。真实网络断线、主项目经济隔离和双客户端重启仍需联机验证。

## 首个联机验收场景

甲放下装有电池的背包，乙拾取后先撤离。甲断线，服务器重启。按实例 ID 检查，背包和电池各一件，均归乙所有。

[更多预研用例](../docs/research/01-inventory-raid.md)
