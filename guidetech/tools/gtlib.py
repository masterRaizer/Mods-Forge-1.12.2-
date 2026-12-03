"""Library for guidetech book scripts (Mantle book format).

A book script (tools/books/<key>.py) builds a book from the pack dump made in game by /gtdump:
    import gtlib as g
    B = g.Book('ie')                       # dump dir: env GT_DUMP or ../run-dump
    S = B.section('intro', 'Вступление', 'immersiveengineering:tool@0')
    S.text('welcome', 'Заголовок', g.p('Абзац ...'), g.link('Ссылка', 'intro.welcome'))
    S.crafting('hammer', 'immersiveengineering:tool@0', 'Инженерный молот', 'Подсказка под сеткой')
    S.machine('press', 'ie.metalPress', 'immersiveengineering:metal@30', 'Пресс', 'Пояснение')
    S.structure('crusher', 'Дробилка', [5, 3, 3], [g.block(...), ...], 'подпись')
    B.write()                              # writes src/main/resources/assets/guidetech/books/ie
Every item, block and fluid id is checked against the dump; any unknown id stops the script.
"""
import json
import os
import re
import sys
import textwrap

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DUMP = os.environ.get('GT_DUMP', os.path.join(ROOT, 'run-dump'))
LANGS = ('ru_ru', 'en_us')   # the books are Russian; en_us is a copy so they open in any game language

# --------------------------------------------------------------------------- dump

def _tsv(name):
    rows = []
    with open(os.path.join(DUMP, name), encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if line:
                rows.append(line.split('\t'))
    return rows


ITEMS = {}      # 'mod:item@meta' -> (name, ores)
for r in _tsv('items.tsv'):
    ITEMS[r[0]] = (r[1] if len(r) > 1 else '', r[2] if len(r) > 2 else '')
ITEM_IDS = {k.split('@')[0] for k in ITEMS}


def _snbt_flat(txt):
    """a flat SNBT compound '{a:1b,b:"x"}' -> dict for Mantle ItemStackData.nbt, or None if nested/odd"""
    txt = txt.strip()
    if not (txt.startswith('{') and txt.endswith('}')) or '{' in txt[1:] or '[' in txt:
        return None
    d = {}
    for part in filter(None, re.split(r',(?=[A-Za-z_][A-Za-z0-9_]*:)', txt[1:-1])):
        k, _, v = part.partition(':')
        if v.startswith('"') and v.endswith('"'):
            d[k] = v[1:-1]
            continue
        m = re.match(r'^(-?\d+(?:\.\d+)?(?:E-?\d+)?)([bslfdBSLFD]?)$', v)
        if not m:
            return None
        num = m.group(1)
        d[k] = float(num) if ('.' in num or 'E' in num or m.group(2) in 'fdFD' and m.group(2)) else int(num)
    return d


NBT_BY_NAME = {}  # ('mod:item@meta', name) -> flat nbt dict (variants that differ only by NBT, e.g. IC2 cables, Mekanism tiers)
for r in _tsv('items.tsv'):
    if len(r) > 3 and r[3].startswith('NBT '):
        nb = _snbt_flat(r[3][4:])
        if nb is not None and (r[0], r[1]) not in NBT_BY_NAME:
            NBT_BY_NAME[(r[0], r[1])] = nb
BLOCKS = {r[0]: (r[1] if len(r) > 1 else '', r[2] if len(r) > 2 else '') for r in _tsv('blocks.tsv')}
FLUIDS = {r[0]: (r[1] if len(r) > 1 else r[0]) for r in _tsv('fluids.tsv')}
MODS = {r[0]: r for r in _tsv('mods.tsv')}

CATEGORIES = {}  # uid -> (mod, title, count, file)
_cat = os.path.join(DUMP, 'jei-categories.txt')
if os.path.exists(_cat):
    for r in _tsv('jei-categories.txt'):
        CATEGORIES[r[0]] = (r[1], r[2], int(r[3]), r[4])

STACK = re.compile(r'([a-z0-9_.-]+:[a-z0-9_./-]+)@(\d+|\*)(?: x(\d+))? \(')
FLUID = re.compile(r'fluid:([^ ]+) (\d+)mB')


class Slot(object):
    """one recipe slot: alternatives [(id@meta, count)] or a fluid (name, mB)"""

    def __init__(self, text):
        self.text = text.strip()
        self.fluid = None
        self.stacks = []
        self.names = []
        m = FLUID.match(self.text)
        if m:
            self.fluid = (m.group(1), int(m.group(2)))
        else:
            for sm in STACK.finditer(self.text):
                meta = '0' if sm.group(2) == '*' else sm.group(2)
                self.stacks.append(('%s@%s' % (sm.group(1), meta), int(sm.group(3) or 1)))
                nm = re.match(r'([^)]*)\)', self.text[sm.end():])
                self.names.append(nm.group(1) if nm else '')

    @property
    def empty(self):
        return not self.fluid and not self.stacks

    def first(self):
        return self.stacks[0][0] if self.stacks else None

    def items(self, n=6):
        """Mantle item dicts of the first n alternatives, with the NBT that tells variants apart"""
        out = []
        for i, (spec, c) in enumerate(self.stacks[:n]):
            out.append(item_nbt(spec, self.names[i] if i < len(self.names) else '', c))
        return out

    def __repr__(self):
        return self.text


class Recipe(object):
    def __init__(self, line):
        out, rest = line.split(' <= ', 1)
        self.shape = None
        m = re.match(r'\[(\d+)x(\d+)\] ', rest)
        if m:
            self.shape = (int(m.group(1)), int(m.group(2)))
            rest = rest[m.end():]
        self.outputs = [Slot(s) for s in out.split(' | ')]
        self.inputs = [Slot(s) for s in rest.split(' | ')] if rest.strip() else []
        self.line = line

    def out_ids(self):
        return [s.first() for s in self.outputs if s.stacks]


_RECIPES = {}


def recipes(uid):
    """all recipes of a JEI category (see jei-categories.txt for uids)"""
    if uid not in _RECIPES:
        if uid not in CATEGORIES:
            raise SystemExit('unknown JEI category: %s' % uid)
        lst = []
        with open(os.path.join(DUMP, 'jei', CATEGORIES[uid][3]), encoding='utf-8') as f:
            for line in f:
                line = line.rstrip('\n')
                if line and not line.startswith('#') and not line.startswith('!') and ' <= ' in line:
                    lst.append(Recipe(line))
        _RECIPES[uid] = lst
    return _RECIPES[uid]


def find(uid, output, which=0, has=None):
    """the recipe of category `uid` whose first output is `output` (id@meta); `has` = an input id it must use"""
    out = norm(output)
    found = [r for r in recipes(uid) if out in r.out_ids()]
    if has:
        found = [r for r in found if any(norm(has) == st[0] for s in r.inputs for st in s.stacks)]
    if not found:
        raise SystemExit('no recipe in %s for %s' % (uid, output))
    return found[which]


def norm(spec):
    return spec if '@' in spec else spec + '@0'


def name(spec):
    """the item's name as the game shows it (language of the dump)"""
    return ITEMS[check_item(spec)][0]


def fluid_name(fid):
    return FLUIDS.get(fid, fid)


def check_item(spec):
    s = norm(spec)
    if s not in ITEMS:
        if s.split('@')[0] in ITEM_IDS:
            return s   # meta not in the creative list (e.g. damage values) but the item exists
        raise SystemExit('unknown item: %s' % spec)
    return s


def check_block(bid):
    if bid not in BLOCKS:
        raise SystemExit('unknown block: %s' % bid)
    return bid


def mod_loaded(modid):
    return modid in MODS

# --------------------------------------------------------------------------- page data

def item(spec, amount=1):
    """'mod:item@meta' -> Mantle ItemStackData"""
    if spec in (None, '-', ''):
        return {'id': ''}
    s = check_item(spec)
    iid, meta = s.split('@')
    d = {'id': iid}
    if meta not in ('0', '32767'):
        d['damage'] = int(meta)
    if amount > 1:
        d['amount'] = min(amount, 64)
    return d


def item_nbt(spec, nm, amount=1):
    """item() plus the NBT of the variant called `nm` in the dump (if it is one of several NBT variants)"""
    d = item(spec, amount)
    nb = NBT_BY_NAME.get((norm(spec), nm))
    if nb:
        d['nbt'] = nb
    return d


def bucket(fluid):
    """a Forge universal bucket filled with `fluid` (crafting cells of forge:bucketfilled have no NBT in the dump)"""
    if fluid not in FLUIDS:
        raise SystemExit('unknown fluid: ' + fluid)
    return {'id': 'forge:bucketfilled', 'nbt': {'FluidName': fluid, 'Amount': 1000}}


def _cell(spec):
    if spec == 'forge:bucketfilled@0':
        raise SystemExit('a filled bucket needs subst={"forge:bucketfilled@0": g.bucket("fluid")}')
    return item(spec)


def t(text, **kw):
    d = {'text': text}
    d.update(kw)
    return d


def p(text, **kw):
    """a paragraph: starts on a new line"""
    return t(text, paragraph=True, **kw)


def h(text):
    """a small heading inside a page"""
    return t(text, bold=True, paragraph=True, color='dark_blue')


def link(text, target):
    """a link to 'section.page' (with a return button)"""
    return t(text, color='blue', underlined=True, action='go-to-page-rtn:' + target, paragraph=True)


def note(text):
    return p(text, italic=True, color='dark_gray')


def block(pos, end, bid, meta=None, state=None, nbt=None):
    """a block (or a box of blocks pos..end) of a structure page"""
    b = {'pos': list(pos), 'endPos': list(end), 'block': check_block(bid)}
    if meta is not None:
        b['meta'] = meta
    if state:
        b['state'] = state
    if nbt:
        b['nbt'] = nbt
    return b


def box(x0, y0, z0, x1, y1, z1, bid, meta=None, state=None):
    return block((x0, y0, z0), (x1, y1, z1), bid, meta, state)

def ie_multiblock(name):
    """IE multiblock from the dump (multiblocks_ie.txt): blocks for Section.structure() and its size.
    IE keeps structure[y][x][z] (checked in ManualPageMultiblock$MultiblockBlockAccess), the dump rows are x, columns z."""
    path = os.path.join(DUMP, 'multiblocks_ie.txt')
    layers, cur, found = [], None, False
    with open(path, encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if line.startswith('## '):
                if found:
                    break
                found = line.split()[1] == name
            elif found and line.startswith('h='):
                cur = []
                layers.append(cur)
            elif found and line.startswith('total:'):
                break
            elif found and cur is not None:
                cur.append(line.split(' '))
    if not found:
        raise SystemExit('no IE multiblock ' + name)
    blocks = []
    sx = max(len(layer) for layer in layers)
    sz = max(len(row) for layer in layers for row in layer)
    for y, layer in enumerate(layers):
        for x, row in enumerate(layer):
            for z, cell in enumerate(row):
                if cell == '-' or cell.endswith('(item)'):
                    continue
                bid, meta = cell.split('@')
                blocks.append(block((x, y, z), (x, y, z), bid, int(meta)))
    return blocks, (sx, len(layers), sz)


def ie_materials(name):
    """'27 x Кирпич коксовой печи, ...' - the 'total:' line of an IE multiblock in the dump"""
    found = False
    with open(os.path.join(DUMP, 'multiblocks_ie.txt'), encoding='utf-8') as f:
        for line in f:
            if line.startswith('## '):
                found = line.split()[1] == name
            elif found and line.startswith('total:'):
                out = []
                for part in line[6:].strip().split(' | '):
                    m = re.match(r'(\S+?)(?: x(\d+))? \((.*)\)$', part.strip())
                    if m:
                        out.append('%s x %s' % (m.group(2) or '1', m.group(3)))
                return ', '.join(out)
    raise SystemExit('no IE multiblock ' + name)

# --------------------------------------------------------------------------- pages and sections

CHARS_PER_LINE = 34
LINES_PER_PAGE = 14


def _cost(part):
    lines = max(1, -(-len(part.get('text', '')) // CHARS_PER_LINE))
    return lines + (1 if part.get('paragraph') else 0)


class Section(object):
    def __init__(self, book, name, title, icon):
        self.book, self.name, self.title = book, name, title
        self.icon = {'item': item(icon)} if icon else None
        self.pages = []   # (name, type, content)

    def _add(self, pname, ptype, content):
        if any(n == pname for n, _, _ in self.pages):
            raise SystemExit('duplicate page %s.%s' % (self.name, pname))
        self.pages.append((pname, ptype, content))
        return self

    def text(self, pname, title, *parts):
        """a text page; a long one is split into several pages: name, name_2, ..."""
        chunks, cur, used = [], [], 0
        for part in parts:
            c = _cost(part)
            if cur and used + c > LINES_PER_PAGE:
                chunks.append(cur)
                cur, used = [], 0
            cur.append(part)
            used += c
        chunks.append(cur)
        for i, chunk in enumerate(chunks):
            n = pname if i == 0 else '%s_%d' % (pname, i + 1)
            tt = title if i == 0 else '%s (%d)' % (title, i + 1)
            self._add(n, 'text', {'title': tt, 'text': chunk})
        return self

    def crafting(self, pname, output, title, desc=None, which=0, has=None, uid='minecraft.crafting', subst=None, result_nbt=None):
        """a crafting-table recipe from the dump (JEI category minecraft.crafting);
        subst = {'id@meta': item dict} replaces cells, e.g. {'forge:bucketfilled@0': g.bucket('creosote')}"""
        r = find(uid, output, which, has)
        ings = [s.first() or '-' for s in r.inputs]
        named = {}
        for s_ in r.inputs:
            if s_.stacks:
                named.setdefault(s_.first(), s_.items(1)[0])
        subst = subst or {}
        if r.shape:
            w, hgt = r.shape
        else:
            w = hgt = 2 if len(ings) <= 4 else 3
            ings = ings + ['-'] * (w * hgt - len(ings))
        size = 2 if w <= 2 and hgt <= 2 else 3
        rows = [ings[i * w:(i + 1) * w] for i in range(hgt)]
        rows = [r_ + ['-'] * (size - len(r_)) for r_ in rows] + [['-'] * size] * (size - hgt)
        count = r.outputs[0].stacks[0][1]
        page = {'title': title, 'grid_size': 'small' if size == 2 else 'large',
                'grid': [[subst[c] if c in subst else (named[c] if c in named and 'nbt' in named[c] else _cell(c))
                          for c in row] for row in rows],
                'result': r.outputs[0].items(1)[0]}
        if result_nbt:
            page['result']['nbt'] = result_nbt
        if desc:
            # under a 3x3 grid only three lines fit above the page number
            limit = 3 if size == 3 else 6
            if len(textwrap.wrap(desc, 44)) > limit:
                raise SystemExit('crafting text too long (%d lines max): %s.%s' % (limit, self.name, pname))
            page['description'] = [t(desc)]
        return self._add(pname, 'crafting', page)

    def smelting(self, pname, output, title, desc=None):
        r = find('minecraft.smelting', output)
        page = {'title': title, 'input': item(r.inputs[0].first()),
                'result': item(r.outputs[0].first(), r.outputs[0].stacks[0][1])}
        if desc:
            page['description'] = [t(desc)]
        return self._add(pname, 'smelting', page)

    def machine(self, pname, uid, output, title, desc=None, machine=None, which=0, has=None, extra=None):
        """a machine recipe from a JEI category; fluids are written as text lines above `desc`"""
        r = find(uid, output, which, has)
        return self.machine_raw(pname, title, r.inputs, r.outputs, desc, machine, extra)

    def machine_raw(self, pname, title, inputs, outputs, desc=None, machine=None, extra=None):
        """a machine page from slots: Slot objects, 'id@meta', 'id@meta x2' or 'fluid:name 1000mB'"""
        def slots(lst):
            items_, fluids = [], []
            for s in lst:
                if isinstance(s, str):
                    s = Slot(s if (' (' in s or s.startswith('fluid:')) else _as_slot(s))
                if s.fluid:
                    fluids.append(s.fluid)
                elif s.stacks:
                    items_.append(s.items(6))
            return items_, fluids
        ins, fin = slots(inputs)
        outs, fout = slots(outputs)
        lines = []
        for fid, mb in fin:
            lines.append(p('Вход: %s, %d мВ' % (fluid_name(fid), mb), color='dark_aqua'))
        for fid, mb in fout:
            lines.append(p('Выход: %s, %d мВ' % (fluid_name(fid), mb), color='dark_aqua'))
        for e in extra or []:
            lines.append(p(e, color='dark_green'))
        if desc:
            lines.append(p(desc))
        rows = max(-(-len(ins) // 3), -(-len(outs) // 2), 1)
        room = LINES_PER_PAGE - 3 * rows - (2 if machine else 0) - 1
        used = sum(_cost(x) for x in lines)
        if used > room:
            raise SystemExit('machine page text too long (%d > %d lines): %s.%s' % (used, room, self.name, pname))
        page = {'title': title, 'inputs': ins, 'outputs': outs, 'description': lines}
        if machine:
            page['machine'] = item(machine)
        return self._add(pname, 'guidetech:machine', page)

    def structure(self, pname, title, size, blocks, text=None):
        """a multiblock with the build animation button; blocks from g.block()/g.box()"""
        path = '%s/%s_structure.json' % (self.name, pname)
        for b in blocks:
            for axis in range(3):
                if not (0 <= b['pos'][axis] <= b['endPos'][axis] < size[axis]):
                    raise SystemExit('block outside the structure size %s: %s' % (size, b))
        self.book.structures[path] = {'size': list(size), 'structure': blocks}
        page = {'title': title, 'data': path}
        if text:
            # Mantle ContentStructure.text is a plain String (a TextData[] array breaks the page: ContentError)
            if isinstance(text, (list, tuple)):
                text = ' '.join(x['text'] if isinstance(x, dict) else str(x) for x in text)
            elif isinstance(text, dict):
                text = text['text']
            page['text'] = text
        return self._add(pname, 'guidetech:structure', page)

    def block_interaction(self, pname, title, held, target, desc=None):
        page = {'title': title, 'input': item(held), 'block': item(target)}
        if desc:
            page['description'] = [t(desc)]
        return self._add(pname, 'block_interaction', page)

    def image(self, pname, title, png, w, h, text=None):
        """a picture from assets/guidetech/textures/book/<png> (w x h of the visible part, texture size 256)"""
        if not os.path.exists(os.path.join(ROOT, 'src/main/resources/assets/guidetech/textures/book', png)):
            raise SystemExit('missing picture ' + png)
        page = {'title': title, 'image': {'file': 'guidetech:textures/book/' + png, 'width': w, 'height': h,
                                          'uw': w, 'vh': h, 'texWidth': 256, 'texHeight': 256}}
        if text:
            page['text'] = text
            return self._add(pname, 'image with text below', page)
        return self._add(pname, 'image', page)

    def toc(self, title, intro=None):
        """a contents page first in the section: links to every first page of a topic"""
        parts = [p(intro)] if intro else []
        seen = []
        for n, ty, c in self.pages:
            if re.search(r'_\d+$', n) and n.rsplit('_', 1)[0] in seen:
                continue
            seen.append(n)
            parts.append(link('» ' + c.get('title', n), '%s.%s' % (self.name, n)))
        self.pages.insert(0, ('contents', 'text', {'title': title, 'text': parts}))
        return self


def _as_slot(spec):
    m = re.match(r'(.+?)(?: x(\d+))?$', spec)
    s = check_item(m.group(1))
    return '%s%s (%s)' % (s, ' x' + m.group(2) if m.group(2) else '', ITEMS.get(s, ('?',))[0])


class Book(object):
    def __init__(self, key, title=None, subtitle='Справочник', color=0x3A3A3A):
        self.key, self.title, self.subtitle, self.color = key, title, subtitle, color
        self.sections = []
        self.structures = {}

    def section(self, name, title, icon=None):
        s = Section(self, name, title, icon)
        self.sections.append(s)
        return s

    def write(self, out=None):
        out = out or os.path.join(ROOT, 'src/main/resources/assets/guidetech/books', self.key)
        if os.path.isdir(out):
            import shutil
            shutil.rmtree(out)
        targets = {'%s.%s' % (s.name, n) for s in self.sections for n, _, _ in s.pages}
        for s in self.sections:
            for n, ty, c in s.pages:
                for part in c.get('text', []) if isinstance(c.get('text'), list) else []:
                    a = part.get('action', '')
                    if a.startswith('go-to-page') and a.split(':', 1)[1] not in targets:
                        raise SystemExit('broken link %s in %s.%s' % (a, s.name, n))
        index, lang = [], []
        for s in self.sections:
            entry = {'name': s.name, 'data': 'sections/%s.json' % s.name}
            if s.icon:
                entry['icon'] = s.icon
            index.append(entry)
            lang.append('%s=%s' % (s.name, s.title))
            plist = []
            for n, ty, c in s.pages:
                plist.append({'name': n, 'type': ty, 'data': '%s/%s.json' % (s.name, n)})
                for lg in LANGS:
                    _write(os.path.join(out, lg, s.name, n + '.json'), c)
            _write(os.path.join(out, 'sections', s.name + '.json'), plist)
        _write(os.path.join(out, 'index.json'), index)
        _write(os.path.join(out, 'appearance.json'), {
            'title': self.title, 'subtitle': self.subtitle, 'drawSectionListText': True, 'coverColor': self.color})
        for path, data in self.structures.items():
            for lg in LANGS:
                _write(os.path.join(out, lg, path), data)
        for lg in LANGS:
            with open(os.path.join(out, lg, 'language.lang'), 'w', encoding='utf-8', newline='\n') as f:
                f.write('\n'.join(lang) + '\n')
        pages = sum(len(s.pages) for s in self.sections)
        print('%s: sections %d, pages %d, structures %d' % (self.key, len(self.sections), pages, len(self.structures)))


def _write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
