# 预研 07 · 玩家 SCAV 的档案与信誉

2026-12-14 · [讨论稿](../design/scav-profile.md) · [进入战局](06-scav-entry.md) · [撤离与转移](05-raid-outcomes.md) · [研究单 #57](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/57)

本地 SPT5 样本把角色生成与成长保存分开。新的 SCAV 可以更换外观和物资，原有的 SCAV 等级和技能仍然保留。下文记录的是样本行为，MCEFT 的起始信誉、冷却、奖励与物品配置尚未定案。

## 档案与任务

服务端文件相对前缀为 `server-src/SPTarkov.Server.Core.`，配置文件相对前缀为 `SPT_Runtime/SPT_Data/`。行号只对应维护者提供的样本。

| 证据位置 | 观察与边界 |
| --- | --- |
| P1 · `Generators.Bot/PlayerScavGenerator.cs` 37–61、80–112、291–313，`Generators.Bot/BotGenerator.cs` 55–71、96–102 | 生成本次库存和外观，沿用旧 SCAV 的档案标识、技能、统计、等级和经验，移除安全箱与 PMC 专用仓库。新角色按生命上限初始化，不直接带入 PMC 当前伤势 |
| P2 · `Services.InRaid/LocationLifecycleService.cs` 487–535、654–655、966–969 | 局后写回 SCAV 的成长与统计，失败分支也会先保存再重新生成。Fence 信誉和图鉴可在两种身份间同步 |
| P3 · `Controllers/RepeatableQuestController.cs` 50–73、795–800，`Services.InRaid/LocationLifecycleService.cs` 543–564 | 有特定身份和类型的任务进入 SCAV 档案，局后按已有任务 ID 迁移部分条件、状态和计时。不能据此推断所有 PMC 任务都可由 SCAV 推进 |
| P4 · `Controllers/InventoryController.cs` 321–336 | 鉴定物品的处理会给两档增加鉴定经验并更新图鉴。这是样本中的共享例外，不能推断累计经验与本次撤离判定使用同一份数值 |

[独立玩家指南](https://escapefromtarkov.party/en/guides/scav-run-guide/)也区分角色经验和物品交付条件。项目可选用共享图鉴、独立成长的规则，鉴定经验的归属需另定。

## 冷却与生成时机

| 证据位置 | 观察与边界 |
| --- | --- |
| P5 · `Generators.Bot/PlayerScavGenerator.cs` 95–98、322–335，`Services.Commerce/FenceService.cs` 1215–1225，`database/globals.json` 7968–8238、14683 | 生成时按当前时间、基础冷却、PMC 的冷却加成和 Fence 档位倍率写入解锁时刻。普通样本基础值为 1,500 秒，开发账号另有覆盖 |
| P6 · `Services.Profile/CreateProfileService.cs` 179–190，`Services.InRaid/LocationLifecycleService.cs` 529–535，`Routers.Static/ProfileStaticRouter.cs` 22，`Controllers/ProfileController.cs` 335–337 | 建档和失败结算都有生成路径，也存在单独的重新生成接口。成功撤离后客户端何时调用、首局是否有额外豁免，静态证据不足。项目建议的“首局可用、结果提交即开始冷却”是独立选择 |

按样本的普通账号、无额外加成计算，0 档为 25 分钟，+6 档为 10 分钟。信誉向下取整，−0.01 已落入 −1 档，冷却变为 31 分 15 秒。这个负向跳变需要在设计扣分规则时考虑。个人冷却和已有战局的开放时间分开验证，后者见[预研 06](06-scav-entry.md)。

## 信誉与补给

本节的生还奖励只是一项增量，车辆、合作撤离、协助和委托的证据见[预研 08](08-fence-standing.md)。

| 证据位置 | 观察与边界 |
| --- | --- |
| P7 · `Extensions/EndRaidResultExtensions.cs` 21–24，`Services.InRaid/LocationLifecycleService.cs` 512–524，`configs/inraid.json` 33，`configs/trader.json` 483–484 | 在参考样本中，普通生还且信誉未满时有额外 +0.01 的奖励。匆匆逃离未触发这一笔，其他信誉变化单独处理。信誉上限和物资档位上限是两个参数 |
| P8 · `Extensions/ProfileExtensions.cs` 93–104，`Generators.Bot/PlayerScavGenerator.cs` 43–61、122–150、179–197，`configs/playerscav.json` 592–607、630–635、675、1155–1199、1222–1227、1266–1270 | 物资配置按信誉分档，最高使用 +6 档。对照 0 与 +6 档，背包权重、医疗补给数量和额外抽取项不同。权重修正不能直接当作最终掉落率，候选物品也要有可用空间 |

[开发者频道的调整说明](https://t.me/s/escapefromtarkovEN?before=5922)提到 Fence 信誉影响 SCAV 初始装备质量。[早期补丁记录](https://www.tarkovbox.com/news/205)还列出了冷却和撤离点数量。上述数值来自本地配置，未据公开公告假定当前正式服与本地样本完全一致。
