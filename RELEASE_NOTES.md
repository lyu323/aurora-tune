# 极空调优 AuroraTune v1.1.0

在 v1.0.0 的「APK + 可回滚调优模块」基础上，**加上 LSPosed 模块功能**并继续完善 UI 与联动。
同一固定证书 `b6eb627d…0f98`，可直接覆盖 v1.0.0 安装，偏好不丢。

## ① LSPosed 模块

- 清单加入 `xposedmodule` / `xposeddescription` / `xposedminversion=82` /
  `xposedscope`（推荐作用域**仅 `android`**）；`assets/xposed_init` 指向 `LspModule`
- Xposed API 用 **compile-only stub** 编译，运行时由框架提供，APK 不含框架实现
- 系统框架进程里**延迟执行一次**：读 `Settings.Global` 的极空调优档位键 → 按档位写
  三个公开动画缩放键（省电 0.5x / 均衡·流畅 1.0x）→ 写前把原值存进自定义备份键
- `restore` 写回原值并清空自定义键；配置经 root shell 的标准 `settings put global` 提交
- **不 hook 任何方法、不调用 XposedHelpers、不注入其它应用、不联网、不改 SELinux/温控**

## ② APK 完善与优化

- 新增「LSPosed 模块」卡片：说明、当前档位/备份状态、省电 0.5x / 均衡 1.0x / 还原并关闭，
  以及作用域说明复制；诊断报告附 LSP 段
- 卡片间距/字号/行距统一，状态与结果区实时刷新；安全边界卡补 LSP 说明
- 「刷新读数」「复制诊断」与 LSP 状态读取合并为单次后台线程，避免多次起 su

## ③ 模块联动

- `tune.sh lsp powersave|balanced|performance|restore` 同步 LSP 档位，`status` 显示当前档位
- `aurora.conf` 新增 `LSP_SYNC`（默认 0）；开启后智能驾驶切档会同步 LSP 档位
- WebUI 补 LSP 段；`module.prop` 升到 v1.1.0 / versionCode 110

## ④ 核验

`bash build.sh` 本地 BUILD SUCCESSFUL；`check_safety.py` 门禁通过：
ZIP 完整、v3 签名有效（minSdk 28 时 apksigner 自动省略 v1/v2）、清单零权限零后台组件、
`xposed_init` 纯文本且入口正确、dex 无联网/危险/hook 模式、模块 ZIP 纯文本且无危险模式。
`SHA256SUMS.txt` 覆盖两个交付物。

边界：LSP 档位需**重启系统框架或设备**后由模块应用一次；作用域只勾系统框架；
未做真机 LSPosed 激活、模块刷入与长期续航验证；不会提升跑分或把 FPS 翻倍。
