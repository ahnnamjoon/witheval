"""Cross-check DatalabOfficialPriorityMenus labels against live portal GNB HTML."""
import re
import urllib.request

PAGES = {
    "bigdata_telecom": "https://datalab.visitkorea.or.kr/datalab/portal/bda/getByLocgoVisitor.do",
    "bigdata_card": "https://datalab.visitkorea.or.kr/datalab/portal/bda/getByLocgoCnsmAmt.do",
    "domestic_survey": "https://datalab.visitkorea.or.kr/datalab/portal/ts/getDomTourExmn.do",
    "lodge_theme": "https://datalab.visitkorea.or.kr/datalab/portal/bzm/getLodgeStatus.do",
    "regional": "https://datalab.visitkorea.or.kr/datalab/portal/loc/getAreaDataForm.do",
    "lodging_license": "https://datalab.visitkorea.or.kr/datalab/portal/bzm/getBzmanLodgForm.do",
}

CHECKS = [
    ("빅데이터|이동통신|지역별 방문자수", ["bigdata_telecom"], ["빅데이터", "이동통신", "지역별 방문자수"]),
    ("빅데이터|신용카드|지역별 관광지출", ["bigdata_card"], ["빅데이터", "신용카드", "지역별 관광지출액", "지역별 관광 지출액"]),
    ("여행실태|국민여행", ["domestic_survey"], ["여행실태조사", "국민여행조사"]),
    ("테마별|숙박여행 현황", ["lodge_theme"], ["테마별 분석", "숙박여행 현황"]),
    ("지역별|숙박/체류", ["regional"], ["지역별 분석", "숙박/체류시간"]),
    ("관광산업|숙박업종별", ["lodging_license"], ["관광산업 분석", "숙박업종별 세부현황"]),
]

def fetch(key):
    url = PAGES[key]
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return urllib.request.urlopen(req, timeout=25).read().decode("utf-8", "replace")

html_cache = {}
for k in PAGES:
    try:
        html_cache[k] = fetch(k)
        print(f"OK fetch {k} len={len(html_cache[k])}")
    except Exception as e:
        print(f"FAIL fetch {k}: {e}")
        html_cache[k] = ""

print("\n--- label presence in GNB/link text ---")
for name, keys, labels in CHECKS:
  combined = "\n".join(html_cache.get(k, "") for k in keys)
  parts = []
  for lab in labels:
    parts.append(f"{lab}={'Y' if lab in combined else 'N'}")
  print(f"{name}: {', '.join(parts)}")