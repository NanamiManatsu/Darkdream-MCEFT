# 跨模块测试

存放集成测试与多人验收场景。使用合成数据，避免提交真实玩家档案。

## M2.3 整备首屏

2026-12-13 在独立开发服用两个客户端执行 `/mceft stash`，分别检查初始视图、单击背包选中、双击打开内部空间、关闭后右键检视和关闭浮窗后滚动的画面。1920×1200 使用临时 10×22 仓库，已占 75 格，滚动一行时背包顶部被视口裁剪，滚回顶部应完整显示。1440×810 使用默认 10×12 仓库，样例占 11 格，无溢出时滚轮不移动网格。背包浮窗应显示 4×3 主袋和 1×2 侧袋，临时大仓库的背包主袋有五件样品，默认样例背包为空。临时数据不随模组分发。两种分辨率下均检查仓库中有背包但未装备时，胸挂、背包和安全箱只显示空槽，口袋和特殊装备栏保留，中央不出现多余滚动条。

按[工程说明](../modules/README.md)消耗 15 单位后应剩 45/60，重新进入后检查余量。自动化测试覆盖旧档、资源和耐久、版本重放及界面缩放。尚未验证主项目整合包和自定义 PNG 热重载。

## M2.1–M2.2 独立仓库实机验证

在隔离开发世界使用相同构建的服务端和两个客户端。启动方式见[工程说明](../modules/README.md)。普通登录不产生仓库，开发服只在本机运行。甲使用测试身份，乙保持普通玩法。替换以下尖括号中的 ID，坐标从 0 开始。命令仅用于调试。

| 指令 | 预期 |
| --- | --- |
| `/mceft enter` | 首次建档，重复进入复用本人会话 |
| `/mceft sample` | 仅权限等级至少 2 且从未写入的空仓库可生成一次样例 |
| `/mceft list` | 获取版本、物品 ID、父容器、格位和朝向 |
| `/mceft move <电池ID> root main 8 8 0` | 移动后版本加一 |
| `/mceft move <电池ID> <背包ID> side 0 0 0` | 电池进入背包侧袋 |
| `/mceft move <背包ID> root main 4 5 90` | 背包旋转，内部格位不变 |
| `/mceft split <陶珠ID> root main 0 0 0 3` | 从 8 拆为 5 和 3，记录新堆 ID |
| `/mceft merge <新堆ID> <原堆ID>` | 合并后仅保留原堆，数量 8 |
| `/mceft leave` | 清理会话，再进入仍能查询已提交的位置 |

2026-12-13 在 Windows、JDK 21.0.1、NeoForge 21.1.265 开发服使用两个本机客户端。临时测试脚本只为甲预置样品，调用客户端指令。甲打开版本 3，重复领样被拒，电池从 (2,0) 移至 (8,8) 后版本 4，退出再进入和刷新均为版本 4。乙的原版背包保持空，客户端仓库缓存为空，服务端未创建乙的仓库目录。临时脚本与世界不进入发行包。

[自动化测试](../modules/src/test/java/io/github/nanamimanatsu/mceft/StashTest.java)另覆盖空档权限、跨玩家拒绝、嵌套、旋转、拆分合并、重连、重开存档、协议往返及迟到响应。尚未在主项目整合包验证，也未在真实战局中跨玩家转移。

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
