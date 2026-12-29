package net.lyu323.auroratune;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** 调优档位、节点白名单、root shell 写入与结果解析。 */
public final class Tune {

    public static final int BALANCED = 0;
    public static final int POWERSAVE = 1;
    public static final int PERFORMANCE = 2;
    public static final int REVERT = 3;

    public static final String[] PROFILE_NAMES = {"均衡", "省电", "流畅", "还原"};

    /** 单个可调节点。路径只允许 /proc/sys 与 /sys/block，值全部是内部常量。 */
    public static final class Knob {
        public final String key;
        public final String path;
        public final String[] values; // 对应 BALANCED / POWERSAVE / PERFORMANCE
        public final boolean needZram;

        Knob(String k, String p, String balanced, String powersave, String perf, boolean zram) {
            key = k; path = p; needZram = zram;
            values = new String[]{balanced, powersave, perf};
        }
    }

    /**
     * 参数来源与取舍均写在 ATTRIBUTION.md：
     * - swappiness/dirty_* / page-cluster / I/O 调度器来自有实测的公开调优记录
     * - watermark_scale_factor / min_free_kbytes / ZRAM 容量 / 温控 / SELinux 全部刻意排除
     */
    public static final List<Knob> KNOBS = new ArrayList<>();

    static {
        // VM：仅在 ZRAM 存在时才动 swappiness / page-cluster（否则换出到闪存会更卡更费电）
        KNOBS.add(new Knob("swappiness", "/proc/sys/vm/swappiness", "100", "80", "120", true));
        KNOBS.add(new Knob("page_cluster", "/proc/sys/vm/page-cluster", "0", "0", "0", true));
        KNOBS.add(new Knob("vfs_cache_pressure", "/proc/sys/vm/vfs_cache_pressure", "60", "80", "50", false));
        KNOBS.add(new Knob("dirty_ratio", "/proc/sys/vm/dirty_ratio", "10", "10", "10", false));
        KNOBS.add(new Knob("dirty_background_ratio", "/proc/sys/vm/dirty_background_ratio", "5", "5", "5", false));
        KNOBS.add(new Knob("dirty_expire_centisecs", "/proc/sys/vm/dirty_expire_centisecs", "1000", "1500", "1000", false));
        KNOBS.add(new Knob("dirty_writeback_centisecs", "/proc/sys/vm/dirty_writeback_centisecs", "200", "500", "200", false));
        // 块设备队列：只对实际存在 scheduler 节点的物理块设备写；dm-* 没有自己的调度器
        KNOBS.add(new Knob("io_sched_mmcblk0", "/sys/block/mmcblk0/queue/scheduler", "deadline", "deadline", "deadline", false));
        KNOBS.add(new Knob("read_ahead_mmcblk0", "/sys/block/mmcblk0/queue/read_ahead_kb", "128", "128", "128", false));
        KNOBS.add(new Knob("nr_requests_mmcblk0", "/sys/block/mmcblk0/queue/nr_requests", "128", "128", "128", false));
        KNOBS.add(new Knob("rq_affinity_mmcblk0", "/sys/block/mmcblk0/queue/rq_affinity", "1", "1", "1", false));
        KNOBS.add(new Knob("io_sched_sda", "/sys/block/sda/queue/scheduler", "deadline", "deadline", "deadline", false));
        KNOBS.add(new Knob("read_ahead_sda", "/sys/block/sda/queue/read_ahead_kb", "128", "128", "128", false));
        // 网络：节点不存在自动跳过
        KNOBS.add(new Knob("tcp_fastopen", "/proc/sys/net/ipv4/tcp_fastopen", "1", "1", "1", false));
        KNOBS.add(new Knob("tcp_tw_reuse", "/proc/sys/net/ipv4/tcp_tw_reuse", "1", "1", "1", false));
    }

    private static final String PREF = "aurora_tune_backup";

    private Tune() { }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 生成一次 root shell 命令：写前打印原值、写入、写入后回读。全部为固定路径与固定值。 */
    public static String buildCommand(int profile, boolean zram) {
        if (profile == REVERT) throw new IllegalArgumentException("还原请用 buildRevertCommand");
        StringBuilder b = new StringBuilder();
        for (Knob k : KNOBS) {
            if (k.needZram && !zram) continue;
            // B|key|old   写入前原值；A|key|new 写入后回读；F|key 写入失败
            b.append("if [ -r \"").append(k.path).append("\" ]; then ")
                    .append("printf 'B|").append(k.key).append("|%s\\n' \"$(cat ").append(k.path).append(" 2>/dev/null)\"; ")
                    .append("echo '").append(k.values[profile]).append("' > ").append(k.path).append(" 2>/dev/null && ")
                    .append("printf 'A|").append(k.key).append("|%s\\n' \"$(cat ").append(k.path).append(" 2>/dev/null)\" || ")
                    .append("printf 'F|").append(k.key).append("\\n'; ")
                    .append("else printf 'F|").append(k.key).append("\\n'; fi; ");
        }
        return b.toString();
    }

    /** 还原命令：从 Java 侧已保存的原值生成，避免 root shell 读 app 私有目录。 */
    public static String buildRevertCommand(SharedPreferences sp) {
        StringBuilder b = new StringBuilder();
        for (Knob k : KNOBS) {
            String old = sp.getString(k.key, "");
            if (old.isEmpty()) continue;
            b.append("if [ -w \"").append(k.path).append("\" ]; then ")
                    .append("echo '").append(sanitize(old)).append("' > ").append(k.path)
                    .append(" 2>/dev/null && printf 'A|").append(k.key)
                    .append("|%s\\n' \"$(cat ").append(k.path).append(" 2>/dev/null)\" || ")
                    .append("printf 'F|").append(k.key).append("\\n'; else ")
                    .append("printf 'F|").append(k.key).append("\\n'; fi; ");
        }
        return b.toString();
    }

    private static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9 \\[\\]_.\\-]", "").trim();
    }

    public static final class Result {
        public final List<String> applied = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();
        public final StringBuilder text = new StringBuilder();
    }

    /** 解析 shell 输出，同时把 B| 行原值写进备份。 */
    public static Result parse(String out, SharedPreferences sp, boolean saveBackup) {
        Result r = new Result();
        if (out == null) return r;
        SharedPreferences.Editor ed = sp.edit();
        for (String line : out.split("\\n")) {
            String[] p = line.split("\\|", 3);
            if (p.length >= 3 && p[0].equals("B")) {
                if (saveBackup && !sp.contains(p[1])) ed.putString(p[1], p[2]);
            } else if (p.length >= 3 && p[0].equals("A")) {
                r.applied.add(p[1] + " = " + p[2]);
            } else if (p.length >= 2 && p[0].equals("F")) {
                r.skipped.add(p[1]);
            }
        }
        ed.apply();
        r.text.append("已应用 ").append(r.applied.size()).append(" 项\n");
        for (String s : r.applied) r.text.append("  ✓ ").append(s).append('\n');
        if (!r.skipped.isEmpty()) {
            r.text.append("跳过 ").append(r.skipped.size()).append(" 项（节点不存在或不可写，已自动略过）\n");
        }
        return r;
    }

    public static String profileHint(int p) {
        switch (p) {
            case POWERSAVE: return "省电：降低换出倾向与回写唤醒频率，I/O 仍走 deadline；不锁 CPU 频率、不动温控。";
            case PERFORMANCE: return "流畅：更积极利用 ZRAM、保留页缓存、缩短脏页回写间隔；不关闭温控、不超频。";
            case BALANCED: return "均衡：对齐 Android 官方对 ZRAM 设备的常见取值，减少大块写入造成的卡顿。";
            default: return "还原：把白名单内每一项恢复到首次写入前记录的原值。";
        }
    }
}
