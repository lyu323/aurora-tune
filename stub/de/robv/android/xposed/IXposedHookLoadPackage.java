package de.robv.android.xposed;

/** 仅用于编译的最小 stub；运行时由 LSPosed / Xposed 框架提供，不打进 APK。 */
public interface IXposedHookLoadPackage {
    void handleLoadPackage(LoadPackageParam lpparam) throws Throwable;

    final class LoadPackageParam {
        public String packageName;
        public String processName;
        public ClassLoader classLoader;
        public android.content.pm.ApplicationInfo appInfo;
        public boolean isFirstApplication;
    }
}
