# 安全边界（可被静态检查）

## APK

- 清单**零 `uses-permission`**：无 INTERNET、无 WRITE_SECURE_SETTINGS、无 QUERY_ALL_PACKAGES、
  无 FOREGROUND_SERVICE、无 RECEIVE_BOOT_COMPLETED
- 无 `<service>` / `<receiver>` / `<provider>`；无 native so、无 assets 二进制
- 读取仅 `/proc`、`/sys` 与标准 `BatteryManager` sticky 广播
- 唯一的进程调用是 `Runtime.exec(["su","-c",cmd])`，`cmd` **完全由内部常量拼成**，
  不接受任何用户输入或外部路径；仅在用户点击「应用档位」并过确认框后执行
- 备份存于 app 私有 SharedPreferences；还原只写回这些已记录的原值

## LSPosed 模块侧

- 仅 `assets/xposed_init` 一个纯文本入口文件；Xposed API 是 compile-only stub，不打包进 dex
- 入口只在 `packageName == "android"` 时排队一次延迟任务，不产生常驻循环
- 不实现 `IXposedHookZygoteInit`、不调用 `XposedHelpers` / `findAndHookMethod`、不 hook 任何方法
- 只读写 `Settings.Global` 的 5 个键：2 个极空调优自定义配置键 + 3 个公开动画缩放键
- 获取系统 ContentResolver 采用 Xposed 模块标准的 `ActivityThread` 方式，仅用于上述公开 Settings 读写
- 全部异常静默吞掉；`restore` 会写回备份原值并清空自定义键

## 模块

- 全部为文本：`.prop` / `.sh` / `.conf` / `.html` / `META-INF` 入口；**零二进制、零 so、零 jar**
- 节点白名单硬编码在 `bin/tune.sh` 的 `path_of()`，仅 `/proc/sys/**` 与 `/sys/block/**/queue/**`
- 写前 `cat > $BACKUP/$key`，写后 `cat` 回读，不匹配记 `mismatch` 并计入 skipped
- 节点不存在 / 只读 / 写入被拒 → 跳过并写日志，不报错、不重试轰炸
- `uninstall.sh` 调用 `revert` 后删除自身配置目录
- 智能驾驶默认 `AUTOPILOT=0`；开启后最小间隔 10 秒、默认 30 秒，带温度滞回
- `customize.sh` 只建目录、拷配置、chmod，不改系统分区、不注入 initrc、不装二进制

## 发布门禁

`check_safety.py` 断言：APK ZIP/签名完整、dex 无联网或危险字符串（含 `XposedHelpers` /
`findAndHookMethod` 等 hook 模式）、清单无权限与后台组件且带 `xposedmodule`、
无 testOnly、`xposed_init` 恰为入口类名；模块 ZIP 内无二进制、文本不含 `setenforce` / `resetprop` / `mount -o rw,remount` /
`rm -rf /system` / `dd if=` / `insmod` / `swapon` / `mkswap` / `curl` / `wget` / `http(s)://` 等模式。

## 仍然存在的风险

- 任何内核参数改动都可能与厂商私有温控、其它调度模块互相覆盖
- 模块刷入与 root 授权**未在真机验证**，刷前请备份数据
- 校验值只证明「文件与本次构建一致」，不等于安全审计结论
