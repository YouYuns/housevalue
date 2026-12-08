import React, { useEffect, useState, useCallback, useRef } from 'react'
import {
  Send,
  Sparkles,
  ExternalLink,
  Database,
  SlidersHorizontal,
  Building2,
  Train,
  Car,
  RotateCcw,
  Home,
  LogOut,
  CheckCircle2,
} from 'lucide-react'
import MapView from './components/MapView'
import SyncModal from './components/SyncModal'

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')
const STORAGE_KEY = 'housevalue_saved_profile_v1'
const AUTH_TOKEN_KEY = 'zippin_auth_token_v1'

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
  '5년 뒤에는 어디까지 살 수 있어?',
]

function formatMoney(manwon) {
  if (manwon == null) return '-'
  const eok = Math.floor(manwon / 10000)
  const rest = manwon % 10000
  if (eok === 0) return `${manwon.toLocaleString()}만 원`
  if (rest === 0) return `${eok}억`
  return `${eok}억 ${rest.toLocaleString()}만`
}

function toPyeongLabel(areaType) {
  if (!areaType) return ''
  if (areaType <= 65) return '20평대'
  if (areaType <= 92) return '30평대'
  return '40평대+'
}

function toWalkMin(distM) {
  if (!distM) return null
  return Math.max(1, Math.round(distM / 75))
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
    '가진 돈과 연봉을 편하게 말해 주세요. 지금과 몇 년 뒤 살 수 있는 최고의 아파트를 찾아드릴게요.'
  )
  const [showAdvanced, setShowAdvanced] = useState(false)
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(false)
  const [selectedId, setSelectedId] = useState(null)
  const [showSync, setShowSync] = useState(false)
  const [error, setError] = useState(null)
  const [user, setUser] = useState(null)
  const [authLoading, setAuthLoading] = useState(false)
  const [saveStatus, setSaveStatus] = useState('idle') // 'idle' | 'saving' | 'saved'
  const skipNextSaveRef = useRef(false)

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(form))
    } catch {}
  }, [form])

  const syncProfileToServer = useCallback(async (profileToSave, summaryText) => {
    const token = localStorage.getItem(AUTH_TOKEN_KEY)
    if (!token) return
    setSaveStatus('saving')
    try {
      const res = await fetch(`${API_BASE}/api/auth/profile`, {
        method: 'PUT',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({ profile: profileToSave, lastChatSummary: summaryText }),
      })
      if (res.ok) {
        setSaveStatus('saved')
      } else {
        setSaveStatus('idle')
      }
    } catch {
      setSaveStatus('idle')
    }
  }, [])

  // 카카오 OAuth 콜백 처리 및 기존 로그인 세션 복원
  useEffect(() => {
    const params = new URLSearchParams(window.location.search)
    const code = params.get('code')

    async function initAuth() {
      if (code && window.location.pathname.includes('/auth/kakao/callback')) {
        setAuthLoading(true)
        try {
          const redirectUri = `${window.location.origin}/auth/kakao/callback`
          const res = await fetch(`${API_BASE}/api/auth/kakao/callback`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ code, redirectUri }),
          })
          const data = await res.json()
          window.history.replaceState({}, '', '/')
          if (!res.ok) throw new Error(data.error || '카카오 로그인에 실패했습니다.')

          localStorage.setItem(AUTH_TOKEN_KEY, data.token)
          setUser(data.user)
          if (data.user?.profile) {
            skipNextSaveRef.current = true
            setForm((prev) => ({ ...prev, ...data.user.profile }))
            setAssistantMsg(
              `${data.user.nickname}님 반가워요! 저장해 둔 내 조건을 자동으로 불러왔어요.`
            )
            setSaveStatus('saved')
          } else {
            await syncProfileToServer(form, assistantMsg)
            setAssistantMsg(
              `${data.user.nickname}님 환영해요! 지금 입력된 조건을 계정에 저장해 두었어요.`
            )
          }
        } catch (e) {
          setError(e.message)
          window.history.replaceState({}, '', '/')
        } finally {
          setAuthLoading(false)
        }
        return
      }

      const token = localStorage.getItem(AUTH_TOKEN_KEY)
      if (!token) return
      try {
        const res = await fetch(`${API_BASE}/api/auth/me`, {
          headers: { Authorization: `Bearer ${token}` },
        })
        if (!res.ok) {
          localStorage.removeItem(AUTH_TOKEN_KEY)
          return
        }
        const data = await res.json()
        setUser(data.user)
        if (data.user?.profile) {
          skipNextSaveRef.current = true
          setForm((prev) => ({ ...prev, ...data.user.profile }))
          setSaveStatus('saved')
        }
      } catch {}
    }

    initAuth()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // 로그인 상태에서 조건이 변경되면 자동으로 DB에 저장
  useEffect(() => {
    if (!user) return
    if (skipNextSaveRef.current) {
      skipNextSaveRef.current = false
      return
    }
    const timer = setTimeout(() => {
      syncProfileToServer(form, assistantMsg)
    }, 800)
    return () => clearTimeout(timer)
  }, [form, user, assistantMsg, syncProfileToServer])

  const handleKakaoLogin = async () => {
    setAuthLoading(true)
    setError(null)
    try {
      const res = await fetch(`${API_BASE}/api/auth/kakao/config`)
      const data = await res.json()
      if (!data.configured || !data.clientId) {
        throw new Error('서버에 KAKAO_REST_API_KEY가 아직 설정되지 않았습니다.')
      }
      const redirectUri = `${window.location.origin}/auth/kakao/callback`
      window.location.href =
        `https://kauth.kakao.com/oauth/authorize?client_id=${encodeURIComponent(data.clientId)}` +
        `&redirect_uri=${encodeURIComponent(redirectUri)}&response_type=code`
    } catch (e) {
      setError(e.message)
      setAuthLoading(false)
    }
  }

  const handleLogout = () => {
    localStorage.removeItem(AUTH_TOKEN_KEY)
    setUser(null)
    setSaveStatus('idle')
  }

  const runSimulation = useCallback(async (payload) => {
    setLoading(true)
    setError(null)
    try {
      const res = await fetch(`${API_BASE}/api/simulate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      })
      if (!res.ok) throw new Error('서버를 깨우는 중입니다. 잠시 후 다시 시도해 주세요.')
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
      if (!res.ok) throw new Error('요청을 처리하지 못했습니다. 잠시 후 다시 눌러주세요.')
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
    setAssistantMsg('조건을 처음 상태로 되돌렸어요.')
  }

  const budget = result?.budget
  const complexes = result?.topComplexes || []

  const regionLabel =
    form.regionPrefix === '11' ? '서울' : form.regionPrefix === '41' ? '경기' : form.regionPrefix === '28' ? '인천' : '수도권 전체'
  const areaLabel =
    form.areaFilter === '59' ? '20평대' : form.areaFilter === '84' ? '30평대' : form.areaFilter === '101+' ? '40평대+' : '평형 전체'

  return (
    <div className="min-h-screen flex flex-col bg-[#F5F7FA] text-slate-900">
      {/* Clean Light Header */}
      <header className="bg-white border-b border-slate-200/80 sticky top-0 z-30">
        <div className="max-w-[1440px] mx-auto px-4 h-14 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <img src="/favicon.svg" alt="ZIPPIN" className="w-8 h-8 rounded-xl shadow-sm" />
            <div className="flex items-baseline gap-1.5">
              <span className="font-black text-base tracking-tight text-slate-900">집핀</span>
              <span className="text-[11px] font-extrabold tracking-widest text-blue-600">ZIPPIN</span>
            </div>
            <span className="hidden sm:inline text-xs text-slate-400 font-medium ml-1">
              내 돈으로 꽂는 내 집 핀
            </span>
          </div>

          <div className="flex items-center gap-2">
            {user ? (
              <div className="flex items-center gap-1.5 pl-1.5 pr-2 py-1 rounded-xl bg-slate-50 border border-slate-200">
                {user.profileImageUrl ? (
                  <img
                    src={user.profileImageUrl}
                    alt={user.nickname}
                    className="w-6 h-6 rounded-full object-cover"
                  />
                ) : (
                  <div className="w-6 h-6 rounded-full bg-[#FEE500] text-[#191919] text-[11px] font-black flex items-center justify-center">
                    {user.nickname?.slice(0, 1)}
                  </div>
                )}
                <span className="text-xs font-bold text-slate-800 max-w-[80px] truncate">
                  {user.nickname}
                </span>
                {saveStatus === 'saved' && (
                  <span
                    title="내 조건이 계정에 자동 저장됨"
                    className="hidden sm:inline-flex items-center gap-0.5 text-[10px] font-semibold text-emerald-600 bg-emerald-50 px-1.5 py-0.5 rounded-md"
                  >
                    <CheckCircle2 className="w-3 h-3" />
                    저장됨
                  </span>
                )}
                <button
                  onClick={handleLogout}
                  title="로그아웃"
                  className="p-1 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-200/60 transition"
                >
                  <LogOut className="w-3.5 h-3.5" />
                </button>
              </div>
            ) : (
              <button
                onClick={handleKakaoLogin}
                disabled={authLoading}
                className="px-3 py-1.5 rounded-xl text-xs font-extrabold bg-[#FEE500] hover:bg-[#F5DC00] disabled:opacity-60 text-[#191919] flex items-center gap-1.5 shadow-sm transition"
              >
                <svg className="w-3.5 h-3.5" viewBox="0 0 24 24" fill="currentColor">
                  <path d="M12 3C6.48 3 2 6.58 2 11c0 2.83 1.87 5.32 4.68 6.72-.2.74-.73 2.68-.84 3.1-.13.52.19.51.4.37.17-.11 2.62-1.78 3.68-2.5.68.1 1.37.15 2.08.15 5.52 0 10-3.58 10-8s-4.48-8-10-8z" />
                </svg>
                <span>{authLoading ? '로그인 중...' : '카카오 로그인'}</span>
              </button>
            )}
            <button
              onClick={() => setShowAdvanced((v) => !v)}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold flex items-center gap-1.5 border transition ${
                showAdvanced
                  ? 'bg-blue-50 border-blue-300 text-blue-700'
                  : 'bg-white border-slate-200 text-slate-600 hover:bg-slate-50'
              }`}
            >
              <SlidersHorizontal className="w-3.5 h-3.5" />
              직접 조절
            </button>
            <button
              onClick={() => setShowSync(true)}
              title="공공 API 실거래가 동기화"
              className="p-2 rounded-xl bg-white border border-slate-200 text-slate-500 hover:text-blue-600 hover:border-blue-200 transition"
            >
              <Database className="w-4 h-4" />
            </button>
          </div>
        </div>
      </header>

      {/* Friendly Hero Search / Chat Area */}
      <section className="bg-white border-b border-slate-200/80">
        <div className="max-w-[1440px] mx-auto px-4 py-5 space-y-3.5">
          <div className="flex flex-col md:flex-row md:items-end justify-between gap-3">
            <div>
              <h1 className="text-xl sm:text-2xl font-extrabold text-slate-900 tracking-tight">
                {form.yearsLater === 0
                  ? '지금 내 돈으로 어디까지 살 수 있을까?'
                  : `${form.yearsLater}년 뒤, 내 돈으로 어디까지 살 수 있을까?`}
              </h1>
              <p className="text-xs sm:text-sm text-slate-500 mt-1 flex items-center gap-1.5">
                <Sparkles className="w-4 h-4 text-blue-600 shrink-0" />
                <span>{assistantMsg}</span>
              </p>
            </div>

            {/* Easy Budget Highlight Pill */}
            {budget && (
              <div className="flex items-center gap-3 bg-blue-50/80 border border-blue-100 rounded-2xl px-4 py-2.5 shrink-0">
                <div>
                  <div className="text-[11px] font-semibold text-blue-600">
                    {form.yearsLater === 0 ? '지금' : `${form.yearsLater}년 뒤`} 살 수 있는 최대 집값
                  </div>
                  <div className="text-lg font-black text-slate-900 leading-tight">
                    {formatMoney(budget.maxPurchaseBudgetManwon)}
                  </div>
                </div>
                <div className="h-8 w-px bg-blue-200/80" />
                <div className="text-right">
                  <div className="text-[11px] text-slate-500">한 달 대출금 (30년)</div>
                  <div className="text-sm font-bold text-slate-800">
                    약 {budget.estimatedMonthlyPaymentManwon}만 원
                  </div>
                </div>
              </div>
            )}
          </div>

          {/* One-line Natural Language Input */}
          <form
            onSubmit={(e) => {
              e.preventDefault()
              handleChatSubmit()
            }}
            className="flex gap-2"
          >
            <input
              value={chatInput}
              onChange={(e) => setChatInput(e.target.value)}
              placeholder='편하게 말해 보세요! 예) "현금 1억, 연봉 6천, 월 150 저축, 3년 뒤 서울 20평대"'
              className="flex-1 px-4 py-3 rounded-2xl bg-[#F5F7FA] border border-slate-200 focus:bg-white focus:border-blue-500 focus:ring-2 focus:ring-blue-500/15 focus:outline-none text-sm text-slate-900 placeholder:text-slate-400 transition"
            />
            <button
              type="submit"
              disabled={loading}
              className="px-5 py-3 rounded-2xl bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white font-bold text-sm flex items-center gap-1.5 shadow-sm shrink-0 transition"
            >
              <Send className="w-4 h-4" />
              <span>찾기</span>
            </button>
          </form>

          {/* Quick Example Chips + Saved Condition Summary */}
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="text-[11px] font-semibold text-slate-400 mr-1">이렇게 물어보세요</span>
              {EXAMPLE_PROMPTS.map((p) => (
                <button
                  key={p}
                  onClick={() => handleChatSubmit(p)}
                  className="px-3 py-1 rounded-full bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-600 text-xs font-medium transition"
                >
                  “{p}”
                </button>
              ))}
            </div>

            <div className="flex flex-wrap items-center gap-1.5 text-xs">
              <span className="px-2.5 py-1 rounded-full bg-white border border-slate-200 text-slate-700 font-semibold">
                현금 {formatMoney(form.cashManwon)}
              </span>
              <span className="px-2.5 py-1 rounded-full bg-white border border-slate-200 text-slate-700 font-semibold">
                연봉 {formatMoney(form.annualIncomeManwon)}
              </span>
              <span className="px-2.5 py-1 rounded-full bg-white border border-slate-200 text-slate-700 font-semibold">
                월 저축 {form.monthlySavingManwon}만
              </span>
              <span className="px-2.5 py-1 rounded-full bg-white border border-slate-200 text-slate-600">
                {regionLabel} · {areaLabel}
              </span>
              <button
                onClick={resetProfile}
                title="조건 초기화"
                className="p-1.5 rounded-full text-slate-400 hover:text-slate-700 hover:bg-slate-100 transition"
              >
                <RotateCcw className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        </div>
      </section>

      {/* Optional Simple Sliders Drawer */}
      {showAdvanced && (
        <div className="bg-slate-50 border-b border-slate-200 px-4 py-4">
          <div className="max-w-[1440px] mx-auto grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 text-xs">
            <div className="bg-white p-3 rounded-xl border border-slate-200">
              <div className="flex justify-between mb-1.5">
                <span className="text-slate-500 font-medium">지금 가진 현금</span>
                <span className="font-bold text-blue-600">{formatMoney(form.cashManwon)}</span>
              </div>
              <input
                type="range"
                min={2000}
                max={60000}
                step={1000}
                value={form.cashManwon}
                onChange={(e) => updateField('cashManwon', Number(e.target.value))}
                className="w-full accent-blue-600"
              />
            </div>
            <div className="bg-white p-3 rounded-xl border border-slate-200">
              <div className="flex justify-between mb-1.5">
                <span className="text-slate-500 font-medium">세전 연봉</span>
                <span className="font-bold text-blue-600">{formatMoney(form.annualIncomeManwon)}</span>
              </div>
              <input
                type="range"
                min={2500}
                max={25000}
                step={500}
                value={form.annualIncomeManwon}
                onChange={(e) => updateField('annualIncomeManwon', Number(e.target.value))}
                className="w-full accent-blue-600"
              />
            </div>
            <div className="bg-white p-3 rounded-xl border border-slate-200">
              <div className="flex justify-between mb-1.5">
                <span className="text-slate-500 font-medium">매달 모으는 돈</span>
                <span className="font-bold text-emerald-600">월 {form.monthlySavingManwon}만 원</span>
              </div>
              <input
                type="range"
                min={0}
                max={600}
                step={10}
                value={form.monthlySavingManwon}
                onChange={(e) => updateField('monthlySavingManwon', Number(e.target.value))}
                className="w-full accent-emerald-600"
              />
            </div>
            <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-3">
              <label className="flex items-center gap-1.5 cursor-pointer font-medium text-slate-700">
                <input
                  type="checkbox"
                  checked={form.firstTimeBuyer}
                  onChange={(e) => updateField('firstTimeBuyer', e.target.checked)}
                  className="accent-blue-600"
                />
                첫 집 구매
              </label>
              <label className="flex items-center gap-1.5 cursor-pointer font-medium text-slate-700">
                <input
                  type="checkbox"
                  checked={form.policyLoanEligible}
                  onChange={(e) => updateField('policyLoanEligible', e.target.checked)}
                  className="accent-blue-600"
                />
                신혼·특례대출
              </label>
              <button
                onClick={() => updateField('mode', form.mode === 'RESIDENCE' ? 'INVESTMENT' : 'RESIDENCE')}
                className="ml-auto px-2.5 py-1 rounded-lg bg-blue-50 text-blue-700 font-bold"
              >
                {form.mode === 'RESIDENCE' ? '살기 좋은 집 우선' : '오를 만한 집 우선'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Main Content: Friendly Map + Easy TOP 10 List */}
      <div className="flex-1 max-w-[1440px] w-full mx-auto p-4 grid grid-cols-1 lg:grid-cols-12 gap-4">
        {/* Left: Future Timeline Tabs + Map */}
        <main className="lg:col-span-7 flex flex-col gap-3 min-h-[520px] lg:max-h-[calc(100vh-14.5rem)]">
          {/* Simple Year Selector Buttons */}
          {result?.milestones && (
            <div className="bg-white rounded-2xl p-2 border border-slate-200/80 shadow-sm grid grid-cols-4 gap-2">
              {result.milestones.map((m) => {
                const active = form.yearsLater === m.yearsLater
                return (
                  <button
                    key={m.yearsLater}
                    onClick={() => updateField('yearsLater', m.yearsLater)}
                    className={`py-2 px-3 rounded-xl text-left transition ${
                      active
                        ? 'bg-blue-600 text-white shadow-sm'
                        : 'bg-slate-50 text-slate-700 hover:bg-slate-100'
                    }`}
                  >
                    <div className={`text-[11px] font-semibold ${active ? 'text-blue-100' : 'text-slate-500'}`}>
                      {m.yearsLater === 0 ? '지금 당장' : `${m.yearsLater}년 뒤`}
                    </div>
                    <div className="text-sm font-extrabold">
                      {formatMoney(m.maxPurchaseBudgetManwon)}
                    </div>
                  </button>
                )
              })}
            </div>
          )}

          {/* Map Box */}
          <div className="flex-1 bg-white rounded-2xl p-2 border border-slate-200/80 shadow-sm min-h-[420px] relative">
            {error && (
              <div className="absolute inset-0 z-20 bg-white/90 backdrop-blur-sm flex items-center justify-center p-6 text-center rounded-2xl">
                <div className="max-w-sm space-y-2">
                  <div className="text-blue-600 font-bold text-sm">{error}</div>
                  <p className="text-xs text-slate-500">
                    무료 서버가 처음 깨어날 때 20~30초 정도 걸릴 수 있어요. 잠시 후 다시 눌러주세요.
                  </p>
                </div>
              </div>
            )}
            <MapView complexes={complexes} selectedId={selectedId} onSelect={setSelectedId} />
          </div>
        </main>

        {/* Right: Friendly TOP 10 Cards */}
        <section className="lg:col-span-5 bg-white rounded-2xl p-4 border border-slate-200/80 shadow-sm flex flex-col lg:max-h-[calc(100vh-14.5rem)]">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h2 className="font-extrabold text-base text-slate-900">
                추천 아파트 TOP {complexes.length}
              </h2>
              <p className="text-xs text-slate-400">
                {form.mode === 'INVESTMENT' ? '저평가 · 가치상승 기준으로 골랐어요' : '역세권 · 살기 좋은 기준으로 골랐어요'}
              </p>
            </div>
            {loading && <span className="text-xs font-semibold text-blue-600">찾는 중...</span>}
          </div>

          <div className="flex-1 overflow-y-auto space-y-3 pr-1">
            {complexes.map((c) => {
              const isSelected = c.complexId === selectedId
              const walkMin = toWalkMin(c.nearestSubwayDistM)
              return (
                <div
                  key={`${c.complexId}-${c.areaType}`}
                  onClick={() => setSelectedId(c.complexId)}
                  className={`p-4 rounded-2xl border cursor-pointer transition ${
                    isSelected
                      ? 'bg-blue-50/60 border-blue-500 ring-2 ring-blue-500/15'
                      : 'bg-white border-slate-200/90 hover:border-blue-300 hover:shadow-sm'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2 mb-2">
                    <div>
                      <div className="flex items-center gap-2">
                        <span
                          className={`px-2 py-0.5 rounded-lg text-xs font-extrabold ${
                            c.rank <= 3
                              ? 'bg-blue-600 text-white'
                              : 'bg-slate-100 text-slate-700'
                          }`}
                        >
                          {c.rank}위
                        </span>
                        <span className="font-extrabold text-[15px] text-slate-900">{c.aptName}</span>
                      </div>
                      <div className="text-xs text-slate-500 mt-1">
                        {c.umdNm} · {toPyeongLabel(c.areaType)}({c.areaType}㎡) · {c.buildYear || '-'}년 입주
                      </div>
                    </div>
                    <div className="text-right shrink-0">
                      <div className="text-base font-black text-blue-600">
                        {formatMoney(c.projectedPriceManwon || c.recentAvgPriceManwon)}
                      </div>
                      <div className="text-xs font-bold text-slate-500">
                        가치 {c.totalScore}점
                      </div>
                    </div>
                  </div>

                  {/* Easy Everyday Badges */}
                  <div className="flex flex-wrap gap-1.5 text-xs mb-2.5">
                    {c.dropRateFromPeak != null && c.dropRateFromPeak > 0 && (
                      <span className="px-2.5 py-0.5 rounded-full bg-rose-50 text-rose-600 font-semibold">
                        최고가보다 {c.dropRateFromPeak}% 저렴
                      </span>
                    )}
                    {c.nearestSubwayName && (
                      <span className="px-2.5 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium flex items-center gap-1">
                        <Train className="w-3 h-3 text-slate-500" />
                        {c.nearestSubwayName} {walkMin ? `도보 ${walkMin}분` : ''}
                      </span>
                    )}
                    {c.totalHouseholds && (
                      <span className="px-2.5 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium flex items-center gap-1">
                        <Building2 className="w-3 h-3 text-slate-500" />
                        {c.totalHouseholds.toLocaleString()}세대
                      </span>
                    )}
                    {c.parkingPerHousehold && (
                      <span className="px-2.5 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium flex items-center gap-1">
                        <Car className="w-3 h-3 text-slate-500" />
                        주차 {c.parkingPerHousehold}대
                      </span>
                    )}
                  </div>

                  {/* Friendly AI Summary */}
                  <p className="text-xs text-slate-600 leading-relaxed bg-[#F8FAFC] rounded-xl p-3 border border-slate-100 mb-3">
                    {c.aiBriefing}
                  </p>

                  {/* Footer */}
                  <div className="flex items-center justify-between text-xs pt-1">
                    <span className="text-slate-500">
                      한 달 대출금 <strong className="text-slate-900">약 {c.estimatedMonthlyPaymentManwon}만 원</strong>
                    </span>
                    <a
                      href={c.naverSearchUrl}
                      target="_blank"
                      rel="noreferrer"
                      onClick={(e) => e.stopPropagation()}
                      className="px-3 py-1.5 rounded-xl bg-emerald-50 hover:bg-emerald-100 text-emerald-700 font-bold flex items-center gap-1 transition"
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
