#!/system/bin/sh
# 智能驾驶默认关闭（AUTOPILOT=0），不产生常驻循环；开启后由配置中的间隔驱动
MOD=/data/adb/modules/aurora_tune
[ -f "$MOD/disable" ] && exit 0
CFG=/data/adb/aurora_tune
[ -f "$CFG/aurora.conf" ] || exit 0
A=$(grep -E '^AUTOPILOT=' "$CFG/aurora.conf" | tail -n 1 | cut -d= -f2- | tr -d ' "\r')
[ "$A" = "1" ] || exit 0
sh "$MOD/bin/tune.sh" autopilot &
