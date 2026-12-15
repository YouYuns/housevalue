package com.housevalue.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Scoring Engine v3.0 스키마 확장 (idempotent):
 * 1) apt_complex: 카카오 로컬 상권·인프라(대형마트·병원·학원가) 컬럼
 * 2) poi_place: 학교알리미 학군 퀄리티(quality_score) 컬럼
 * 3) sgg_supply_outlook: 향후 2~3년 시군구별 입주 예정 물량(공급 과잉/절벽 리스크) 테이블
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchemaInitializer {

    private final JdbcTemplate jdbcTemplate;

    private void execQuietly(String sql) {
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception e) {
            log.warn("[SchemaInitializer] DDL 스킵: {}", e.getMessage());
        }
    }

    @PostConstruct
    public void ensureV3Schema() {
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS mart_count_1km INT");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS hospital_count_1km INT");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS academy_count_1km INT");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS ai_catalyst_score NUMERIC(5,2)");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS ai_catalyst_tags TEXT");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS ai_catalyst_summary TEXT");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS ai_catalyst_updated_at TIMESTAMP");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS hall_type VARCHAR(30)");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS underground_parking_ratio NUMERIC(5,2)");
        execQuietly("ALTER TABLE apt_complex ADD COLUMN IF NOT EXISTS ev_charger_count INT");
        execQuietly("ALTER TABLE poi_place ADD COLUMN IF NOT EXISTS quality_score NUMERIC(5,2)");
        execQuietly("ALTER TABLE apt_area_score ADD COLUMN IF NOT EXISTS avm_predicted_price BIGINT");
        execQuietly("ALTER TABLE apt_area_score ADD COLUMN IF NOT EXISTS avm_undervalued_pct NUMERIC(6,2)");

        execQuietly("""
                CREATE TABLE IF NOT EXISTS site_visit_stats (
                    visit_date DATE PRIMARY KEY,
                    visit_count BIGINT NOT NULL DEFAULT 0
                )
                """);

        execQuietly("""
                CREATE TABLE IF NOT EXISTS site_daily_unique_visitor (
                    visit_date DATE NOT NULL,
                    client_ip VARCHAR(64) NOT NULL,
                    created_at TIMESTAMPTZ DEFAULT NOW(),
                    PRIMARY KEY (visit_date, client_ip)
                )
                """);

        execQuietly("""
                CREATE TABLE IF NOT EXISTS site_activity_log (
                    id BIGSERIAL PRIMARY KEY,
                    event_type VARCHAR(20) NOT NULL,
                    client_ip VARCHAR(64),
                    device_type VARCHAR(20),
                    summary TEXT,
                    query_text TEXT,
                    result_count INT,
                    referer TEXT,
                    created_at TIMESTAMPTZ DEFAULT NOW()
                )
                """);
        execQuietly("CREATE INDEX IF NOT EXISTS idx_activity_log_created_at ON site_activity_log (created_at DESC)");

        try {
            jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS sgg_supply_outlook (
                        sgg_cd VARCHAR(5) PRIMARY KEY,
                        sgg_name VARCHAR(50) NOT NULL,
                        annual_avg_supply INT NOT NULL DEFAULT 0,
                        risk_level VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
                        defense_bonus NUMERIC(5,2) NOT NULL DEFAULT 0,
                        updated_at TIMESTAMP DEFAULT NOW()
                    )
                    """);

            jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS user_bookmark (
                        id BIGSERIAL PRIMARY KEY,
                        user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
                        complex_id BIGINT NOT NULL,
                        area_type SMALLINT NOT NULL,
                        snapshot_json TEXT NOT NULL,
                        created_at TIMESTAMP DEFAULT NOW(),
                        UNIQUE (user_id, complex_id, area_type)
                    )
                    """);

            jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS site_visit_stats (
                        visit_date DATE PRIMARY KEY,
                        visit_count BIGINT NOT NULL DEFAULT 0
                    )
                    """);

            jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS site_activity_log (
                        id BIGSERIAL PRIMARY KEY,
                        event_type VARCHAR(20) NOT NULL,
                        client_ip VARCHAR(64),
                        device_type VARCHAR(20),
                        summary TEXT,
                        query_text TEXT,
                        result_count INT,
                        referer TEXT,
                        created_at TIMESTAMPTZ DEFAULT NOW()
                    )
                    """);
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_activity_log_created_at ON site_activity_log (created_at DESC)");

            // 2026~2028 수도권 40개 시군구 입주 예정 물량 기반 공급 절벽(+)/과잉(-) 방어력 보정 초기 시드
            // (향후 한국부동산원 입주예정물량 API 연동 시 ON CONFLICT DO UPDATE로 갱신 가능)
            jdbcTemplate.execute("""
                    INSERT INTO sgg_supply_outlook (sgg_cd, sgg_name, annual_avg_supply, risk_level, defense_bonus) VALUES
                    ('11110', '서울 종로구', 450, 'SHORTAGE', 5.0),
                    ('11140', '서울 중구', 600, 'SHORTAGE', 5.0),
                    ('11170', '서울 용산구', 900, 'SHORTAGE', 6.0),
                    ('11200', '서울 성동구', 1100, 'SHORTAGE', 5.5),
                    ('11215', '서울 광진구', 850, 'SHORTAGE', 5.0),
                    ('11230', '서울 동대문구', 3800, 'NORMAL', 0.0),
                    ('11260', '서울 중랑구', 1600, 'LOW', 3.0),
                    ('11290', '서울 성북구', 2400, 'NORMAL', 1.5),
                    ('11305', '서울 강북구', 950, 'SHORTAGE', 4.0),
                    ('11320', '서울 도봉구', 550, 'SHORTAGE', 5.0),
                    ('11350', '서울 노원구', 1200, 'SHORTAGE', 5.0),
                    ('11380', '서울 은평구', 2200, 'NORMAL', 1.5),
                    ('11410', '서울 서대문구', 1400, 'LOW', 3.5),
                    ('11440', '서울 마포구', 1300, 'SHORTAGE', 5.0),
                    ('11470', '서울 양천구', 800, 'SHORTAGE', 6.0),
                    ('11500', '서울 강서구', 1600, 'LOW', 3.5),
                    ('11530', '서울 구로구', 1500, 'LOW', 3.0),
                    ('11545', '서울 금천구', 900, 'SHORTAGE', 3.5),
                    ('11560', '서울 영등포구', 1900, 'LOW', 3.5),
                    ('11590', '서울 동작구', 2100, 'NORMAL', 2.5),
                    ('11620', '서울 관악구', 1300, 'LOW', 3.5),
                    ('11650', '서울 서초구', 2800, 'LOW', 4.0),
                    ('11680', '서울 강남구', 2600, 'LOW', 4.5),
                    ('11710', '서울 송파구', 2900, 'NORMAL', 2.0),
                    ('11740', '서울 강동구', 4200, 'OVERSUPPLY', -2.0),
                    ('41135', '성남 분당구', 650, 'SHORTAGE', 6.0),
                    ('41131', '성남 수정구', 1800, 'LOW', 3.0),
                    ('41133', '성남 중원구', 1500, 'LOW', 2.5),
                    ('41290', '과천시', 900, 'SHORTAGE', 5.5),
                    ('41450', '하남시', 2400, 'NORMAL', 1.0),
                    ('41210', '광명시', 4800, 'OVERSUPPLY', -4.0),
                    ('41173', '안양 동안구', 1100, 'SHORTAGE', 4.5),
                    ('41465', '용인 수지구', 1000, 'SHORTAGE', 4.5),
                    ('41463', '용인 기흥구', 2200, 'NORMAL', 1.5),
                    ('41117', '수원 영통구', 1800, 'LOW', 2.5),
                    ('41597', '화성시 동탄구', 4500, 'OVERSUPPLY', -3.0),
                    ('41192', '부천시 원미구', 1200, 'SHORTAGE', 3.5),
                    ('41570', '김포시', 3200, 'NORMAL', 0.0),
                    ('41410', '군포시(산본)', 800, 'SHORTAGE', 4.0),
                    ('41430', '의왕시', 1400, 'LOW', 2.5),
                    ('41285', '고양 일산동구', 950, 'SHORTAGE', 3.5),
                    ('41287', '고양 일산서구', 850, 'SHORTAGE', 3.5),
                    ('41310', '구리시', 1400, 'LOW', 2.5),
                    ('41360', '남양주시', 4500, 'OVERSUPPLY', -3.0),
                    ('28185', '인천 연수구(송도)', 4200, 'OVERSUPPLY', -3.5),
                    ('28275', '인천 서해구(청라)', 3500, 'NORMAL', -1.0),
                    ('28290', '인천 검단구', 5500, 'OVERSUPPLY', -4.5),
                    ('28237', '인천 부평구', 2600, 'NORMAL', 0.0)
                    ON CONFLICT (sgg_cd) DO NOTHING
                    """);

            // 핵심 학군지 중학교 퀄리티 초기 가중치 (학교알리미 특목·자사고 진학률 상위권 지역 기반, 추후 CSV 전체 덮어쓰기 지원)
            jdbcTemplate.execute("""
                    UPDATE poi_place
                    SET quality_score = 92.0
                    WHERE category = 'MID_SCHOOL'
                      AND quality_score IS NULL
                      AND name IN (
                        '대청중학교','대명중학교','도곡중학교','역삼중학교','단국대학교사범대학부속중학교',
                        '휘문중학교','숙명여자중학교','신동중학교','원촌중학교','서운중학교','반포중학교',
                        '세화여자중학교','목운중학교','월촌중학교','목일중학교','신목중학교','양정중학교',
                        '을지중학교','불암중학교','중계중학교','상명중학교','재현중학교',
                        '내정중학교','서현중학교','수내중학교','분당중학교','이매중학교',
                        '평촌중학교','범계중학교','귀인중학교','손곡중학교','정평중학교','수지중학교'
                      )
                    """);

            log.info("[SchemaInitializer] Scoring Engine v3.0 스키마 및 초기 시드 점검 완료");
        } catch (Exception e) {
            log.warn("[SchemaInitializer] 스키마 점검 중 경고(무시 가능): {}", e.getMessage());
        }
    }
}
