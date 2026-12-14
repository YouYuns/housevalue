"""
집핀(ZIPPIN) 0원 Python LightGBM AVM (Automated Valuation Model) 배치 파이프라인
- Supabase PostgreSQL의 전체 apt_area_score + apt_complex 데이터를 로드
- 5-Fold Out-of-Fold 교차검증으로 각 단지의 'AI 적정 시세(avm_predicted_price)' 및 '저평가율(%)' 산출
- 과적합 방지: 각 단지는 자기 자신의 가격을 학습하지 않은 Fold 모델로만 예측
- 실행 비용: 0원 (GitHub Actions 무료 러너에서 일 1회 ~15초 실행 후 DB 적재)
"""

import os
import sys
import math
import numpy as np
import pandas as pd
import psycopg2
from psycopg2.extras import execute_values
from sklearn.model_selection import KFold
from sklearn.metrics import r2_score, mean_absolute_percentage_error
import lightgbm as lgb


JOB_HUBS = [
    (37.4979, 127.0276),  # 강남(GBD)
    (37.5216, 126.9242),  # 여의도(YBD)
    (37.5759, 126.9769),  # 광화문(CBD)
    (37.3948, 127.1112),  # 판교
]


def haversine_km(lat1, lng1, lat2, lng2):
    r = 6371.0
    dlat = np.radians(lat2 - lat1)
    dlng = np.radians(lng2 - lng1)
    a = np.sin(dlat / 2) ** 2 + np.cos(np.radians(lat1)) * np.cos(np.radians(lat2)) * np.sin(dlng / 2) ** 2
    return 2 * r * np.arcsin(np.sqrt(np.clip(a, 0, 1)))


def main():
    db_url = os.environ.get("DATABASE_URL")
    if not db_url:
        print("ERROR: DATABASE_URL environment variable is required.", file=sys.stderr)
        sys.exit(1)

    conn = psycopg2.connect(db_url)
    conn.autocommit = False
    cur = conn.cursor()

    # Ensure columns exist
    cur.execute("ALTER TABLE apt_area_score ADD COLUMN IF NOT EXISTS avm_predicted_price BIGINT")
    cur.execute("ALTER TABLE apt_area_score ADD COLUMN IF NOT EXISTS avm_undervalued_pct NUMERIC(6,2)")
    conn.commit()

    query = """
        SELECT
            s.id AS score_id,
            s.area_type,
            s.recent_avg_price,
            s.trade_count_6m,
            s.jeonse_ratio,
            s.score_location,
            s.score_infra,
            c.sgg_cd,
            c.umd_nm,
            c.build_year,
            c.total_households,
            c.parking_per_household,
            c.far,
            c.nearest_subway_dist_m,
            c.nearest_elem_dist_m,
            c.academy_count_1km,
            c.mart_count_1km,
            c.hospital_count_1km,
            c.ai_catalyst_score,
            ST_Y(c.location) AS lat,
            ST_X(c.location) AS lng
        FROM apt_area_score s
        JOIN apt_complex c ON c.id = s.complex_id
        WHERE s.recent_avg_price > 3000
          AND s.area_type >= 15
          AND c.location IS NOT NULL
    """
    df = pd.read_sql_query(query, conn)
    print(f"[AVM] Loaded {len(df)} apartment area rows for training.")
    if len(df) < 100:
        print("[AVM] Too few rows (<100), skipping.")
        return

    # Feature engineering
    current_year = 2026
    df["age"] = current_year - df["build_year"].fillna(2005)
    df["min_job_km"] = np.minimum.reduce([
        haversine_km(df["lat"].values, df["lng"].values, hlat, hlng)
        for hlat, hlng in JOB_HUBS
    ])
    df["sgg_cat"] = df["sgg_cd"].astype("category")
    df["umd_cat"] = (df["sgg_cd"].astype(str) + "_" + df["umd_nm"].astype(str)).astype("category")

    feature_cols = [
        "area_type",
        "age",
        "total_households",
        "parking_per_household",
        "far",
        "nearest_subway_dist_m",
        "nearest_elem_dist_m",
        "academy_count_1km",
        "mart_count_1km",
        "hospital_count_1km",
        "ai_catalyst_score",
        "trade_count_6m",
        "jeonse_ratio",
        "lat",
        "lng",
        "min_job_km",
        "sgg_cat",
        "umd_cat",
    ]

    X = df[feature_cols].copy()
    # Target: log(price per sqm)
    ppsm = df["recent_avg_price"].values / df["area_type"].values
    y = np.log1p(ppsm)

    kf = KFold(n_splits=5, shuffle=True, random_state=42)
    oof_log_ppsm = np.zeros(len(df))

    params = {
        "objective": "regression",
        "metric": "mape",
        "learning_rate": 0.05,
        "num_leaves": 31,
        "min_child_samples": 15,
        "subsample": 0.85,
        "colsample_bytree": 0.85,
        "n_estimators": 600,
        "random_state": 42,
        "verbose": -1,
    }

    for fold, (tr_idx, val_idx) in enumerate(kf.split(X), 1):
        model = lgb.LGBMRegressor(**params)
        model.fit(
            X.iloc[tr_idx], y[tr_idx],
            eval_set=[(X.iloc[val_idx], y[val_idx])],
            callbacks=[lgb.early_stopping(40, verbose=False)],
        )
        oof_log_ppsm[val_idx] = model.predict(X.iloc[val_idx])

    pred_ppsm = np.expm1(oof_log_ppsm)
    pred_price = np.round(pred_ppsm * df["area_type"].values).astype(np.int64)
    actual_price = df["recent_avg_price"].values

    r2 = r2_score(actual_price, pred_price)
    mape = mean_absolute_percentage_error(actual_price, pred_price) * 100.0
    print(f"[AVM] 5-Fold OOF Accuracy -> R2: {r2:.4f} | MAPE: {mape:.2f}%")

    # Undervalued % = (predicted - actual) / predicted * 100 (positive = undervalued)
    undervalued_pct = np.clip(((pred_price - actual_price) / np.maximum(pred_price, 1)) * 100.0, -50.0, 50.0)

    update_rows = [
        (int(sid), int(pp), round(float(up), 2))
        for sid, pp, up in zip(df["score_id"].values, pred_price, undervalued_pct)
    ]

    execute_values(
        cur,
        """
        UPDATE apt_area_score AS s
        SET avm_predicted_price = v.pp,
            avm_undervalued_pct = v.up
        FROM (VALUES %s) AS v(id, pp, up)
        WHERE s.id = v.id
        """,
        update_rows,
        page_size=500,
    )
    conn.commit()
    print(f"[AVM] Successfully updated {len(update_rows)} rows in apt_area_score!")
    cur.close()
    conn.close()


if __name__ == "__main__":
    main()
