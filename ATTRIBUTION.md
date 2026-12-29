# 调研来源与取舍

本项目的参数选择来自 GitHub 与中文玩机社区的**公开资料**，代码全部原创，未复制任何仓库源码、
未内置任何第三方二进制、未引入第三方依赖。以下列出参考对象与被采纳/被拒绝的理由。

## GitHub / 模块库

- `yc9559/uperf`（Apache-2.0，3.4k stars）：用户态性能控制器，识别触控/负载/渲染场景动态调 sysfs 节点；其 README 明确「只能控制性能释放，后台 App 计算量大时无法显著延长续航」，以及待机优化靠减少唤醒时长比例。本项目采纳「不做超频、不改后台行为」的边界，不引入其二进制守护。
- `Xposed-Modules-Repo` 无关；KernelSU 模块库里的 **`ylh440104/KernelSU-Tuner`**（GPL-3.0）给出两条关键工程规矩：**写入前必须备份原值、设备不支持就跳过而不是报错**；其 AutoPilot 还强调了温度切档必须带**滞回**，否则临界温度反复切档「比不切还费电」。本项目完整采纳这三条。
- `nanhe-ovo/nanhe_ovo-module`、`慕容调度 6.11 免费版`、`Rem01Gaming/encore`、`yudharn/HyperCool`、`c0d3h01/CoreTaskOptimizer`：社区主流做法是「表驱动 CPU 策略 + 前台识别 + 帧感知调频」，需要 SoC 专属功耗模型与常驻守护。本项目刻意**不做 SoC 专属频率上限与常驻高频循环**，因为缺少逐机型校准且会增加自身耗电。
- 有实测对照的调优记录（`PERFORMANCE.md` 类文档）给出可复核的一组：I/O 调度器 CFQ→deadline、`read_ahead_kb`/`nr_requests`=128、`vm.dirty_ratio` 20→10、`dirty_expire/writeback` 缩短、`swappiness` 60→100、`page-cluster`=0；并诚实标注「这些没有改善空闲机的应用启动时间，只是压力下的余量」。本项目采纳这组并保留同样诚实的预期。

## LSPosed / Xposed 模块机制

- LSPosed 官方模块开发约定：`xposedmodule` / `xposeddescription` / `xposedminversion` 三个
  meta-data、`assets/xposed_init` 入口清单、`IXposedHookLoadPackage` 接口、
  `xposedscope` 推荐作用域；Xposed API 为 compileOnly，运行时由框架注入。
- 截图中 HookVip 标 `API 101`、Scene 与玩机工具箱标 `legacy`，对应 LSPosed 的现代模块与
  旧版 Xposed 兼容标记。本项目按现代模块声明，作用域只取 `android`。
- 社区常见「框架层省电」做法（Doze 常量、禁用温控、隐藏检测）不在本项目范围：
  只保留公开动画缩放这种可见、可解释、可回滚的设置。

## 官方 Android 文档

- developer.android.com「系统范围内的故障排除」：现代内核 `swappiness` 范围 0–200，Android 常见 100–160，因为 **ZRAM 交换通常比从 UFS/eMMC 读回页面更快**，保留页缓存对启动与响应更关键。本项目据此把 swappiness 设为 80/100/120，并在无 ZRAM 时完全跳过。
- 同一文档关于抖动与 kswapd 的说明，是 `dirty_ratio` 收缩与 `page-cluster=0` 的依据。

## 中文玩机社区

- 酷安 K50/天玑8100 省电贴与 yc 调度贴：强调「避免安装功能重复的模块」、按场景选省电/均衡/性能档、息屏省电；也指出「想要兼顾 120 帧一条直线又省电几乎不可能」。本项目据此把档位做成可切换而非「一键全局最优」。
- Scene / Uperf 前端的评测普遍指出：这类工具**不会让 FPS 翻倍**，降低的是随机卡顿概率；且 Scene 初始化会停用温控、与 Uperf 同时启用容易冲突。本项目明确不碰温控并在文档里提示冲突。
- ZRAM 调优复盘（AndGeek 等）：`watermark_scale_factor=125` + 过高 swappiness 会让微信常驻内存只剩 ~25MB、近 1GB 逐页换回导致白屏；新版按 RAM 容量自适应并回归保守值，且有「不缩容」「算法校验」保护。本项目**完全排除** `watermark_scale_factor`、`min_free_kbytes`、ZRAM 容量与压缩算法切换。

## 被明确拒绝的「玄学调参」

禁用温控、`setenforce 0`、`debug.sf.*`、`dalvik.vm.dex2oat-filter`、`windowsmgr.max_events_per_sec`、
`data=writeback`、`barrier=0`、`nodelalloc`、全局强制 Vulkan、关闭 cached_apps_freezer、
提高 `max_cached_processes`、`isolcpus` —— 这些在公开实测里被标为无效、已移除或有数据损坏风险，
故不出现在任何脚本里。`check_safety.py` 会对其中关键字做发布门禁。
