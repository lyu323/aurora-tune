package net.lyu323.auroratune;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** 极空调优主界面：纯 framework View，无联网、无后台服务、无开机自启。 */
public final class MainActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private float dens;
    private int accent = 0xFF7FF0C6;
    private int fg = 0xFFF2F8FC;
    private int sub = 0xFFA9C6D2;
    private final List<View> cards = new ArrayList<>();
    private LinearLayout box;
    private TextView status, monitor, result, hint, profileLabel, lspState;
    private int profile = Tune.BALANCED;
    private boolean rootOk;
    private boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dens = getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(24), dp(14), dp(28));
        sv.addView(box, new ScrollView.LayoutParams(-1, -2));
        setContentView(sv);

        addTitle();
        LinearLayout c1 = card(getString(R.string.card_device));
        status = text("", 11f, sub);
        c1.addView(status);
        box.addView(buttonRow(new String[]{getString(R.string.refresh), getString(R.string.copy)},
                new View.OnClickListener() {
                    @Override public void onClick(View v) { refresh(); }
                }, new View.OnClickListener() {
                    @Override public void onClick(View v) { copyReport(); }
                }));

        LinearLayout c2 = card(getString(R.string.card_monitor));
        monitor = text("", 11f, fg);
        monitor.setLineSpacing(dp(3), 1f);
        c2.addView(monitor);

        LinearLayout c3 = card(getString(R.string.card_profile));
        profileLabel = text("", 10f, sub);
        c3.addView(profileLabel);
        final String[] names = {getString(R.string.profile_balanced), getString(R.string.profile_powersave),
                getString(R.string.profile_performance), getString(R.string.profile_revert)};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] labels = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int p = i;
            TextView t = chip(names[i]);
            labels[i] = t;
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    profile = p;
                    for (int j = 0; j < labels.length; j++) paintChip(labels[j], j == p);
                    profileLabel.setText(Tune.profileHint(p));
                }
            });
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            paintChip(t, i == profile);
        }
        c3.addView(row);
        profileLabel.setText(Tune.profileHint(profile));
        c3.addView(buttonRow(new String[]{getString(R.string.apply)}, new View.OnClickListener() {
            @Override public void onClick(View v) { confirmApply(); }
        }));

        LinearLayout c4 = card(getString(R.string.card_result));
        result = text(getString(R.string.hint_root), 11f, fg);
        result.setLineSpacing(dp(3), 1f);
        c4.addView(result);

        LinearLayout c6 = card(getString(R.string.card_lsp));
        TextView lspIntro = text(getString(R.string.lsp_intro), 10f, sub);
        lspIntro.setLineSpacing(dp(3), 1f);
        c6.addView(lspIntro);
        lspState = text("读取中…", 11f, fg);
        lspState.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(-1, -2);
        lpL.topMargin = dp(8); lpL.bottomMargin = dp(6);
        c6.addView(lspState, lpL);
        final String[] lspNames = {getString(R.string.lsp_powersave), getString(R.string.lsp_balanced),
                getString(R.string.lsp_restore)};
        final String[] lspVals = {"powersave", "balanced", "restore"};
        View.OnClickListener[] lspLs = new View.OnClickListener[lspNames.length];
        for (int i = 0; i < lspNames.length; i++) {
            final int q = i;
            lspLs[i] = new View.OnClickListener() {
                @Override public void onClick(View v) { doLsp(lspVals[q]); }
            };
        }
        c6.addView(buttonRow(lspNames, lspLs));

        LinearLayout c5 = card(getString(R.string.card_safety));
        TextView safe = text(getString(R.string.safety_body), 10f, sub);
        safe.setLineSpacing(dp(3), 1f);
        c5.addView(safe);
        TextView safeLsp = text(getString(R.string.safety_lsp), 10f, sub);
        safeLsp.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams lpS = new LinearLayout.LayoutParams(-1, -2);
        lpS.topMargin = dp(8);
        c5.addView(safeLsp, lpS);

        refresh();
    }

    // ---------- UI ----------

    private void addTitle() {
        TextView t = text(getString(R.string.title), 22f, fg);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(2);
        box.addView(t, lp);
        TextView s = text(getString(R.string.subtitle), 10f, sub);
        s.setLetterSpacing(0.05f);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
        lp2.bottomMargin = dp(16);
        box.addView(s, lp2);
    }

    private LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.argb(42, 8, 28, 38));
        g.setCornerRadius(22 * dens);
        g.setStroke(Math.max(1, (int) dens), Color.argb(70, Color.red(accent), Color.green(accent), Color.blue(accent)));
        c.setBackground(g);
        cards.add(c);
        if (title != null) {
            TextView h = text(title, 12f, fg);
            h.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            h.setLetterSpacing(0.06f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            c.addView(h, lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        box.addView(c, lp);
        return c;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    private TextView chip(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(11f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(9), dp(6), dp(9));
        t.setClickable(true);
        return t;
    }

    private void paintChip(TextView t, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? Color.argb(190, Color.red(accent), Color.green(accent), Color.blue(accent))
                : Color.argb(30, 8, 28, 38));
        g.setCornerRadius(14 * dens);
        g.setStroke(Math.max(1, (int) dens), Color.argb(on ? 150 : 60,
                Color.red(accent), Color.green(accent), Color.blue(accent)));
        t.setBackground(g);
        t.setTextColor(on ? 0xFF08202A : fg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(2), dp(4), dp(2), dp(2));
        t.setLayoutParams(lp);
    }

    private LinearLayout buttonRow(String[] names, View.OnClickListener... ls) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < names.length; i++) {
            TextView b = chip(names[i]);
            paintChip(b, false);
            b.setTextColor(fg);
            b.setOnClickListener(ls[i]);
            r.addView(b);
        }
        return r;
    }

    // ---------- 逻辑 ----------

    private void refresh() {
        final String dev = Diag.device() + "\n内核 " + Diag.kernel();
        final String rep = Diag.report(this, rootOk ? getString(R.string.root_ok) : getString(R.string.no_root));
        monitor.setText(rep.replace("极空调优 AuroraTune · 只读诊断\n", "").replace("设备：" + Diag.device() + "\n", "")
                .replace("内核：" + Diag.kernel() + "\n", ""));
        status.setText(dev + "\n" + (rootOk ? getString(R.string.root_ok) : getString(R.string.no_root)));
        new Thread(new Runnable() {
            @Override public void run() {
                final boolean ok = checkRoot();
                final String lspOut = ok ? execSu(LspConfig.readCommand()) : "";
                final LspConfig.State ls = LspConfig.parse(lspOut);
                ui.post(new Runnable() {
                    @Override public void run() {
                        rootOk = ok;
                        status.setText(dev + "\n" + (ok ? getString(R.string.root_ok) : getString(R.string.no_root)));
                        lspState.setText(ls.text);
                    }
                });
            }
        }).start();
    }

    private boolean checkRoot() {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id -u"});
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()), 256);
            String s = r.readLine();
            p.waitFor();
            return s != null && s.trim().equals("0");
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }

    private void copyReport() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("aurora_tune_diag",
                    Diag.report(this, rootOk ? getString(R.string.root_ok) : getString(R.string.no_root))
                            + "\nLSPosed 模块\n" + getString(R.string.lsp_scope_text) + "\n"));
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmApply() {
        if (busy) return;
        if (!rootOk) { Toast.makeText(this, R.string.no_root, Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.confirm_title))
                .setMessage(getString(R.string.confirm_body) + "\n\n" + Tune.profileHint(profile))
                .setPositiveButton(getString(R.string.ok), new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { doApply(); }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void doApply() {
        busy = true;
        result.setText("正在写入并逐项回读校验…");
        final int p = profile;
        final boolean zram = Diag.hasZram();
        final SharedPreferences sp = Tune.prefs(this);
        new Thread(new Runnable() {
            @Override public void run() {
                String cmd;
                boolean revert = p == Tune.REVERT;
                if (revert) {
                    cmd = Tune.buildRevertCommand(sp);
                    if (cmd.isEmpty()) {
                        ui.post(new Runnable() {
                            @Override public void run() {
                                busy = false;
                                result.setText(getString(R.string.no_backup));
                            }
                        });
                        return;
                    }
                } else cmd = Tune.buildCommand(p, zram);
                final String out = execSu(cmd);
                final Tune.Result r = Tune.parse(out, sp, !revert);
                ui.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        String s = (revert ? getString(R.string.restored) + "\n" : "")
                                + r.text.toString();
                        if (r.applied.isEmpty() && !revert) s = getString(R.string.failed) + "\n" + s;
                        result.setText(s);
                        refresh();
                    }
                });
                if (revert) sp.edit().clear().apply();
            }
        }).start();
    }

    private void doLsp(final String profile) {
        if (busy) return;
        if (!rootOk) { Toast.makeText(this, R.string.no_root, Toast.LENGTH_SHORT).show(); return; }
        busy = true;
        result.setText("正在提交 LSPosed 档位…");
        new Thread(new Runnable() {
            @Override public void run() {
                String cmd = LspConfig.setCommand(profile);
                String out = cmd.isEmpty() ? "" : execSu(cmd);
                final String finalOut = out;
                ui.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        result.setText(getString(R.string.lsp_applied) + " · " + profile
                                + "\n" + finalOut.trim());
                        refresh();
                    }
                });
            }
        }).start();
    }

    /** 唯一一次 shell 调用：命令由内部常量构成，不接受任何用户输入。 */
    private String execSu(String cmd) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()), 4096);
            StringBuilder b = new StringBuilder();
            String s;
            while ((s = r.readLine()) != null) b.append(s).append('\n');
            p.waitFor();
            return b.toString();
        } catch (Throwable ignored) {
            return "";
        } finally {
            if (p != null) p.destroy();
        }
    }

    private int dp(float v) { return (int) (v * dens + 0.5f); }
}
