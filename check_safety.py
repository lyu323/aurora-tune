#!/usr/bin/env python3
"""发布门禁：静态断言 APK 与模块不含危险能力。"""
import sys, zipfile, re, subprocess, os
apk, mod, bt, root = sys.argv[1:5]

def bad(cond, msg):
    if cond: raise SystemExit('安全检查失败: ' + msg)

z = zipfile.ZipFile(apk)
assert z.testzip() is None
names = z.namelist()
bad(any(n.startswith('lib/') for n in names), 'APK 不应内含 native 二进制')
# LSPosed 入口清单是纯文本，允许；其它 assets 一律禁止
assets = [n for n in names if n.startswith('assets/')]
bad([n for n in assets if n != 'assets/xposed_init'], 'APK 含非预期 assets: ' + repr(assets))
if 'assets/xposed_init' in names:
    init = z.read('assets/xposed_init').decode('ascii').strip()
    bad(init != 'net.lyu323.auroratune.LspModule', 'xposed_init 入口异常: ' + init)
dex = z.read('classes.dex')
for s in [b'INTERNET', b'setenforce', b'resetprop', b'/system/bin/mount', b'rm -rf /system',
          b'stop thermal', b'thermald', b'http://', b'https://',
          b'XposedHelpers', b'findAndHookMethod', b'IXposedHookZygoteInit',
          b'hide', b'HookVip', b'LSPatch']:
    bad(s in dex, 'dex 含危险/联网字符串: ' + s.decode())

tree = subprocess.run([bt + '/aapt2', 'dump', 'xmltree', '--file', 'AndroidManifest.xml', apk],
                      capture_output=True, text=True).stdout
bad('android.permission.INTERNET' in tree, '清单声明了 INTERNET 权限')
bad('E: service' in tree or 'E: receiver' in tree or 'E: provider' in tree,
    '清单声明了后台 service / receiver / provider')
bad('android:testOnly' in tree, '清单含 testOnly（安装会被 -15 拒绝）')
bad('xposedmodule' not in tree, '清单缺少 LSPosed 模块声明')

m = zipfile.ZipFile(mod)
assert m.testzip() is None
mn = m.namelist()
bad('module.prop' not in mn, '缺少 module.prop')
bad('bin/tune.sh' not in mn, '缺少主控脚本')
texts = [n for n in mn if n.endswith(('.sh', '.conf', '.html', '.prop', '.xml', '/update-binary', '/updater-script'))]
binary = [n for n in mn if n not in texts and not n.endswith('/')]
bad(bool(binary), '模块含非文本文件: ' + repr(binary))
blob = ''.join(m.read(n).decode('utf-8', 'ignore') for n in texts)
for pat in ['setenforce', 'resetprop', 'mount -o rw,remount', 'rm -rf /system',
            'dd if=', 'insmod', 'http://', 'https://', 'curl ', 'wget ',
            'chmod 777', 'ro.debuggable', 'scaling_max_freq', 'swapon', 'mkswap']:
    bad(pat in blob, '模块文本含危险模式: ' + pat)
bad('deadline' not in blob or 'swappiness' not in blob, '调优节点白名单缺失')
print('安全门禁通过：APK 零权限/零联网/零后台组件、LSPosed 入口为纯文本，模块纯文本且无危险模式')
