#!/system/bin/sh
# 卸载时把白名单内每一项恢复成首次写入前的原值
MOD=/data/adb/modules/aurora_tune
[ -f "$MOD/bin/tune.sh" ] && sh "$MOD/bin/tune.sh" revert >/dev/null 2>&1
rm -rf /data/adb/aurora_tune 2>/dev/null
