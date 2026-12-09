-- 7. 최신 주택금융 대출 정책 마스터 테이블 (신생아 특례 · 신혼/생애최초 디딤돌 · 보금자리론 · 시중은행 주담대)
CREATE TABLE IF NOT EXISTS loan_policy (
    code                VARCHAR(40) PRIMARY KEY,
    name                VARCHAR(80) NOT NULL,
    annual_rate         NUMERIC(4, 2) NOT NULL,   -- 적용 우대 금리 (%)
    max_loan_manwon     BIGINT NOT NULL,          -- 최대 대출 한도 (만원)
    max_house_manwon    BIGINT NOT NULL,          -- 대상 주택가액 상한 (만원, 0이면 상한 없음)
    max_area_m2         INT NOT NULL DEFAULT 85,  -- 대상 전용면적 상한 (㎡, 0이면 상한 없음)
    ltv_first_time      NUMERIC(4, 2) NOT NULL,   -- 생애최초 LTV (예: 0.80)
    ltv_normal          NUMERIC(4, 2) NOT NULL,   -- 일반 LTV (예: 0.70)
    income_ratio_limit  NUMERIC(4, 2) NOT NULL,   -- DTI 또는 DSR 한도 (예: 0.60, 0.40)
    ratio_type          VARCHAR(10) NOT NULL,     -- 'DTI' or 'DSR'
    summary             VARCHAR(200),
    updated_at          TIMESTAMP DEFAULT NOW()
);

INSERT INTO loan_policy (
    code, name, annual_rate, max_loan_manwon, max_house_manwon, max_area_m2,
    ltv_first_time, ltv_normal, income_ratio_limit, ratio_type, summary
) VALUES
('NEWBORN_SPECIAL', '신생아 특례 디딤돌', 2.90, 40000, 90000, 85, 0.70, 0.70, 0.60, 'DTI', '출산 2년 이내 · 9억 이하 · 최대 4억(6·27 대책 반영) · DTI 60%'),
('NEWLYWED_DIDIMDOL', '신혼부부 디딤돌', 3.10, 32000, 60000, 85, 0.70, 0.70, 0.60, 'DTI', '혼인 7년 이내 · 6억 이하 · 최대 3.2억(6·27 대책 반영) · DTI 60%'),
('FIRST_HOME_DIDIMDOL', '생애최초 디딤돌', 3.20, 24000, 50000, 85, 0.70, 0.70, 0.60, 'DTI', '생애최초 무주택 · 5억 이하 · 최대 2.4억(6·27 대책 반영) · DTI 60%'),
('BOGEUMJARI', '보금자리론', 3.90, 42000, 60000, 0, 0.70, 0.70, 0.60, 'DTI', '6억 이하 · 생애최초 최대 4.2억(일반 3.6억) · DTI 60%'),
('STANDARD_MORTGAGE', '시중은행 주담대', 4.20, 60000, 0, 0, 0.70, 0.70, 0.40, 'DSR', '수도권 최대 6억 · LTV 70% · 스트레스 DSR 40%')
ON CONFLICT (code) DO UPDATE SET
    name = EXCLUDED.name,
    annual_rate = EXCLUDED.annual_rate,
    max_loan_manwon = EXCLUDED.max_loan_manwon,
    max_house_manwon = EXCLUDED.max_house_manwon,
    max_area_m2 = EXCLUDED.max_area_m2,
    ltv_first_time = EXCLUDED.ltv_first_time,
    ltv_normal = EXCLUDED.ltv_normal,
    income_ratio_limit = EXCLUDED.income_ratio_limit,
    ratio_type = EXCLUDED.ratio_type,
    summary = EXCLUDED.summary,
    updated_at = NOW();
