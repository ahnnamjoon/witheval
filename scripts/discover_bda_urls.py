import re
import urllib.request

def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return urllib.request.urlopen(req, timeout=25).read().decode("utf-8", "replace")

h = fetch("https://datalab.visitkorea.or.kr/datalab/portal/bda/getByLocgoCnsmAmt.do")
seen = set()
for m in re.finditer(r"goUrl\('(/datalab/portal/bda/[^']+)'", h):
    u = m.group(1)
    if u not in seen:
        seen.add(u)
# context: link text after each goUrl in depth2/3
for m in re.finditer(
    r"goUrl\('(/datalab/portal/bda/[^']+)','[^']*','[^']*'\)\">([^<]+)</a>", h
):
    print(m.group(1), "->", m.group(2).strip())

h2 = fetch("https://datalab.visitkorea.or.kr/datalab/portal/ts/getDomTourExmn.do")
for m in re.finditer(
    r"goUrl\('(/datalab/portal/ts/[^']+)','[^']*','[^']*'\)\">([^<]+)</a>", h2
):
    print(m.group(1), "->", m.group(2).strip())

# stats / library
for m in re.finditer(
    r"goUrl\('(/datalab/portal/[^']+)','[^']*','[^']*'\)\">([^<]*발간[^<]*)</a>", h2[:200000]
):
    print(m.group(1), "->", m.group(2).strip())