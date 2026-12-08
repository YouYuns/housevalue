-- 6. 카카오 로그인 회원 & 개인 맞춤 조건 저장 테이블
CREATE TABLE IF NOT EXISTS app_user (
    id                BIGSERIAL PRIMARY KEY,
    kakao_id          BIGINT UNIQUE NOT NULL,
    nickname          VARCHAR(100) NOT NULL,
    profile_image_url TEXT,
    email             VARCHAR(150),
    profile_json      TEXT,
    last_chat_summary TEXT,
    created_at        TIMESTAMP DEFAULT NOW(),
    updated_at        TIMESTAMP DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_app_user_kakao_id ON app_user (kakao_id);
