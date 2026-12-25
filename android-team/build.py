# -*- coding: utf-8 -*-
"""PU++ 团队构建入口 —— 一条命令出包。

    python build.py

改版本号只改下面 VERSION_CODE / VERSION_NAME 两行（5 个字符，如 2.9.6）。
产物：
    out/release/PU++_v<版本>.apk
    out/release/latest.json
    out/release/index.html      （页面补丁，要单独上传到 pages.dev）

约束（脚本会自动拦截，不用记）：
  * 永远从 base/PU++_v2.9.5.apk 出包，不要拿自己上一次的产物当基准
  * 注入脚本里已成功的行为片段不许删（guard.py 逐条校验）
  * 注入脚本必须 ≤ decompile 出来的字符串槽位（当前 50311 字节）
  * 版本号必须比上一版大，且 versionName 正好 5 个字符
"""

import glob
import hashlib
import io
import json
import os
import shutil
import struct
import subprocess
import sys
import zlib
import zipfile

# ==================== 只改这两行 ====================
VERSION_CODE = 57
VERSION_NAME = '3.0.2'
# 发布说明，会写进 latest.json
NOTES = '修复团队版点「新版本/检查更新」被旧版原生逻辑覆盖、误弹“已是最新版本”的问题；首页更新说明完整显示；筛选方案套用后学时/关键词正确重置；同步网页 v37'
# ===================================================

BASE = os.path.dirname(os.path.abspath(__file__))
BASE_APK = os.path.join(BASE, 'base', 'PU++_v2.9.5.apk')      # 基准包，永不更换
SRC = os.path.join(BASE, 'src')
JS_PATH = os.path.join(SRC, 'js_loc.js')
MAN_PATH = os.path.join(SRC, 'AndroidManifest_new.xml')
JAVASRC = os.path.join(SRC, 'javasrc')
SITE = os.path.join(SRC, 'site_index_patched.html')

BUILD = os.path.join(BASE, 'build')
OUT_JAVA = os.path.join(BUILD, 'out_java')
OUT_DEX = os.path.join(BUILD, 'dexout')
UNSIGNED = os.path.join(BUILD, 'unsigned.apk')
ALIGNED = os.path.join(BUILD, 'aligned.apk')
RELEASE = os.path.join(BASE, 'out', 'release')

# 签名配置：通过环境变量提供，不要把 keystore 或口令写进代码/仓库
KS = os.environ.get('PU_KS') or os.path.join(BASE, 'keystore', 'pu-team.ks')
KS_PASS = os.environ.get('PU_KS_PASS', '')
KS_ALIAS = os.environ.get('PU_KS_ALIAS', 'pu-team')
# 可选：设置 PU_CERT_SHA256（64 位十六进制，可带冒号）后，强制校验签名证书指纹；
# 多人协作时所有人用同一把 key 才能互相覆盖安装。
CERT_SHA256 = os.environ.get('PU_CERT_SHA256', '').replace(':', '').strip().lower()

# 模板 manifest 里的原始版本号（模板不随发布更新，别按当前版本填）
TPL_NAME = '2.7.2'
TPL_CODE = 34

APK_BASE = os.environ.get('PU_APK_BASE', 'https://nuist-pu-2026-11.pages.dev/pu/')
JS_SLOT = 50311
MARK = '(function(){try{ if(!window.PuLoc)return;'


# ---------------------------------------------------------------- 工具定位
def find_jdk():
    cand = []
    env = os.environ.get('PU_JDK') or os.environ.get('JAVA_HOME')
    if env:
        cand.append(env)
    # Windows 常见安装位置
    for root in (r'C:\pu_tools\jdk', r'C:\Program Files\Java', r'C:\Program Files\Eclipse Adoptium'):
        if os.path.isdir(root):
            for name in sorted(os.listdir(root), reverse=True):
                cand.append(os.path.join(root, name))
    for home in cand:
        javac = os.path.join(home, 'bin', 'javac.exe')
        if os.path.isfile(javac):
            return home
    which = shutil.which('javac')
    if which:
        return os.path.dirname(os.path.dirname(which))
    raise SystemExit('找不到 JDK 17。请装 JDK 17 并设置环境变量 PU_JDK=JDK根目录')


JDK = find_jdk()
JAVAC = os.path.join(JDK, 'bin', 'javac.exe')
JAVA = os.path.join(JDK, 'bin', 'java.exe')
D8 = os.path.join(BASE, 'tools', 'lib', 'd8.jar')
APKSIGNER = os.path.join(BASE, 'tools', 'lib', 'apksigner.jar')
ZIPALIGN = os.path.join(BASE, 'tools', 'zipalign.exe')
ANDROID_JAR = os.path.join(BASE, 'tools', 'android.jar')


def run(cmd, title, allow_fail=False):
    r = subprocess.run(cmd, capture_output=True, text=True, encoding='utf-8', errors='replace')
    tail = ((r.stdout or '') + (r.stderr or '')).strip()
    print('[%s] rc=%d %s' % (title, r.returncode, tail[-600:] if tail else ''))
    if r.returncode != 0 and not allow_fail:
        raise SystemExit('步骤失败：' + title)
    return r


# ---------------------------------------------------------------- 1. 守卫
def guard():
    for f, why in ((BASE_APK, '基准包'), (JS_PATH, '注入脚本'), (MAN_PATH, 'manifest 模板'),
                   (SITE, '页面补丁'), (KS, '签名库'), (D8, 'd8.jar'),
                   (APKSIGNER, 'apksigner.jar'), (ZIPALIGN, 'zipalign.exe'),
                   (ANDROID_JAR, 'android.jar')):
        if not os.path.exists(f):
            raise SystemExit('缺少%s：%s' % (why, f))

    if not KS_PASS:
        raise SystemExit('请设置环境变量 PU_KS_PASS（签名库口令），不要把口令写进代码或仓库')

    if not (len(VERSION_NAME) == 5 and VERSION_NAME.count('.') == 2):
        raise SystemExit('versionName 必须是 5 个字符的三段式（如 2.9.6），当前 %r' % VERSION_NAME)

    r = run([sys.executable, os.path.join(BASE, 'guard.py')], 'guard')
    if r.returncode != 0:
        raise SystemExit('已成功部分被改动，先看 README「不许改的东西」')

    man = open(MAN_PATH, 'rb').read()
    if TPL_NAME.encode('utf-16-le') not in man:
        raise SystemExit('manifest 模板里找不到 %s，模板被改坏了' % TPL_NAME)
    if b'\x08\x00\x00\x10' + struct.pack('<I', TPL_CODE) not in man:
        raise SystemExit('manifest 模板里找不到 versionCode %d' % TPL_CODE)


# ---------------------------------------------------------------- 2. 编 dex
def build_dex():
    for d in (OUT_JAVA, OUT_DEX):
        if os.path.isdir(d):
            shutil.rmtree(d)
        os.makedirs(d)

    srcs = glob.glob(os.path.join(JAVASRC, '**', '*.java'), recursive=True)
    if not srcs:
        raise SystemExit('src/javasrc 下没有 .java')
    print('[javac] %d 个源文件' % len(srcs))
    run([JAVAC, '-nowarn', '-encoding', 'UTF-8', '-source', '8', '-target', '8',
         '-bootclasspath', ANDROID_JAR, '-d', OUT_JAVA] + srcs, 'javac')

    classes = glob.glob(os.path.join(OUT_JAVA, '**', '*.class'), recursive=True)
    run([JAVA, '-cp', D8, 'com.android.tools.r8.D8', '--release', '--min-api', '24',
         '--lib', ANDROID_JAR, '--output', OUT_DEX] + classes, 'd8')

    dex = os.path.join(OUT_DEX, 'classes.dex')
    data = open(dex, 'rb').read()
    print('[dex] %d 字节  sha256=%s' % (len(data), hashlib.sha256(data).hexdigest()[:16]))
    return dex


# ---------------------------------------------------------------- 3. 重打包
def mutf8(s):
    out = bytearray()
    for ch in s:
        cp = ord(ch)
        if cp == 0:
            out += b'\xc0\x80'
        elif cp < 0x80:
            out.append(cp)
        elif cp < 0x800:
            out.append(0xC0 | (cp >> 6)); out.append(0x80 | (cp & 0x3F))
        elif cp < 0x10000:
            out.append(0xE0 | (cp >> 12)); out.append(0x80 | ((cp >> 6) & 0x3F))
            out.append(0x80 | (cp & 0x3F))
        else:
            cp -= 0x10000
            for u in (0xD800 + (cp >> 10), 0xDC00 + (cp & 0x3FF)):
                out.append(0xE0 | (u >> 12)); out.append(0x80 | ((u >> 6) & 0x3F))
                out.append(0x80 | (u & 0x3F))
    return bytes(out)


def u16len(s):
    return sum(2 if ord(c) > 0xFFFF else 1 for c in s)


def read_uleb(b, i):
    v = 0; shift = 0; start = i
    while True:
        x = b[i]; v |= (x & 0x7F) << shift; i += 1
        if not (x & 0x80):
            break
        shift += 7
    return v, i - start, i


def write_uleb(value, nbytes):
    out = bytearray(); v = value
    for k in range(nbytes):
        b = v & 0x7F; v >>= 7
        if k != nbytes - 1:
            b |= 0x80
        out.append(b)
    return bytes(out)


def repack(dex_path):
    z = zipfile.ZipFile(BASE_APK)

    # --- classes.dex：等长替换注入脚本 ---
    dex = bytearray(z.read('classes.dex'))
    ids_size, ids_off = struct.unpack_from('<II', dex, 56)
    mark = mutf8(MARK)
    target = None
    for n in range(ids_size):
        off = struct.unpack_from('<I', dex, ids_off + 4 * n)[0]
        u16, ub, dstart = read_uleb(dex, off)
        if dex[dstart:dstart + len(mark)] == mark:
            end = dex.index(b'\x00', dstart)
            target = (off, u16, ub, dstart, end)
            break
    if not target:
        raise SystemExit('基准包里找不到注入脚本字符串（基准包被替换过？）')
    off, u16_old, ub_old, dstart, end = target
    slot = end - dstart

    js = io.open(JS_PATH, encoding='utf-8').read()
    nb = mutf8(js)
    if len(nb) > slot:
        raise SystemExit('注入脚本 %d 字节 > 槽位 %d，先压缩文案' % (len(nb), slot))
    pad = slot - len(nb)
    dex[dstart:end] = nb + b' ' * pad
    u16_new = u16len(js) + pad
    dex[off:off + ub_old] = write_uleb(u16_new, ub_old)
    # dex 头必须重算，否则 ART 直接拒绝加载
    dex[12:32] = hashlib.sha1(bytes(dex[32:])).digest()
    dex[8:12] = struct.pack('<I', zlib.adler32(bytes(dex[12:])) & 0xFFFFFFFF)
    print('[dex] 注入脚本 %d/%d 字节，留白 %d' % (len(nb), slot, pad))

    # --- manifest：模板 + 版本号 ---
    man = bytearray(open(MAN_PATH, 'rb').read())
    vn = TPL_NAME.encode('utf-16-le')
    p = man.find(vn)
    assert p > 0
    man[p:p + len(vn)] = VERSION_NAME.encode('utf-16-le')
    code_pat = b'\x08\x00\x00\x10' + struct.pack('<I', TPL_CODE)
    q = man.find(code_pat)
    assert q > 0
    man[q:q + 8] = b'\x08\x00\x00\x10' + struct.pack('<I', VERSION_CODE)
    print('[manifest] %s(%d) -> %s(%d)' % (TPL_NAME, TPL_CODE, VERSION_NAME, VERSION_CODE))

    # --- 重写 zip（META-INF 交给 apksigner）---
    dex2 = open(dex_path, 'rb').read()
    items = []
    for info in z.infolist():
        if info.filename.upper().startswith('META-INF/'):
            continue
        data = z.read(info.filename)
        if info.filename == 'classes.dex':
            data = bytes(dex)
        elif info.filename == 'classes2.dex':
            data = dex2
        elif info.filename == 'AndroidManifest.xml':
            data = bytes(man)
        items.append((info.filename, info.compress_type, data))

    body = bytearray()
    central = bytearray()
    for name, ctype, data in items:
        name_b = name.encode('utf-8')
        stored = (ctype == zipfile.ZIP_STORED)
        if stored:
            comp = data
        else:
            co = zlib.compressobj(9, zlib.DEFLATED, -15)
            comp = co.compress(data) + co.flush()
        crc = zlib.crc32(data) & 0xFFFFFFFF
        method = 0 if stored else 8
        local_off = len(body)
        extra = b''
        if stored:
            base = local_off + 30 + len(name_b)
            k = (4 - (base + 4) % 4) % 4
            extra = struct.pack('<HH', 0xD935, k) + b'\x00' * k
        body += struct.pack('<IHHHHHIIIHH', 0x04034B50, 20, 0, method, 0, 0x21,
                            crc, len(comp), len(data), len(name_b), len(extra))
        body += name_b + extra + comp
        central += struct.pack('<IHHHHHHIIIHHHHHII', 0x02014B50, 20, 20, 0, method, 0, 0x21,
                               crc, len(comp), len(data), len(name_b), 0, 0, 0, 0, 0, local_off)
        central += name_b

    cd_off = len(body)
    body += central
    body += struct.pack('<IHHHHIIH', 0x06054B50, 0, 0, len(items), len(items),
                        len(central), cd_off, 0)
    open(UNSIGNED, 'wb').write(bytes(body))
    print('[zip] %d 条目 -> %s' % (len(items), os.path.basename(UNSIGNED)))


# ---------------------------------------------------------------- 4. 签名
def sign():
    if os.path.exists(ALIGNED):
        os.remove(ALIGNED)
    run([ZIPALIGN, '-p', '-f', '4', UNSIGNED, ALIGNED], 'zipalign')

    os.makedirs(RELEASE, exist_ok=True)
    apk = os.path.join(RELEASE, 'PU++_v%s.apk' % VERSION_NAME)
    if os.path.exists(apk):
        os.remove(apk)
    run([JAVA, '-jar', APKSIGNER, 'sign',
         '--ks', KS, '--ks-pass', 'pass:' + KS_PASS,
         '--ks-key-alias', KS_ALIAS, '--key-pass', 'pass:' + KS_PASS,
         '--v1-signing-enabled', 'true', '--v2-signing-enabled', 'true',
         '--out', apk, ALIGNED], 'apksigner sign')

    r = run([JAVA, '-jar', APKSIGNER, 'verify', '--print-certs', apk], 'apksigner verify')
    digest = None
    for line in (r.stdout or '').splitlines():
        if 'SHA-256' in line and 'certificate' in line:
            digest = line.split(':', 1)[1].strip().replace(':', '').lower()
            break
    if not digest:
        raise SystemExit('读不到签名证书指纹')
    if CERT_SHA256 and digest != CERT_SHA256:
        raise SystemExit('证书指纹不匹配！\n  期望 %s\n  实际 %s\n说明 keystore 不是你俩约定的那把' % (CERT_SHA256, digest))
    print('[cert] %s ... %s  ✓' % (digest[:12], digest[-8:]))
    return apk


# ---------------------------------------------------------------- 5. 发布物
def release(apk):
    data = open(apk, 'rb').read()
    meta = {
        'versionCode': VERSION_CODE,
        'versionName': VERSION_NAME,
        'apkUrl': APK_BASE + 'PU++_v%s.apk' % VERSION_NAME,
        'sha256': hashlib.sha256(data).hexdigest(),
        'size': len(data),
        'publishedAt': __import__('datetime').datetime.now().astimezone().isoformat(timespec='seconds'),
        'notes': NOTES or ('PU++ v%s' % VERSION_NAME),
    }
    jp = os.path.join(RELEASE, 'latest.json')
    io.open(jp, 'w', encoding='utf-8', newline='\n').write(
        json.dumps(meta, ensure_ascii=False, indent=2))
    shutil.copy2(SITE, os.path.join(RELEASE, 'index.html'))
    print('\n===== 发布物 =====')
    for f in sorted(os.listdir(RELEASE)):
        print('  out/release/' + f)
    print('  apk  %d 字节' % len(data))
    print('  sha256 %s' % meta['sha256'])
    print('\n上传到 pages.dev 的 pu/ 目录：PU++_v%s.apk、latest.json、index.html' % VERSION_NAME)


def main():
    print('版本 %s (versionCode %d)  JDK=%s' % (VERSION_NAME, VERSION_CODE, JDK))
    guard()
    dex = build_dex()
    repack(dex)
    apk = sign()
    release(apk)


if __name__ == '__main__':
    main()
