# 校验 pinyin14.prism.bin：trie 自洽性 + 合并码 → 音节映射
# 用法：python tools/pinyin14/verify.py <生成的 prism> [原版 pinyin.prism]
import os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mkprism import Reader, REP  # noqa: E402

path = sys.argv[1] if len(sys.argv) > 1 else 'imesdk/src/main/assets/rime/build/pinyin14.prism.bin'
src = sys.argv[2] if len(sys.argv) > 2 else None

r = Reader(path)


def exact(key):
    pos = 0
    for ch in key:
        u = r.unit(pos)
        pos ^= (u >> 10) << ((u & (1 << 9)) >> 6) ^ ord(ch)
        if pos >= r.units or (r.unit(pos) & 0xFF) != ord(ch):
            return -1
    u = r.unit(pos)
    if not ((u >> 8) & 1):
        return -1
    lp = pos ^ (u >> 10) << ((u & (1 << 9)) >> 6)
    if lp >= r.units:
        return -1
    return r.unit(lp) & 0x7FFFFFFF


def prefix(key):
    pos = 0
    res = []
    for i, ch in enumerate(key):
        u = r.unit(pos)
        pos ^= (u >> 10) << ((u & (1 << 9)) >> 6) ^ ord(ch)
        if pos >= r.units or (r.unit(pos) & 0xFF) != ord(ch):
            return res
        u = r.unit(pos)
        if (u >> 8) & 1:
            lp = pos ^ (u >> 10) << ((u & (1 << 9)) >> 6)
            if lp < r.units:
                res.append((key[:i + 1], r.unit(lp) & 0x7FFFFFFF))
    return res


names = {}
for k, kid in r.keys():
    names.setdefault(kid, k)

ok = 0
bad = []
for kid, name in names.items():
    if exact(name) == kid:
        ok += 1
    else:
        bad.append((name, kid, exact(name)))
print('exact match ok=%d bad=%d' % (ok, len(bad)))
if bad:
    print('bad sample', bad[:5])
print('n_spl=%d enumerated names=%d' % (r.n_spl, len(names)))
miss = [k for k in range(r.n_spl) if k not in names]
print('key ids without name (should be 0):', len(miss), miss[:5])

for q in ['bugao', 'tyui', 'jubtuabtuabqu', 'asghuieruiydfas', 'zguabg', 'ee', 'oo']:
    print('%-18s prefix=%s exact=%s' % (q, prefix(q), exact(q)))

for code in ['bugao', 'tyui', 'gu', 'bu']:
    kid = exact(code)
    if kid < 0:
        print(code, 'NOT A KEY')
        continue
    sids = [s for (s, t, c) in r.descriptors(kid)]
    print(code, '-> ids', sids[:24], 'count', len(sids))

# ü 系：u 写法与 v 写法必须是两个都能命中的码，且指向同一批音节
if src:
    s = Reader(src)
    canon = {}
    for k, kid in s.keys():
        for (sid, typ, cred) in s.descriptors(kid):
            if typ == 0:
                canon.setdefault(sid, []).append(k)
    for sid, ks in sorted(canon.items()):
        if len(ks) < 2:
            continue
        codes = [k.translate(REP) for k in ks]
        ids = [exact(c) for c in codes]
        flags = ['OK' if i >= 0 and sid in [x[0] for x in r.descriptors(i)] else 'MISS'
                 for i in ids]
        print('%-6s %-28s %s' % (canon[sid][0], ' '.join(codes), ' '.join(flags)))
