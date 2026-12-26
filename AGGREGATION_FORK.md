# AGGREGATION_FORK.md

本仓库是 **Aggregation**（Android Minecraft Java 启动器）的 UI 基座，**fork 自上游
[`ZalithLauncher/ZalithLauncher2`](https://github.com/ZalithLauncher/ZalithLauncher2)**。

- 上游仓库：https://github.com/ZalithLauncher/ZalithLauncher2
- fork 基准提交：`be191e5d7c318ce0d8bb99ece44e6d91d7dadd79`（上游 main）
- 许可证：**GPL-3.0**（与上游一致，本 fork 继续以 GPL-3.0 发布）
- 主项目仓库：https://github.com/Dsdkwe/Aggregation

## 本 fork 的定位

上游 ZL2 已经成熟的**实例管理、下载管理、输入映射（InputMap）、鼠标指针替换、
Bongo Cat（PetLib）、LWJGL/Terracotta 启动链、驱动与渲染配置**等能力，本 fork
直接沿用，不做重复开发；本项目只在此基础上做“小改”，把 UI/配置体系改成
Aggregation 的需求（全局设置 / 实例独立设置分离、下载源默认不内置等）。

## 改动清单（相对上游 upstream/main）

1. `ZalithLauncher/gradle.properties`
   - `launcher_name` = `Aggregation`
   - `launcher_app_name` = `Aggregation`
   - `launcher_short_name` = `AGG`
   - `url_home` = https://github.com/Dsdkwe/Aggregation
   - `launcher_version_code` = `1`，`launcher_version_name` = `0.1.0`
2. `ZalithLauncher/build.gradle.kts`
   - `applicationId` 由 `com.movtery.zalithlauncher` + 后缀 `.v2` 改为
     `com.dsdkwe.aggregation`（可与原版 ZL2 并存安装）。
   - `namespace` 保持上游 `com.movtery.zalithlauncher` 不变，以减小改动面。
3. 新增本文件 `AGGREGATION_FORK.md`。

## 合规与协作约定

- 本 fork 遵守上游 `AGENTS.md`：**不向上游仓库发起 PR**，上游不对 fork 改动负责。
- 上游作者与贡献者保留全部著作权；本项目改动同样以 GPL-3.0 释出，
  再分发须附完整许可证与源码。
- 上游 `.github/workflows` 保留：`push_ci.yml` 在任意分支推送时构建 Debug APK，
  `release_ci.yml` 负责 release（需要上游的签名/接口密钥，fork 中未配置，故不可用）。
