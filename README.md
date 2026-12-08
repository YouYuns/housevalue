# 집가치 지도 (HouseValue)

내 현금·연봉(DSR/LTV) + N년 후 저축 시뮬레이션을 기반으로, **지금 또는 몇 년 뒤 살 수 있는 최고의 아파트 TOP 10**을 지도에 역산해 주는 풀스택 플랫폼입니다.

## 기술 스택
- **Backend:** Spring Boot 4 + Java 21 + PostgreSQL (Supabase PostGIS)
- **Frontend:** React + Vite + Tailwind CSS + Leaflet Map
- **External APIs:** 국토부 매매/전월세 실거래가 API, 건축물대장 API, 공동주택 기본정보 API, 카카오 로컬 API, Gemini API

## 실행 방법 (Windows PowerShell)

### 1. 백엔드 실행 (8080)
```powershell
cd backend
$env:DB_PASSWORD="여기에_SUPABASE_비밀번호"
$env:PUBLIC_API_SERVICE_KEY="여기에_공공데이터포털_인코딩_인증키"
# (선택) 카카오 좌표 변환 / Gemini AI 브리핑
# $env:KAKAO_REST_API_KEY="여기에_카카오_REST_API_키"
# $env:GEMINI_API_KEY="여기에_제미나이_API_키"
.\gradlew.bat bootRun
```

### 2. 프론트엔드 실행 (5173)
```powershell
cd frontend
npm install
npm run dev
```

브라우저에서 `http://localhost:5173` 접속 후 우측 상단 **`공공 API 동기화`** 버튼을 눌러 원하는 구(예: `11680` 강남구)의 실거래가를 Supabase DB에 바로 적재할 수 있습니다.
