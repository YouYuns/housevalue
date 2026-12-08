import React, { useEffect, useState, useCallback } from 'react'
import {
  Home,
  TrendingUp,
  Clock,
  Sparkles,
  ExternalLink,
  Database,
  SlidersHorizontal,
  Building2,
  Train,
  Car,
} from 'lucide-react'
import MapView from './components/MapView'
import SyncModal from './components/SyncModal'

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')

function formatMoney(manwon) {
  if (manwon == null) return '-'
  const eok = Math.floor(manwon / 10000)
  const rest = manwon % 10000
  if (eok === 0) return `${manwon.toLocaleString()}만`
  if (rest === 0) return `${eok}억`
  return `${eok}억 ${rest.toLocaleString()}만`
}

export default function App() {
  const [form, setForm] = useState({
    cashManwon: 12000,
    annualIncomeManwon: 6500,
    existingMonthlyDebtManwon: 0,
    monthlySavingManwon: 150,
    yearsLater: 0,
    housePriceGrowthRate: 2.0,
    savingReturnRate: 3.5,
    incomeGrowthRate: 3.0,
    mortgageInterestRate: 4.2,
    firstTimeBuyer: true,
    policyLoanEligible: false,
    mode: 'RESIDENCE',
    areaFilter: 'ALL',
    regionPrefix: '',
  })

  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(false)
  const [selectedId, setSelectedId] = useState(null)
  const [showSync, setShowSync] = useState(false)
  const [error, setError] = useState(null)

  const runSimulation = useCallback(async (payload) => {
    setLoading(true)
    setError(null)
    try {
      const res = await fetch(`${API_BASE}/api/simulate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      })
      if (!res.ok) throw new Error('백엔드 서버(8080)에 연결할 수 없습니다.')
      const data = await res.json()
      setResult(data)
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    const timer = setTimeout(() => runSimulation(form), 220)
    return () => clearTimeout(timer)
  }, [form, runSimulation])

  const updateField = (key, value) => setForm((prev) => ({ ...prev, [key]: value }))

  const budget = result?.budget
  const complexes = result?.topComplexes || []

  return (
    <div className="min-h-screen flex flex-col bg-slate-950 text-slate-100">
      {/* Header */}
      <header className="h-14 border-b border-slate-800 px-4 flex items-center justify-between bg-slate-900/80 backdrop-blur sticky top-0 z-30">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-lg bg-gradient-to-br from-emerald-400 to-sky-500 flex items-center justify-center text-slate-950 font-black">
            집
          </div>
          <div>
            <h1 className="font-bold text-sm leading-tight">집가치 지도</h1>
            <p className="text-[11px] text-slate-400">내 현금·연봉(DSR) 기반 최고의 집 역산 시뮬레이터</p>
          </div>
          {result?.dataSource && (
            <span
              className={`ml-2 px-2 py-0.5 rounded-full text-[10px] font-semibold border ${
                result.dataSource === 'LIVE_DB'
                  ? 'bg-emerald-500/15 text-emerald-300 border-emerald-500/40'
                  : 'bg-amber-500/15 text-amber-300 border-amber-500/40'
              }`}
            >
              {result.dataSource === 'LIVE_DB' ? 'Supabase 실시간 DB' : '샘플 미리보기 (공공 API 동기화 전)'}
            </span>
          )}
        </div>

        <button
          onClick={() => setShowSync(true)}
          className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 border border-slate-700 text-xs font-medium flex items-center gap-1.5 transition"
        >
          <Database className="w-3.5 h-3.5 text-emerald-400" />
          공공 API 동기화
        </button>
      </header>

      {/* Main 3-column layout */}
      <div className="flex-1 grid grid-cols-1 lg:grid-cols-12 gap-3 p-3 max-w-[1800px] w-full mx-auto">
        {/* Left: Financial & Preference Inputs */}
        <aside className="lg:col-span-3 bg-slate-900 border border-slate-800 rounded-2xl p-4 space-y-4 overflow-y-auto lg:max-h-[calc(100vh-5rem)]">
          <div className="flex items-center gap-2 text-sm font-bold text-white">
            <SlidersHorizontal className="w-4 h-4 text-emerald-400" />
            <span>내 자금 & 조건 입력</span>
          </div>

          {/* Mode Toggle */}
          <div className="grid grid-cols-2 gap-1.5 p-1 bg-slate-950 rounded-xl border border-slate-800">
            <button
              onClick={() => updateField('mode', 'RESIDENCE')}
              className={`py-2 rounded-lg text-xs font-bold flex items-center justify-center gap-1.5 transition ${
                form.mode === 'RESIDENCE'
                  ? 'bg-emerald-500 text-slate-950'
                  : 'text-slate-400 hover:text-white'
              }`}
            >
              <Home className="w-3.5 h-3.5" /> 실거주 우선
            </button>
            <button
              onClick={() => updateField('mode', 'INVESTMENT')}
              className={`py-2 rounded-lg text-xs font-bold flex items-center justify-center gap-1.5 transition ${
                form.mode === 'INVESTMENT'
                  ? 'bg-sky-500 text-slate-950'
                  : 'text-slate-400 hover:text-white'
              }`}
            >
              <TrendingUp className="w-3.5 h-3.5" /> 가치상승 우선
            </button>
          </div>

          {/* Cash */}
          <div>
            <div className="flex justify-between text-xs mb-1">
              <span className="text-slate-300">보유 현금</span>
              <span className="font-bold text-emerald-400">{formatMoney(form.cashManwon)}</span>
            </div>
            <input
              type="range"
              min={2000}
              max={60000}
              step={1000}
              value={form.cashManwon}
              onChange={(e) => updateField('cashManwon', Number(e.target.value))}
              className="w-full accent-emerald-400"
            />
          </div>

          {/* Annual Income */}
          <div>
            <div className="flex justify-between text-xs mb-1">
              <span className="text-slate-300">세전 연봉 (합산 가능)</span>
              <span className="font-bold text-sky-400">{formatMoney(form.annualIncomeManwon)}</span>
            </div>
            <input
              type="range"
              min={2500}
              max={25000}
              step={500}
              value={form.annualIncomeManwon}
              onChange={(e) => updateField('annualIncomeManwon', Number(e.target.value))}
              className="w-full accent-sky-400"
            />
          </div>

          {/* Monthly Saving */}
          <div>
            <div className="flex justify-between text-xs mb-1">
              <span className="text-slate-300">월 저축 가능액 (미래 계산용)</span>
              <span className="font-bold text-amber-400">월 {form.monthlySavingManwon}만</span>
            </div>
            <input
              type="range"
              min={0}
              max={600}
              step={10}
              value={form.monthlySavingManwon}
              onChange={(e) => updateField('monthlySavingManwon', Number(e.target.value))}
              className="w-full accent-amber-400"
            />
          </div>

          {/* Checkboxes */}
          <div className="grid grid-cols-2 gap-2 pt-1">
            <label className="flex items-center gap-2 bg-slate-950 border border-slate-800 rounded-xl px-3 py-2 cursor-pointer text-xs">
              <input
                type="checkbox"
                checked={form.firstTimeBuyer}
                onChange={(e) => updateField('firstTimeBuyer', e.target.checked)}
                className="accent-emerald-400"
              />
              <span>생애최초 (LTV 80%)</span>
            </label>
            <label className="flex items-center gap-2 bg-slate-950 border border-slate-800 rounded-xl px-3 py-2 cursor-pointer text-xs">
              <input
                type="checkbox"
                checked={form.policyLoanEligible}
                onChange={(e) => updateField('policyLoanEligible', e.target.checked)}
                className="accent-emerald-400"
              />
              <span>정책대출 우대</span>
            </label>
          </div>

          {/* Region & Area Filters */}
          <div className="space-y-2 pt-2 border-t border-slate-800">
            <div className="text-xs text-slate-400">지역 필터</div>
            <div className="grid grid-cols-4 gap-1.5">
              {[
                { label: '전체', val: '' },
                { label: '서울', val: '11' },
                { label: '경기', val: '41' },
                { label: '인천', val: '28' },
              ].map((r) => (
                <button
                  key={r.label}
                  onClick={() => updateField('regionPrefix', r.val)}
                  className={`py-1.5 rounded-lg text-xs font-medium border ${
                    form.regionPrefix === r.val
                      ? 'bg-emerald-500/20 border-emerald-400 text-emerald-300'
                      : 'bg-slate-950 border-slate-800 text-slate-400'
                  }`}
                >
                  {r.label}
                </button>
              ))}
            </div>

            <div className="text-xs text-slate-400 pt-1">희망 평형</div>
            <div className="grid grid-cols-4 gap-1.5">
              {[
                { label: '전체', val: 'ALL' },
                { label: '20평대', val: '59' },
                { label: '30평대', val: '84' },
                { label: '40평+', val: '101+' },
              ].map((a) => (
                <button
                  key={a.label}
                  onClick={() => updateField('areaFilter', a.val)}
                  className={`py-1.5 rounded-lg text-xs font-medium border ${
                    form.areaFilter === a.val
                      ? 'bg-sky-500/20 border-sky-400 text-sky-300'
                      : 'bg-slate-950 border-slate-800 text-slate-400'
                  }`}
                >
                  {a.label}
                </button>
              ))}
            </div>

            <div className="text-xs text-slate-400 pt-1">집값 상승 시나리오</div>
            <div className="grid grid-cols-3 gap-1.5">
              {[
                { label: '보합 0%', val: 0 },
                { label: '물가 2%', val: 2 },
                { label: '상승 4%', val: 4 },
              ].map((g) => (
                <button
                  key={g.label}
                  onClick={() => updateField('housePriceGrowthRate', g.val)}
                  className={`py-1.5 rounded-lg text-xs font-medium border ${
                    form.housePriceGrowthRate === g.val
                      ? 'bg-amber-500/20 border-amber-400 text-amber-300'
                      : 'bg-slate-950 border-slate-800 text-slate-400'
                  }`}
                >
                  {g.label}
                </button>
              ))}
            </div>
          </div>

          {/* Budget Summary Box */}
          {budget && (
            <div className="bg-slate-950 border border-slate-800 rounded-xl p-3.5 space-y-2 text-xs">
              <div className="text-slate-400 font-medium">{budget.appliedLoanRule}</div>
              <div className="flex justify-between">
                <span className="text-slate-400">{form.yearsLater === 0 ? '현재' : `${form.yearsLater}년 후`} 예상 현금</span>
                <span className="font-bold text-white">{formatMoney(budget.projectedCashManwon)}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">최대 대출 한도</span>
                <span className="font-bold text-sky-300">{formatMoney(budget.maxLoanManwon)}</span>
              </div>
              <div className="flex justify-between pt-2 border-t border-slate-800 text-sm">
                <span className="font-bold text-emerald-300">최대 매수 예산</span>
                <span className="font-black text-emerald-400">{formatMoney(budget.maxPurchaseBudgetManwon)}</span>
              </div>
              <div className="flex justify-between text-[11px] text-slate-400">
                <span>예상 월 원리금 (30년)</span>
                <span>
                  월 {budget.estimatedMonthlyPaymentManwon}만 (월급의 {budget.monthlyPaymentToIncomeRatio}%)
                </span>
              </div>
            </div>
          )}
        </aside>

        {/* Center: Map + N-year Time Machine Slider */}
        <main className="lg:col-span-5 flex flex-col gap-3 min-h-[520px] lg:max-h-[calc(100vh-5rem)]">
          {/* Time Machine Bar */}
          <div className="bg-slate-900 border border-slate-800 rounded-2xl p-4">
            <div className="flex items-center justify-between mb-2">
              <div className="flex items-center gap-2 text-sm font-bold">
                <Clock className="w-4 h-4 text-amber-400" />
                <span>
                  {form.yearsLater === 0
                    ? '지금 당장 살 수 있는 단지'
                    : `${form.yearsLater}년 후 내 집 마련 타임머신`}
                </span>
              </div>
              <span className="text-xs font-bold text-amber-400">
                예산 {budget ? formatMoney(budget.maxPurchaseBudgetManwon) : '-'}
              </span>
            </div>

            <input
              type="range"
              min={0}
              max={10}
              step={1}
              value={form.yearsLater}
              onChange={(e) => updateField('yearsLater', Number(e.target.value))}
              className="w-full accent-amber-400 mb-3"
            />

            {/* Milestone Quick Chips */}
            {result?.milestones && (
              <div className="grid grid-cols-4 gap-2">
                {result.milestones.map((m) => (
                  <button
                    key={m.yearsLater}
                    onClick={() => updateField('yearsLater', m.yearsLater)}
                    className={`p-2 rounded-xl border text-left transition ${
                      form.yearsLater === m.yearsLater
                        ? 'bg-amber-400/15 border-amber-400 text-white'
                        : 'bg-slate-950 border-slate-800 text-slate-400 hover:border-slate-700'
                    }`}
                  >
                    <div className="text-[11px] font-bold">
                      {m.yearsLater === 0 ? '지금' : `${m.yearsLater}년 후`}
                    </div>
                    <div className="text-xs font-black text-emerald-400">
                      {formatMoney(m.maxPurchaseBudgetManwon)}
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>

          {/* Map */}
          <div className="flex-1 bg-slate-900 border border-slate-800 rounded-2xl p-2 min-h-[380px] relative">
            {error && (
              <div className="absolute inset-0 z-20 bg-slate-950/85 flex items-center justify-center p-6 text-center rounded-2xl">
                <div className="max-w-sm space-y-2">
                  <div className="text-rose-400 font-bold text-sm">{error}</div>
                  <p className="text-xs text-slate-400">
                    Spring Boot 백엔드(`./gradlew bootRun`)를 먼저 실행해 주세요.
                  </p>
                </div>
              </div>
            )}
            <MapView complexes={complexes} selectedId={selectedId} onSelect={setSelectedId} />
          </div>
        </main>

        {/* Right: TOP 10 Ranked Complexes */}
        <section className="lg:col-span-4 bg-slate-900 border border-slate-800 rounded-2xl p-4 flex flex-col lg:max-h-[calc(100vh-5rem)]">
          <div className="flex items-center justify-between mb-3">
            <h2 className="font-bold text-sm flex items-center gap-1.5">
              <Sparkles className="w-4 h-4 text-emerald-400" />
              <span>내 기준 가치 TOP {complexes.length}</span>
            </h2>
            {loading && <span className="text-[11px] text-slate-400">계산 중...</span>}
          </div>

          <div className="flex-1 overflow-y-auto space-y-3 pr-1">
            {complexes.map((c) => {
              const isSelected = c.complexId === selectedId
              return (
                <div
                  key={`${c.complexId}-${c.areaType}`}
                  onClick={() => setSelectedId(c.complexId)}
                  className={`p-3.5 rounded-xl border cursor-pointer transition ${
                    isSelected
                      ? 'bg-slate-800/90 border-amber-400 ring-1 ring-amber-400/40'
                      : 'bg-slate-950/80 border-slate-800 hover:border-slate-700'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2 mb-2">
                    <div>
                      <div className="flex items-center gap-1.5">
                        <span className="px-1.5 py-0.5 rounded bg-emerald-500 text-slate-950 font-black text-[11px]">
                          #{c.rank}
                        </span>
                        <span className="font-bold text-sm text-white">{c.aptName}</span>
                        <span className="text-[11px] text-slate-400">전용 {c.areaType}㎡</span>
                      </div>
                      <div className="text-[11px] text-slate-400 mt-0.5">
                        {c.umdNm} · {c.buildYear || '-'}년식
                      </div>
                    </div>
                    <div className="text-right">
                      <div className="text-sm font-black text-emerald-400">
                        {formatMoney(c.projectedPriceManwon || c.recentAvgPriceManwon)}
                      </div>
                      <div className="text-[11px] text-amber-300 font-semibold">
                        총점 {c.totalScore}점
                      </div>
                    </div>
                  </div>

                  {/* Key Metrics Pills */}
                  <div className="flex flex-wrap gap-1.5 text-[11px] mb-2.5">
                    {c.dropRateFromPeak != null && (
                      <span className="px-2 py-0.5 rounded-md bg-rose-500/15 text-rose-300 border border-rose-500/30">
                        고점대비 -{c.dropRateFromPeak}%
                      </span>
                    )}
                    {c.jeonseRatio != null && (
                      <span className="px-2 py-0.5 rounded-md bg-sky-500/15 text-sky-300 border border-sky-500/30">
                        전세가율 {c.jeonseRatio}%
                      </span>
                    )}
                    {c.totalHouseholds && (
                      <span className="px-2 py-0.5 rounded-md bg-slate-800 text-slate-300 flex items-center gap-1">
                        <Building2 className="w-3 h-3" /> {c.totalHouseholds.toLocaleString()}세대
                      </span>
                    )}
                    {c.nearestSubwayName && (
                      <span className="px-2 py-0.5 rounded-md bg-slate-800 text-slate-300 flex items-center gap-1">
                        <Train className="w-3 h-3" /> {c.nearestSubwayName} {c.nearestSubwayDistM}m
                      </span>
                    )}
                    {c.parkingPerHousehold && (
                      <span className="px-2 py-0.5 rounded-md bg-slate-800 text-slate-300 flex items-center gap-1">
                        <Car className="w-3 h-3" /> {c.parkingPerHousehold}대
                      </span>
                    )}
                  </div>

                  {/* AI Briefing */}
                  <p className="text-xs text-slate-300 leading-relaxed bg-slate-900/90 rounded-lg p-2.5 border border-slate-800 mb-2.5">
                    {c.aiBriefing}
                  </p>

                  {/* Footer */}
                  <div className="flex items-center justify-between text-[11px]">
                    <span className="text-slate-400">
                      예상 월 원리금 <strong className="text-white">약 {c.estimatedMonthlyPaymentManwon}만</strong>
                    </span>
                    <a
                      href={c.naverSearchUrl}
                      target="_blank"
                      rel="noreferrer"
                      onClick={(e) => e.stopPropagation()}
                      className="text-emerald-400 hover:text-emerald-300 font-semibold flex items-center gap-1"
                    >
                      네이버 매물 보기 <ExternalLink className="w-3 h-3" />
                    </a>
                  </div>
                </div>
              )
            })}
          </div>
        </section>
      </div>

      {showSync && (
        <SyncModal
          onClose={() => setShowSync(false)}
          onSynced={() => runSimulation(form)}
        />
      )}
    </div>
  )
}
