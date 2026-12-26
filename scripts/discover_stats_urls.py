import re
import urllib.request

def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return urllib.request.urlopen(req, timeout=25).read().decode("utf-8", "replace")

for start_url in [
    "https://datalab.visitkorea.or.kr/datalab/portal/ts/getEntcnyFrgnCust2Form.do",
    "https://datalab.visitkorea.or.kr/datalab/portal/ts/getDomTourExmn.do",
]:
    h = fetch(start_url)
    print("===", start_url.split("/")[-1])
    for m in re.finditer(
        r"goUrl\('([^']+)','[^']*','[^']*'\)\">([^<]+)</a>", h
    ):
        t = m.group(2).strip()
        if any(k in t for k in ("발간", "한국관광통계", "국제회의", "MICE", "여행실태", "관광통계")):
            print(m.group(1), "->", t)