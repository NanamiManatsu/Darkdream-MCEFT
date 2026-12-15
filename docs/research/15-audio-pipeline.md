# 预研 15 · Mirage、SPT5 与客户端音频边界

2026-12-15 · [研究单 #68](https://github.com/NanamiManatsu/Nightmare-MCEFT/issues/68) · [声音设计与验收](../design/raid-audio.md) · [决策 007](../decisions/007-audio-pipeline.md)

**结论。** Mirage 提供了分发、缓存、混音和优先级的参考。它的自定义播放仍和 Minecraft 的上下文、生命周期及失败回退存在耦合。SPT5 样本对区分本地提示、角色场景声、房间和音源复用尤其有用。MCEFT 采用独立播放边界。以下为静态核对，没有播放素材、运行客户端或测量听感。

## Mirage 的播放链

核对维护者指定的 [mirage-cs2-datapack 快照](https://github.com/sswer154/mirage-cs2-datapack/tree/d635cb80da045c8be67956003c0614de5d13d98e)。以下只涉及本次检查的模块与版本。

| 位置 | 可核对的行为 | 对 MCEFT 的意义 |
| --- | --- | --- |
| [服务端分发](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2fairplay/src/main/java/com/sandrone/cs2fairplay/ServerFootsteps.java#L67-L101)、[客户端许可](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2fairplay/src/main/java/com/sandrone/cs2fairplay/FootstepWire.java#L37-L48)、[重复脚步处理](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2fairplay/src/main/java/com/sandrone/cs2fairplay/mixin/PlayerStepSoundMixin.java#L19-L43) | 按听者下发带维度和实体范围的策略，原版脚步的抑制有条件限制 | 可借鉴按听者分流。MCEFT 还需区分参局、角色切换、重连和同一维度的不同场次 |
| [客户端脚步分支](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/ClientFootsteps.java#L416-L431)、[候选队列](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/ClientFootsteps.java#L252-L268) | 优先尝试自定义路径。不可用、未接单或部分错误时可把原版声音排回候选队列，最终由游戏的声音管理器播放 | 这条回退路径不符合自建要求。自有资源缺失、队列满和设备失败要分别处理 |
| [任务提交](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/audio/Pipeline.java#L104-L116)、[优先级与分层](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/audio/Pipeline.java#L226-L250)、[解码缓存](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/audio/Pipeline.java#L326-L347) | 有界队列、并发限制、音频分层和采样缓存。该版本设定 16 个活跃音源、32 个待处理任务 | 可参考限流思想。MCEFT 需分别压测多人脚步、持续翻找、环境和界面操作，不能直接套用预算 |
| [启动与上下文](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/audio/Pipeline.java#L57-L69)、[工作线程](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/audio/Pipeline.java#L171-L210)、[生命周期](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/mixin/SoundEngineMixin.java#L129-L161) | 工作线程读取并检查游戏的当前 OpenAL 上下文。初始化、销毁、音量、暂停与恢复挂在游戏的声音引擎上 | 独立工作线程仍可能共享监听器和设备状态。验证时要检查原版重载、自有输出失败与两者并存 |
| [混音处理](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/audio/Pipeline.java#L352-L388)、[音源释放](https://github.com/sswer154/mirage-cs2-datapack/blob/d635cb80da045c8be67956003c0614de5d13d98e/%E6%BA%90%E7%A0%81/cs2footsteps/src/main/java/com/sandrone/cs2footsteps/audio/Pipeline.java#L391-L404) | 可见低通与混响处理，以及已结束音源和缓冲的回收 | 短音可以预处理。环境、喘息和翻找需要在持续期间更新和中断，单独验证快速切换 |

## SPT5 的动作与声音

使用维护者的本地 1.3.5.48982 样本。D 为 `dump.cs`，S 为 `script.json` 对应入口，G 为 `database/globals.json`。版本和定位方式见[预研 14](14-injuries-survival.md)。声明只能证明存在相应结构，下表区分配置、入口和行为。

| 主题 | 静态观察及限制 | 依据 |
| --- | --- | --- |
| 地表与步态 | 地表编号 0 至 19，各有名称。0 为混凝土，没有独立的未知项。普通与完整玻璃分列，不能单凭名称断定另一类一定是碎玻璃。步态变化与最短间隔共同影响连续步声。自身与旁观有不同入口，未证实每一步都由网络发送 | D 83285–83309、191296–191341、223617–223634、312114–312131、420958–420964，S 264833、264869、266573、267221–267227、406727、406763、413237、413255 |
| 速度与负重 | 速度对音量和衰减有不同修正。相对负重进度从 0 至 1 时，关联的衰减参数倍率从 1 至 1.3。该值不能直接换算为音量百分比或固定可听方块数 | G 15257–15260，D 174614–174616、241256，S 103925、104861、267077、267107–267113、407453–407459 |
| 界面和角色 | 开关背包、拖动和逐件发现有界面音路径。本人及旁观者各有搜索播放或停止入口。开包状态可同步，旁人是否必然听到开包声尚未证实。打开时追加一次轻微装备声是 MCEFT 的决定 | D 268630–268636、415130–415151、537287–537302，S 266945、400883–400889、407405、407441、407447、461999、526601、526715、534149、534605、591983 |
| 呼吸、转身和丢包 | 低体力或低氧可早于停跑进入呼吸可听状态。可见本人和旁观者的呼吸、转身与丢下背包入口。未核实普通衣料的独立混音层 | G 15273，D 100377–100379、100593、415106–415109，S 104765、266837、266843、267137、267245、407357、407363、407567、407669 |
| 分组与优先级 | 角色、环境和非空间声等有分组。预设包括混合、优先级、预热和池配置。可见与听者距离相关的优先级计算入口，尚未确定各组并发上限 | D 117496–117514、118218–118246、311683–311724，S 121457、185999 |
| 借出和停止 | 复用时更新音源代次，延迟停止时检查代次。归还时清理旧状态，回收有分批处理入口。搜索停止及观察者销毁时会释放相关声音 | D 117412、117425–117466、118530–118542、118571–118611、118908–118917，S 120593、121565、121571、121589、121619、121877、121883、407447、407705 |
| 室内外过渡 | 房间有边界、相邻与室外标记。可见听者换房间、室内外底声、降水和混响配置。两个混音入口默认过渡为 0.5 秒，仅作测试起点 | D 121434–121469、189850–189886、190811–190857、192399–192422，S 189137–189239 |

## 客户端输出验证

项目以 [Minecraft 1.21.1、NeoForge 21.1.265、Java 21](../PROJECT.md) 为当前验证环境。检查 [Gradle 工程](../../modules/build.gradle)、[版本配置](../../modules/gradle.properties)、本地 NeoForm 客户端类路径及正式包 1.0.0 版本清单，均与使用 LWJGL OpenAL、STB 3.3.3 的客户端环境相符。依赖可见不代表最终装载和设备兼容性已验证。

原版客户端的 `com/mojang/blaze3d/audio/Library.java` 73–109 会设置当前上下文。对照 [LWJGL 3.3.3 AL 实现](https://github.com/LWJGL/lwjgl3/blob/3.3.3/modules/lwjgl/openal/src/main/java/org/lwjgl/openal/AL.java#L189-L196)及[线程本地上下文接口](https://javadoc.lwjgl.org/org/lwjgl/openal/EXTThreadLocalContext.html)，只有扩展可用且当前线程已绑定上下文时，创建 AL 能力才走线程级设置。否则可能修改进程级状态。原型应先验证扩展、绑定结果、回读值和释放顺序。

原版的音量、字幕通知、设备更新和暂停处理不能假设会自动覆盖新管线。验收时让两套输出同时存在，核对游戏静音、自有音源上限、暂停恢复、切设备、资源重载、退出和异常重试。未证实独立输出可行前，保留后端选择，不新增二进制依赖。
