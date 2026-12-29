package net.lyu323.auroratune;

/**
 * App 侧 LSPosed 配置桥：经 root shell 调用标准 {@code settings} 命令读写我们自己的
 * 两个 Settings.Global 键；命令全部由内部常量构成，不接受外部输入。
 */
public final class LspConfig {

    public static final String KEY_PROFILE = "aurora_tune_lsp_profile";
    public static final String KEY_BACKUP = "aurora_tune_lsp_backup";

    private LspConfig() { }

    /** 设置档位：powersave=0.5 动画缩放，balanced/performance=1.0，restore=还原。 */
    public static String setCommand(String profile) {
        switch (profile) {
            case "powersave":
            case "balanced":
            case "performance":
            case "restore":
                return "settings put global " + KEY_PROFILE + " " + profile;
            default:
                return "";
        }
    }

    public static String readCommand() {
        return "echo P=$(settings get global " + KEY_PROFILE + "); echo B=$(settings get global " + KEY_BACKUP + ")";
    }

    public static String clearCommand() {
        return "settings put global " + KEY_PROFILE + " ''; settings put global " + KEY_BACKUP + " ''";
    }

    public static final class State {
        public String profile = "未配置";
        public String backup = "无";
        public String text = "";
    }

    /** 解析 root shell 输出，全部为只读展示。 */
    public static State parse(String out) {
        State s = new State();
        if (out == null) { s.text = "读取失败（需要 root shell）"; return s; }
        for (String line : out.split("\\n")) {
            if (line.startsWith("P=")) {
                String v = line.substring(2).trim();
                if (!v.isEmpty() && !"null".equals(v)) s.profile = v;
            } else if (line.startsWith("B=")) {
                String v = line.substring(2).trim();
                if (!v.isEmpty() && !"null".equals(v)) s.backup = "已保存原值";
            }
        }
        s.text = "LSP 档位：" + s.profile + "\n动画缩放原值：" + s.backup
                + "\n作用域：系统框架（android）\n生效时机：系统框架重启后由模块延迟应用一次";
        return s;
    }
}
