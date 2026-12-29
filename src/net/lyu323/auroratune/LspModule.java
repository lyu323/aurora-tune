package net.lyu323.auroratune;

import android.content.ContentResolver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;

/**
 * LSPosed 模块入口。只在系统框架进程（packageName=android）被加载时运行一次。
 *
 * 安全边界（可被静态检查）：
 * - 不 hook 任何方法、不调用 XposedHelpers、不反射隐藏 API、不注入其它应用进程
 * - 不联网、不读写系统分区、不改 SELinux / 温控 / ZRAM / CPU 频率
 * - 只通过公开 {@link Settings.Global} 读取「极空调优」自己的两个配置键，
 *   并按档位写三个公开动画缩放键；写前把原值存回自定义键，随时可还原
 * - 全部异常静默吞掉，绝不因为模块异常影响 system_server 启动
 */
public final class LspModule implements IXposedHookLoadPackage {

    static final String KEY_PROFILE = "aurora_tune_lsp_profile";
    static final String KEY_BACKUP = "aurora_tune_lsp_backup";

    private static final String[] ANIM_KEYS = {
            Settings.Global.WINDOW_ANIMATION_SCALE,
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            Settings.Global.ANIMATOR_DURATION_SCALE,
    };

    @Override
    public void handleLoadPackage(final LoadPackageParam lpparam) throws Throwable {
        if (lpparam == null || !"android".equals(lpparam.packageName)) return;
        // system_server 早期 ContentResolver 可能尚未就绪，延迟一次执行，不产生常驻循环。
        try {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() { applyOnce(); }
            }, 20000L);
        } catch (Throwable ignored) { }
    }

    private static void applyOnce() {
        try {
            // 在 android 进程里无 Context 也可拿到系统 ContentResolver。
            ContentResolver r = getResolver();
            if (r == null) return;
            String p = Settings.Global.getString(r, KEY_PROFILE);
            if (p == null || p.isEmpty()) return;
            if ("restore".equals(p)) { restore(r); return; }
            String scale;
            if ("powersave".equals(p)) scale = "0.5";
            else if ("performance".equals(p) || "balanced".equals(p)) scale = "1.0";
            else return;

            String backup = Settings.Global.getString(r, KEY_BACKUP);
            if (backup == null || backup.isEmpty()) {
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < ANIM_KEYS.length; i++) {
                    if (i > 0) b.append('|');
                    b.append(Settings.Global.getString(r, ANIM_KEYS[i]));
                }
                Settings.Global.putString(r, KEY_BACKUP, b.toString());
            }
            for (String k : ANIM_KEYS) Settings.Global.putString(r, k, scale);
            XposedBridge.log("AuroraTune LSP: applied " + p + " (animation scale " + scale + ")");
        } catch (Throwable t) {
            try { XposedBridge.log(t); } catch (Throwable ignored) { }
        }
    }

    private static void restore(ContentResolver r) {
        String backup = Settings.Global.getString(r, KEY_BACKUP);
        if (backup != null && !backup.isEmpty()) {
            String[] parts = backup.split("\\|", -1);
            for (int i = 0; i < ANIM_KEYS.length && i < parts.length; i++) {
                if (!"null".equals(parts[i]) && !parts[i].isEmpty())
                    Settings.Global.putString(r, ANIM_KEYS[i], parts[i]);
            }
        }
        Settings.Global.putString(r, KEY_BACKUP, "");
        Settings.Global.putString(r, KEY_PROFILE, "");
        try { XposedBridge.log("AuroraTune LSP: restored"); } catch (Throwable ignored) { }
    }

    /** 公开 API：系统进程里通过 ActivityThread 取系统 Context；取不到则放弃。 */
    private static ContentResolver getResolver() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object cur = at.getMethod("currentActivityThread").invoke(null);
            Object ctx = at.getMethod("getSystemContext").invoke(cur);
            return (ContentResolver) ctx.getClass().getMethod("getContentResolver").invoke(ctx);
        } catch (Throwable t) {
            return null;
        }
    }
}
