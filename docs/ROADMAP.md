# MCEFT 开发目标清单

M1 已用模拟玩家验证物品在转移、撤离和重启后仍有唯一归属。M2 已在独立开发服接入单人整备。接下来要让两人从各自的仓库出发，完成一局，再带着结算结果进入下一局。

已确定的开发基线是 [Minecraft Java 版 1.21.1 与 NeoForge](decisions/001-minecraft-neoforge.md)。以下为建议顺序，优先级和排期由维护者确认。按[协作规则](../AGENTS.md)拆分或复用 Issue，进度以 Issue 原生 Status 为准。验收通过后勾选对应条目，附上 Issue 或 PR 链接。

## 下一步建议 · 两项可并行的验证

按[模块边界](decisions/006-system-boundaries.md)统一维护角色、声音和战局。当前差距与分系统验收见[系统总表](architecture/systems.md)，依据与局限见[预研 04](research/04-system-survey.md)。以下为建议顺序，尚未开始联机验收。

- [ ] 用两份合成档案创建同一场次，验证背包换手、信息可见范围、重复请求和重启恢复。按[战局结果规则](design/raid-outcomes.md)分别验收 PMC 与 SCAV。
- [ ] 用空手角色在同一条短路线验证调速、多档蹲姿、侧倾、视点、身体动画和脚步。先测单人，再核对另一名玩家看到和听到的结果。

## 短期目标 · 跑通双人原型

### 搭建验证环境

- [ ] 依据[整合包接入决策](decisions/002-subproject.md)，先在独立的单服开发环境用合成物品验证双人场景和经济隔离。沿用[测试包核对单 #52](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/52)，在副本上核对实际加载、许可、入口及部署方式。

- [x] 在 [modules/](../modules/) 初始化工程，记录工具链和构建命令，使用本机缓存完成离线构建与开发服启停验证。[PR #12](https://github.com/NanamiManatsu/Nightmare-MCEFT/pull/12)
- [ ] 由另一位协作者在新环境克隆仓库，按工程说明完成首次构建并启动开发服务端，记录环境与结果。
- [x] 用固定 ID 准备甲乙两个档案、两个仓库及装有电池的背包，提供[重建并复跑快照的命令](../modules/README.md)。[Issue #19](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/19)
- [x] 在开发服加载[内置与外部 JSON 模板](../content/README.md)，验证修订查询、实例创建和错误配置隔离。[Issue #23](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/23)
- [x] 用内存库存执行背包换手，验证并发争抢和失败回滚。[Issue #25](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/25)
- [x] 原型使用[单进程原子存档](decisions/004-checkpoint.md)，一起提交物品归属与结算结果。[Issue #27](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/27) 重启后可按实例 ID 查询物品位置、父容器和最终归属。正式数据库另行评估。

### 验证物品转移与结算

[Issue #29](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/29) 已将[六个用例](research/01-inventory-raid.md)写成可重复运行的模拟测试。勾选表示原型自动化通过，详见[命令和结果](../tests/)。下列自动入仓只描述 M1 的旧行为。后续 PMC 撤离改为按原位保留装备，需单独验收。

- [x] **先撤离后掉线**。甲带包入局并放下，乙拾取后撤离，甲断线，服务端重启。按原始 ID 清点，背包和电池各一件，均归乙，电池仍在包内，甲的仓库没有副本。
- [x] **同时拾取**。甲乙基于同一容器版本争抢一件物品。仅一人成功，另一人刷新后看到空箱。
- [x] **嵌套转移失败**。分别尝试移入容量不足的容器、将背包放入自身子容器。两次操作均被拒绝，背包和内容物的位置与归属保持原样。
- [x] **提交后丢失响应**。乙撤离结算已提交，模拟回包丢失后重试。重试返回首次提交的结算结果，仓库只入账一次。
- [x] **提交前崩溃**。在物品变更与结算记录写入之间中断进程。重启后核对两者，要么都生效，要么都未生效。
- [x] **战局隔离**。同一地图开启两局，清空第一局的箱子后断线重连。第一局仍为空箱，第二局物资不变。

**待独立复核**　由另一位协作者按文档复跑六项测试，记录环境、提交版本和逐项结果。原型可先独立验证，无需等待客户端界面或正式数据库定型。

## 长期目标 · 完成联机玩法与上线验证

### 从模拟玩家到真实联机

- [x] 用独立开发服验证主动建档、仓库操作和网络同步。[Issue #31](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/31)
- [x] 接入三栏仓库预览、网格和首批原创模型。[Issue #33](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/33)
- [x] 验证胸挂、背包、安全箱装备与卸下回仓。[Issue #36](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/36)
- [ ] 跟踪拖拽、数量选择与后续交互验收。[M2 总清单](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/35)

- [ ] 补充双端安装清单和多人持久化决策。按[系统架构](architecture/)验证参局与未参局玩家并存、退出恢复及切服隔离。
- [ ] 按[玩法设计](design/raid-outcomes.md)验证留场重连、PMC 满仓撤离、SCAV 转移与出售、临时整理中断恢复、死亡与迷失回保差异和安全箱去勾。另测主动放弃按迷失、撤离与关局同刻成功、PMC 死亡后以 SCAV 加入原局的两份独立结算。
- [ ] 对比正常生还和匆匆逃离的带勾状态，分别验收无勾上架和任务要求。对照迷失时随身、提前丢弃、丢后拾回、他人带出四种去向验证回保。
- [ ] 在 NeoForge 测试服用两个真实客户端复跑[背包与电池场景](../tests/README.md)。核对双方界面、服务端记录和重启后的仓库，确认结果一致。

### 从单场战局到连续游玩

- [ ] 准备一张可测试地图、一组可拾取物品和撤离条件。在 [content/](../content/) 记录配置与资源授权，用[校验工具](../tools/)检查无效引用和缺失资源。
- [ ] 让两名玩家完成整备、入局、搜索、交战、撤离或失败结算。按已确认的玩法规则核对双方仓库，再开一局验证带出物品可用、已失去的物品不会恢复。

### 从测试服到正式发布

- [ ] 由维护者确认并发人数、测试时长和性能目标。在测试服演练并发拾取、重连、重复结算和进程中断，记录延迟、失败次数及物品核对结果。
- [ ] 从指定提交生成发布包，列出客户端和服务端所需文件及版本。在测试服演练存档备份、升级和回滚，恢复后核对物品归属和结算记录。
- [ ] 由维护者安排正式部署。上线验证通过后，按[发布流程](../AGENTS.md#正式部署与热修)登记部署提交、产物和验证结果，更新[正式服发布说明](../RELEASE.md)及置顶更新日志。
