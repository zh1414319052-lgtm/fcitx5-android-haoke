"""Offline, reproducible keyboard suggestions. Same sources and licences as build_haoke_t9_dict.py."""
from pathlib import Path
from collections import Counter, defaultdict
import re
import opencc

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "plugin/rime/src/main/cpp"
OUT = ROOT / "app/src/main/assets/keyboard/phrases.tsv"
valid = re.compile("[a-z]+(?: [a-z]+)*")
weights = Counter()
for row in (DATA / "rime-essay/essay.txt").read_text("utf8").splitlines():
    word, _, freq = row.partition("\t")
    if len(word) == 1 and freq.isdecimal():
        weights[word] = int(freq)
entries = {}
for path in [DATA / "rime-luna-pinyin/luna_pinyin.dict.yaml", DATA / "haoke_pinyin_t9.dict.yaml"]:
    for row in path.read_text("utf8").splitlines():
        cols = row.split("\t")
        if len(cols) < 2:
            continue
        word, code = cols[:2]
        if not valid.fullmatch(code) or len(word) != code.count(" ")+1 or len(word) > 8:
            continue
        if len(word) == 1 and not "\u3400" <= word <= "\u9fff":
            continue
        w = weights.get(word, 0) if len(word) == 1 else (int(cols[2]) if len(cols) > 2 and cols[2].isdecimal() else 100)
        if len(word) > 1 and w == 100:
            continue
        entries[(word, code)] = max(w, entries.get((word, code), 0))
for row in ("你好 ni hao", "谢谢 xie xie", "再见 zai jian", "中国 zhong guo", "中文 zhong wen", "输入法 shu ru fa", "拼音 pin yin", "小企鹅 xiao qi e", "李明 li ming", "张三 zhang san", "王伟 wang wei", "王小明 wang xiao ming", "北京 bei jing", "我爱你 wo ai ni", "世界 shi jie", "测试 ce shi", "也是 ye shi", "没有 mei you", "你好世界 ni hao shi jie"):
    name, code = row.split(" ", 1)
    entries[(name, code)] = max(entries.get((name,code), 0), 90000 if len(name)>1 else 1000)
converter = opencc.OpenCC("t2s")
ordered = sorted(entries, key=lambda k: (-entries[k], k))
simple = converter.convert("\n".join(w for w, _ in ordered)).splitlines()
assert len(simple) == len(ordered)
unique = set()
count = Counter()
lines = []
for (traditional, code), word in zip(ordered, simple):
    if (word, code) in unique or count[code] >= (72 if len(word) == 1 else 12):
        continue
    unique.add((word, code))
    count[code] += 1
    lines.append(f"{code}\t{word}")
OUT.parent.mkdir(exist_ok=True, parents=True)
OUT.write_text("\n".join(lines)+"\n", encoding="utf8", newline="\n")
print(f"{len(lines)} readings, {len(count)} distinct spellings, {OUT.stat().st_size} bytes")
