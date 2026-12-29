# 极空调优 AuroraTune v1.0.0

新建独立仓库的首发：**一个 APK + 一个 KernelSU/Magisk/APatch 模块**，全部原创代码，
纯 Java framework View + 纯 shell，无第三方依赖、无联网、无恶意代码。

## APK

只读诊断（CPU/GPU 频率、governor、thermal 峰值、电池温度与功率、内存、负载、ZRAM、
当前 VM / IO / TCP 参数）+ 复制诊断报告；3 档调优与一键还原；每次写入都要过确认框，
经 root shell 一次调用完成「备份原值 → 写入 → 回读校验」，节点不支持自动跳过。
未 root 时全部只读。

## 模块

`module.prop` + `post-fs-data.sh` 开机应用当前档位 + `uninstall.sh` 自动还原 +
可选智能驾驶（默认关闭、30s 间隔、温度滞回）+ 纯本地 WebUI 说明页 +
Magisk 兼容的 META-INF 入口。日志在 `/data/adb/aurora_tune/tune.log`，自动限 64KB。

## 参数取舍

只写 `/proc/sys/vm/*`、`/sys/block/*/queue/*`、`/proc/sys/net/ipv4/*` 白名单：
swappiness（80/100/120，仅 ZRAM 存在时）、page-cluster=0、vfs_cache_pressure、
dirty_ratio=10、dirty_background_ratio=5、dirty_expire/writeback 间隔、
I/O scheduler=deadline、read_ahead_kb/nr_requests=128、rq_affinity=1、tcp_fastopen/tcp_tw_reuse。

明确排除：温控、SELinux、ZRAM 容量/算法、CPU/GPU/DDR 频率上限、刷新率、App Standby、
watermark_scale_factor、min_free_kbytes、后台冻结、机型伪装、boot 与系统分区。

## 核验

`bash build.sh` 本地 BUILD SUCCESSFUL；`check_safety.py` 发布门禁通过：
ZIP 完整、v3 签名有效（minSdk 28 时 apksigner 自动省略 v1/v2）、清单零权限与零后台组件、dex 无联网/危险字符串、
模块 ZIP 纯文本且无危险模式。`SHA256SUMS.txt` 覆盖两个交付物。

边界：未在真机验证刷入、root 授权与续航收益；厂商私有温控或其它调度模块可能覆盖写入；
不会提升跑分或把游戏 FPS 翻倍，改善的是内存/IO 压力下的卡顿余量。
