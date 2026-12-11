"""从项目内置 luna_pinyin.dict.yaml 与 rime-essay/essay.txt（均已声明开源许可）
生成九键扩充词库 haoke_pinyin_t9.dict.yaml 与高效离线联想词表 haoke_t9_predict.tsv。
完全本地离线可复现，零外部网络请求，零第三方未声明词库引入。
"""

from __future__ import annotations

from collections import defaultdict
from pathlib import Path
import re

import opencc

ROOT = Path(__file__).resolve().parents[1]
RIME_CPP = ROOT / "plugin/rime/src/main/cpp"
LUNA_DICT = RIME_CPP / "rime-luna-pinyin/luna_pinyin.dict.yaml"
ESSAY_TXT = RIME_CPP / "rime-essay/essay.txt"
OUT_DICT = RIME_CPP / "haoke_pinyin_t9.dict.yaml"
OUT_PREDICT = RIME_CPP / "haoke_t9_predict.tsv"

# 补充现代日常、平板办公、数码学习高频短语（繁体/简体均会自动归入并按 luna_pinyin 规则提供读音）
MODERN_PHRASES: list[tuple[str, str, int]] = [
    ("小企鹅输入法", "xiao qi e shu ru fa", 80000),
    ("平板电脑", "ping ban dian nao", 95000),
    ("分体键盘", "fen ti jian pan", 60000),
    ("九宫格", "jiu gong ge", 70000),
    ("手写笔", "shou xie bi", 65000),
    ("快捷短语", "kuai jie duan yu", 55000),
    ("剪贴板", "jian tie ban", 75000),
    ("自定义", "zi ding yi", 90000),
    ("候选词", "hou xuan ci", 65000),
    ("联想词", "lian xiang ci", 60000),
    ("双拼方案", "shuang pin fang an", 50000),
    ("小鹤双拼", "xiao he shuang pin", 55000),
    ("小鹤音形", "xiao he yin xing", 55000),
    ("自然码", "zi ran ma", 45000),
    ("五笔输入法", "wu bi shu ru fa", 50000),
    ("中州韵", "zhong zhou yun", 50000),
    ("输入法", "shu ru fa", 120000),
    ("工具栏", "gong ju lan", 65000),
    ("状态栏", "zhuang tai lan", 60000),
    ("横屏模式", "heng ping mo shi", 50000),
    ("分屏模式", "fen ping mo shi", 55000),
    ("单手模式", "dan shou mo shi", 55000),
    ("深色模式", "shen se mo shi", 70000),
    ("护眼模式", "hu yan mo shi", 65000),
    ("跟随系统", "gen sui xi tong", 60000),
    ("本地离线", "ben di li xian", 55000),
    ("无广告", "wu guang gao", 70000),
    ("开源免费", "kai yuan mian fei", 60000),
    ("安装包", "an zhuang bao", 75000),
    ("压缩包", "ya suo bao", 65000),
    ("二维码", "er wei ma", 120000),
    ("小程序", "xiao cheng xu", 110000),
    ("朋友圈", "peng you quan", 120000),
    ("公众号", "gong zhong hao", 100000),
    ("短视频", "duan shi pin", 100000),
    ("评论区", "ping lun qu", 95000),
    ("弹幕", "dan mu", 90000),
    ("点赞收藏", "dian zan shou cang", 70000),
    ("一键三连", "yi jian san lian", 65000),
    ("充电宝", "chong dian bao", 90000),
    ("数据线", "shu ju xian", 80000),
    ("蓝牙耳机", "lan ya er ji", 85000),
    ("无线充电", "wu xian chong dian", 70000),
    ("智能手机", "zhi neng shou ji", 95000),
    ("新能源汽车", "xin neng yuan qi che", 80000),
    ("人工智能", "ren gong zhi neng", 120000),
    ("大模型", "da mo xing", 85000),
    ("云计算", "yun ji suan", 75000),
    ("大数据", "da shu ju", 85000),
    ("区块链", "qu kuai lian", 60000),
    ("程序员", "cheng xu yuan", 95000),
    ("开发者", "kai fa zhe", 85000),
    ("代码编辑器", "dai ma bian ji qi", 45000),
    ("数据库", "shu ju ku", 85000),
    ("服务器", "fu wu qi", 95000),
    ("路由器", "lu you qi", 80000),
    ("浏览器", "liu lan qi", 95000),
    ("网盘链接", "wang pan lian jie", 60000),
    ("百度网盘", "bai du wang pan", 75000),
    ("夸克网盘", "kua ke wang pan", 65000),
    ("微信支付", "wei xin zhi fu", 95000),
    ("支付宝", "zhi fu bao", 120000),
    ("点外卖", "dian wai mai", 90000),
    ("快递柜", "kuai di gui", 75000),
    ("网约车", "wang yue che", 75000),
    ("共享单车", "gong xiang dan che", 75000),
    ("高铁站", "gao tie zhan", 90000),
    ("地铁站", "di tie zhan", 95000),
    ("红绿灯", "hong lv deng", 80000),
    ("导航软件", "dao hang ruan jian", 55000),
    ("双十一", "shuang shi yi", 85000),
    ("性价比", "xing jia bi", 95000),
    ("天花板", "tian hua ban", 85000),
    ("仪式感", "yi shi gan", 75000),
    ("氛围感", "fen wei gan", 75000),
    ("松弛感", "song chi gan", 65000),
    ("情绪价值", "qing xu jia zhi", 70000),
    ("打工人", "da gong ren", 80000),
    ("摸鱼", "mo yu", 75000),
    ("内卷", "nei juan", 80000),
    ("种草", "zhong cao", 75000),
    ("避雷", "bi lei", 75000),
    ("真香", "zhen xiang", 80000),
    ("干饭", "gan fan", 70000),
    ("早安", "zao an", 85000),
    ("晚安", "wan an", 90000),
    ("不好意思", "bu hao yi si", 110000),
    ("没关系", "mei guan xi", 120000),
    ("没问题", "mei wen ti", 120000),
    ("谢谢你", "xie xie ni", 110000),
    ("辛苦了", "xin ku le", 100000),
    ("太棒了", "tai bang le", 95000),
    ("加油", "jia you", 120000),
    ("收到", "shou dao", 120000),
    ("好的", "hao de", 150000),
    ("可以的", "ke yi de", 110000),
    ("稍等一下", "shao deng yi xia", 95000),
    ("等一下", "deng yi xia", 110000),
    ("马上到", "ma shang dao", 95000),
    ("在路上", "zai lu shang", 95000),
    ("发给你", "fa gei ni", 95000),
    ("看一下", "kan yi xia", 110000),
    ("试一下", "shi yi xia", 100000),
    ("怎么回事", "zen me hui shi", 100000),
    ("什么时候", "shen me shi hou", 120000),
    ("为什么", "wei shen me", 140000),
    ("怎么样", "zen me yang", 130000),
    ("有没有", "you mei you", 130000),
    ("是不是", "shi bu shi", 130000),
    ("能不能", "neng bu neng", 120000),
    ("要不要", "yao bu yao", 110000),
    ("好不好", "hao bu hao", 110000),
    ("对不对", "dui bu dui", 100000),
]

HAN_RE = re.compile(r"^[\u4e00-\u9fff]+$")


def parse_luna_single_char_pinyin() -> tuple[dict[str, str], set[str]]:
    """从 luna_pinyin.dict.yaml 解析每个单字权重最高的标准拼音与已有词条集合。"""
    char_best: dict[str, tuple[str, float]] = {}
    existing_words: set[str] = set()
    in_body = False
    for raw in LUNA_DICT.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not in_body:
            if line == "...":
                in_body = True
            continue
        if not line or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        word, code = parts[0], parts[1].strip()
        existing_words.add(word)
        if len(word) == 1 and HAN_RE.match(word) and re.fullmatch(r"[a-z]+", code):
            weight = 1.0
            if len(parts) >= 3:
                w_str = parts[2].strip()
                if w_str.endswith("%"):
                    try:
                        weight = float(w_str[:-1])
                    except ValueError:
                        weight = 1.0
                else:
                    try:
                        weight = float(w_str)
                    except ValueError:
                        weight = 1.0
            prev = char_best.get(word)
            if prev is None or weight > prev[1]:
                char_best[word] = (code, weight)
    return {k: v[0] for k, v in char_best.items()}, existing_words


def main() -> None:
    t2s = opencc.OpenCC("t2s")
    s2t = opencc.OpenCC("s2t")

    char_pinyin, existing_words = parse_luna_single_char_pinyin()
    print(f"Parsed {len(char_pinyin)} single-char readings, {len(existing_words)} existing entries from luna_pinyin")

    # 1. 解析 essay.txt（44万高质量词条），筛选高频实用 2~5 字词
    essay_entries: list[tuple[str, int]] = []
    for raw in ESSAY_TXT.read_text(encoding="utf-8").splitlines():
        parts = raw.split("\t")
        if len(parts) < 2:
            continue
        w = parts[0].strip()
        if not (2 <= len(w) <= 6) or not HAN_RE.match(w):
            continue
        try:
            freq = int(parts[1].strip())
        except ValueError:
            continue
        if freq >= 30:
            essay_entries.append((w, freq))

    essay_entries.sort(key=lambda x: x[1], reverse=True)
    print(f"Filtered {len(essay_entries)} essay entries (freq>=30)")

    # 2. 生成 haoke_pinyin_t9.dict.yaml：
    #    继承 luna_pinyin，补充现代高频词 + essay 中前 28,000 条高权重多字词（避免单字误拼且保持编译体积紧凑）
    dict_lines = [
        "# SPDX-License-Identifier: GPL-3.0-only",
        "# Generated from bundled rime-essay (essay.txt) + luna_pinyin readings + curated modern phrases.",
        "---",
        "name: haoke_pinyin_t9",
        "version: \"3.0\"",
        "sort: by_weight",
        "use_preset_vocabulary: true",
        "import_tables:",
        "  - luna_pinyin",
        "...",
        "",
    ]

    added_words: set[str] = set()
    # 先加精选现代词（统一按繁体写入，配合 schema 的 zh_hans + t2s.json 简繁自动转换，避免繁体模式下混入简体词）
    for simp_w, py, wt in MODERN_PHRASES:
        trad_w = s2t.convert(simp_w)
        if trad_w not in added_words:
            dict_lines.append(f"{trad_w}\t{py}\t{wt}")
            added_words.add(trad_w)

    # 再从 essay.txt 取前 26,000 条高频词补充到 T9 词库（仅当所有字在 luna_pinyin 有读音且原表无该词）
    extra_count = 0
    for trad_w, freq in essay_entries:
        if extra_count >= 26000:
            break
        if len(trad_w) > 4:
            continue
        if trad_w in existing_words or trad_w in added_words:
            continue
        pys = []
        ok = True
        for ch in trad_w:
            p = char_pinyin.get(ch)
            if not p:
                ok = False
                break
            pys.append(p)
        if not ok:
            continue
        dict_lines.append(f"{trad_w}\t{' '.join(pys)}\t{freq}")
        added_words.add(trad_w)
        extra_count += 1

    OUT_DICT.write_text("\n".join(dict_lines) + "\n", encoding="utf-8")
    print(f"Wrote {OUT_DICT.name}: {len(added_words)} added phrases ({OUT_DICT.stat().st_size / 1024:.1f} KB)")

    # 3. 生成 haoke_t9_predict.tsv：
    #    构建「前 1 字 / 前 2 字 -> 高频续接词列表」离线联想索引（同时覆盖简体与繁体输入！）
    #    格式：prefix \t cand1,cand2,...,cand12
    simp_map: dict[str, dict[str, int]] = defaultdict(dict)
    trad_map: dict[str, dict[str, int]] = defaultdict(dict)

    def feed(word_simp: str, word_trad: str, freq: int) -> None:
        if len(word_simp) >= 2:
            # 1-char prefix -> suffix
            p1s, s1s = word_simp[:1], word_simp[1:]
            if freq > simp_map[p1s].get(s1s, 0):
                simp_map[p1s][s1s] = freq
            # 2-char prefix -> suffix
            if len(word_simp) >= 3:
                p2s, s2s = word_simp[:2], word_simp[2:]
                if freq > simp_map[p2s].get(s2s, 0):
                    simp_map[p2s][s2s] = freq
        if len(word_trad) >= 2:
            p1t, s1t = word_trad[:1], word_trad[1:]
            if freq > trad_map[p1t].get(s1t, 0):
                trad_map[p1t][s1t] = freq
            if len(word_trad) >= 3:
                p2t, s2t = word_trad[:2], word_trad[2:]
                if freq > trad_map[p2t].get(s2t, 0):
                    trad_map[p2t][s2t] = freq

    # 现代常用联想对优先注入
    for simp_w, _, wt in MODERN_PHRASES:
        feed(simp_w, s2t.convert(simp_w), wt * 2)

    # 额外高频口语续接双词组合（让“今天→天气/晚上/怎么”、“你好→呀/吗/请问”等生活联想极自然）
    extra_combos = [
        ("今天天气", 160000), ("今天晚上", 150000), ("今天下午", 145000), ("今天早上", 140000),
        ("明天见", 150000), ("明天上午", 140000), ("明天下午", 140000), ("明天晚上", 135000),
        ("你好呀", 150000), ("你好吗", 145000), ("你好请问", 130000),
        ("谢谢你", 160000), ("谢谢大家", 140000), ("非常感谢", 150000),
        ("没关系", 160000), ("没问题", 155000), ("没办法", 140000),
        ("好的没问题", 130000), ("好的谢谢", 140000), ("好的收到", 145000),
        ("我现在", 135000), ("我觉得", 150000), ("我认为", 140000), ("我希望", 135000),
        ("你在哪", 145000), ("你什么时候", 140000), ("你觉得", 145000), ("你可以", 140000),
        ("平板电脑", 140000), ("平板适配", 120000), ("平板模式", 120000),
        ("输入法设置", 110000), ("输入法皮肤", 110000), ("输入法词库", 115000),
        ("手机号码", 150000), ("手机屏幕", 130000), ("手机电量", 120000),
        ("电脑版", 130000), ("电脑屏幕", 120000), ("电脑桌面", 125000),
        ("下班回家", 130000), ("上班路上", 125000), ("周末愉快", 130000),
        ("生日快乐", 150000), ("新年快乐", 150000), ("恭喜发财", 140000),
        ("一路顺风", 135000), ("注意安全", 145000), ("早点休息", 145000),
    ]
    for w, wt in extra_combos:
        feed(w, s2t.convert(w), wt)

    # 汇总 essay.txt 前 95,000 条词组构建高覆盖联想表
    for trad_w, freq in essay_entries[:95000]:
        simp_w = t2s.convert(trad_w)
        feed(simp_w, trad_w, freq)

    # 只保留足够高频的前缀，按 S/T 分区标记：S\tprefix\tc1,c2,...  和 T\tprefix\tc1,c2,...
    pred_lines = ["# SPDX-License-Identifier: GPL-3.0-only"]
    s_keys = 0
    for prefix, cands in sorted(simp_map.items(), key=lambda kv: max(kv[1].values()), reverse=True):
        if s_keys >= 16000:
            break
        top = [w for w, _ in sorted(cands.items(), key=lambda kv: kv[1], reverse=True)[:12]]
        if top:
            pred_lines.append(f"S\t{prefix}\t{','.join(top)}")
            s_keys += 1

    t_keys = 0
    for prefix, cands in sorted(trad_map.items(), key=lambda kv: max(kv[1].values()), reverse=True):
        if t_keys >= 10000:
            break
        top = [w for w, _ in sorted(cands.items(), key=lambda kv: kv[1], reverse=True)[:12]]
        if top:
            pred_lines.append(f"T\t{prefix}\t{','.join(top)}")
            t_keys += 1

    OUT_PREDICT.write_text("\n".join(pred_lines) + "\n", encoding="utf-8")
    print(f"Wrote {OUT_PREDICT.name}: S={s_keys}, T={t_keys} prefixes ({OUT_PREDICT.stat().st_size / 1024:.1f} KB)")


if __name__ == "__main__":
    main()
