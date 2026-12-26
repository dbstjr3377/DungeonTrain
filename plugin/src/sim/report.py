"""더미 실험 결과를 표로 만든다. 사용: report.py 결과폴더 고리와메아리를뺀결과폴더 출력폴더"""
import re
import statistics as st
import sys
from collections import defaultdict
from pathlib import Path

A, B, OUT = map(Path, sys.argv[1:4])
OUT.mkdir(parents=True, exist_ok=True)


def rows(d, f):
    p = d / (f + '.tsv')
    return [l.split('\t') for l in p.read_text().splitlines()]


INFO = {r[0]: r for r in rows(A, 'info')}
OWNER = {'스킬:' + k: r[0] for r in INFO.values() for k in r[6].split(',') if k}
GRADE = {'일반': 0, '고급': 1, '희귀': 2, '전설': 3, '실버': 0, '골드': 1, '프리즘': 2}


def name(k): return '+'.join(INFO[x][1] if x in INFO else x for x in k.split('+'))
def n(x): return f'{x:,.0f}'
def pc(x): return f'{100 * x:+.0f}%'


def table(head, body):
    return '\n'.join(['| ' + ' | '.join(head) + ' |', '|' + '---|' * len(head)] + ['| ' + ' | '.join(map(str, r)) + ' |' for r in body]) + '\n'


def load(d):
    b, s, r = {}, defaultdict(dict), defaultdict(dict)
    for c in rows(d, 'damage'):
        k = (c[1], c[2])
        if c[0] == 'B':
            b[k] = dict(items=[x for x in c[3].split(',') if x != '-'], d3=float(c[4]), d12=float(c[5]), hp=float(c[6]), df=float(c[7]),
                        style=c[8], m3=float(c[9]), m12=float(c[10]))
        elif c[0] == 'S': s[k][c[3]] = float(c[4])
        else: r[k][c[3]] = (float(c[4]), float(c[5]))
    return b, s, r


# ---- 아이템 값어치: 빈칸에 넣었을 때 피해가 오르는 정도 ----
gain = defaultdict(list)
for c in rows(A, 'value'): gain[c[0]].append((float(c[4]), float(c[5])))
item = {}
for k, v in gain.items():
    v3, v12 = sorted(x[0] for x in v), sorted(x[1] for x in v)
    q = max(1, len(v) // 4)
    item[k] = dict(n=len(v), m3=st.median(v3), m12=st.median(v12), t12=st.mean(v12[-q:]))
group = defaultdict(list)
for k in item: group[INFO[k][2], INFO[k][3]].append(k)
for g, ks in group.items():
    m = st.mean(item[k]['m12'] for k in ks)
    t = st.mean(item[k]['t12'] for k in ks)
    s = st.pstdev(item[k]['m12'] for k in ks) or 1
    ts = st.pstdev(item[k]['t12'] for k in ks) or 1
    for k in ks: item[k].update(gm=m, gt=t, z=(item[k]['m12'] - m) / s, tz=(item[k]['t12'] - t) / ts)

out = ['# 아이템별 값어치 (더미)\n', '빌드 176개(직접 짠 56개, 무작위 120개)의 빈칸에 하나씩 넣고, 비었을 때보다 피해가 얼마나 오르는지 쟀다.\n',
       '- **보통**: 가운데 값. 아무 빌드에나 넣었을 때', '- **잘 맞을 때**: 가장 잘 맞는 빌드 1/4의 평균',
       '- **차이**: 같은 종류, 같은 등급의 평균에서 떨어진 정도(표준편차). +1.5 이상이면 굵게\n']
for kind in ['무기', '보조무기', '장신구', '증강']:
    for gr in sorted({INFO[k][3] for k in item if INFO[k][2] == kind}, key=GRADE.get):
        ks = sorted(group[kind, gr], key=lambda k: -item[k]['m12'])
        out += [f'\n## {kind} · {gr} (평균: 보통 {pc(item[ks[0]]["gm"])}, 잘 맞을 때 {pc(item[ks[0]]["gt"])})\n']
        z = lambda x: f'**{x:+.1f}**' if abs(x) >= 1.5 else f'{x:+.1f}'
        out.append(table(['아이템', '3초', '12초 보통', '차이', '12초 잘 맞을 때', '차이'],
                         [[INFO[k][1], pc(item[k]['m3']), pc(item[k]['m12']), z(item[k]['z']), pc(item[k]['t12']), z(item[k]['tz'])] for k in ks]))
(OUT / 'items.md').write_text('\n'.join(out))


# ---- 빌드 ----
def builds(d, f, title):
    b, s, r = load(d)
    o = [f'# {title}\n', '- **직접 준 피해**: 그 아이템의 효과나 스킬, 또는 그것이 건 상태이상이 낸 피해의 비율. 평타는 아이템에 넣지 않고 피해 출처에 따로 적었다',
         '- **빼면**: 그 아이템만 뺐을 때 줄어드는 피해. 위력이나 치명타처럼 다른 피해를 키우는 아이템은 여기에 나타난다',
         '- 체력 1000, 방어력 30인 더미. 200번 평균\n']
    order = sorted(b, key=lambda k: -b[k]['d12'])
    o.append(table(['빌드', '구성', '3초 평균', '3초 최대', '12초 평균', '12초 최대', '체력', '방어력'],
                   [[k[0], k[1], n(b[k]['d3']), n(b[k]['m3']), n(b[k]['d12']), n(b[k]['m12']), n(b[k]['hp']), n(b[k]['df'])] for k in order]))
    for k in order:
        x, tot = b[k], sum(s[k].values())
        by = defaultdict(float)
        for src, v in s[k].items():
            a = src.split('+')[0]
            by[OWNER.get(a, a)] += v / tot
        o.append(f'\n## {k[0]} ({k[1]}) · 3초 {n(x["d3"])} · 12초 {n(x["d12"])}\n')
        body = [[INFO[i][1], INFO[i][2], INFO[i][3], f'{100 * by.get(i, 0):.0f}%', '-' if i not in r[k] else pc(-r[k][i][0]),
                 '-' if i not in r[k] else pc(-r[k][i][1])] for i in sorted(x['items'], key=lambda i: -r[k].get(i, (9, 9))[1])]
        o.append(table(['아이템', '종류', '등급', '직접 준 피해', '빼면 3초', '빼면 12초'], body))
        o.append('피해 출처: ' + ', '.join(f'{name(a)} {100 * v / tot:.0f}%' for a, v in sorted(s[k].items(), key=lambda t: -t[1]) if v / tot >= .02) + '\n')
    (OUT / f).write_text('\n'.join(o))
    return b, s, r


ra = builds(A, 'builds.md', '빌드별 피해 (더미)')
rb = builds(B, 'builds-no-loop.md', '빌드별 피해: 시간의 고리와 메아리 주문을 뺐을 때 (더미)')

# ---- 이상치 ----
MINUS = re.compile(r'(?<![\d.])-\d|소모|잃는|받는 피해 \+')


def outliers():
    body = []
    for k in item:
        x, (_, nm, kind, gr, _, text, _) = item[k], INFO[k]
        if len(group[kind, gr]) < 4 or max(x['z'], x['tz']) < 1.5: continue
        up = [g for g in group if g[0] == kind and GRADE[g[1]] == GRADE[gr] + 1]
        um = item[group[up[0]][0]]['gm'] if up else None
        body.append([f'**{nm}**', f'{kind} {gr}', pc(x['m12']), pc(x['gm']), '-' if um is None else pc(um) + (' (넘음)' if x['m12'] > um else ''),
                     pc(x['t12']), '있음' if MINUS.search(text) else '없음', text, x['m12'] / max(.01, x['gm'])])
    body.sort(key=lambda b: -float(b[2].strip('%+')))
    return table(['아이템', '등급', '피해 증가', '같은 등급 평균', '한 등급 위 평균', '잘 맞는 빌드', '페널티', '내용'], [b[:-1] for b in body])


def cause(b, s, kd):
    c = defaultdict(float)
    ks = [k for k in b if k[1] == kd]
    for k in ks:
        tot = sum(s[k].values())
        for a, v in s[k].items():
            head, _, dot = a.partition('+')
            c['냉기 (빙결 해제 200)' if dot == '냉기' else '출혈 (폭발, 지속)' if dot == '출혈' else dot if dot else '무기와 보조무기 스킬' if head.startswith('스킬:')
              else head if head in ('평타', '고정 피해 스탯') else '메아리 주문' if head == 'double_cast' else '그 밖의 아이템 효과'] += v / tot / len(ks)
    return c


print(outliers())
for lab, (b, s, r) in (('기본', ra), ('고리,메아리 제외', rb)):
    for kd in ('순수', '혼합'):
        v, w = [b[k]['d12'] for k in b if k[1] == kd], [b[k]['d3'] for k in b if k[1] == kd]
        print(lab, kd, '3초', n(st.mean(w)), '12초', n(st.mean(v)), '중앙', n(st.median(v)), '최소', n(min(v)), '최대', n(max(v)))
        print('   ', ', '.join(f'{a} {100 * x:.0f}%' for a, x in sorted(cause(b, s, kd).items(), key=lambda t: -t[1])))
