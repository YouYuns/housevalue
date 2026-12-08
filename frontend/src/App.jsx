import React, { useEffect, useState, useCallback } from 'react'
import {
  Send,
  Clock,
  Sparkles,
  ExternalLink,
  Database,
  SlidersHorizontal,
  Building2,
  Train,
  Car,
  RotateCcw,
  ChevronDown,
  ChevronUp,
} from 'lucide-react'
import MapView from './components/MapView'
import SyncModal from './components/SyncModal'

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')
const STORAGE_KEY = 'housevalue_saved_profile_v1'

const DEFAULT_FORM = {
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
}

const EXAMPLE_PROMPTS = [
  '현금 8천, 연봉 5500, 월 150 저축, 3년 뒤 서울 20평대',
  '현금 2억, 부부합산 1억 2천, 경기 30평대 투자',
  '생애최초 신혼, 현금 1억, 연봉 7천, 지금 서울',
  '5년 뒤로 바꿔줘',
]

function formatMoney(manwon) {
  if (manwon == null) return '-'
  const eok = Math.floor(manwon / 10000)
  const rest = manwon % 10000
  if (eok === 0) return `${manwon.toLocaleString()}만`
  if (rest === 0) return `${eok}억`
  return `${eok}억 ${rest.toLocaleString()}만`
}

export default function App() {
  const [form, setForm] = useState(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY)
      return saved ? { ...DEFAULT_FORM, ...JSON.parse(saved) } : DEFAULT_FORM
    } catch {
      return DEFAULT_FORM
    }
  })

  const [chatInput, setChatInput] = useState('')
  const [assistantMsg, setAssistantMsg] = useState(
    '내 상황을 말하듯 입력해 보세요. 조건을 자동으로 저장하고 지도와 TOP 10을 뽑아드립니다.'
  )
  const [showAdvanced, setShowAdvanced] = useState(false)
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(false)
  const [selectedId, setSelectedId] = useState(null)
  const [showSync, setShowSync] = useState(false)
  const [error, setError] = useState(null)

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(form))
    } catch {}
  }, [form])

  const runSimulation = useCallback(async (payload) => {
    setLoading(true)
    setError(null)
    try {
      const res = await fetch(`${API_BASE}/api/simulate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      })
      if (!res.ok) throw new Error('백엔드 서버 응답을 기다리는 중입니다. 잠시 후 다시 시도해 주세요.')
      const data = await res.json()
      setResult(data)
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    const timer = setTimeout(() => runSimulation(form), 200)
    return () => clearTimeout(timer)
  }, [form, runSimulation])

  const handleChatSubmit = async (textOverride) => {
    const text = (textOverride ?? chatInput).trim()
    if (!text) return
    setLoading(true)
    setError(null)
    try {
      const res = await fetch(`${API_BASE}/api/chat-simulate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ message: text, currentForm: form }),
      })
      if (!res.ok) throw new Error('AI 조건 분석 요청에 실패했습니다.')
      const data = await res.json()
      setForm(data.updatedForm)
      setResult(data.simulation)
      setAssistantMsg(data.assistantReply)
      setSelectedId(null)
      setChatInput('')
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const updateField = (key, value) => setForm((prev) => ({ ...prev, [key]: value }))
  const resetProfile = () => {
    setForm(DEFAULT_FORM)
    setAssistantMsg('조건을 기본값으로 초기화했습니다.')
  }

  const budget = result?.budget
  const complexes = result?.topComplexes || []

  const regionLabel =
    form.regionPrefix === '11' ? '서울' : form.regionPrefix === '41' ? '경기' : form.regionPrefix === '28' ? '인천' : '전체 지역'
  const areaLabel =
    form.areaFilter === '59' ? '20평대' : form.areaFilter === '84' ? '30평대' : form.areaFilter === '101+' ? '40평+' : '전체 평형'

  return (
    <div className="min-h-screen flex flex-col bg-slate-950 text-slate-100">
      {/* Header */}
      <header className="h-14 border-b border-slate-800 px-4 flex items-center justify-between bg-slate-900/90 backdrop-blur sticky top-0 z-30">
        <div className="flex items-center gap-2.5">
          <div className="w-8 h-8 rounded-lg bg-gradient-to-br from-emerald-400 to-sky-500 flex items-center justify-center text-slate-950 font-black">
            집
          </div>
          <div>
            <h1 className="font-bold text-sm leading-tight">집가치 지도</h1>
            <p className="text-[11px] text-slate-400">말로 물어보는 내 집 마련 역산 지도</p>
          </div>
          {result?.dataSource && (
            <span
              className={`hidden sm:inline-block ml-2 px-2 py-0.5 rounded-full text-[10px] font-semibold border ${
                result.dataSource === 'LIVE_DB'
                  ? 'bg-emerald-500/15 text-emerald-300 border-emerald-500/40'
                  : 'bg-amber-500/15 text-amber-300 border-amber-500/40'
              }`}
            >
              {result.dataSource === 'LIVE_DB' ? '실시간 DB' : '샘플 미리보기'}
            </span>
          )}
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => setShowAdvanced((v) => !v)}
            className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 border border-slate-700 text-xs font-medium flex items-center gap-1.5 transition"
          >
            <SlidersHorizontal className="w-3.5 h-3.5 text-sky-400" />
            세부 조정
            {showAdvanced ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
          </button>
          <button
            onClick={() => setShowSync(true)}
            className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 border border-slate-700 text-xs font-medium flex items-center gap-1.5 transition"
          >
            <Database className="w-3.5 h-3.5 text-emerald-400" />
            공공 API 동기화
          </button>
        </div>
      </header>

      {/* Top AI Chat Command Bar */}
      <section className="border-b border-slate-800 bg-slate-900/60 px-4 py-3">
        <div className="max-w-[1600px] mx-auto space-y-2.5">
          <form
            onSubmit={(e) => {
              e.preventDefault()
              handleChatSubmit()
            }}
            className="flex gap-2"
          >
            <div className="relative flex-1">
              <Sparkles className="w-4 h-4 text-emerald-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
              <input
                value={chatInput}
                onChange={(e) => setChatInput(e.target.value)}
                placeholder='예: "현금 1억, 연봉 6천, 월 150 저축, 3년 뒤 서울 20평대 실거주 찾아줘"'
                className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-slate-950 border border-slate-700 focus:border-emerald-400 focus:outline-none text-sm text-white placeholder:text-slate-500"
              />
            </div>
            <button
              type="submit"
              disabled={loading}
              className="px-5 py-2.5 rounded-xl bg-emerald-500 hover:bg-emerald-400 disabled:opacity-50 text-slate-950 font-bold text-sm flex items-center gap-1.5 shrink-0 transition"
            >
              <Send className="w-4 h-4" />
              <span>분석</span>
            </button>
          </form>

          {/* AI Reply + Quick Example Chips */}
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="text-emerald-300/90 flex items-center gap-1.5">
              <span className="font-bold">AI:</span>
              <span>{assistantMsg}</span>
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              {EXAMPLE_PROMPTS.map((p) => (
                <button
                  key={p}
                  onClick={() => handleChatSubmit(p)}
                  className="px-2.5 py-1 rounded-full bg-slate-800/90 hover:bg-slate-700 border border-slate-700 text-[11px] text-slate-300 transition"
                >
                  {p}
                </button>
              ))}
            </div>
          </div>

          {/* Saved Active Condition Pills */}
          <div className="flex flex-wrap items-center gap-1.5 text-[11px] pt-1">
            <span className="text-slate-500 mr-1">저장된 내 조건:</span>
            <span className="px-2.5 py-0.5 rounded-full bg-emerald-500/15 text-emerald-300 border border-emerald-500/30 font-semibold">
              현금 {formatMoney(form.cashManwon)}
            </span>
            <span className="px-2.5 py-0.5 rounded-full bg-sky-500/15 text-sky-300 border border-sky-500/30 font-semibold">
              연봉 {formatMoney(form.annualIncomeManwon)}
            </span>
            <span className="px-2.5 py-0.5 rounded-full bg-amber-500/15 text-amber-300 border border-amber-500/30 font-semibold">
              월 저축 {form.monthlySavingManwon}만
            </span>
            <span className="px-2.5 py-0.5 rounded-full bg-slate-800 text-slate-200 border border-slate-700">
              {form.yearsLater === 0 ? '지금 당장' : `${form.yearsLater}년 후`}
            </span>
            <span className="px-2.5 py-0.5 rounded-full bg-slate-800 text-slate-200 border border-slate-700">
              {regionLabel} · {areaLabel}
            </span>
            <span className="px-2.5 py-0.5 rounded-full bg-slate-800 text-slate-200 border border-slate-700">
              {form.mode === 'INVESTMENT' ? '가치상승 우선' : '실거주 우선'}
            </span>
            {budget && (
              <span className="px-2.5 py-0.5 rounded-full bg-emerald-400 text-slate-950 font-black ml-auto">
                최대 예산 {formatMoney(budget.maxPurchaseBudgetManwon)} (월 {budget.estimatedMonthlyPaymentManwon}만)
              </span>
            )}
            <button
              onClick={resetProfile}
              title="조건 초기화"
              className="p-1 text-slate-400 hover:text-white"
            >
              <RotateCcw className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      </section>

      {/* Optional Collapsible Advanced Sliders */}
      {showAdvanced && (
        <div className="border-b border-slate-800 bg-slate-900/90 px-4 py-3">
          <div className="max-w-[1600px] mx-auto grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 text-xs">
            <div>
              <div className="flex justify-between mb-1">
                <span className="text-slate-400">보유 현금</span>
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
            <div>
              <div className="flex justify-between mb-1">
                <span className="text-slate-400">세전 연봉</span>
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
            <div>
              <div className="flex justify-between mb-1">
                <span className="text-slate-400">월 저축액</span>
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
            <div className="flex items-center gap-3">
              <label className="flex items-center gap-1.5 cursor-pointer">
                <input
                  type="checkbox"
                  checked={form.firstTimeBuyer}
                  onChange={(e) => updateField('firstTimeBuyer', e.target.checked)}
                  className="accent-emerald-400"
                />
                <span>생애최초</span>
              </label>
              <label className="flex items-center gap-1.5 cursor-pointer">
                <input
                  type="checkbox"
                  checked={form.policyLoanEligible}
                  onChange={(e) => updateField('policyLoanEligible', e.target.checked)}
                  className="accent-emerald-400"
                />
                <span>정책대출</span>
              </label>
              <button
                onClick={() => updateField('mode', form.mode === 'RESIDENCE' ? 'INVESTMENT' : 'RESIDENCE')}
                className="ml-auto px-2.5 py-1 rounded-lg bg-slate-800 border border-slate-700 font-semibold"
              >
                {form.mode === 'RESIDENCE' ? '실거주 → 투자' : '투자 → 실거주'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Clean 2-Column Workspace: Wide Map + TOP 10 */}
      <div className="flex-1 grid grid-cols-1 lg:grid-cols-12 gap-3 p-3 max-w-[1600px] w-full mx-auto">
        {/* Left/Center: Time Machine + Map */}
        <main className="lg:col-span-7 flex flex-col gap-3 min-h-[540px] lg:max-h-[calc(100vh-13.5rem)]">
          {/* Compact Time Machine */}
          <div className="bg-slate-900 border border-slate-800 rounded-2xl px-4 py-3 flex flex-col sm:flex-row sm:items-center gap-3">
            <div className="flex items-center gap-2 text-xs font-bold shrink-0">
              <Clock className="w-4 h-4 text-amber-400" />
              <span>{form.yearsLater === 0 ? '지금' : `${form.yearsLater}년 후`}</span>
            </div>
            <input
              type="range"
              min={0}
              max={10}
              step={1}
              value={form.yearsLater}
              onChange={(e) => updateField('yearsLater', Number(e.target.value))}
              className="flex-1 accent-amber-400"
            />
            {result?.milestones && (
              <div className="flex gap-1.5 shrink-0">
                {result.milestones.map((m) => (
                  <button
                    key={m.yearsLater}
                    onClick={() => updateField('yearsLater', m.yearsLater)}
                    className={`px-2.5 py-1 rounded-lg border text-[11px] font-bold transition ${
                      form.yearsLater === m.yearsLater
                        ? 'bg-amber-400 text-slate-950 border-amber-300'
                        : 'bg-slate-950 border-slate-800 text-slate-300 hover:border-slate-700'
                    }`}
                  >
                    {m.yearsLater === 0 ? '지금' : `${m.yearsLater}년`} · {formatMoney(m.maxPurchaseBudgetManwon)}
                  </button>
                ))}
              </div>
            )}
          </div>

          {/* Map */}
          <div className="flex-1 bg-slate-900 border border-slate-800 rounded-2xl p-2 min-h-[420px] relative">
            {error && (
              <div className="absolute inset-0 z-20 bg-slate-950/85 flex items-center justify-center p-6 text-center rounded-2xl">
                <div className="max-w-sm space-y-2">
                  <div className="text-amber-300 font-bold text-sm">{error}</div>
                  <p className="text-xs text-slate-400">
                    무료 서버가 잠에서 깨는 중일 수 있습니다. 20~30초 후 다시 분석을 눌러보세요.
                  </p>
                </div>
              </div>
            )}
            <MapView complexes={complexes} selectedId={selectedId} onSelect={setSelectedId} />
          </div>
        </main>

        {/* Right: TOP 10 Cards */}
        <section className="lg:col-span-5 bg-slate-900 border border-slate-800 rounded-2xl p-4 flex flex-col lg:max-h-[calc(100vh-13.5rem)]">
          <div className="flex items-center justify-between mb-3">
            <h2 className="font-bold text-sm flex items-center gap-1.5">
              <Sparkles className="w-4 h-4 text-emerald-400" />
              <span>내 조건 가치 TOP {complexes.length}</span>
            </h2>
            {loading && <span className="text-[11px] text-emerald-400">계산 중...</span>}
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

                  <div className="flex flex-wrap gap-1.5 text-[11px] mb-2">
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

                  <p className="text-xs text-slate-300 leading-relaxed bg-slate-900/90 rounded-lg p-2.5 border border-slate-800 mb-2">
                    {c.aiBriefing}
                  </p>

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
