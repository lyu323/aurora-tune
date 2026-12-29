#!/system/bin/sh
# 开机早期应用一次当前档位；幂等，重复执行不会重复备份
MOD=/data/adb/modules/aurora_tune
[ -f "$MOD/disable" ] && exit 0
[ -f "$MOD/bin/tune.sh" ] || exit 0
sh "$MOD/bin/tune.sh" apply >/dev/null 2>&1
