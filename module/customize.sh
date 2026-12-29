#!/system/bin/sh
# 安装期：只准备配置目录与权限，不改系统分区、不动温控/SELinux、不装二进制
CFG=/data/adb/aurora_tune
mkdir -p "$CFG/backup" 2>/dev/null
[ -f "$CFG/aurora.conf" ] || cp "$MODPATH/config/aurora.conf" "$CFG/aurora.conf" 2>/dev/null
chmod 644 "$CFG/aurora.conf" 2>/dev/null
chmod 755 "$MODPATH/bin/tune.sh" "$MODPATH/post-fs-data.sh" "$MODPATH/service.sh" "$MODPATH/uninstall.sh" 2>/dev/null
ui_print " 极空调优 AuroraTune v1.0.0"
ui_print " - 配置文件: $CFG/aurora.conf"
ui_print " - 写前备份 / 写后回读 / 不支持即跳过"
ui_print " - 不碰温控、SELinux、ZRAM 容量与 CPU 频率上限"
ui_print " - 与其它调度类模块同时启用可能互相覆盖，建议只留一个"
