#!/system/bin/sh
# 极空调优 AuroraTune 模块主控
# 安全约束：只写 /proc/sys 与 /sys/block 白名单节点；写前备份原值，写后回读校验；
# 节点不存在/不可写一律跳过；不改温控、SELinux、ZRAM 容量、CPU 频率上限、boot、系统分区；
# 不联网、不含二进制、不含反射/注入/提权利用代码。
CFG=/data/adb/aurora_tune
BACKUP=$CFG/backup
LOG=$CFG/tune.log
CONF=$CFG/aurora.conf
[ -f "$CONF" ] || CONF=/data/adb/modules/aurora_tune/config/aurora.conf
mkdir -p "$BACKUP" 2>/dev/null

log() {
  printf '%s %s\n' "$(date '+%m-%d %H:%M:%S')" "$*" >> "$LOG"
  # 日志上限 64KB，避免长时间运行堆积
  [ -f "$LOG" ] && [ "$(wc -c < "$LOG")" -gt 65536 ] && tail -n 200 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"
}
get() { grep -E "^$1=" "$CONF" 2>/dev/null | tail -n 1 | cut -d= -f2- | tr -d ' "\r'; }

has_zram() {
  grep -q zram /proc/swaps 2>/dev/null && return 0
  [ -e /dev/block/zram0 ] && return 0
  return 1
}

# 节点白名单：key 对应 $BACKUP 下的备份文件名
KEYS="swappiness page_cluster vfs_cache_pressure dirty_ratio dirty_background_ratio dirty_expire_centisecs dirty_writeback_centisecs io_sched_mmcblk0 read_ahead_mmcblk0 nr_requests_mmcblk0 rq_affinity_mmcblk0 io_sched_sda read_ahead_sda tcp_fastopen tcp_tw_reuse"

path_of() {
  case "$1" in
    swappiness) echo /proc/sys/vm/swappiness ;;
    page_cluster) echo /proc/sys/vm/page-cluster ;;
    vfs_cache_pressure) echo /proc/sys/vm/vfs_cache_pressure ;;
    dirty_ratio) echo /proc/sys/vm/dirty_ratio ;;
    dirty_background_ratio) echo /proc/sys/vm/dirty_background_ratio ;;
    dirty_expire_centisecs) echo /proc/sys/vm/dirty_expire_centisecs ;;
    dirty_writeback_centisecs) echo /proc/sys/vm/dirty_writeback_centisecs ;;
    io_sched_mmcblk0) echo /sys/block/mmcblk0/queue/scheduler ;;
    read_ahead_mmcblk0) echo /sys/block/mmcblk0/queue/read_ahead_kb ;;
    nr_requests_mmcblk0) echo /sys/block/mmcblk0/queue/nr_requests ;;
    rq_affinity_mmcblk0) echo /sys/block/mmcblk0/queue/rq_affinity ;;
    io_sched_sda) echo /sys/block/sda/queue/scheduler ;;
    read_ahead_sda) echo /sys/block/sda/queue/read_ahead_kb ;;
    tcp_fastopen) echo /proc/sys/net/ipv4/tcp_fastopen ;;
    tcp_tw_reuse) echo /proc/sys/net/ipv4/tcp_tw_reuse ;;
    *) echo "" ;;
  esac
}

# 档位取值：全部为内部常量，不接受外部输入
val_of() {
  case "$1" in
    swappiness)
      case "$2" in powersave) echo 80 ;; performance) echo 120 ;; *) echo 100 ;; esac ;;
    page_cluster) echo 0 ;;
    vfs_cache_pressure)
      case "$2" in powersave) echo 80 ;; performance) echo 50 ;; *) echo 60 ;; esac ;;
    dirty_ratio) echo 10 ;;
    dirty_background_ratio) echo 5 ;;
    dirty_expire_centisecs)
      case "$2" in powersave) echo 1500 ;; *) echo 1000 ;; esac ;;
    dirty_writeback_centisecs)
      case "$2" in powersave) echo 500 ;; *) echo 200 ;; esac ;;
    io_sched_mmcblk0|io_sched_sda) echo deadline ;;
    read_ahead_mmcblk0|read_ahead_sda|nr_requests_mmcblk0) echo 128 ;;
    rq_affinity_mmcblk0|tcp_fastopen|tcp_tw_reuse) echo 1 ;;
    *) echo "" ;;
  esac
}

apply() {
  P=${1:-$(get PROFILE)}
  [ -n "$P" ] || P=balanced
  case "$P" in balanced|powersave|performance) ;; *) P=balanced ;; esac
  Z=1; has_zram && Z=0
  N=0; S=0
  log "apply $P (zram=$Z)"
  for k in $KEYS; do
    case "$k" in swappiness|page_cluster) [ "$Z" -eq 0 ] || { S=$((S+1)); continue; } ;; esac
    p=$(path_of "$k"); v=$(val_of "$k" "$P")
    [ -n "$p" ] && [ -n "$v" ] || continue
    [ -r "$p" ] && [ -w "$p" ] || { S=$((S+1)); log "skip $k (node missing/ro)"; continue; }
    [ -f "$BACKUP/$k" ] || cat "$p" > "$BACKUP/$k" 2>/dev/null
    printf '%s\n' "$v" > "$p" 2>/dev/null || { S=$((S+1)); log "fail $k (write rejected)"; continue; }
    now=$(cat "$p" 2>/dev/null)
    case "$now" in
      *"$v"*) N=$((N+1)); log "ok $k=$v (readback $now)" ;;
      *) S=$((S+1)); log "mismatch $k want=$v got=$now" ;;
    esac
  done
  log "apply done: applied=$N skipped=$S"
  echo "applied=$N skipped=$S profile=$P"
}

revert() {
  N=0; S=0
  log "revert"
  for k in $KEYS; do
    p=$(path_of "$k"); f="$BACKUP/$k"
    [ -f "$f" ] && [ -n "$p" ] && [ -w "$p" ] || { S=$((S+1)); continue; }
    old=$(cat "$f" 2>/dev/null)
    # scheduler 节点回显形如 "[cfq] deadline noop"，还原时取首个有效名字
    case "$k" in io_sched_*) old=$(echo "$old" | tr -d '[]' | awk '{print $1}') ;; esac
    [ -n "$old" ] || { S=$((S+1)); continue; }
    printf '%s\n' "$old" > "$p" 2>/dev/null || { S=$((S+1)); log "fail revert $k"; continue; }
    now=$(cat "$p" 2>/dev/null)
    case "$now" in *"$old"*) N=$((N+1)); log "reverted $k=$old" ;; *) S=$((S+1)); log "revert mismatch $k" ;; esac
    rm -f "$f"
  done
  log "revert done: restored=$N skipped=$S"
  echo "restored=$N skipped=$S"
}

lsp() {
  P=${1:-$(get PROFILE)}
  case "$P" in powersave|balanced|performance|restore) ;; *) P=balanced ;; esac
  settings put global aurora_tune_lsp_profile "$P" 2>/dev/null || { log "lsp set failed"; return 1; }
  log "lsp profile=$P"
  echo "lsp_profile=$P (重启系统框架后由 LSPosed 模块应用一次)"
}

status() {
  echo "AuroraTune status"
  echo "profile=$(get PROFILE) autopilot=$(get AUTOPILOT) lsp_sync=$(get LSP_SYNC)"
  echo "lsp_profile=$(settings get global aurora_tune_lsp_profile 2>/dev/null)"
  echo "zram=$(has_zram && echo yes || echo no)"
  echo "backup_count=$(ls "$BACKUP" 2>/dev/null | wc -l)"
  for k in swappiness page_cluster dirty_ratio vfs_cache_pressure io_sched_mmcblk0 tcp_fastopen; do
    p=$(path_of "$k"); [ -n "$p" ] && echo "$k=$(cat "$p" 2>/dev/null)"
  done
  tail -n 12 "$LOG" 2>/dev/null
}

# 温度峰值（毫摄氏度），只取合理范围，跳过无关传感器
temp_milli() {
  max=0
  for z in /sys/class/thermal/thermal_zone*/temp; do
    [ -r "$z" ] || continue
    v=$(cat "$z" 2>/dev/null | tr -d '[:space:]')
    case "$v" in ''|*[!0-9-]*) continue ;; esac
    [ "$v" -gt 1000 ] 2>/dev/null || v=$((v * 1000))
    [ "$v" -gt 200000 ] 2>/dev/null && continue
    [ "$v" -gt "$max" ] 2>/dev/null && max=$v
  done
  echo "$max"
}

screen_on() {
  d=$(dumpsys power 2>/dev/null | grep -m1 'mWakefulness=' | tr -d ' ')
  case "$d" in *Asleep*|*Doze*) return 1 ;; *) return 0 ;; esac
}

autopilot_once() {
  hi=$(get AUTO_TEMP_HIGH); lo=$(get AUTO_TEMP_LOW)
  [ -n "$hi" ] || hi=45000; [ -n "$lo" ] || lo=39000
  t=$(temp_milli); base=$(get PROFILE); [ -n "$base" ] || base=balanced
  [ -f "$CFG/cooling" ] && cool=1 || cool=0
  if [ "$t" -ge "$hi" ] 2>/dev/null; then touch "$CFG/cooling"; cool=1
  elif [ "$t" -le "$lo" ] 2>/dev/null; then rm -f "$CFG/cooling"; cool=0; fi
  if ! screen_on; then P=powersave
  elif [ "$cool" -eq 1 ]; then P=powersave
  else P=$base; fi
  if [ "$P" != "$(cat "$CFG/current" 2>/dev/null)" ]; then
    apply "$P"
    echo "$P" > "$CFG/current"
    [ "$(get LSP_SYNC)" = "1" ] && lsp "$P" >/dev/null 2>&1
  fi
}

autopilot() {
  iv=$(get AUTO_INTERVAL); [ -n "$iv" ] || iv=30
  case "$iv" in ''|*[!0-9]*) iv=30 ;; esac
  [ "$iv" -lt 10 ] && iv=10
  log "autopilot start interval=${iv}s"
  while [ "$(get AUTOPILOT)" = "1" ]; do
    autopilot_once
    sleep "$iv"
  done
  log "autopilot stop"
}

case "$1" in
  apply) apply "$2" ;;
  revert) revert ;;
  status) status ;;
  monitor) temp_milli; screen_on && echo screen=on || echo screen=off ;;
  autopilot) autopilot ;;
  once) autopilot_once ;;
  lsp) lsp "$2" ;;
  *) echo "usage: tune.sh apply [balanced|powersave|performance] | revert | status | monitor | autopilot | once | lsp [powersave|balanced|performance|restore]" ;;
esac
