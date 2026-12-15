# -*- coding: utf-8 -*-
"""生成五年级题库 Questions.java（目标 1000 题：数学/语文/英语/无锡乡土）
题目全部经程序校验：答案索引合法、选项互不重复、题干不重复。
"""
import random
import math
import re
from collections import defaultdict
from fractions import Fraction

random.seed(20261213)

all_q = []
seen_text = set()


def auto_explain(text, opts, ans, subject):
    """根据题干模式自动生成解题思路（正确答案=opts[ans]）。"""
    right = opts[ans] if 0 <= ans < len(opts) else "?"
    r = lambda s: str(s)
    # ---------- 数学 ----------
    m = re.match(r'^([\d.]+) \+ ([\d.]+) = \?$', text)
    if m:
        return "小数加法：先把小数点对齐，从最低位加起，%s + %s = %s。" % (m.group(1), m.group(2), right)
    m = re.match(r'^([\d.]+) - ([\d.]+) = \?$', text)
    if m:
        return "小数减法：小数点对齐，不够减时向前一位借 1，%s - %s = %s。" % (m.group(1), m.group(2), right)
    m = re.match(r'^([\d.]+) × (\d+) = \?$', text)
    if m:
        return "小数乘整数：先按整数乘法算出积，再看因数里有几位小数，就从积的右边数几位点上小数点，结果是 %s。" % right
    m = re.match(r'^([\d.]+) ÷ (\d+) = \?$', text)
    if m:
        return "小数除以整数：按整数除法算，商的小数点要和被除数的小数点对齐，结果是 %s。" % right
    m = re.match(r'^(\d+)/(\d+) \+ (\d+)/(\d+) = \?（结果化简）$', text)
    if m:
        a, b, c, d = int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4))
        return "同分母分数相加，分母 %d 不变，分子相加 %d+%d=%d，再约分化简得 %s。" % (b, a, c, a + c, right)
    m = re.match(r'^(\d+)/(\d+) - (\d+)/(\d+) = \?（结果化简）$', text)
    if m:
        a, b, c, d = int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4))
        return "同分母分数相减，分母 %d 不变，分子相减 %d-%d=%d，再约分化简得 %s。" % (b, a, c, a - c, right)
    m = re.match(r'^解方程：(\d+)x \+ (\d+) = (\d+)，x = \?$', text)
    if m:
        k, b, c = int(m.group(1)), int(m.group(2)), int(m.group(3))
        return "解方程：先把 %d 移到右边得 %dx=%d-%d=%d，再两边同除以 %d，得 x=%s。" % (b, k, c, b, c - b, k, right)
    m = re.match(r'^一个平行四边形的底是 (\d+) 厘米，高是 (\d+) 厘米，面积是多少平方厘米？$', text)
    if m:
        return "平行四边形面积 = 底 × 高 = %d × %d = %s 平方厘米。" % (int(m.group(1)), int(m.group(2)), right)
    m = re.match(r'^一个三角形的底是 (\d+) 厘米，高是 (\d+) 厘米，面积是多少平方厘米？$', text)
    if m:
        return "三角形面积 = 底 × 高 ÷ 2 = %d × %d ÷ 2 = %s 平方厘米。" % (int(m.group(1)), int(m.group(2)), right)
    m = re.match(r'^一个梯形的上底是 (\d+) 厘米，下底是 (\d+) 厘米，高是 (\d+) 厘米，面积是多少平方厘米？$', text)
    if m:
        return "梯形面积 = (上底 + 下底) × 高 ÷ 2 = (%d + %d) × %d ÷ 2 = %s 平方厘米。" % (
            int(m.group(1)), int(m.group(2)), int(m.group(3)), right)
    m = re.match(r'^(\d+) 和 (\d+) 的最大公因数是？$', text)
    if m:
        return "分别列出两数的因数，找出最大的公有因数，即最大公因数 = %s。" % right
    m = re.match(r'^(\d+) 和 (\d+) 的最小公倍数是？$', text)
    if m:
        return "用两数乘积除以最大公因数，或用短除法，得到最小公倍数 = %s。" % right
    m = re.match(r'^下面哪个数是 (\d+) 的倍数？$', text)
    if m:
        return "能被 %d 整除（没有余数）的数就是它的倍数，%s ÷ %d 除得尽。" % (int(m.group(1)), right, int(m.group(1)))
    m = re.match(r'^(\d+) ([^ ]+) = \( \) ([^ ）]+)？$', text)
    if m:
        return "单位换算：看清两个单位间的进率，大单位化小单位乘进率，%d %s = %s %s。" % (
            int(m.group(1)), m.group(2), right, m.group(3))
    m = re.match(r'^(\d+) 的 (\d+)% 是多少？$', text)
    if m:
        return "求一个数的百分之几，用乘法：%d × %d%% = %s。" % (int(m.group(1)), int(m.group(2)), right)
    m = re.match(r'^一本书 (\d+) 元，买 (\d+) 本需要多少元？$', text)
    if m:
        return "总价 = 单价 × 数量 = %d × %d = %s 元。" % (int(m.group(1)), int(m.group(2)), right)
    m = re.match(r'^一辆汽车每小时行驶 (\d+) 千米，(\d+) 小时行驶多少千米？$', text)
    if m:
        return "路程 = 速度 × 时间 = %d × %d = %s 千米。" % (int(m.group(1)), int(m.group(2)), right)
    if subject == "数学":
        return "仔细读题，找准已知条件，按运算顺序计算，正确答案是 %s。" % right
    # ---------- 语文 ----------
    m = re.match(r'^“(.+)”的下一句是？$', text)
    if m:
        return "这是课内必背古诗，上句“%s”的下一句是“%s”，要联系全诗记忆。" % (m.group(1), right)
    m = re.match(r'^诗句“(.+)，(.+)”的作者是？$', text)
    if m:
        return "“%s，%s”出自课文必背古诗，作者是 %s，记住作者与诗句的对应。" % (m.group(1), m.group(2), right)
    m = re.match(r'^《(.+)》的作者是？$', text)
    if m:
        return "《%s》是课内要求掌握的篇目，作者是 %s。" % (m.group(1), right)
    m = re.match(r'^成语“(.+)”的意思是？$', text)
    if m:
        return "成语“%s”的意思是：%s。理解词义就能选对。" % (m.group(1), right)
    m = re.match(r'^“(.+)”的(近义词|反义词)是？$', text)
    if m:
        return "“%s”的%s是“%s”。先弄清原词意思，再找意思相近/相反的词。" % (m.group(1), m.group(2), right)
    if "书写完全正确" in text:
        return "逐个检查词语中的易错字，只有“%s”书写完全正确，其他选项都有错别字。" % right
    if subject == "语文":
        return "这是语文常识题，记住相关文学/字词知识，正确答案是 %s。" % right
    # ---------- 英语 ----------
    m = re.match(r'^“(.+)”的中文意思是？$', text)
    if m:
        return "“%s”是课内要求掌握的单词，中文意思是“%s”。" % (m.group(1), right)
    m = re.match(r'^“(.+)”对应的英文单词是？$', text)
    if m:
        return "“%s”对应的英文单词是“%s”，注意拼写。" % (m.group(1), right)
    if subject == "英语":
        return "根据句子意思和语法规则判断，正确答案是 %s。" % right
    # ---------- 无锡常识 ----------
    if subject == "无锡":
        return "这是无锡乡土常识，结合本地风土人情可知答案是 %s。" % right
    return "正确答案是 %s。" % right


def add(text, opts, ans, subject, explain=None):
    if text in seen_text:
        return False
    if len(opts) != len(set(opts)):
        return False
    if not (0 <= ans < len(opts)):
        raise ValueError((text, opts, ans))
    seen_text.add(text)
    ex = explain if explain else auto_explain(text, opts, ans, subject)
    all_q.append([text, opts, ans, subject, ex])
    return True


def fmt(x):
    if isinstance(x, (int, float)):
        x = round(float(x), 6)
        if abs(x - round(x)) < 1e-9:
            return str(int(round(x)))
        return ("%.6f" % x).rstrip("0").rstrip(".")
    return str(x)


def fstr(n, d):
    f = Fraction(int(n), int(d))
    return str(f.numerator) if f.denominator == 1 else "%d/%d" % (f.numerator, f.denominator)


def pick3(pool, exclude):
    ws = []
    guard = 0
    while len(ws) < 3 and guard < 500:
        guard += 1
        x = random.choice(pool)
        x = fmt(x) if isinstance(x, (int, float)) else str(x)
        if x != exclude and x not in ws:
            ws.append(x)
    return ws if len(ws) == 3 else None


def addmk(text, corr, wrongs, subject):
    corr = fmt(corr) if isinstance(corr, (int, float)) else str(corr)
    ws = pick3(wrongs, corr)
    if ws is None:
        return
    opts = [corr] + ws
    random.shuffle(opts)
    add(text, opts, opts.index(corr), subject)


# ============================================================
# 数学（苏教版五年级）：小数四则、分数、方程、面积、因数倍数、单位换算、百分数、应用题
# ============================================================

for _ in range(70):
    a = round(random.uniform(0.1, 30), 1)
    b = round(random.uniform(0.1, 30), 1)
    s = round(a + b, 2)
    addmk("%s + %s = ?" % (fmt(a), fmt(b)), fmt(s),
          [round(s + d, 2) for d in (0.1, -0.1, 0.5, -0.5, 1, -1, 0.2, -0.2, 2, -2)], "数学")

for _ in range(70):
    a = round(random.uniform(1, 50), 1)
    b = round(random.uniform(0.1, a - 0.1), 1)
    s = round(a - b, 2)
    addmk("%s - %s = ?" % (fmt(a), fmt(b)), fmt(s),
          [round(s + d, 2) for d in (0.1, -0.1, 0.5, -0.5, 1, -1, 0.2, -0.2, 2, -2)], "数学")

for _ in range(70):
    a = round(random.uniform(0.1, 9.9), 1)
    b = random.randint(2, 9)
    s = round(a * b, 2)
    addmk("%s × %d = ?" % (fmt(a), b), fmt(s),
          [round(s + d, 2) for d in (0.1, -0.1, 1, -1, 0.5, -0.5, a, -a, 2)], "数学")

for _ in range(70):
    b = random.randint(2, 9)
    c = round(random.uniform(0.2, 9.9), 1)
    a = round(b * c, 2)
    addmk("%s ÷ %d = ?" % (fmt(a), b), fmt(c),
          [round(c + d, 2) for d in (0.1, -0.1, 1, -1, 0.5, -0.5, 2, -2)], "数学")

for _ in range(70):
    d = random.randint(3, 12)
    a = random.randint(1, d - 1)
    c = random.randint(1, d - 1)
    addmk("%d/%d + %d/%d = ?（结果化简）" % (a, d, c, d), fstr(a + c, d),
          [fstr(a + c + 1, d), fstr(a + c - 1, d), fstr(a + c + d, d),
           fstr(a + c + 2, d), fstr(a + c - 2, d)], "数学")

for _ in range(70):
    d = random.randint(3, 12)
    a = random.randint(2, d - 1)
    c = random.randint(1, a - 1)
    addmk("%d/%d - %d/%d = ?（结果化简）" % (a, d, c, d), fstr(a - c, d),
          [fstr(a - c + 1, d), fstr(a - c - 1, d), fstr(a - c + d, d),
           fstr(a - c + 2, d), fstr(a - c - 2, d)], "数学")

for _ in range(70):
    k = random.randint(2, 9)
    x = random.randint(1, 20)
    b = random.randint(1, 30)
    c = k * x + b
    addmk("解方程：%dx + %d = %d，x = ?" % (k, b, c), str(x),
          [x + 1, x - 1, x + 2, x - 2, k, x + k], "数学")

for _ in range(60):
    base = random.randint(3, 20)
    h = random.randint(2, 15)
    s = base * h
    addmk("一个平行四边形的底是 %d 厘米，高是 %d 厘米，面积是多少平方厘米？" % (base, h), str(s),
          [s // 2, s * 2, base + h, s + base, s + h], "数学")

for _ in range(60):
    base = random.randint(4, 20)
    h = random.randint(2, 15)
    if (base * h) % 2:
        continue
    s = base * h // 2
    addmk("一个三角形的底是 %d 厘米，高是 %d 厘米，面积是多少平方厘米？" % (base, h), str(s),
          [base * h, s * 2, s + 1, s - 1, base + h], "数学")

for _ in range(60):
    u = random.randint(2, 12)
    d = random.randint(u + 1, 20)
    h = random.randint(2, 12)
    if ((u + d) * h) % 2:
        continue
    s = (u + d) * h // 2
    addmk("一个梯形的上底是 %d 厘米，下底是 %d 厘米，高是 %d 厘米，面积是多少平方厘米？" % (u, d, h),
          str(s), [(u + d) * h, s + 1, s - 1, s // 2, u + d + h], "数学")

for _ in range(60):
    a = random.randint(12, 99)
    b = random.randint(12, 99)
    g = math.gcd(a, b)
    addmk("%d 和 %d 的最大公因数是？" % (a, b), str(g),
          [g + 1, g - 1 if g > 1 else 2, g * 2, g + 2, 1], "数学")

for _ in range(60):
    a = random.randint(2, 20)
    b = random.randint(2, 20)
    l = a * b // math.gcd(a, b)
    addmk("%d 和 %d 的最小公倍数是？" % (a, b), str(l),
          [a * b, l + a, l + b, l // 2 if l > 1 else 1, l + 1], "数学")

for _ in range(40):
    k = random.choice([2, 3, 5])
    corr = k * random.randint(4, 40)
    wrongs = []
    guard = 0
    while len(wrongs) < 3 and guard < 300:
        guard += 1
        n = random.randint(10, 99)
        if n % k != 0 and n != corr and n not in wrongs:
            wrongs.append(n)
    if len(wrongs) == 3:
        opts = [str(corr)] + [str(w) for w in wrongs]
        random.shuffle(opts)
        add("下面哪个数是 %d 的倍数？" % k, opts, opts.index(str(corr)), "数学")

conv_units = [
    ("米", "厘米", 100), ("分米", "厘米", 10), ("千米", "米", 1000),
    ("千克", "克", 1000), ("吨", "千克", 1000),
    ("小时", "分", 60), ("分", "秒", 60),
    ("元", "角", 10), ("角", "分", 10),
    ("平方米", "平方分米", 100), ("平方分米", "平方厘米", 100),
    ("周", "天", 7),
]
for _ in range(80):
    a, b, f = random.choice(conv_units)
    n = random.randint(2, 30)
    addmk("%d %s = ( ) %s？" % (n, a, b), str(n * f),
          [n, n * f // 10, n * f * 10, n * f + f, n + f], "数学")

for _ in range(50):
    base = random.choice([20, 40, 50, 60, 80, 100, 120, 200, 400, 500])
    pct = random.choice([10, 20, 25, 50, 75])
    if (base * pct) % 100:
        continue
    v = base * pct // 100
    addmk("%d 的 %d%% 是多少？" % (base, pct), str(v),
          [v + 1, v - 1, base // pct, base - pct, base * pct], "数学")

for _ in range(50):
    price = random.randint(2, 30)
    n = random.randint(2, 9)
    total = price * n
    addmk("一本书 %d 元，买 %d 本需要多少元？" % (price, n), str(total),
          [price + n, total + price, total - n, total + 1, price + n * 2], "数学")

for _ in range(50):
    v = random.randint(20, 90)
    t = random.randint(2, 8)
    s = v * t
    addmk("一辆汽车每小时行驶 %d 千米，%d 小时行驶多少千米？" % (v, t), str(s),
          [v + t, s + v, s - t, s + 10, v * t + v], "数学")

print("数学题生成:", sum(1 for q in all_q if q[3] == "数学"))

# ============================================================
# 语文（部编版五年级）：古诗、成语、近反义词、文学常识、错别字
# ============================================================

poems = [
    ("床前明月光", "疑是地上霜", "李白", "静夜思"),
    ("举头望明月", "低头思故乡", "李白", "静夜思"),
    ("春眠不觉晓", "处处闻啼鸟", "孟浩然", "春晓"),
    ("夜来风雨声", "花落知多少", "孟浩然", "春晓"),
    ("白日依山尽", "黄河入海流", "王之涣", "登鹳雀楼"),
    ("欲穷千里目", "更上一层楼", "王之涣", "登鹳雀楼"),
    ("锄禾日当午", "汗滴禾下土", "李绅", "悯农"),
    ("谁知盘中餐", "粒粒皆辛苦", "李绅", "悯农"),
    ("离离原上草", "一岁一枯荣", "白居易", "赋得古原草送别"),
    ("野火烧不尽", "春风吹又生", "白居易", "赋得古原草送别"),
    ("两个黄鹂鸣翠柳", "一行白鹭上青天", "杜甫", "绝句"),
    ("窗含西岭千秋雪", "门泊东吴万里船", "杜甫", "绝句"),
    ("好雨知时节", "当春乃发生", "杜甫", "春夜喜雨"),
    ("随风潜入夜", "润物细无声", "杜甫", "春夜喜雨"),
    ("独在异乡为异客", "每逢佳节倍思亲", "王维", "九月九日忆山东兄弟"),
    ("遥知兄弟登高处", "遍插茱萸少一人", "王维", "九月九日忆山东兄弟"),
    ("清明时节雨纷纷", "路上行人欲断魂", "杜牧", "清明"),
    ("借问酒家何处有", "牧童遥指杏花村", "杜牧", "清明"),
    ("停车坐爱枫林晚", "霜叶红于二月花", "杜牧", "山行"),
    ("远上寒山石径斜", "白云生处有人家", "杜牧", "山行"),
    ("日照香炉生紫烟", "遥看瀑布挂前川", "李白", "望庐山瀑布"),
    ("飞流直下三千尺", "疑是银河落九天", "李白", "望庐山瀑布"),
    ("故人西辞黄鹤楼", "烟花三月下扬州", "李白", "黄鹤楼送孟浩然之广陵"),
    ("孤帆远影碧空尽", "唯见长江天际流", "李白", "黄鹤楼送孟浩然之广陵"),
    ("桃花潭水深千尺", "不及汪伦送我情", "李白", "赠汪伦"),
    ("两岸猿声啼不住", "轻舟已过万重山", "李白", "早发白帝城"),
    ("朝辞白帝彩云间", "千里江陵一日还", "李白", "早发白帝城"),
    ("月落乌啼霜满天", "江枫渔火对愁眠", "张继", "枫桥夜泊"),
    ("姑苏城外寒山寺", "夜半钟声到客船", "张继", "枫桥夜泊"),
    ("千山鸟飞绝", "万径人踪灭", "柳宗元", "江雪"),
    ("孤舟蓑笠翁", "独钓寒江雪", "柳宗元", "江雪"),
    ("墙角数枝梅", "凌寒独自开", "王安石", "梅花"),
    ("遥知不是雪", "为有暗香来", "王安石", "梅花"),
    ("爆竹声中一岁除", "春风送暖入屠苏", "王安石", "元日"),
    ("千门万户曈曈日", "总把新桃换旧符", "王安石", "元日"),
    ("横看成岭侧成峰", "远近高低各不同", "苏轼", "题西林壁"),
    ("不识庐山真面目", "只缘身在此山中", "苏轼", "题西林壁"),
    ("水光潋滟晴方好", "山色空蒙雨亦奇", "苏轼", "饮湖上初晴后雨"),
    ("欲把西湖比西子", "淡妆浓抹总相宜", "苏轼", "饮湖上初晴后雨"),
    ("竹外桃花三两枝", "春江水暖鸭先知", "苏轼", "惠崇春江晚景"),
    ("蒌蒿满地芦芽短", "正是河豚欲上时", "苏轼", "惠崇春江晚景"),
    ("山重水复疑无路", "柳暗花明又一村", "陆游", "游山西村"),
    ("莫笑农家腊酒浑", "丰年留客足鸡豚", "陆游", "游山西村"),
    ("死去元知万事空", "但悲不见九州同", "陆游", "示儿"),
    ("王师北定中原日", "家祭无忘告乃翁", "陆游", "示儿"),
    ("三万里河东入海", "五千仞岳上摩天", "陆游", "秋夜将晓出篱门迎凉有感"),
    ("昼出耘田夜绩麻", "村庄儿女各当家", "范成大", "四时田园杂兴"),
    ("童孙未解供耕织", "也傍桑阴学种瓜", "范成大", "四时田园杂兴"),
    ("梅子金黄杏子肥", "麦花雪白菜花稀", "范成大", "四时田园杂兴"),
    ("儿童急走追黄蝶", "飞入菜花无处寻", "杨万里", "宿新市徐公店"),
    ("篱落疏疏一径深", "树头新绿未成阴", "杨万里", "宿新市徐公店"),
    ("接天莲叶无穷碧", "映日荷花别样红", "杨万里", "晓出净慈寺送林子方"),
    ("毕竟西湖六月中", "风光不与四时同", "杨万里", "晓出净慈寺送林子方"),
    ("小荷才露尖尖角", "早有蜻蜓立上头", "杨万里", "小池"),
    ("泉眼无声惜细流", "树阴照水爱晴柔", "杨万里", "小池"),
    ("等闲识得东风面", "万紫千红总是春", "朱熹", "春日"),
    ("胜日寻芳泗水滨", "无边光景一时新", "朱熹", "春日"),
    ("问渠那得清如许", "为有源头活水来", "朱熹", "观书有感"),
    ("半亩方塘一鉴开", "天光云影共徘徊", "朱熹", "观书有感"),
    ("纸上得来终觉浅", "绝知此事要躬行", "陆游", "冬夜读书示子聿"),
    ("千锤万凿出深山", "烈火焚烧若等闲", "于谦", "石灰吟"),
    ("粉骨碎身浑不怕", "要留清白在人间", "于谦", "石灰吟"),
    ("咬定青山不放松", "立根原在破岩中", "郑燮", "竹石"),
    ("千磨万击还坚劲", "任尔东西南北风", "郑燮", "竹石"),
    ("洛阳亲友如相问", "一片冰心在玉壶", "王昌龄", "芙蓉楼送辛渐"),
    ("寒雨连江夜入吴", "平明送客楚山孤", "王昌龄", "芙蓉楼送辛渐"),
    ("但使龙城飞将在", "不教胡马度阴山", "王昌龄", "出塞"),
    ("秦时明月汉时关", "万里长征人未还", "王昌龄", "出塞"),
    ("黄河远上白云间", "一片孤城万仞山", "王之涣", "凉州词"),
    ("羌笛何须怨杨柳", "春风不度玉门关", "王之涣", "凉州词"),
    ("独坐幽篁里", "弹琴复长啸", "王维", "竹里馆"),
    ("空山不见人", "但闻人语响", "王维", "鹿柴"),
    ("红豆生南国", "春来发几枝", "王维", "相思"),
    ("劝君更尽一杯酒", "西出阳关无故人", "王维", "送元二使安西"),
    ("海内存知己", "天涯若比邻", "王勃", "送杜少府之任蜀州"),
]
all_down = [p[1] for p in poems]
all_author = [p[2] for p in poems]
all_title = list(dict.fromkeys(p[3] for p in poems))
for up, down, author, title in poems:
    ws = pick3(all_down, down)
    if ws:
        opts = [down] + ws
        random.shuffle(opts)
        add("“%s”的下一句是？" % up, opts, opts.index(down), "语文")
    ws = pick3(all_author, author)
    if ws:
        opts = [author] + ws
        random.shuffle(opts)
        add("诗句“%s，%s”的作者是？" % (up, down), opts, opts.index(author), "语文")
for title in all_title:
    author = next(p[2] for p in poems if p[3] == title)
    ws = pick3(all_author, author)
    if ws:
        opts = [author] + ws
        random.shuffle(opts)
        add("《%s》的作者是？" % title, opts, opts.index(author), "语文")

idioms = [
    ("一心一意", "心思、意念专一"), ("一丝不苟", "做事认真细致，一点不马虎"),
    ("兴高采烈", "兴致高，精神饱满"), ("眉开眼笑", "形容高兴愉快的样子"),
    ("垂头丧气", "形容因失败而情绪低落"), ("目瞪口呆", "形容因吃惊而发愣"),
    ("聚精会神", "注意力高度集中"), ("全神贯注", "全部精神集中在一点上"),
    ("滥竽充数", "没有本领的人混在行家里充数"), ("画蛇添足", "做多余的事反而不恰当"),
    ("亡羊补牢", "出了问题后想办法补救"), ("守株待兔", "死守经验不知变通"),
    ("掩耳盗铃", "自己欺骗自己"), ("自相矛盾", "言行前后互相抵触"),
    ("刻舟求剑", "拘泥成例不知变通"), ("井底之蛙", "比喻见识狭窄的人"),
    ("杯弓蛇影", "疑神疑鬼妄自惊慌"), ("完璧归赵", "把原物完好地归还本人"),
    ("四面楚歌", "陷入四面受敌的困境"), ("胸有成竹", "做事前已有通盘考虑"),
    ("从容不迫", "镇定沉着不慌不忙"), ("惊天动地", "声音响亮或事业伟大"),
    ("千钧一发", "情况万分危急"), ("络绎不绝", "人马车往来不断"),
    ("应接不暇", "景物繁多来不及观赏"), ("安然无恙", "平安没有受到损伤"),
    ("焕然一新", "出现崭新的面貌"), ("饶有兴趣", "很有兴趣"),
    ("若有所思", "好像在思考着什么"), ("情不自禁", "感情激动得不能控制"),
    ("目不转睛", "注意力集中地盯着看"), ("依依不舍", "舍不得离开"),
    ("迫不及待", "急迫得不能等待"), ("慢条斯理", "说话做事不慌不忙"),
    ("蹑手蹑脚", "走路脚步放得很轻"), ("若无其事", "像没那回事一样，形容沉着"),
    ("狼吞虎咽", "吃东西又猛又急"), ("津津有味", "吃得有味道或谈得有兴趣"),
    ("饥肠辘辘", "肚子饿得咕咕叫，十分饥饿"), ("心安理得", "自认合乎道理心里坦然"),
    ("忐忑不安", "心神极为不安"), ("提心吊胆", "十分担心或害怕"),
    ("心惊肉跳", "担心灾祸临头恐慌不安"), ("恍然大悟", "一下子明白过来"),
    ("茅塞顿开", "思想忽然开窍明白了"), ("大义凛然", "为正义而神态庄严"),
    ("舍己为人", "牺牲自己利益帮助别人"), ("艰苦卓绝", "形容斗争极其艰苦"),
    ("一丝一毫", "形容极少或极小"), ("无微不至", "关怀照顾非常周到"),
]
all_meaning = [m for _, m in idioms]
for idiom, meaning in idioms:
    ws = pick3(all_meaning, meaning)
    if ws:
        opts = [meaning] + ws
        random.shuffle(opts)
        add("成语“%s”的意思是？" % idiom, opts, opts.index(meaning), "语文")

synonyms = [
    ("美丽", "漂亮"), ("高兴", "快乐"), ("立即", "马上"), ("严寒", "寒冷"),
    ("温暖", "暖和"), ("闻名", "著名"), ("研讨", "讨论"), ("必定", "一定"),
    ("特别", "非常"), ("寻找", "寻觅"), ("仿佛", "好像"), ("观赏", "欣赏"),
    ("珍惜", "爱惜"), ("坚强", "顽强"), ("安静", "宁静"), ("鼓励", "鼓舞"),
    ("慎重", "谨慎"), ("依旧", "仍然"), ("霎时", "瞬间"), ("疲倦", "疲劳"),
    ("舒服", "舒适"), ("姿势", "姿态"), ("普通", "平凡"), ("猜想", "猜测"),
    ("枯萎", "干枯"), ("依赖", "依靠"), ("敏捷", "灵敏"), ("慈祥", "和蔼"),
    ("忧郁", "忧愁"), ("自豪", "骄傲"),
]
antonyms = [
    ("高大", "矮小"), ("明亮", "黑暗"), ("喜欢", "讨厌"), ("危险", "安全"),
    ("复杂", "简单"), ("容易", "困难"), ("认真", "马虎"), ("紧张", "放松"),
    ("高兴", "伤心"), ("前进", "后退"), ("节约", "浪费"), ("保护", "破坏"),
    ("宽阔", "狭窄"), ("深厚", "浅薄"), ("沉重", "轻松"), ("迅速", "缓慢"),
    ("开始", "结束"), ("炎热", "寒冷"), ("光滑", "粗糙"), ("诚实", "虚伪"),
    ("勤奋", "懒惰"), ("胜利", "失败"), ("增加", "减少"), ("清楚", "模糊"),
    ("新鲜", "陈旧"), ("美丽", "丑陋"), ("聚集", "分散"), ("承认", "否认"),
    ("慷慨", "吝啬"), ("浪费", "节约"),
]
syn_pool = [b for _, b in synonyms] + [b for _, b in antonyms]
ant_pool = [b for _, b in antonyms] + [b for _, b in synonyms]
for a, b in synonyms:
    ws = pick3(syn_pool, b)
    if ws:
        opts = [b] + ws
        random.shuffle(opts)
        add("“%s”的近义词是？" % a, opts, opts.index(b), "语文")
for a, b in antonyms:
    if a in ("rise", "fall"):
        continue
    ws = pick3(ant_pool, b)
    if ws:
        opts = [b] + ws
        random.shuffle(opts)
        add("“%s”的反义词是？" % a, opts, opts.index(b), "语文")

lit = [
    (["吴承恩", "罗贯中", "施耐庵", "曹雪芹"], 0, "《西游记》的作者是？"),
    (["施耐庵", "吴承恩", "罗贯中", "曹雪芹"], 0, "《水浒传》的作者是？"),
    (["罗贯中", "施耐庵", "吴承恩", "曹雪芹"], 0, "《三国演义》的作者是？"),
    (["曹雪芹", "吴承恩", "罗贯中", "施耐庵"], 0, "《红楼梦》的作者是？"),
    (["李白", "杜甫", "白居易", "王维"], 0, "被称为“诗仙”的诗人是？"),
    (["杜甫", "李白", "白居易", "王维"], 0, "被称为“诗圣”的诗人是？"),
    (["白居易", "李白", "杜甫", "王维"], 0, "被称为“诗魔”的诗人是？"),
    (["青莲居士", "东坡居士", "少陵野老", "易安居士"], 0, "李白的号是？"),
    (["东坡居士", "青莲居士", "少陵野老", "易安居士"], 0, "苏轼的号是？"),
    (["西游记", "水浒传", "三国演义", "红楼梦"], 0, "孙悟空是哪部名著里的人物？"),
    (["水浒传", "西游记", "三国演义", "红楼梦"], 0, "武松是哪部名著里的人物？"),
    (["三国演义", "西游记", "水浒传", "红楼梦"], 0, "诸葛亮是哪部名著里的人物？"),
    (["红楼梦", "西游记", "水浒传", "三国演义"], 0, "林黛玉是哪部名著里的人物？"),
    (["诸葛亮", "周瑜", "鲁肃", "曹操"], 0, "“草船借箭”的主人公是？"),
    (["孙悟空", "猪八戒", "沙僧", "唐僧"], 0, "“大闹天宫”的主人公是？"),
    (["鲁迅", "老舍", "巴金", "茅盾"], 0, "《少年闰土》的作者是？"),
    (["周树人", "周作人", "鲁迅", "沈雁冰"], 0, "鲁迅的原名是？"),
    (["《繁星》", "《家》", "《骆驼祥子》", "《子夜》"], 0, "下面哪部作品是冰心的？"),
    (["安徒生", "格林兄弟", "叶圣陶", "王尔德"], 0, "《卖火柴的小女孩》的作者是？"),
    (["丹麦", "德国", "英国", "法国"], 0, "安徒生是哪国人？"),
    (["列夫·托尔斯泰", "法布尔", "高尔基", "雨果"], 0, "《穷人》的作者是？"),
    (["法布尔", "托尔斯泰", "达尔文", "巴金"], 0, "《昆虫记》的作者是？"),
    (["曹文轩", "杨红樱", "郑渊洁", "秦文君"], 0, "《草房子》的作者是？"),
    (["林海音", "冰心", "萧红", "丁玲"], 0, "《城南旧事》的作者是？"),
    (["泰山", "华山", "衡山", "嵩山"], 0, "五岳中的“东岳”是？"),
    (["华山", "泰山", "恒山", "嵩山"], 0, "五岳中的“西岳”是？"),
    (["衡山", "泰山", "华山", "恒山"], 0, "五岳中的“南岳”是？"),
    (["恒山", "泰山", "华山", "嵩山"], 0, "五岳中的“北岳”是？"),
    (["嵩山", "泰山", "华山", "衡山"], 0, "五岳中的“中岳”是？"),
    (["地动仪", "指南针", "造纸术", "火药"], 0, "下面哪项不属于四大发明？"),
    (["笔墨纸砚", "琴棋书画", "梅兰竹菊", "诗词歌赋"], 0, "“文房四宝”指的是？"),
    (["松竹梅", "梅兰竹菊", "桃李杏", "兰菊莲"], 0, "“岁寒三友”指的是？"),
    (["松", "兰", "竹", "菊"], 0, "下面哪项不属于“花中四君子”？"),
    (["孔子", "老子", "庄子", "孟子"], 0, "《论语》记录的是哪位思想家的言行？"),
    (["《论语》", "《孟子》", "《老子》", "《庄子》"], 0, "“敏而好学，不耻下问”出自哪部经典？"),
    (["《论语》", "《孟子》", "《老子》", "《庄子》"], 0, "“三人行，必有我师焉”出自哪部经典？"),
    (["《诗经》", "《楚辞》", "《论语》", "《山海经》"], 0, "我国第一部诗歌总集是？"),
    (["屈原", "李白", "杜甫", "苏轼"], 0, "《离骚》的作者是？"),
    (["苏轼", "辛弃疾", "陆游", "李清照"], 0, "“但愿人长久，千里共婵娟”的作者是？"),
    (["施耐庵", "罗贯中", "吴承恩", "曹雪芹"], 0, "“倒拔垂杨柳”出自哪位作者的作品？"),
]
for opts, ans, text in lit:
    add(text, opts, ans, "语文")

typos = [
    ("金壁辉煌", "金碧辉煌"), ("迫不急待", "迫不及待"), ("阴谋鬼计", "阴谋诡计"),
    ("再接再励", "再接再厉"), ("专心至志", "专心致志"), ("甘败下风", "甘拜下风"),
    ("一愁莫展", "一筹莫展"), ("穿流不息", "川流不息"), ("直接了当", "直截了当"),
    ("谈笑风声", "谈笑风生"), ("委屈求全", "委曲求全"), ("一诺千斤", "一诺千金"),
    ("走头无路", "走投无路"), ("世外桃园", "世外桃源"), ("天翻地复", "天翻地覆"),
    ("滥芋充数", "滥竽充数"), ("变本加利", "变本加厉"), ("按步就班", "按部就班"),
    ("不容质疑", "不容置疑"), ("默默无蚊", "默默无闻"), ("随心所浴", "随心所欲"),
]
wrong_forms = [w for w, _ in typos]
for i, (_, right) in enumerate(typos):
    ws = pick3(wrong_forms, right)
    if ws:
        opts = [right] + ws
        random.shuffle(opts)
        add("下列词语书写完全正确的一项是（第%d组）？" % (i + 1), opts, opts.index(right), "语文")

print("语文题生成:", sum(1 for q in all_q if q[3] == "语文"))

# ============================================================
# 英语（译林版五年级）：词汇英汉互译 + 基础语法句型
# ============================================================

words = [
    ("cat", "猫"), ("dog", "狗"), ("bird", "鸟"), ("fish", "鱼"), ("rabbit", "兔子"),
    ("monkey", "猴子"), ("tiger", "老虎"), ("lion", "狮子"), ("elephant", "大象"),
    ("panda", "熊猫"), ("bear", "熊"), ("cow", "奶牛"), ("pig", "猪"), ("duck", "鸭子"),
    ("hen", "母鸡"), ("horse", "马"), ("sheep", "绵羊"), ("mouse", "老鼠"),
    ("snake", "蛇"), ("frog", "青蛙"),
    ("rice", "米饭"), ("noodles", "面条"), ("bread", "面包"), ("milk", "牛奶"),
    ("egg", "鸡蛋"), ("meat", "肉"), ("vegetable", "蔬菜"), ("potato", "土豆"),
    ("tomato", "西红柿"), ("apple", "苹果"), ("banana", "香蕉"), ("orange", "橙子"),
    ("grape", "葡萄"), ("pear", "梨"), ("peach", "桃子"), ("watermelon", "西瓜"),
    ("cake", "蛋糕"), ("hamburger", "汉堡包"), ("sandwich", "三明治"),
    ("ice cream", "冰淇淋"), ("chocolate", "巧克力"), ("candy", "糖果"),
    ("water", "水"), ("juice", "果汁"), ("tea", "茶"),
    ("red", "红色"), ("blue", "蓝色"), ("yellow", "黄色"), ("green", "绿色"),
    ("black", "黑色"), ("white", "白色"), ("purple", "紫色"), ("pink", "粉色"),
    ("brown", "棕色"),
    ("head", "头"), ("face", "脸"), ("eye", "眼睛"), ("ear", "耳朵"), ("nose", "鼻子"),
    ("mouth", "嘴"), ("hand", "手"), ("foot", "脚"), ("arm", "胳膊"), ("leg", "腿"),
    ("hair", "头发"), ("tooth", "牙齿"),
    ("book", "书"), ("pen", "钢笔"), ("pencil", "铅笔"), ("ruler", "尺子"),
    ("eraser", "橡皮"), ("bag", "书包"), ("desk", "书桌"), ("chair", "椅子"),
    ("paper", "纸"), ("crayon", "蜡笔"), ("classroom", "教室"), ("blackboard", "黑板"),
    ("shirt", "衬衫"), ("coat", "外套"), ("jacket", "夹克"), ("sweater", "毛衣"),
    ("dress", "连衣裙"), ("skirt", "裙子"), ("trousers", "裤子"), ("shoe", "鞋"),
    ("sock", "袜子"), ("hat", "帽子"),
    ("sunny", "晴朗的"), ("rainy", "下雨的"), ("cloudy", "多云的"), ("windy", "有风的"),
    ("snowy", "下雪的"), ("warm", "暖和的"), ("hot", "炎热的"), ("cool", "凉爽的"),
    ("cold", "寒冷的"), ("weather", "天气"),
    ("Monday", "星期一"), ("Tuesday", "星期二"), ("Wednesday", "星期三"),
    ("Thursday", "星期四"), ("Friday", "星期五"), ("Saturday", "星期六"),
    ("Sunday", "星期日"), ("week", "星期"), ("weekend", "周末"),
    ("January", "一月"), ("February", "二月"), ("March", "三月"), ("April", "四月"),
    ("May", "五月"), ("June", "六月"), ("July", "七月"), ("August", "八月"),
    ("September", "九月"), ("October", "十月"), ("November", "十一月"),
    ("December", "十二月"),
    ("Chinese", "语文"), ("English", "英语"), ("Maths", "数学"), ("music", "音乐"),
    ("art", "美术"), ("science", "科学"), ("computer", "计算机"), ("lesson", "课"),
    ("run", "跑步"), ("jump", "跳"), ("swim", "游泳"), ("football", "足球"),
    ("basketball", "篮球"), ("volleyball", "排球"), ("table tennis", "乒乓球"),
    ("ride", "骑"), ("skate", "滑冰"), ("ski", "滑雪"),
    ("school", "学校"), ("home", "家"), ("park", "公园"), ("zoo", "动物园"),
    ("library", "图书馆"), ("playground", "操场"), ("hospital", "医院"),
    ("shop", "商店"), ("supermarket", "超市"), ("restaurant", "餐馆"),
    ("cinema", "电影院"), ("farm", "农场"),
    ("bus", "公共汽车"), ("car", "小汽车"), ("bike", "自行车"), ("train", "火车"),
    ("plane", "飞机"), ("ship", "轮船"), ("subway", "地铁"), ("taxi", "出租车"),
    ("eat", "吃"), ("drink", "喝"), ("sleep", "睡觉"), ("read", "读"), ("write", "写"),
    ("sing", "唱歌"), ("dance", "跳舞"), ("draw", "画"), ("watch", "观看"),
    ("listen", "听"), ("speak", "说"), ("learn", "学习"), ("teach", "教"),
    ("help", "帮助"), ("work", "工作"), ("walk", "走路"), ("come", "来"), ("go", "去"),
    ("make", "制作"), ("buy", "买"),
    ("big", "大的"), ("small", "小的"), ("long", "长的"), ("short", "短的"),
    ("tall", "高的"), ("thin", "瘦的"), ("happy", "高兴的"), ("sad", "伤心的"),
    ("young", "年轻的"), ("old", "年老的"), ("new", "新的"), ("beautiful", "美丽的"),
    ("clever", "聪明的"), ("kind", "友善的"), ("busy", "忙碌的"), ("easy", "容易的"),
    ("difficult", "困难的"), ("interesting", "有趣的"),
    ("friend", "朋友"), ("father", "父亲"), ("mother", "母亲"), ("brother", "兄弟"),
    ("sister", "姐妹"), ("grandpa", "爷爷"), ("grandma", "奶奶"), ("uncle", "叔叔"),
    ("aunt", "阿姨"), ("cousin", "堂兄弟姐妹"),
    ("teacher", "老师"), ("student", "学生"), ("doctor", "医生"), ("nurse", "护士"),
    ("driver", "司机"), ("farmer", "农民"), ("worker", "工人"), ("policeman", "警察"),
    ("today", "今天"), ("tomorrow", "明天"), ("yesterday", "昨天"), ("morning", "早上"),
    ("afternoon", "下午"), ("evening", "傍晚"), ("night", "夜晚"), ("time", "时间"),
]
zh_pool = [z for _, z in words]
en_pool = [e for e, _ in words]
for en, zh in words:
    ws = pick3(zh_pool, zh)
    if ws:
        opts = [zh] + ws
        random.shuffle(opts)
        add("“%s”的中文意思是？" % en, opts, opts.index(zh), "英语")
    ws = pick3(en_pool, en)
    if ws:
        opts = [en] + ws
        random.shuffle(opts)
        add("“%s”对应的英文单词是？" % zh, opts, opts.index(en), "英语")

grammar = [
    (["am", "is", "are", "be"], 0, "I ___ a student."),
    (["is", "am", "are", "be"], 0, "He ___ my friend."),
    (["are", "is", "am", "be"], 0, "We ___ happy."),
    (["are", "is", "am", "be"], 0, "They ___ playing football."),
    (["is", "are", "am", "be"], 0, "There ___ a book on the desk."),
    (["are", "is", "am", "be"], 0, "There ___ two apples in the bag."),
    (["is", "are", "am", "be"], 0, "There ___ some milk in the glass."),
    (["playing", "play", "plays", "played"], 0, "I like ___ football."),
    (["listening", "listen", "listens", "listened"], 0, "She likes ___ to music."),
    (["is running", "runs", "run", "ran"], 0, "Look! The boy ___."),
    (["goes", "go", "going", "went"], 0, "He ___ to school every day."),
    (["watches", "watch", "watching", "watched"], 0, "She ___ TV in the evening."),
    (["works", "work", "working", "worked"], 0, "My father ___ in a hospital."),
    (["don't", "doesn't", "not", "no"], 0, "I ___ like fish."),
    (["doesn't", "don't", "not", "no"], 0, "He ___ like apples."),
    (["Do", "Does", "Is", "Are"], 0, "___ you like bananas?"),
    (["Does", "Do", "Is", "Are"], 0, "___ he like bananas?"),
    (["are", "is", "am", "do"], 0, "What ___ you doing?"),
    (["are", "is", "am", "do"], 0, "Where ___ you from?"),
    (["old", "much", "many", "long"], 0, "How ___ are you?"),
    (["What", "Where", "Who", "How"], 0, "___ is your name?"),
    (["What", "Where", "Who", "How"], 0, "___ is the weather like today?"),
    (["by", "on", "in", "at"], 0, "I go to school ___ bus."),
    (["on", "in", "under", "at"], 0, "The book is ___ the desk."),
    (["under", "on", "in", "at"], 0, "The cat is ___ the chair."),
    (["at", "on", "in", "to"], 0, "I get up ___ six o'clock."),
    (["on", "at", "in", "to"], 0, "We have English ___ Monday."),
    (["an", "a", "the", "/"], 0, "I have ___ apple."),
    (["a", "an", "the", "/"], 0, "He is ___ teacher."),
    (["an", "a", "the", "/"], 0, "This is ___ orange."),
    (["an", "a", "the", "/"], 0, "She is ___ English teacher."),
    (["swim", "swims", "swimming", "swam"], 0, "I can ___."),
    (["dance", "dances", "dancing", "danced"], 0, "Can you ___?"),
    (["play", "plays", "playing", "played"], 0, "Let's ___ football."),
    (["taller", "tall", "tallest", "more tall"], 0, "He is ___ than me."),
    (["books", "book", "bookes", "book's"], 0, "I have three ___."),
    (["children", "childs", "child", "childrens"], 0, "There are many ___ in the park."),
    (["feet", "foots", "foot", "feet's"], 0, "My ___ are big."),
    (["go", "goes", "going", "went"], 0, "I ___ to school by bike."),
    (["like", "likes", "liking", "liked"], 0, "They ___ apples very much."),
]
for opts, ans, text in grammar:
    add(text, opts, ans, "英语")

print("英语题生成:", sum(1 for q in all_q if q[3] == "英语"))

# ============================================================
# 无锡乡土常识（五年级课外拓展）
# ============================================================

wuxi = [
    (["太湖", "洪泽湖", "洞庭湖", "鄱阳湖"], 0, "无锡最著名的淡水湖是？"),
    (["惠山泥人", "苏绣", "宜兴紫砂", "南京云锦"], 0, "无锡的传统泥塑工艺品是？"),
    (["梅花", "杜鹃花", "桂花", "荷花"], 0, "无锡的市花是？"),
    (["经过", "不经过"], 0, "京杭大运河是否经过无锡？"),
    (["灵山大佛", "寒山寺", "虎丘", "拙政园"], 0, "位于无锡太湖之滨的佛教圣地是？"),
    (["鼋头渚", "蠡园", "梅园", "锡惠公园"], 0, "无锡最著名的赏樱胜地是？"),
    (["《二泉映月》", "《高山流水》", "《十面埋伏》", "《春江花月夜》"], 0, "民间音乐家阿炳的代表作是？"),
    (["华彦钧", "华罗庚", "徐霞客", "顾宪成"], 0, "阿炳的原名是？"),
    (["三凤桥", "稻香村", "全聚德", "狗不理"], 0, "无锡最有名的酱排骨老字号是？"),
    (["水蜜桃", "苹果", "梨", "葡萄"], 0, "无锡阳山以盛产什么水果闻名？"),
    (["白鹅", "白鱼", "白虾", "银鱼"], 0, "下面哪一项不属于“太湖三白”？"),
    (["江苏省", "浙江省", "安徽省", "山东省"], 0, "无锡属于哪个省？"),
    (["南部", "北部", "西北部", "东北部"], 0, "无锡位于江苏省的什么方位？"),
    (["江阴市", "昆山市", "常熟市", "张家港市"], 0, "下面哪个城市是无锡下辖的县级市？"),
    (["紫砂壶", "惠山泥人", "苏绣", "云锦"], 0, "宜兴以什么工艺品最负盛名？"),
    (["顾宪成", "王阳明", "朱熹", "顾炎武"], 0, "明代东林书院与哪位思想家有关？"),
    (["苏B", "苏A", "苏C", "苏D"], 0, "无锡汽车牌照以什么开头？"),
    (["0510", "021", "025", "0571"], 0, "无锡的电话区号是？"),
    (["长江三角洲", "珠江三角洲", "黄河三角洲", "成都平原"], 0, "无锡位于哪个三角洲？"),
    (["天下第二泉", "天下第一泉", "天下第三泉", "江南第一泉"], 0, "惠山泉被誉为什么？"),
    (["锡惠公园", "蠡园", "梅园", "鼋头渚"], 0, "“天下第二泉”位于无锡哪个景区？"),
    (["惠山泉", "虎跑泉", "趵突泉", "中泠泉"], 0, "《二泉映月》的创作与哪口泉有关？"),
    (["三国城", "水浒城", "唐城", "明清宫苑"], 0, "无锡影视基地中因拍摄《三国演义》闻名的是？"),
    (["《水浒传》", "《三国演义》", "《西游记》", "《红楼梦》"], 0, "无锡的“水浒城”是为拍摄哪部电视剧而建？"),
    (["马山", "惠山", "鼋头渚", "南长街"], 0, "无锡的拈花湾位于哪里？"),
    (["范蠡", "越王勾践", "项羽", "刘邦"], 0, "无锡的蠡园名字来源于哪位历史人物？"),
    (["西施", "王昭君", "貂蝉", "杨贵妃"], 0, "传说中范蠡和哪位美女曾在蠡园一带泛舟？"),
    (["梅花", "桃花", "荷花", "菊花"], 0, "无锡的梅园以什么花闻名？"),
    (["地方戏曲", "相声", "评书", "杂技"], 0, "锡剧属于哪一类艺术形式？"),
    (["吴语", "粤语", "闽南语", "客家话"], 0, "无锡话属于哪种方言？"),
    (["鼋头渚", "拙政园", "西湖", "黄山"], 0, "下面哪个景点位于无锡？"),
    (["历史文化街区", "工业园区", "大学城", "机场"], 0, "无锡的南长街是著名的什么？"),
    (["事事关心", "声声入耳", "个个皆知", "处处留心"], 0, "“家事国事天下事”的下一句是？"),
    (["声声入耳", "事事关心", "书声琅琅", "朗朗上口"], 0, "“风声雨声读书声”的下一句是？"),
    (["太湖", "阳澄湖", "洪泽湖", "巢湖"], 0, "无锡的鼋头渚位于哪片水域边？"),
    (["88 米", "66 米", "100 米", "108 米"], 0, "无锡灵山大佛通高约多少米？"),
    (["汤汁鲜美", "外酥里嫩", "又香又辣", "甜而不腻"], 0, "无锡小笼馒头的皮薄特点是？"),
    (["甜", "辣", "咸", "酸"], 0, "无锡菜的口味一般偏什么？"),
    (["酱排骨", "小笼包", "水蜜桃", "惠山泥人"], 0, "无锡的“三凤桥”以什么闻名？"),
    (["溶洞", "瀑布", "湖泊", "沙滩"], 0, "宜兴的善卷洞属于什么景观？"),
    (["太湖", "西湖", "洞庭湖", "青海湖"], 0, "无锡被称为“太湖明珠”，是靠近哪个湖？"),
    (["鱼和稻米", "鱼和小麦", "鱼和玉米", "鱼和棉花"], 0, "“鱼米之乡”中的“鱼米”指的是？"),
    (["无锡", "苏州", "上海", "南京"], 0, "《围城》的作者钱钟书是哪里人？"),
    (["无锡", "杭州", "北京", "广州"], 0, "钱钟书出生于下面哪个城市？"),
    (["江阴", "宜兴", "锡山", "惠山"], 0, "徐霞客是无锡哪个地方人？"),
    (["徐霞客", "郦道元", "沈括", "宋应星"], 0, "《徐霞客游记》的作者是？"),
    (["商业步行街", "寺庙景区", "大学校区", "火车站"], 0, "无锡的崇安寺一带是著名的什么？"),
    (["祠堂群", "石窟", "瀑布", "海滨"], 0, "无锡的惠山古镇以什么闻名？"),
    (["春季", "夏季", "秋季", "冬季"], 0, "鼋头渚在哪个季节赏樱最盛？"),
    (["无锡这座城市", "太湖里的小岛", "一颗珍珠", "一座高山"], 0, "“太湖明珠”常用来美称什么？"),
]
for opts, ans, text in wuxi:
    add(text, opts, ans, "无锡")

print("总题量:", len(all_q))
for subj in ("数学", "语文", "英语", "无锡"):
    print("  %s: %d" % (subj, sum(1 for q in all_q if q[3] == subj)))

# 统一打乱每题选项顺序，避免答案总落在同一个位置
for q in all_q:
    opts = list(q[1])
    right = opts[q[2]]
    random.shuffle(opts)
    q[1] = opts
    q[2] = opts.index(right)

# 按科目配额抽取 1000 题
target = {"数学": 350, "语文": 300, "英语": 300, "无锡": 50}
by_subject = defaultdict(list)
for q in all_q:
    by_subject[q[3]].append(q)
final = []
for subj, need in target.items():
    pool = by_subject[subj]
    if len(pool) < need:
        raise SystemExit("题目不足：%s 只有 %d 题，需要 %d 题" % (subj, len(pool), need))
    random.shuffle(pool)
    final.extend(pool[:need])
random.shuffle(final)
assert len(final) == 1000, len(final)


def java_escape(s):
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n")


lines = []
lines.append("package com.ts.launcher;")
lines.append("")
lines.append("/** 五年级课内题库 - 数学/语文/英语/无锡常识，共 1000 题（含解题思路） */")
lines.append("public final class Questions {")
lines.append("    public static final class Q {")
lines.append("        public final String text; public final String[] opts; public final int answer; public final String subject; public final String explain;")
lines.append("        Q(String t, String[] o, int a, String s, String e){ text=t; opts=o; answer=a; subject=s; explain=e; }")
lines.append("    }")
lines.append("    public static final Q[] ALL = new Q[]{")
for text, opts, ans, subj, ex in final:
    opts_java = ", ".join('"%s"' % java_escape(o) for o in opts)
    lines.append('        new Q("%s", new String[]{%s}, %d, "%s", "%s"),'
                 % (java_escape(text), opts_java, ans, java_escape(subj), java_escape(ex)))
lines.append("    };")
lines.append("}")
out = "\n".join(lines)
with open(r"D:\android-build\kidslock\src\com\ts\launcher\Questions.java", "w", encoding="utf-8") as f:
    f.write(out)
print("已生成 Questions.java，共 %d 题" % len(final))
print("最终分布:", dict((s, sum(1 for q in final if q[3] == s)) for s in target))
