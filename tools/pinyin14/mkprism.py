# 生成 14 键全拼的 Rime::Prism/3.0（复用主词库 pinyin 的音节编号）
import struct, sys
from collections import defaultdict

REP = str.maketrans('abcdefghijklmnopqrstuvwxyz', 'abcdedggujjlmbooqeatucqztz')

def u32(d, o): return struct.unpack_from('<I', d, o)[0]
def i32(d, o): return struct.unpack_from('<i', d, o)[0]
def off_of(u): return (u >> 10) << ((u & (1 << 9)) >> 6)

class Reader:
    def __init__(self, path):
        self.d = d = open(path, 'rb').read()
        assert d[:15] == b'Rime::Prism/3.0'
        self.dict_cs, self.schema_cs, self.n_syl, self.n_spl = u32(d, 32), u32(d, 36), u32(d, 40), u32(d, 44)
        self.units = u32(d, 48)
        self.da = 52 + i32(d, 52)
        self.sm = 56 + i32(d, 56)
        self.alphabet = d[60:316].split(b'\x00')[0].decode()
    def unit(self, i): return u32(self.d, self.da + 4 * i)
    def keys(self):
        out, stack = [], [(0, b'', 0)]
        while stack:
            pos, s, dep = stack.pop()
            u = self.unit(pos)
            if (u >> 8) & 1:
                lp = pos ^ off_of(u)
                if lp < self.units:
                    out.append((s.decode('latin1'), self.unit(lp) & 0x7FFFFFFF))
            o = off_of(u)
            for c in [ord(x) for x in self.alphabet]:
                nxt = pos ^ o ^ c
                if nxt and nxt < self.units and (self.unit(nxt) & 0xFF) == c and dep < 40:
                    stack.append((nxt, s + bytes([c]), dep + 1))
        return out
    def descriptors(self, sid):
        o = self.sm + 4 + sid * 8
        n = u32(self.d, o)
        p = o + 4 + i32(self.d, o + 4)
        return [(u32(self.d, p + 16 * k), i32(self.d, p + 16 * k + 4),
                 struct.unpack_from('<f', self.d, p + 16 * k + 8)[0]) for k in range(n)]

class Builder:
    """darts-clone 兼容双数组：XOR 寻址、bit8=has_leaf、offset 在 bit10 起"""

    def __init__(self):
        self.units = [0] * 256
        self.used = {0}

    def _grow(self, n):
        if n >= len(self.units):
            self.units.extend([0] * (n + 1 - len(self.units)))

    def _try(self, labels, terminal):
        limit = max(self.used) + 257
        home = 0
        while home <= limit:
            for b in range(256):
                base = home + b
                if base in self.used:
                    continue
                slots = [base ^ c for c in labels]
                if len(set(slots)) != len(slots):
                    continue
                if any(s in self.used for s in slots):
                    continue
                return base, slots
            home += 256
        raise RuntimeError('alloc failed')

    def build(self, keys):
        root = {}
        for kid, k in enumerate(keys):
            n = root
            for ch in k:
                n = n.setdefault(ch, {})
            n['#'] = kid
        queue = [(root, 0, 0)]
        qi = 0
        while qi < len(queue):
            node, pos, label = queue[qi]; qi += 1
            labels = [ord(c) for c in sorted(x for x in node if x != '#')]
            terminal = '#' in node
            base, slots = self._try(labels, terminal)
            u = label | ((1 << 8) if terminal else 0)
            o = pos ^ base
            assert o < (1 << 22), o
            u |= o << 10
            self._grow(pos)
            self.units[pos] = u
            if terminal:
                self.used.add(base)
                self._grow(base)
                self.units[base] = node['#'] | (1 << 31)
            for c, slot in zip(labels, slots):
                self.used.add(slot)
                self._grow(slot)
                queue.append((node[chr(c)], slot, c))
        return self.units

def build(keys):
    return Builder().build(keys)

def write_prism(path, keys, spelling_map, dict_cs, n_syl, alphabet):
    units = build(keys)
    n_spl = len(keys)
    da_off = 316
    sm_off = da_off + 4 * len(units)
    out = bytearray()
    hdr = bytearray(b'\x00' * 316)
    hdr[0:15] = b'Rime::Prism/3.0'
    struct.pack_into('<I', hdr, 32, dict_cs)
    struct.pack_into('<I', hdr, 36, 0)
    struct.pack_into('<I', hdr, 40, n_syl)
    struct.pack_into('<I', hdr, 44, n_spl)
    struct.pack_into('<I', hdr, 48, len(units))
    struct.pack_into('<i', hdr, 52, da_off - 52)
    struct.pack_into('<i', hdr, 56, sm_off - 56)
    ab = alphabet.encode()
    hdr[60:60 + len(ab)] = ab
    out += hdr
    for u in units:
        out += struct.pack('<I', u)
    assert len(out) == sm_off, (len(out), sm_off)
    out += struct.pack('<I', n_spl)
    body = bytearray()
    list_pos = []
    cur = sm_off + 4 + 8 * n_spl
    for sid in range(n_spl):
        list_pos.append(cur)
        body += b''.join(struct.pack('<IIfI', s, t, c, 0) for (s, t, c) in spelling_map[sid])
        cur += 16 * len(spelling_map[sid])
    for sid in range(n_spl):
        o = sm_off + 4 + 8 * sid
        out += struct.pack('<Ii', len(spelling_map[sid]), list_pos[sid] - (o + 4))
    out += body
    open(path, 'wb').write(out)
    return len(out), len(units)

if __name__ == '__main__':
    src, dst = sys.argv[1], sys.argv[2]
    r = Reader(src)
    # 一个音节在原版 prism 里可能有多个规范拼写：ü 系音节同时登记了 u 写法与 v 写法
    # （xu / xv、jue / jve、nve …）。两个 key 都要保留，否则合并后只剩其中一个，
    # 另一条就永远打不出字——最典型的是 xu 只落在 v 码上，导致「许、需、学、去、雨」按 UI 键全部落空。
    spelling_of = defaultdict(list)
    for k, kid in r.keys():
        for (sidx, typ, cred) in r.descriptors(kid):
            if typ == 0:
                spelling_of[sidx].append(k)
    missing = [i for i in range(r.n_syl) if i not in spelling_of]
    print('syllables', len(spelling_of), 'missing', len(missing))
    if missing:
        print('missing ids sample', missing[:10]); sys.exit(1)
    groups = defaultdict(set)
    for sid in range(r.n_syl):
        for spelling in spelling_of[sid]:
            groups[spelling.translate(REP)].add(sid)
    keys = sorted(groups)
    print('merged codes', len(keys), 'max len', max(len(k) for k in keys))
    spells = [[(sid, 0, 0.0) for sid in sorted(groups[k])] for k in keys]
    alphabet = ''.join(sorted(set(''.join(keys))))
    print('alphabet', alphabet)
    size, units = write_prism(dst, keys, spells, r.dict_cs, r.n_syl, alphabet)
    print('written', dst, size, 'bytes, units', units)
