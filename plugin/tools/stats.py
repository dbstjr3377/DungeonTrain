#!/usr/bin/env python3
"""판 기록(plugins/DungeonTrain/logs/*.json)을 모아 밸런스 표를 만든다.

    python3 plugin/tools/stats.py <logs 폴더> [-o 결과.md] [--source human|bot|all] [--balance <id>|latest|all] [--min 100]

- 선택률: 고르기 화면에 나왔을 때 고른 비율 (슬레이 더 스파이어 방식)
- 결투 승률: 끼고 싸운 결투에서 이긴 비율. 같은 등급끼리 비교한다. 이기는 사람이 좋은 것을 더 갖기 때문이다
- 피해 비중: 결투에서 낸 피해 중 그 아이템의 효과나 스킬이 낸 몫
- 판정은 결투가 --min번 이상이고 오차 범위까지 넘었을 때만 한다 (롤처럼 기준을 정해 두고 본다)
"""
import argparse
import json
import math
import re
from collections import Counter, defaultdict
from pathlib import Path

HIGH, LOW = 0.55, 0.45  # 결투 승률이 이보다 확실히 높거나 낮으면 후보
NOT_OFFER = ("변경할", "강화할", "바꿀", "변화시킬", "계약할까")  # 가진 것 중에서 고르는 화면은 선택률이 아니다
BIG_MENU = 12  # 이보다 많이 나오는 화면(악마의 계약)은 선택률에서 뺀다


def wilson(k, n, z=1.96):
    if not n:
        return 0, 1
    p, d = k / n, 1 + z * z / n
    c, r = p + z * z / (2 * n), z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n))
    return (c - r) / d, (c + r) / d


def pct(x):
    return f"{100 * x:.0f}%"


def table(head, rows):
    return "\n".join(["| " + " | ".join(head) + " |", "|" + "---|" * len(head)] + ["| " + " | ".join(map(str, r)) + " |" for r in rows]) + "\n"


def base(i):
    return i.split("+")[0]


def gear(p):
    return {base(i) for k in ("weapons", "offhand", "accessories", "augments") for i in p[k]}


def load(folder, source, balance):
    games, names = [], {}
    for p in sorted(folder.glob("*.json")):
        try:
            d = json.loads(p.read_text("utf-8"))
        except ValueError:
            print(f"읽지 못함: {p.name}")
            continue
        if p.name.startswith("catalog-"):
            names[p.stem.removeprefix("catalog-")] = d
        elif d.get("format") == 2 and source in ("all", d["source"]):
            games.append(d)
    if balance == "latest" and games:
        balance = max(games, key=lambda g: g["startedAt"])["balance"]
    if balance not in ("latest", "all"):
        games = [g for g in games if g["balance"] == balance]
    info = {}
    for g in games:
        info.update(names.get(g["balance"], {}))
    return games, info, balance


def offers(g):
    """고르기 화면. 상점과 식당은 하나 살 때마다 다시 뜨므로 같은 진열이 이어지면 한 번으로 친다."""
    open_, out = {}, []
    for c in g["choices"]:
        opts = [o for o in c["options"]]
        if not opts or len(opts) > BIG_MENU or c["title"].startswith(NOT_OFFER):
            continue
        key = (c["player"], c["stage"], c["room"], c["title"])
        last = open_.get(key)
        again = last and set(opts) <= set(last["options"]) and (last["again"] or c["title"] in ("상점", "식당"))
        if not again:
            last = open_[key] = dict(options=opts, picked=set(), title=c["title"], again=c["title"] in ("상점", "식당"), money=c["money"])
            out.append(last)
        if c.get("picked") in opts:
            last["picked"].add(c["picked"])
    return out


def main():
    a = argparse.ArgumentParser()
    a.add_argument("folder", type=Path)
    a.add_argument("-o", "--out", type=Path)
    a.add_argument("--source", default="human")
    a.add_argument("--balance", default="latest")
    a.add_argument("--min", type=int, default=100)
    a = a.parse_args()
    games, info, balance = load(a.folder, a.source, a.balance)
    if not games:
        raise SystemExit("조건에 맞는 판 기록이 없다.")
    name = lambda i: info.get(i, {}).get("name", i)
    grade = lambda i: (info[i]["kind"], info[i]["grade"]) if i in info else ("?", "?")

    shown, picked, room_for = Counter(), Counter(), defaultdict(float)
    for g in games:
        for o in offers(g):
            for i in o["options"]:
                shown[i] += 1
                picked[i] += i in o["picked"]
                room_for[i] += 1 / len(o["options"])
    fights, wins, share, power, tag_n, tag_w = Counter(), Counter(), defaultdict(list), [], Counter(), Counter()
    lengths, left = defaultdict(list), defaultdict(list)
    hurt, killed, deaths, room_time = Counter(), Counter(), Counter(), defaultdict(list)
    dealt_all = Counter()
    for g in games:
        for s in g["stages"]:
            for r, t in s["roomSeconds"].items():
                room_time[int(r)].append(t)
            for p in s["players"]:
                for k, v in p["taken"].items():
                    hurt[k.split("+")[0]] += v
                killed.update(p["kills"])
                deaths.update(p["killedBy"])
        for d in g["duels"]:
            if d["teamB"] is None:
                continue
            lengths[d["stage"]].append(d["seconds"])
            left[d["stage"]].append(max(d["healthA"], d["healthB"]))
            for p in d["players"]:
                won = None if d["winner"] is None else p["team"] == d["winner"]
                total = sum(p["dealt"].values()) or 1
                by = Counter()
                for k, v in p["dealt"].items():
                    src = re.split(r"[:+]", k)[0]
                    by[src] += v
                    dealt_all[k] += v
                for i in gear(p):
                    share[i].append(by[i] / total)
                    if won is not None:
                        fights[i] += 1
                        wins[i] += won
                if won is not None:
                    for t, n in Counter(t for i in gear(p) for t in info.get(i, {}).get("tags", [])).items():
                        if n >= 3:
                            tag_n[t] += 1
                            tag_w[t] += won
    same = defaultdict(lambda: [0, 0])
    for i in fights:
        same[grade(i)][0] += wins[i]
        same[grade(i)][1] += fights[i]

    def verdict(i):
        n = fights[i]
        if n < a.min:
            return f"판수 부족 ({n}/{a.min})"
        lo, hi = wilson(wins[i], n)
        w, of = same[grade(i)]
        avg = w / of
        rate, even = picked[i] / shown[i] if shown[i] else 0, room_for[i] / shown[i] if shown[i] else 1
        if lo > max(0.5, avg) and wins[i] / n > HIGH:
            return "**너무 셈**" if rate >= even else "**숨은 강템** (안 고르는데 이김)"
        if hi < min(0.5, avg) and wins[i] / n < LOW:
            return "**함정** (고르는데 짐)" if rate > even else "**버려진 템**"
        return "정상"

    out = [f"# 판 기록 분석\n\n판 {len(games)}개, 결투 {sum(map(len, lengths.values()))}번, 기록 종류 {a.source}, 밸런스 {balance}.\n",
           "승률의 괄호는 95% 오차 범위다. 이 범위가 넓으면 아직 믿을 수 없다.\n"]
    if len({p["player"] for g in games for t in g["teams"] for p in t["players"]}) < 8:
        out.append("**플레이어가 8명보다 적다.** 아이템이 아니라 사람의 실력 차이일 수 있다.\n")
    out.append("## 결투 길이\n")
    out.append(table(["스테이지", "결투", "평균", "가장 짧음", "가장 긺", "이긴 쪽 남은 체력"],
                     [[s, len(v), f"{sum(v) / len(v):.1f}초", f"{min(v):.1f}초", f"{max(v):.1f}초", pct(sum(left[s]) / len(v))] for s, v in sorted(lengths.items())]))
    for kind in ("무기", "보조무기", "장신구", "증강"):
        rows = []
        for i in sorted((i for i in set(shown) | set(fights) if grade(i)[0] == kind), key=lambda i: (-fights[i], -shown[i], i)):
            n = fights[i]
            lo, hi = wilson(wins[i], n)
            rows.append([name(i), grade(i)[1], f"{picked[i]}/{shown[i]} ({pct(picked[i] / shown[i])})" if shown[i] else "-",
                         f"{wins[i]}/{n} {pct(wins[i] / n)} ({pct(lo)}~{pct(hi)})" if n else "-",
                         pct(sum(share[i]) / len(share[i])) if share[i] else "-", verdict(i)])
        if rows:
            out.append(f"\n## {kind}\n")
            out.append(table(["이름", "등급", "선택률", "결투 승률", "피해 비중", "판정"], rows))
    out.append("\n## 태그 (3개 이상 모았을 때)\n")
    rows = []
    for t, n in tag_n.most_common():
        lo, hi = wilson(tag_w[t], n)
        rows.append([f"#{t}", n, f"{pct(tag_w[t] / n)} ({pct(lo)}~{pct(hi)})"])
    out.append(table(["태그", "결투", "승률"], rows))
    out.append("\n## 결투 피해 출처\n")
    total = sum(dealt_all.values()) or 1

    def source_name(k):
        k, _, dot = k.partition("+")
        i, _, skill = k.partition(":")
        return name(i) + (f" {skill}" if skill else "") + (f" ({dict(burn='화상', poison='중독', bleed='출혈', shock='감전', chill='빙결')[dot]})" if dot else "")
    out.append(table(["출처", "비중"], [[source_name(k), f"{100 * v / total:.1f}%"] for k, v in dealt_all.most_common(25)]))
    out.append("\n## 몬스터가 준 피해\n")
    out.append(table(["몬스터", "잡힌 수", "한 마리당 준 피해", "플레이어를 쓰러뜨림"],
                     [[m, killed[m], f"{hurt[m] / killed[m]:.0f}" if killed[m] else "-", deaths[m]] for m in sorted(set(hurt) | set(killed), key=lambda m: -hurt[m] / max(1, killed[m])) if m not in ("player", "?")]))
    text = "\n".join(out)
    if a.out:
        a.out.write_text(text, "utf-8")
        print(f"{a.out}: 판 {len(games)}개")
    else:
        print(text)


if __name__ == "__main__":
    main()
