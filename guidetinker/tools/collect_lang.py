#!/usr/bin/env python3
"""Collects ru_ru (falling back to en_us) translations from every jar of a mods folder, for book_gen.py.

Usage: python3 -I tools/collect_lang.py <mods dir> [<more dirs>...] <out.json>
"""
import json
import os
import re
import sys
import zipfile

LANG_RE = re.compile(r'^assets/[^/]+/lang/(ru_ru|en_us)\.lang$', re.I)


def read(z, name):
    out = {}
    for line in z.read(name).decode('utf-8', 'replace').splitlines():
        line = line.strip().lstrip('﻿')
        if not line or line.startswith('#') or '=' not in line:
            continue
        k, v = line.split('=', 1)
        out[k.strip()] = v.strip()
    return out


def main():
    dirs, target = sys.argv[1:-1], sys.argv[-1]
    ru, en = {}, {}
    for d in dirs:
        for root, _, files in os.walk(d):
            if 'memory_repo' in root:
                continue
            for f in files:
                if not f.endswith('.jar'):
                    continue
                try:
                    with zipfile.ZipFile(os.path.join(root, f)) as z:
                        for name in z.namelist():
                            m = LANG_RE.match(name)
                            if m:
                                (ru if m.group(1).lower() == 'ru_ru' else en).update(read(z, name))
                except (zipfile.BadZipFile, OSError) as e:
                    print('skip', f, e)
    merged = dict(en)
    merged.update(ru)
    with open(target, 'w', encoding='utf-8') as f:
        json.dump(merged, f, ensure_ascii=False, indent=0, sort_keys=True)
    print('keys', len(merged), 'ru', len(ru))


main()
