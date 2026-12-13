# 001 · Minecraft 1.21.1 与 NeoForge

2026-12-13 · 已确定 · [Issue #5](https://github.com/NanamiManatsu/Darkdream-MCEFT/issues/5)

## 决策

项目维护者已确认，MCEFT 以 **Minecraft Java 版 1.21.1** 为目标版本，采用 **NeoForge** 作为模组框架。

## 背景与影响

预研阶段曾讨论 Paper 插件、Fabric 和 NeoForge。选型确定后，涉及 Minecraft 的模块、依赖兼容性检查和测试环境统一以此组合为准。引用其他版本或框架的示例时，先在目标环境验证相关接口。

2026-12-13 经维护者确认，NeoForge 开发基线调整为 **21.1.265**（[Issue #15](https://github.com/NanamiManatsu/Darkdream-MCEFT/issues/15)）。构建依赖固定到该版本，运行时最低版本同步提高，保留 21.2 之前的兼容范围。整合包接入见[决策 002](002-subproject.md)。
