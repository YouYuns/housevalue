-- Scoring Engine v3.0 스키마 마이그레이션
-- (백엔드 SchemaInitializer가 서버 기동 시 자동 실행하므로 수동 실행은 선택사항입니다.)

-- 1. 카카오 로컬 상권·인프라(대형마트·병원·학원가) DB 캐시 컬럼
ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS mart_count_1km INT;
ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS hospital_count_1km INT;
ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS academy_count_1km INT;

-- 2. 학교알리미 학군 퀄리티(학업성취도·특목고 진학률) 점수 컬럼
ALTER TABLE poi_place ADD COLUMN IF NOT EXISTS quality_score NUMERIC(5,2);

-- 3. 향후 2~3년 시군구별 입주 예정 물량(공급 절벽/과잉 리스크) 테이블
CREATE TABLE IF NOT EXISTS sgg_supply_outlook (
    sgg_cd VARCHAR(5) PRIMARY KEY,
    sgg_name VARCHAR(50) NOT NULL,
    annual_avg_supply INT NOT NULL DEFAULT 0,
    risk_level VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    defense_bonus NUMERIC(5,2) NOT NULL DEFAULT 0,
    updated_at TIMESTAMP DEFAULT NOW()
);
