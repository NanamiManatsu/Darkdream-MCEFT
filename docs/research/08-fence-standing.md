# 预研 08 · Fence 信誉从哪里来

2026-12-14 · [玩家 SCAV 设计](../design/scav-profile.md) · [档案与冷却](07-scav-profile.md) · [研究单 #57](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/57)

正常生还的 **+0.01 只是一个来源**。如果只靠这项，从 0 到 +6 需要 600 次正常生还。车辆撤离、合作撤离、委托和局内协助都会改变这个估算。不能把 600 次当成玩家的实际成长周期。

## 玩家 SCAV 协助同阵营的示例

[Scavs 社区资料表](https://escapefromtarkov.fandom.com/wiki/Scavs)和[玩家指南的信誉表](https://escapefromtarkov.party/en/guides/scav-karma-guide/)列出了下列分档。[另一份社区整理](https://game.antewise.com/guides/eft-scav-karma/)也给出相同的奖励范围。来源可能相互引用。这些是用于对照的游戏信誉数值，尚未核实本地版本的完整结算公式。

| 事件 | 社区记录的奖励 |
| --- | --- |
| 玩家 SCAV 击杀的 PMC 在本局已击杀 1 名 SCAV | +0.02 |
| 该 PMC 在本局已击杀至少 2 名 SCAV | +0.03，与上一档二选一 |
| 玩家 SCAV 击杀叛徒 SCAV | +0.03 |

按这份表，不能仅凭目标是 PMC 就发放奖励。例如同一目标此前击杀了两名 SCAV，参考值为 +0.03。按项目已确认的分开结算原则，若玩家 SCAV 同时正常生还，再加 +0.01，合计 +0.04。项目对真人和 AI PMC 采用同一判定。这里的分值仍是测试样本。

## 本地 SPT5 能确认到哪一步

服务端文件统一补前缀 `server-src/SPTarkov.Server.Core.`，数据文件统一补前缀 `SPT_Runtime/SPT_Data/`。行号只对应维护者提供的样本。

| 证据位置 | 观察与限制 |
| --- | --- |
| F1 · `database/locales/global/ch.json` 22138–22146、27658，客户端 `dump.cs` 400536–400546 | 中文说明列出任务、载具或合作撤离、SCAV 成功撤离及对敌对 PMC 的贡献。结算标签还区分帮助 SCAV、协助 Boss、叛徒和惩罚等来源。标签不提供分值 |
| F2 · `database/bots/types/assault.json` 2304–2305、2317–2318，`database/globals.json` 8284，`Generators.Bot/BotGenerator.cs` 290–291、374–381、391–398 | 一份普通 AI 样本将奖励与惩罚列为两个值，生成路径却给两项都传入了同一张表。AI PMC 项为倍率，不能单独推出实得数值。该差异需实测，不能用模板中的 0.02 证明玩家事件每次固定加分 |
| F3 · `Services.InRaid/LocationLifecycleService.cs` 512–524、922–930，`Extensions/EndRaidResultExtensions.cs` 21–24，`configs/inraid.json` 33 | 局后会接收信誉变化，再给符合条件且信誉未满的正常生还 SCAV 加 0.01。匆匆逃离没有这笔生还奖励。其他事件能否保留要分开核对 |
| F4 · `configs/inraid.json` 12–33，`configs/trader.json` 398–399、483–484，`Services.InRaid/LocationLifecycleService.cs` 352–375、420–471 | PMC 车辆撤离基础 +0.20，合作撤离基础 +0.25。两类按撤离点名称分别计次。合作分支还检查送礼开关。SCAV 分支先返回，不能据此认定双方各拿 +0.25 |
| F5 · `configs/quest.json` 3156–3175、3212–3221、3275–3284，`Controllers/RepeatableQuestController.cs` 611–649，`Generators.RepeatableQuests/RepeatableQuestRewardGenerator.cs` 129–146、172–188、209–215 | 样本中 SCAV 日常任务每 24 小时 1 项，检查情报中心等级和 Fence 解锁状态。等级表中的信誉基值为 0.02 至 0.05，最终信誉奖励还受难度和浮动影响。以实际任务奖励为准 |
| F6 · `database/templates/quests.json` 256546–256548、256565–256584、256627，`database/locales/global/ch.json` 29406，`database/globals.json` 7755–7756 | PMC 固定任务《建立联系》的成功奖励中有 Fence 信誉 +0.02。模板存在不能证明该任务当前对所有玩家开放 |

### 重复撤离的计算示例

[开发者频道的平衡公告](https://t.me/s/escapefromtarkovEN?after=3981)确认合作撤离的奖励曾上调，未给出固定分值。以下算例只使用本地服务端样本。

同类同名撤离点第 n 次的名义增量为 `max(基础值 / n, 0.01)`。先将增量加到已有信誉，再限制总值并保留两位小数。以下假设原信誉为 0，无其他奖励且未达到上限。

| 行为 | 第一次 | 第二次 | 第三次 |
| --- | --- | --- | --- |
| 同一车辆撤离点 | +0.20 | +0.10 | 约 +0.07 |
| 同一合作撤离点，PMC 一方 | +0.25 | +0.125（取整前） | 约 +0.083（取整前） |

同一账号第一次用车辆撤离，再次用该点，然后首次从合作点撤离，三次合计 +0.55。计次不应因为重发同一份结算回执而增加。这里只说明样本的计算方式，未给 MCEFT 设定数值。

## 负信誉的影响

**扣分和跨档是两个问题。** F2 的普通 AI SCAV 模板给出 −0.04，但生成路径存在差异。[社区指南](https://escapefromtarkov.party/en/guides/scav-karma-guide/)和[另一份整理](https://game.antewise.com/guides/eft-scav-karma/)列出误杀非叛徒 AI SCAV 的扣分约为 0.03 至 0.05，玩家 SCAV 约为 0.10。这些样本描述的是受害 SCAV 的类别，与项目中真人和 AI PMC 共用协助判定分属两件事。项目只确认保留负信誉，扣分表待定。

| 证据位置 | 观察与限制 |
| --- | --- |
| F7 · `database/globals.json` 7757–8037、14683，`Services.Commerce/FenceService.cs` 1215–1225，`Generators.Bot/PlayerScavGenerator.cs` 322–335 | 普通账号基础冷却 1,500 秒，信誉向下取整后按档位乘倍率。下表排除其他加成。撤离点数为配置值，尚未按地图实测 |
| F8 · `Controllers/TradeController.cs` 185–207、257–276 | SCAV 将剩余物品卖给 Fence 时，普通物品小计先应用商人系数并向下取整，再除以档位除数并向下取整。已有卢布另加。仅适用于这条出售路径 |
| F9 · `configs/playerscav.json` 3–18、82–97、167–182、252–267、337–352、422–437、507–522、592–607 | 负档的背包权重修正均为 −2，0 档为 0。权重修正无法直接换算成获得概率 |

| 信誉档位 | 个人冷却 | 撤离点配置数 | 出售除数 |
| --- | --- | --- | --- |
| 0 | 25 分钟 | 3 | 1.00 |
| −1 | 31 分 15 秒 | 3 | 1.05 |
| −2 | 37 分 30 秒 | 2 | 1.08 |
| −3 | 50 分钟 | 2 | 1.10 |
| −4 | 62 分 30 秒 | 2 | 1.12 |
| −5 | 75 分钟 | 1 | 1.15 |
| −6 | 100 分钟 | 1 | 1.17 |
| −7 | 150 分钟 | 1 | 1.20 |

按样本，从 0 降到 −0.01 即进入 −1 档，下次冷却增加 6 分 15 秒。若同组普通物品应用商人系数后的小计为 12,000 卢布，在 −7 档可得 10,000 卢布。建议先测首次跌入负档和恢复到 0 的体验，再决定是否同时采用多种惩罚。

## 建议补测

- 分开记录协助、叛徒、委托与生还各项变动，并核对同一事件有没有被两个标签重复计入。
- 对比同样的参局记录在正常生还、匆匆逃离、死亡和迷失后的明细。四种结果均保留已得行为奖励，仅正常生还追加生还奖励。
- 核对相同行为下真人和 AI PMC 对应同一协助档位，合作撤离两方各得一笔。把同一结算重复提交，确认分值、计次和解锁时间都不会再次改变。
