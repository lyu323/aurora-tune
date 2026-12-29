package net.lyu323.auroratune;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;

/** 只读诊断：/proc、/sys 与标准 BatteryManager。不执行任何写入、不调用 shell。 */
public final class Diag {

    private Diag() { }

    public static String read(String path) {
        BufferedReader r = null;
        try {
            File f = new File(path);
            if (!f.canRead()) return null;
            r = new BufferedReader(new FileReader(f), 512);
            String s = r.readLine();
            return s == null ? null : s.trim();
        } catch (Throwable ignored) {
            return null;
        } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) { }
        }
    }

    public static String cpuGov() {
        return read("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor");
    }

    public static String cpuAvailableGov() {
        return read("/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_governors");
    }

    public static int cpuMaxMhz() {
        int max = 0;
        for (int i = 0; i < 12; i++) {
            String s = read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (s == null) s = read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_cur_freq");
            int v = khzToMhz(s);
            if (v > max) max = v;
        }
        return max;
    }

    public static int khzToMhz(String s) {
        if (s == null) return 0;
        try {
            String n = s.replaceAll("[^0-9]", "");
            if (n.isEmpty()) return 0;
            long v = Long.parseLong(n);
            if (v > 1000000L) return (int) (v / 1000000L);   // Hz
            if (v > 10000L) return (int) (v / 1000L);        // kHz
            return (int) v;                                    // MHz
        } catch (Throwable ignored) { return 0; }
    }

    public static String gpuFreq() {
        String[] paths = {
                "/sys/class/kgsl/kgsl-3d0/gpuclk",
                "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
                "/sys/class/devfreq/gpufreq/cur_freq",
                "/sys/kernel/ged/hal/current_freqency",
        };
        int max = 0;
        for (String p : paths) { int v = khzToMhz(read(p)); if (v > max) max = v; }
        return max > 0 ? max + " MHz" : "—";
    }

    /** thermal_zone 峰值，自动按毫度 / 0.1℃ 归一。 */
    public static String maxTempC() {
        double max = -999;
        for (int i = 0; i < 32; i++) {
            String s = read("/sys/class/thermal/thermal_zone" + i + "/temp");
            if (s == null) continue;
            try {
                double v = Double.parseDouble(s.replaceAll("[^0-9.\\-]", ""));
                if (v > 1000) v /= 1000.0;
                else if (v > 200) v /= 10.0;
                if (v > max && v < 150) max = v;
            } catch (Throwable ignored) { }
        }
        return max < -900 ? "—" : String.format(Locale.CHINA, "%.1f ℃", max);
    }

    public static boolean hasZram() {
        String swaps = read("/proc/swaps");
        if (swaps != null && swaps.contains("zram")) return true;
        for (int i = 0; i < 4; i++) if (new File("/dev/block/zram" + i).exists()) return true;
        return false;
    }

    public static String memInfo() {
        String s = read("/proc/meminfo");
        if (s == null) return "—";
        long total = 0, avail = 0;
        try {
            for (String line : readAll("/proc/meminfo").split("\n")) {
                String[] p = line.split("\\s+");
                if (p.length < 2) continue;
                long kb = Long.parseLong(p[1]);
                if (p[0].startsWith("MemTotal")) total = kb;
                if (p[0].startsWith("MemAvailable")) avail = kb;
            }
        } catch (Throwable ignored) { }
        if (total == 0) return "—";
        return String.format(Locale.CHINA, "%.1f / %.1f GB 可用", avail / 1048576.0, total / 1048576.0);
    }

    public static String readAll(String path) {
        StringBuilder b = new StringBuilder();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(path), 1024);
            String s;
            int n = 0;
            while ((s = r.readLine()) != null && n++ < 60) b.append(s).append('\n');
        } catch (Throwable ignored) { } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) { }
        }
        return b.toString();
    }

    public static String loadAvg() {
        String s = read("/proc/loadavg");
        return s == null ? "—" : s;
    }

    public static String battery(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return "—";
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        double t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE) / 10.0;
        int v = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        long cur = Long.MIN_VALUE;
        try {
            BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) cur = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        } catch (Throwable ignored) { }
        int pct = scale > 0 ? (int) (100.0 * level / scale) : -1;
        StringBuilder b = new StringBuilder();
        b.append(pct >= 0 ? pct + "%" : "—");
        if (t > -200) b.append(" · ").append(String.format(Locale.CHINA, "%.1f℃", t));
        if (v > 0 && cur != Long.MIN_VALUE)
            b.append(String.format(Locale.CHINA, " · %.2f W", Math.abs(cur * v) / 1e9));
        return b.toString();
    }

    public static String device() {
        return Build.MANUFACTURER + " " + Build.MODEL + " · " + Build.VERSION.RELEASE
                + " · " + (Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?");
    }

    public static String kernel() {
        String s = read("/proc/sys/kernel/osrelease");
        return s == null ? System.getProperty("os.version", "—") : s;
    }

    /** 生成可复制的纯文本诊断报告。 */
    public static String report(Context c, String rootState) {
        StringBuilder b = new StringBuilder();
        b.append("极空调优 AuroraTune · 只读诊断\n");
        b.append("设备：").append(device()).append('\n');
        b.append("内核：").append(kernel()).append('\n');
        b.append("通道：").append(rootState).append('\n');
        b.append("CPU governor：").append(nz(cpuGov())).append('\n');
        b.append("可用 governor：").append(nz(cpuAvailableGov())).append('\n');
        b.append("CPU 当前最高频：").append(cpuMaxMhz() > 0 ? cpuMaxMhz() + " MHz" : "—").append('\n');
        b.append("GPU 频率：").append(gpuFreq()).append('\n');
        b.append("thermal 峰值：").append(maxTempC()).append('\n');
        b.append("电池：").append(battery(c)).append('\n');
        b.append("内存：").append(memInfo()).append('\n');
        b.append("负载：").append(loadAvg()).append('\n');
        b.append("ZRAM：").append(hasZram() ? "已启用" : "未启用（跳过 swappiness 调整）").append('\n');
        b.append("vm.swappiness：").append(nz(read("/proc/sys/vm/swappiness"))).append('\n');
        b.append("vm.dirty_ratio：").append(nz(read("/proc/sys/vm/dirty_ratio"))).append('\n');
        b.append("vm.vfs_cache_pressure：").append(nz(read("/proc/sys/vm/vfs_cache_pressure"))).append('\n');
        b.append("vm.page-cluster：").append(nz(read("/proc/sys/vm/page-cluster"))).append('\n');
        b.append("I/O scheduler：").append(nz(read("/sys/block/mmcblk0/queue/scheduler"))).append('\n');
        b.append("TCP 拥塞控制：").append(nz(read("/proc/sys/net/ipv4/tcp_congestion_control"))).append('\n');
        b.append("\n本 App 无联网、无后台服务、无开机自启；写入仅在用户点击后经 root shell 执行。\n");
        return b.toString();
    }

    private static String nz(String s) { return s == null || s.isEmpty() ? "—" : s; }
}
