# 집핀 (ZIPPIN) — 내 돈으로 꽂는 내 집 핀

내 현금·연봉(DSR/DTI/LTV · 신생아 특례대출) + N년 후 저축 시뮬레이션을 기반으로, **지금 또는 몇 년 뒤 살 수 있는 최고의 아파트 TOP 10**을 카카오맵 위에 역산·추천해 주는 풀스택 부동산 분석 플랫폼입니다.

- **프론트엔드 (Vercel)**: https://housevalue.vercel.app
- **백엔드 (Render)**: https://housevalue-mhn4.onrender.com
- **버전별 변경 이력**: [CHANGELOG.md](./CHANGELOG.md) *(v1.0 → v4.0 고도화 과정 및 정확도 개선 수치)*

---

## 종합 평가에 사용하는 데이터 소스 (총 10종)

| 구분 | 데이터 / OpenAPI | 활용 목적 |
| :--- | :--- | :--- |
| **실거래가** | 국토교통부 아파트 매매 실거래가 API | 최근 90일(우선)·180일 실거래 시세, 5년 전고점 대비 하락률, 6개월 거래 회전율 |
| **전월세** | 국토교통부 아파트 전월세 실거래가 API | 최근 전세 평균가 및 전세가율(하락 방어력) 산출 |
| **분양권** | 국토교통부 아파트 분양권전매 실거래가 API | 신축 분양권 실거래 시세 반영 |
| **단지 스펙** | 국토교통부 공동주택 단지목록 · 기본/상세정보 · **건축물대장(총괄표제부)** API | 총 세대수, 세대당 주차대수, 준공년도, **용적률(재건축 사업성)·건폐율** |
| **생활 인프라** | **카카오 로컬 카테고리 API** (`MT1` 대형마트 · `HP8` 병원 · `AC5` 학원가) | 단지 반경 1~1.5km 내 대형마트·병원·학원 밀집도 실시간 표시 |
| **공시가격·세금** | 브이월드(V-World) 공동주택가격속성조회 API | 단지별 최신 공시가격 및 1주택자 특례세율 기준 연간 예상 재산세 자동 계산 |
| **교통 (현재)** | 전국 도시철도 역사 표준데이터 (1,099개 역, PostGIS) | 단지별 최단 지하철역명 및 직선/도보 거리(m) |
| **교통 호재** | 수도권 GTX-A·B·C · 신안산선 · 월판선 · 동북선 · 위례신사선 예정역 (35곳, PostGIS) | 반경 1.2km/2.0km 이내 철도 호재 가산점 및 `★ 철도호재` 배지 |
| **학군** | 전국 초·중·고등학교 위치 표준데이터 (12,004개교, PostGIS) | 초등학교 400m 이내(`★ 초품아`) + 반경 1km 이내 중·고 학군 밀집도 |
| **공세권** | 전국 주요 도시공원 표준데이터 (6,484곳, 5,000㎡+ · 근린/수변/체육공원, PostGIS) | 반경 500m 이내 주요 공원(`★ 공세권`) 가산점 및 배지 |
| **지도·AI·인증** | 카카오맵 JS SDK · 카카오 로컬 API · 카카오 OAuth 2.0 · **NAVER API HUB(뉴스·블로그·카페)** · **Gemini 3.5 Flash Lite** | 주소→좌표 변환, 일반/스카이뷰 지도, 개인 조건·찜 DB 저장, 3종 채널 Hybrid RAG 호재 점수화 및 자연어 파싱 |
| **대출 정책 DB** | Supabase `loan_policy` 테이블 (6·27 대책 반영 · 주간 AI 자동 갱신) | 신생아 특례(4억), 신혼부부 디딤돌(3.2억), 생애최초 디딤돌(2.4억), 보금자리론(4.2억), 시중 주담대(6억 · LTV 70%) |

---

## 5대 종합 가치 점수 산정 로직 (각 0~100점)

실거주 모드(`RESIDENCE`)와 투자·갈아타기 모드(`INVESTMENT`)에 따라 가중치를 실시간으로 다르게 적용해 TOP 10 순위를 매깁니다.

1. **저평가 (`score_price`)** — 실거주 20% / 투자 30%
   - 최근 5년 최고가 대비 최신 실거래가 하락률 기반 저평가 구간 가산
2. **입지 · 교통 호재 (`score_location`)** — 실거주 35% / 투자 25%
   - 최단 지하철역 거리(350m / 600m / 900m) + **GTX·신설 철도 예정역 호재(1.2km +12점, 2.0km +6점)** + **4대 핵심 업무지구(강남·여의도·광화문·판교) 직선거리 접근성**
3. **상품성 · 재건축 (`score_product`)** — 실거주 20% / 투자 25%
   - 총 세대수(1,000세대+ 대단지 가산) + 연식 U자형 평가(10년 이내 신축 프리미엄 / 30년 이상 저용적률 재건축 유망) + 세대당 주차대수
4. **하락 방어력 · 환금성 (`score_defense`)** — 실거주 10% / 투자 15%
   - 전세가율(하방 경직성) + 최근 6개월 실거래 거래량(환금성)
5. **학군 · 생활 인프라 (`score_infra`)** — 실거주 15% / 투자 5%
   - 초등학교 400m 이내(`초품아`) + 반경 1km 내 중·고등학교 밀집도 + **반경 500m 내 주요 도시공원(`공세권` +10점)**

---

## 기술 스택
- **Backend**: Spring Boot 4 + Java 21 + PostgreSQL (Supabase PostGIS) + Spring Scheduler
- **Frontend**: React 18 + Vite + Tailwind CSS + Kakao Maps JS SDK (Leaflet 자동 폴백)

## 시스템 아키텍처
```mermaid
flowchart LR
    User["사용자 (PC / 모바일)"] --> Vercel["React + Vite (Vercel)"]
    Vercel -->|REST API / JWT| Render["Spring Boot 4 (Render)"]
    Render -->|PostGIS 공간쿼리| Supabase[("Supabase PostgreSQL + PostGIS")]
    Render -->|실거래가·분양권·공동주택·건축물대장| Molit["국토교통부 OpenAPI"]
    Render -->|공시가격·재산세| VWorld["브이월드 API"]
    Render -->|좌표변환·인프라·OAuth| Kakao["카카오 로컬 / OAuth"]
    Render -->|최신 뉴스 검색| Naver["NAVER API HUB"]
    Render -->|자연어 파싱·호재 요약·정책 점검| Gemini["Gemini 2.5 Flash"]
```

## 프로젝트 구조
```text
housevalue/
├── frontend/src/
│   ├── api/client.js            # 중앙 집중식 API 클라이언트
│   ├── hooks/useKakaoAuth.js    # 카카오 OAuth + DB 프로필 자동 저장 훅
│   ├── utils/format.js          # 금액·평형·도보시간 포맷 및 상수
│   └── components/
│       ├── Header.jsx           # 상단 네비게이션 및 로그인 상태
│       ├── FilterPanel.jsx      # 예산·5대 대출정책·네이버부동산식 단지 필터
│       ├── ComplexCard.jsx      # 5대 점수·호재·공시가격·인프라·뉴스 카드
│       ├── MapView.jsx          # 카카오맵(스카이뷰/내 위치/2단 핀) + Leaflet 폴백
│       └── SyncModal.jsx        # 공공 API 수동 동기화 모달
└── backend/src/main/java/com/housevalue/
    ├── controller/              # Recommendation, Auth, AdminSync 컨트롤러
    ├── exception/               # GlobalExceptionHandler (@RestControllerAdvice)
    ├── service/                 # BudgetSimulator, Recommendation, AutoSyncScheduler,
    │                            # PublicApiSync, AiBriefing, VWorldPrice, KakaoInfra,
    │                            # KakaoAuth, PolicyRefresh, ChatParse
    ├── repository/              # PostGIS 네이티브 공간 쿼리 & JPA 레포지토리
    └── domain/                  # AptComplex, AptTradeHistory, AptAreaScore, AppUser, LoanPolicy
```

## 주요 트러블슈팅 (실제 배포 환경 해결 사례)
1. **PostgreSQL `UPDATE ... FROM LATERAL` 참조 오류 (`42P10`)**: `LATERAL` 서브쿼리에서 대상 테이블 직접 참조 불가 → `WITH nearest AS (...) UPDATE ... FROM nearest` CTE 패턴으로 해결
2. **Hibernate 7 네이티브 쿼리 `::type` 파라미터 충돌**: `:minPrice` 명명 파라미터와 PostgreSQL `::geography`/`::INT` 캐스팅 혼용 시 500 에러 → 표준 SQL `CAST(... AS ...)`로 전환해 해결
3. **NAVER API HUB `text/plain` JSON 응답 처리**: `Content-Type: text/plain`으로 JSON이 반환되어 `RestClient` 자동 역직렬화 실패 → `String` 수신 후 `ObjectMapper` 명시적 파싱으로 해결
4. **브이월드(V-World) HTTP/2 업그레이드 거부**: Java `HttpClient` 기본 HTTP/2 협상 시 `request not processed by peer` 발생 → `RestClient`를 `HTTP_1_1`로 고정해 안정화
5. **국토부 공동주택 API JSON/소수점 응답 대응**: `AptListService4`·`AptBasisInfoServiceV5`의 JSON 기본 응답 및 `kaptdaCnt: 0.0` 소수점/누락 케이스를 `Double` 파싱 + `hoCnt` 폴백으로 해결

## 필수 환경변수

### 백엔드 (Render)
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (Supabase Session Pooler)
- `PUBLIC_API_SERVICE_KEY` (공공데이터포털 Encoding 인증키)
- `KAKAO_REST_API_KEY` (카카오 로컬 좌표 변환 & 카카오 OAuth)
- `GEMINI_API_KEY` (Gemini 2.5 Flash 자연어 파싱 & AI 브리핑)
- `VWORLD_API_KEY` (브이월드 공동주택 공시가격 & 예상 재산세)
- `NAVER_APIHUB_KEY_ID`, `NAVER_APIHUB_KEY` (NAVER API HUB 최신 뉴스 검색 → Gemini 호재 요약)

### 프론트엔드 (Vercel)
- `VITE_API_BASE_URL` (Render 백엔드 URL)
- `VITE_KAKAO_JS_KEY` (카카오맵 JavaScript 키)
