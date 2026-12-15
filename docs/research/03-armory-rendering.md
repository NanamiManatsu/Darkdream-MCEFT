# 预研 03 · TaCZ 方块美术与多视角渲染

2026-12-14 · [研究任务 #55](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/55) · [Armory 方案](../design/firearms.md)

**要做到精细方块风，第一步需要开发完整的 GLB 渲染器吗？** 建议先用 Blockbench 制作一件原创道具，导出基岩版几何与动画 JSON，优先验证 SimpleBedrockModel（SBM）。保留同一份主体几何，分开存放各视角的动画状态。这条路线能直接验证我们关心的外观替换、手臂显示和多人姿态。

## 证据范围

以 [TaCZ 1.21.1 源码快照 3d994ee](https://github.com/MCModderAnchor/TACZ/commit/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2) 为准，版本标记为 1.2.0-hotfix2。[中文教程](https://tacwiki.mcma.club/zh/) 标注 v1.1.4，适合了解制作流程。下文的文件统计来自该提交，未运行 TaCZ，未核验发行包与源码逐文件一致性。

### 默认包有多少几何细节

| 文件组 | 文件数 | 方块总数 | 单文件方块数范围 | 方块数中位数 | 骨骼数中位数 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 主模型 | 71 | 48,098 | 203–1,772 | 709 | 79 |
| 远景简模（LOD） | 64 | 2,624 | 6–98 | 43.5 | 10 |

复核时，从[完整文件树](https://api.github.com/repos/MCModderAnchor/TACZ/git/trees/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2?recursive=1)取[几何目录](https://github.com/MCModderAnchor/TACZ/tree/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/resources/assets/tacz/custom/tacz_default_gun/assets/tacz/geo_models/gun)下的 JSON，以是否位于 `lod/` 分组。每份文件累加各几何定义的 `bones` 条目及各骨骼的 `cubes` 条目，再按文件计算中位数。135 份均解析成功。计数包含可能隐藏的几何，两组没有逐件配对。不能从这些数值推算帧率、工时或为新模型设最低方块数。

同一默认包有 [71 份动画 JSON](https://github.com/MCModderAnchor/TACZ/tree/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/resources/assets/tacz/custom/tacz_default_gun/assets/tacz/animations)、[71 张格子图标](https://github.com/MCModderAnchor/TACZ/tree/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/resources/assets/tacz/custom/tacz_default_gun/assets/tacz/textures/gun/slot)和 [3 份玩家动画 JSON](https://github.com/MCModderAnchor/TACZ/tree/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/resources/assets/tacz/custom/tacz_default_gun/assets/tacz/player_animator)。一份文件可以包含多个动作。制作预算应分开估算主体、简模、图标和动画，先用简单几何验证流程。

### 制作与显示

| 环节 | 上游观察 | 对原型的建议 |
| --- | --- | --- |
| 源工程 | [制作指南](https://tacwiki.mcma.club/zh/model_guide/setting.html)建议先用自由模型编辑，多贴图时合图再转基岩模型。[Blockbench 格式表](https://www.blockbench.net/wiki/blockbench/formats/)列出各格式的 UV 和贴图支持 | 保存可编辑的 `.bbmodel`，用副本导出，复核贴图、层级与旋转中心 |
| 动画 | [加载逻辑](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/java/com/tacz/guns/client/resource/GunDisplayInstance.java#L465-L535)使用基岩几何。普通动画查找优先 Bedrock，随后尝试 glTF | 首版用动画 JSON。glTF 动画支持不足以证明支持通用 GLB 主模型 |
| 玩家手臂 | [第一人称辅助方法](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/java/com/tacz/guns/util/RenderHelper.java#L95-L127)会调用原版手臂渲染，[第三人称姿态](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/java/com/tacz/guns/client/animation/third/InnerThirdPersonManager.java)另有处理 | 独立手臂是本项目选择。验证普通与细手臂皮肤、袖口和原版回退 |
| 姿态隔离 | [外部视角模型](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/java/com/tacz/guns/client/model/ExternalGunModel.java#L16-L86)从同一几何重新构造，避免读取第一人称可变骨骼树 | 分离本地手臂、各玩家与检视窗口的播放状态。打开检视窗不应打断角色动作 |
| 多种显示距离 | [物品渲染入口](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/java/com/tacz/guns/client/renderer/item/GunItemRendererWrapper.java#L300-L346)在 GUI 使用格子贴图，外部视角可选简模 | 先验证近景和格子，远景按实测补简模。MCEFT 侧可复用[缩略图缓存](../decisions/005-stash-ui.md) |

## 运行库和内容包

[上游构建](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/build.gradle.kts#L146-L168)内嵌 SBM，仍有自己的动画控制与渲染逻辑。[依赖清单](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/gradle/libs.versions.toml#L1-L16)指定 NeoForge 21.1.233、SBM 2.6.4 和 Player Animator 2.0.1 系列。已核对 [SBM 依赖元数据](https://jitpack.io/com/github/mcmodderanchor/simplebedrockmodel/2.6.4-neoforge-mc1.21.1/simplebedrockmodel-2.6.4-neoforge-mc1.21.1.pom)。我们要验证的是 NeoForge 21.1.265、Java 21、专用服加载与 YSM 兼容性。

- 首选试验 [SBM](https://github.com/MCModderAnchor/SimpleBedrockModel)。记录接入手臂、切换视角和资源重载所需的额外代码与制作工时。
- 如果视角隔离或物品接入成本过高，用同一源工程另行导出，对照 [GeckoLib 4 物品接口](https://github.com/bernie-g/geckolib/wiki/Geckolib-Items-%28Geckolib4%29)。两种导出结果能否互用仍需测试。
- [内容包教程](https://tacwiki.mcma.club/zh/gunpack/02_first_pack.html)、[默认清单](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/resources/assets/tacz/custom/tacz_default_gun/gunpack.meta.json)与[加载器](https://github.com/MCModderAnchor/TACZ/blob/3d994ee93683a0e6f6234bb07b49bd1fb26e26a2/src/main/java/com/tacz/guns/resource/GunPackLoader.java)展示了客户端资产、服务端定义、命名空间和版本依赖的分工。建议 Armory 采用自己的声明式清单，开发读目录、分发读 ZIP。先检查缺依赖、重复 ID 和路径错误。暂缓 Lua、通用 GLB 与 TaCZ 包兼容。

## 许可与验收

[TaCZ 许可说明](https://github.com/MCModderAnchor/TACZ#license)分别标注 GPL-3.0 代码与 [CC BY-NC-ND 4.0](https://creativecommons.org/licenses/by-nc-nd/4.0/deed.zh-hans) 资产。[SBM 的许可说明](https://github.com/MCModderAnchor/SimpleBedrockModel#license)也区分 LGPL-3.0 库和示例资源。仅记录公开观察和统计。原型使用原创资源，发布前按实际引入的依赖和素材逐项检查许可。

在 [P0](../design/firearms.md) 用一个示例键切换两套原创外观，比较导出修正工时、资源重载、帧时间中位数与 P95、缓存变化。保留错误样例与回退截图。若必须改 Java 或存档才能换外观，先修订接口再批量制作。人物移动的状态归属另见[动作讨论稿](../design/player-motion.md)。
