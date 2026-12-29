# 极空调优 AuroraTune

**一个 APK + 一个模块**，做可回滚的 Android 性能 / 续航调优。纯 Java framework View + 纯 shell 脚本，
无第三方依赖、无联网、无后台服务、无开机自启、无反射 / 注入 / 提权利用、无恶意代码。

> 新建独立仓库，与 `lyu323/ksulyu`、`lyu323/aurora-home` 等既有项目无代码或构建链关联。

## 两个交付物

| 文件 | 作用 | 生效条件 |
|---|---|---|
| `AuroraTune-v1.1.0.apk` | 只读诊断 + 点击后经 root shell 写白名单节点 + 一键还原 + **LSPosed 模块** | 需 KernelSU / Magisk / APatch 授权 shell；未 root 时全部只读 |
| `AuroraTune-v1.1.0-module.zip` | 开机应用当前档位、可选智能驾驶、卸载自动还原 | 在管理器里刷入模块并重启 |

**两者调的是同一批可逆内核参数，不要同时用来切档**（后写的生效）。APK 适合临时试档与看读数，
模块适合长期保持。

## 做了什么

- 3 档：`balanced` 均衡 / `powersave` 省电 / `performance` 流畅 + `revert` 一键还原
- 只写白名单：`/proc/sys/vm/*`、`/sys/block/*/queue/*`、`/proc/sys/net/ipv4/*`
- **写前备份原值 → 写入 → 逐项回读校验**，节点不存在或不可写直接跳过并记日志
- ZRAM 不存在时跳过 `swappiness` / `page-cluster`（否则换出到闪存更卡更费电）
- 模块侧可选智能驾驶：按温度 / 屏幕状态带**滞回**切档，默认关闭、不产生常驻循环
- 模块 `uninstall.sh` 会把白名单每一项恢复成首次写入前的原值

## LSPosed 模块（v1.1.0 新增）

APK 同时是一个合规的 Xposed 模块：清单带 `xposedmodule` / `xposeddescription` /
`xposedminversion` 与 `xposedscope`（推荐作用域**只有 `android`**），`assets/xposed_init`
指向 `LspModule`。Xposed API 以 **compile-only stub** 参与编译，运行时由 LSPosed 框架提供，
APK 里不含框架 API 实现。

在 LSPosed 管理器里启用并勾选「系统框架」后，模块在 system_server 里**延迟执行一次**：
从 `Settings.Global` 读极空调优自己的档位键，按档位写三个公开动画缩放键
（省电 0.5x / 均衡·流畅 1.0x），**写前把原值存进自定义键**，随时可还原。
配置由 App 或 `tune.sh lsp` 经 root shell 用标准 `settings put global` 写入。

不 hook 任何方法、不调用 `XposedHelpers`、不注入其它应用进程、不反射隐藏系统服务改权限、
不联网。作用域只勾系统框架，不要全选其它 App。

## 明确不做（来自公开实测与社区共识）

不禁用温控、不改 SELinux、不调整 ZRAM 容量、不改 CPU/GPU/DDR 频率上限、不改刷新率、
不冻结后台、不改 App Standby Bucket、不写 `system.prop` 伪装机型、不刷 boot、不改系统分区、
不装任何二进制、不联网、不开机自启。详见 `SAFETY.md` 与 `ATTRIBUTION.md`。

## 构建

```bash
bash build.sh   # 需要 Android SDK build-tools 34 + platforms/android-34
```
产物在 `out/`：APK、模块 zip、`SHA256SUMS.txt`。`check_safety.py` 是发布门禁，
断言 APK 零权限 / 零联网 / 零后台组件、模块纯文本且无危险模式。

## 使用

APK：打开 → 刷新读数 → 选档 → 确认写入 → 可随时「还原」。「复制诊断」输出纯文本报告。

模块：管理器刷入 zip → 重启 → 编辑 `/data/adb/aurora_tune/aurora.conf` 的 `PROFILE` →
`sh /data/adb/modules/aurora_tune/bin/tune.sh apply`；`tune.sh lsp powersave|balanced|performance|restore`
可同步 LSPosed 档位，`status` 会显示当前档位。日志在 `/data/adb/aurora_tune/tune.log`。

## 边界

- **不是超频工具，也不保证跑分 / 帧率提升**：公开实测表明很多 VM/IO 调参在空闲机上没有可感知加速，它们改善的是内存/IO 压力到来时的最坏情况。
- 厂商 PPM / 私有温控 / 其它调度模块可能覆盖写入；写失败会记日志，不会伪造成功。
- 刷模块前备份数据，与其它调度类模块不要同时启用。
- 未在真机验证刷入、root 授权与长期续航收益。
