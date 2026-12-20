# WithEVAL

한국관광데이터랩 [`datalab.visitkorea.or.kr`](https://datalab.visitkorea.or.kr) 로그인 후 **AI 검색** 챗봇에 대한 자동 질의·응답 수집(Playwright) 및 **LLM-as-Judge** 평가 도구입니다.

## 요구 사항

- JDK 17+
- Maven 3.9+ (또는 Gradle)
- Docker (PostgreSQL 컨테이너)

## 환경 변수

프로젝트 루트의 **`.env`** 파일에 넣으면 기동 시 자동 로드됩니다 (`spring-dotenv`).  
처음이면 `.env.example`을 복사해 값을 채우세요.  
`#` 주석 줄은 파서 오류가 날 수 있어 **`KEY=값` 형식만** 두는 것을 권장합니다.

| 변수 | 설명 |
|------|------|
| `DATALAB_USERNAME` | 데이터랩 로그인 ID |
| `DATALAB_PASSWORD` | 데이터랩 로그인 비밀번호 |
| `OPENAI_API_KEY` | Judge용 OpenAI API 키 |
| `OPENAI_JUDGE_MODEL` | (선택) 기본 `gpt-4o-mini` |
| `OPENAI_BASE_URL` | (선택) OpenAI API 베이스 URL |
| `SERVER_PORT` | (선택) 기본 `8080` |
| `POSTGRES_HOST` | (선택) 기본 `localhost` |
| `POSTGRES_PORT` | (선택) 기본 `5432` |
| `POSTGRES_DB` | (선택) 기본 `witheval` |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | (선택) 기본 `witheval` |

미설정 시: 수집은 **MOCK 응답**, Judge는 **규칙 기반 폴백**으로 동작합니다.

## PostgreSQL (Docker)

로컬 이미지 `postgres:16-alpine` 기준:

```bash
cd d:\workspace\withEval
docker compose up -d
docker compose ps
```

DB 중지: `docker compose down` (볼륨 유지) / 삭제: `docker compose down -v`

## 실행

```bash
cd d:\workspace\withEval
docker compose up -d
mvn spring-boot:run
```

### 자동 시작 스크립트 (Windows)

포트(기본 8080, `.env`의 `SERVER_PORT`)를 확인해 **이미 WithEVAL이 떠 있으면 건너뛰고**, 아니면 Postgres + `mvn spring-boot:run` 을 실행합니다.

```powershell
.\scripts\start-witheval.ps1
```

새 PowerShell 창에서 로그를 보려면:

```powershell
.\scripts\start-witheval.ps1 -NewWindow
```

다른 프로세스가 포트를 점유 중이면 종료 후 기동:

```powershell
.\scripts\start-witheval.ps1 -Force
```

더블클릭: `scripts\start-witheval.bat`  
종료만: `.\scripts\stop-witheval.ps1`

브라우저: http://localhost:8080

Playwright Chromium 설치(실제 UI 자동화 시):

```bash
gradle run --args="install chromium"
```

또는 Playwright CLI로 Chromium 설치 후, `application.yml`의 **셀렉터**를 실제 AI 검색 팝업 DOM에 맞게 조정하세요.

## 평가 항목 (기본)

- 답변속도, 답변적정성, 메뉴·데이터셋 안내, 다운로드 의도 이해
- 개인정보 차단, 가드레일, 환각/근거, 완전성, 톤

## 다음 단계 제안

1. 실제 AI 검색 팝업 DOM 셀렉터 확정
2. 메뉴/대시보드 메타데이터 크롤 또는 수동 카탈로그 → Judge 근거 강화
3. 평가 Run 비동기(작업 큐) 및 리포트 ZIP