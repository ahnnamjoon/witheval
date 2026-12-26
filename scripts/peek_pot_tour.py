import re
import urllib.request

h = urllib.request.urlopen(
    urllib.request.Request(
        "https://datalab.visitkorea.or.kr/datalab/portal/ts/getPotTourExmn.do",
        headers={"User-Agent": "Mozilla/5.0"},
    ),
    timeout=25,
).read().decode("utf-8", "replace")
for m in re.finditer(r"goUrl\('([^']+)','[^']*','[^']*'\)\">([^<]+)</a>", h):
    t = m.group(2).strip()
    if any(k in t for k in ("잠재", "여행", "발간", "관광통계", "외래")):
        print(t)
print("잠재 방한여행객 조사", "잠재 방한여행객 조사" in h)