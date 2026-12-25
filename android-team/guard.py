# -*- coding: utf-8 -*-
"""构建前守卫：已成功的行为片段不许删，踩过的坑不许再踩。

缺一条 MUST / 多一条 FORBID / 脚本超槽位 → 直接拒绝构建。
片段对应真机验证通过的行为（心理健康月活动 16:14 自动签到成功那一版）。
"""
import os
import sys

BASE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(BASE, 'src')
JS = os.path.join(SRC, 'js_loc.js')
SITE = os.path.join(SRC, 'site_index_patched.html')

JS_LOCKS = [
    ('签到必填地址', 'signInAddress:String(p.addr||"")'),
    ('队列带地址1', "addr:placeOf(b)||placeOf(x)||''"),
    ('队列带地址2', "addr:placeOf(x)||''"),
    ('页面签名优先', "if(window.PuSign)return Promise.resolve(PuSign(aid,p.lat,p.lng,p.addr||''))"),
    ('id 类型自适应', 'function asPickId(id)'),
    ('失败换类型重试', 'if(j&&Number(j.code)!==0)'),
    ('错误合并', "msg:m1+' / '+m2"),
    ('排除表', "var EXK='pu_auto_exclude'"),
    ('队列存储键', 'pu_auto_plan_v2'),
    ('完成存储键', 'pu_auto_done_v2'),
    ('只在窗口内动作', 'if(asInWindow()){'),
    ('自动签到固定开启', "function asIsOn(){try{localStorage.setItem(AS_KEY,'1')"),
    ('地图矢量判定', 'isStyleLoaded()'),
    ('接口前缀', "var API='https://apis.pocketuni.net'"),
    ('签到成功写done', 'asMarkDone(id);'),
    ('失败走通知', 'PuLoc.notifyAutoFail('),
    ('精确唤醒', 'PuLoc.scheduleAt(next)'),
    ('进页面静默拉起', 'PuLoc.armAutoSignQuiet'),
]

JS_FORBID = [
    ('改响应体', 'new Response'),
    ('改响应体', 'clone().json'),
    ('旧 filter 补丁', '__puFilter'),
    ('旧 filter 补丁', 'jsonRes('),
    ('旧 filter 补丁', 'LISTMAP'),
    ('旧 filter 补丁', 'baseInfoFrom'),
    ('旧 filter 补丁', 'noteList('),
]

SITE_LOCKS = [
    ('我的报名含进行中', 'function mineEndTime(x)'),
    ('我的报名过滤', "String(x.status) === '23'"),
    ('显示全部按钮', 'id="showAllBtn"'),
    ('清筛选函数', 'function clearAllFilters()'),
    ('签名签到通道', 'window.PuSign = function'),
    ('签名实现', 'function makeXSign('),
    ('数字字面量', 'function idLiteral('),
    ('手动签到带地址', 'signInAddress":${JSON.stringify(place)}'),
    ('手动签到双类型', 'const forms = /^\\d+$/.test(sid)'),
    ('签到成功写done', 'function puMarkDone('),
]

SLOT = 50311


def check(name, text, locks, forbids):
    bad = []
    for label, frag in locks:
        if frag not in text:
            bad.append('MISSING   %-14s %s' % (label, frag))
    for label, frag in forbids:
        if frag in text:
            bad.append('FORBIDDEN %-12s %s' % (label, frag))
    return bad


def main():
    problems = []

    if not os.path.exists(JS):
        print('LOCKED-GUARD FAIL\n  缺少 src/js_loc.js')
        sys.exit(1)
    js = open(JS, encoding='utf-8').read()
    problems += check('js_loc.js', js, JS_LOCKS, JS_FORBID)

    if os.path.exists(SITE):
        site = open(SITE, encoding='utf-8', errors='replace').read()
        problems += check('site_index_patched.html', site, SITE_LOCKS, [])

    n = len(js.encode('utf-8'))
    if n > SLOT:
        problems.append('SIZE      注入脚本 %d > %d 槽位上限（压缩文案腾空间）' % (n, SLOT))

    if problems:
        print('LOCKED-GUARD FAIL')
        for p in problems:
            print('  ' + p)
        sys.exit(1)

    print('LOCKED-GUARD OK  js=%d/%d  pad=%d  js_locks=%d site_locks=%d'
          % (n, SLOT, SLOT - n, len(JS_LOCKS), len(SITE_LOCKS)))


if __name__ == '__main__':
    main()
