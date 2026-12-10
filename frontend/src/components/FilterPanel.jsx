import React from 'react'
import {
  REGION_OPTIONS,
  AREA_OPTIONS,
  POLICY_OPTIONS,
  MODE_OPTIONS,
  WORKPLACE_OPTIONS,
  formatMoney,
} from '../utils/format'

const HOUSEHOLD_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 300, l: '300+' },
  { v: 500, l: '500+' },
  { v: 1000, l: '1000+' },
]

const SUBWAY_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 400, l: '도보 5분' },
  { v: 800, l: '도보 10분' },
  { v: 1200, l: '도보 15분' },
]

const PARKING_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 1.0, l: '1.0대+' },
  { v: 1.2, l: '1.2대+' },
  { v: 1.5, l: '1.5대+' },
]

const AGE_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 10, l: '10년 이내' },
  { v: 20, l: '20년 이내' },
]

export default function FilterPanel({ form, onUpdateField, onSelectPolicy, areaUnit = 'pyeong', onToggleAreaUnit }) {
  const activePolicyCode =
    form.loanPolicyCode || (form.policyLoanEligible ? 'NEWBORN_SPECIAL' : 'STANDARD_MORTGAGE')

  return (
    <div className="bg-slate-50 border-b border-slate-200 px-3 sm:px-4 py-3.5">
      <div className="max-w-[1440px] mx-auto space-y-3 text-xs">
        {/* 자금 조건 3종 */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
          <div className="bg-white p-3 rounded-xl border border-slate-200 space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-slate-600 font-bold">보유 현금</span>
              <div className="flex items-center gap-1">
                <input
                  type="number"
                  min={0}
                  max={300000}
                  step={500}
                  value={form.cashManwon}
                  onChange={(e) => onUpdateField('cashManwon', Math.max(0, Number(e.target.value) || 0))}
                  className="w-20 text-right px-2 py-0.5 rounded-lg border border-slate-200 font-bold text-blue-600"
                />
                <span className="text-slate-400">만원</span>
              </div>
            </div>
            <input
              type="range"
              min={1000}
              max={60000}
              step={1000}
              value={Math.min(60000, form.cashManwon)}
              onChange={(e) => onUpdateField('cashManwon', Number(e.target.value))}
              className="w-full accent-blue-600"
            />
            <div className="flex gap-1">
              {[5000, 10000, 20000, 30000].map((v) => (
                <button
                  key={v}
                  type="button"
                  onClick={() => onUpdateField('cashManwon', v)}
                  className={`flex-1 py-1 rounded-lg font-semibold ${
                    form.cashManwon === v
                      ? 'bg-blue-600 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                  }`}
                >
                  {formatMoney(v)}
                </button>
              ))}
            </div>
          </div>

          <div className="bg-white p-3 rounded-xl border border-slate-200 space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-slate-600 font-bold">세전 연봉 (부부합산)</span>
              <div className="flex items-center gap-1">
                <input
                  type="number"
                  min={0}
                  max={100000}
                  step={500}
                  value={form.annualIncomeManwon}
                  onChange={(e) =>
                    onUpdateField('annualIncomeManwon', Math.max(0, Number(e.target.value) || 0))
                  }
                  className="w-20 text-right px-2 py-0.5 rounded-lg border border-slate-200 font-bold text-blue-600"
                />
                <span className="text-slate-400">만원</span>
              </div>
            </div>
            <input
              type="range"
              min={2500}
              max={25000}
              step={500}
              value={Math.min(25000, form.annualIncomeManwon)}
              onChange={(e) => onUpdateField('annualIncomeManwon', Number(e.target.value))}
              className="w-full accent-blue-600"
            />
            <div className="flex gap-1">
              {[4000, 6000, 8000, 12000].map((v) => (
                <button
                  key={v}
                  type="button"
                  onClick={() => onUpdateField('annualIncomeManwon', v)}
                  className={`flex-1 py-1 rounded-lg font-semibold ${
                    form.annualIncomeManwon === v
                      ? 'bg-blue-600 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                  }`}
                >
                  {formatMoney(v)}
                </button>
              ))}
            </div>
          </div>

          <div className="bg-white p-3 rounded-xl border border-slate-200 space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-slate-600 font-bold">매달 저축액</span>
              <div className="flex items-center gap-1">
                <input
                  type="number"
                  min={0}
                  max={2000}
                  step={10}
                  value={form.monthlySavingManwon}
                  onChange={(e) =>
                    onUpdateField('monthlySavingManwon', Math.max(0, Number(e.target.value) || 0))
                  }
                  className="w-16 text-right px-2 py-0.5 rounded-lg border border-slate-200 font-bold text-emerald-600"
                />
                <span className="text-slate-400">만원/월</span>
              </div>
            </div>
            <input
              type="range"
              min={0}
              max={600}
              step={10}
              value={Math.min(600, form.monthlySavingManwon)}
              onChange={(e) => onUpdateField('monthlySavingManwon', Number(e.target.value))}
              className="w-full accent-emerald-600"
            />
            <div className="flex gap-1">
              {[50, 100, 200, 300].map((v) => (
                <button
                  key={v}
                  type="button"
                  onClick={() => onUpdateField('monthlySavingManwon', v)}
                  className={`flex-1 py-1 rounded-lg font-semibold ${
                    form.monthlySavingManwon === v
                      ? 'bg-emerald-600 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                  }`}
                >
                  {v}만
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* 지역 · 평형 · 성향 */}
        <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-1">
            <span className="text-slate-400 font-semibold mr-1">지역</span>
            {REGION_OPTIONS.map((r) => (
              <button
                key={r.value}
                type="button"
                onClick={() => onUpdateField('regionPrefix', r.value)}
                className={`px-2.5 py-1 rounded-lg font-bold transition ${
                  form.regionPrefix === r.value
                    ? 'bg-slate-900 text-white'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                {r.label}
              </button>
            ))}
          </div>

          <div className="flex flex-wrap items-center gap-1">
            <span className="text-slate-400 font-semibold mr-1">평형</span>
            {AREA_OPTIONS.map((a) => {
              const label =
                a.value === 'ALL'
                  ? areaUnit === 'sqm'
                    ? `${a.sqmLabel} (${a.label})`
                    : a.label
                  : areaUnit === 'sqm'
                    ? `${a.sqmLabel} (${a.label})`
                    : `${a.label} (${a.sqmLabel})`
              return (
                <button
                  key={a.value}
                  type="button"
                  onClick={() => onUpdateField('areaFilter', a.value)}
                  className={`px-2.5 py-1 rounded-lg font-bold transition ${
                    form.areaFilter === a.value
                      ? 'bg-slate-900 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                  }`}
                >
                  {label}
                </button>
              )
            })}
            {onToggleAreaUnit && (
              <button
                type="button"
                onClick={onToggleAreaUnit}
                className="ml-1 px-2 py-1 rounded-lg border border-blue-200 bg-blue-50 text-blue-700 font-extrabold hover:bg-blue-100 transition"
                title="평 / ㎡ 표시 단위 전환"
              >
                {areaUnit === 'pyeong' ? '평 ⇄ ㎡' : '㎡ ⇄ 평'}
              </button>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2 ml-auto">
            <label className="flex items-center gap-1.5 cursor-pointer font-semibold text-slate-700 mr-1">
              <input
                type="checkbox"
                checked={form.firstTimeBuyer}
                onChange={(e) => onUpdateField('firstTimeBuyer', e.target.checked)}
                className="accent-blue-600 w-3.5 h-3.5"
              />
              생애최초
            </label>
            <div className="flex flex-wrap items-center gap-1">
              <span className="text-slate-400 font-semibold mr-0.5">평가 기준</span>
              {MODE_OPTIONS.map((m) => (
                <button
                  key={m.value}
                  type="button"
                  onClick={() => onUpdateField('mode', m.value)}
                  title={m.desc}
                  className={`px-2.5 py-1 rounded-lg font-bold transition ${
                    form.mode === m.value
                      ? 'bg-blue-600 text-white shadow-sm'
                      : 'bg-blue-50 text-blue-700 hover:bg-blue-100'
                  }`}
                >
                  {m.label}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* 내 직장 위치 (PostGIS 실시간 출퇴근 거리 반영) */}
        <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-1.5">
          <span className="text-slate-400 font-semibold mr-1">💼 내 직장</span>
          {WORKPLACE_OPTIONS.map((w) => (
            <button
              key={w.value}
              type="button"
              onClick={() => onUpdateField('workplaceQuery', w.value)}
              className={`px-2 py-1 rounded-lg font-bold transition ${
                (form.workplaceQuery || '') === w.value
                  ? 'bg-indigo-600 text-white shadow-sm'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
              }`}
            >
              {w.label}
            </button>
          ))}
          <input
            type="text"
            value={form.workplaceQuery || ''}
            onChange={(e) => onUpdateField('workplaceQuery', e.target.value)}
            placeholder="직접 입력 (예: 용산역, 삼성역)"
            className="ml-auto px-2.5 py-1 rounded-lg border border-slate-200 bg-slate-50 focus:bg-white focus:border-indigo-500 focus:outline-none text-xs w-44"
          />
        </div>

        {/* 최신 5대 주택금융 대출 정책 선택 */}
        <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-1.5">
          <span className="text-slate-400 font-semibold mr-1">대출 정책</span>
          {POLICY_OPTIONS.map((p) => (
            <button
              key={p.code}
              type="button"
              onClick={() => onSelectPolicy(p.code)}
              className={`px-2.5 py-1 rounded-lg font-bold transition ${
                activePolicyCode === p.code
                  ? 'bg-violet-600 text-white shadow-sm'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
              }`}
            >
              {p.label}
            </button>
          ))}
        </div>

        {/* 네이버부동산 스타일 상세 단지 필터 */}
        <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-x-4 gap-y-2">
          <FilterChipGroup
            label="세대수"
            options={HOUSEHOLD_OPTIONS}
            value={form.minHouseholds}
            onChange={(v) => onUpdateField('minHouseholds', v)}
          />
          <FilterChipGroup
            label="역세권"
            options={SUBWAY_OPTIONS}
            value={form.maxSubwayDistM}
            onChange={(v) => onUpdateField('maxSubwayDistM', v)}
          />
          <FilterChipGroup
            label="주차"
            options={PARKING_OPTIONS}
            value={form.minParking}
            onChange={(v) => onUpdateField('minParking', v)}
          />
          <FilterChipGroup
            label="연식"
            options={AGE_OPTIONS}
            value={form.maxBuildAge}
            onChange={(v) => onUpdateField('maxBuildAge', v)}
          />
          <label className="flex items-center gap-1.5 cursor-pointer font-bold text-indigo-700 ml-auto">
            <input
              type="checkbox"
              checked={!!form.elemOnly}
              onChange={(e) => onUpdateField('elemOnly', e.target.checked)}
              className="accent-indigo-600 w-3.5 h-3.5"
            />
            초품아만 보기
          </label>
        </div>
      </div>
    </div>
  )
}

function FilterChipGroup({ label, options, value, onChange }) {
  return (
    <div className="flex items-center gap-1">
      <span className="text-slate-400 font-semibold mr-0.5">{label}</span>
      {options.map((o) => (
        <button
          key={o.v}
          type="button"
          onClick={() => onChange(o.v)}
          className={`px-2 py-1 rounded-lg font-bold transition ${
            value === o.v
              ? 'bg-blue-600 text-white'
              : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
          }`}
        >
          {o.l}
        </button>
      ))}
    </div>
  )
}
