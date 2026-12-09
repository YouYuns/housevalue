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
  LogOut,
  CheckCircle2,
  Map as MapIcon,
  List,
  RefreshCw,
  X,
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
  loanPolicyCode: 'STANDARD_MORTGAGE',
  mode: 'RESIDENCE',
  areaFilter: 'ALL',
  regionPrefix: '',
  minHouseholds: 0,
  maxSubwayDistM: 0,
  minParking: 0,
  maxBuildAge: 0,
  elemOnly: false,
}

const EXAMPLE_PROMPTS = [
  '현금 8천, 연봉 5500, 월 150 저축, 3년 뒤 서울 20평대',
  '현금 2억, 부부합산 1억 2천, 경기 30평대 투자',
  '생애최초 신혼, 현금 1억, 연봉 7천, 지금 서울',
  '5년 뒤에는 어디까지 살 수 있어?',
]

const REGION_OPTIONS = [
  { value: '', label: '수도권 전체' },
  { value: '11', label: '서울' },
  { value: '41', label: '경기' },
  { value: '28', label: '인천' },
]

const AREA_OPTIONS = [
  { value: 'ALL', label: '10~30평대' },
  { value: '45', label: '10평대' },
  { value: '59', label: '20평대' },
  { value: '84', label: '30평대' },
  { value: '101+', label: '40평대+' },
]

const POLICY_OPTIONS = [
  { code: 'STANDARD_MORTGAGE', label: '시중 주담대 (6억)' },
  { code: 'NEWBORN_SPECIAL', label: '신생아 특례 (4억)' },
  { code: 'NEWLYWED_DIDIMDOL', label: '신혼 디딤돌 (3.2억)' },
  { code: 'FIRST_HOME_DIDIMDOL', label: '생애최초 디딤돌 (2.4억)' },
  { code: 'BOGEUMJARI', label: '보금자리론 (4.2억)' },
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
  if (areaType <= 50) return '10평대(초소형)'
  if (areaType <= 68) return '20평대'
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
    '가진 돈과 연봉을 편하게 입력하거나 직접 조절해 보세요.'
  )
  const [showFilters, setShowFilters] = useState(false)
  const [mobileTab, setMobileTab] = useState('MAP') // 'MAP' | 'LIST'
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(false)
  const [slowNotice, setSlowNotice] = useState(false)
  const [selectedId, setSelectedId] = useState(null)
  const [showSync, setShowSync] = useState(false)
  const [error, setError] = useState(null)
  const [syncStatus, setSyncStatus] = useState(null)
  const [publicPriceMap, setPublicPriceMap] = useState({})
  const [infraMap, setInfraMap] = useState({})
  const [newsMap, setNewsMap] = useState({})

  const [user, setUser] = useState(null)
  const [authLoading, setAuthLoading] = useState(false)
  const [saveStatus, setSaveStatus] = useState('idle') // 'idle' | 'saving' | 'saved'
  const skipNextSaveRef = useRef(false)
  const abortRef = useRef(null)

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
      setSaveStatus(res.ok ? 'saved' : 'idle')
    } catch {
      setSaveStatus('idle')
    }
  }, [])

  // 카카오 OAuth 콜백 및 기존 세션 복원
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
            setAssistantMsg(`${data.user.nickname}님 반가워요! 저장해 둔 내 조건을 불러왔어요.`)
            setSaveStatus('saved')
          } else {
            await syncProfileToServer(form, assistantMsg)
            setAssistantMsg(`${data.user.nickname}님 환영해요! 현재 조건을 계정에 저장했어요.`)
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

  // 로그인 상태에서 조건 변경 시 DB 자동 저장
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

  const runSimulation = useCallback(async (payload) => {
    if (abortRef.current) {
      abortRef.current.abort()
    }
    const controller = new AbortController()
    abortRef.current = controller

    setLoading(true)
    setError(null)
    setSlowNotice(false)

    const slowTimer = setTimeout(() => setSlowNotice(true), 4000)
    const timeoutTimer = setTimeout(() => controller.abort(), 45000)

    try {
      const res = await fetch(`${API_BASE}/api/simulate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
        signal: controller.signal,
      })
      if (!res.ok) {
        throw new Error(`서버 응답 오류 (${res.status}). 잠시 후 다시 시도해 주세요.`)
      }
      const data = await res.json()
      setResult(data)
    } catch (e) {
      if (e.name === 'AbortError') {
        if (abortRef.current === controller) {
          setError('무료 서버가 깨어나는 데 시간이 오래 걸리고 있어요. [다시 불러오기]를 눌러주세요.')
        }
      } else {
        setError('서버에 연결하지 못했습니다. 무료 서버가 깨어나는 중일 수 있어요.')
      }
    } finally {
      clearTimeout(slowTimer)
      clearTimeout(timeoutTimer)
      if (abortRef.current === controller) {
        setLoading(false)
        setSlowNotice(false)
      }
    }
  }, [])

  useEffect(() => {
    const timer = setTimeout(() => runSimulation(form), 250)
    return () => clearTimeout(timer)
  }, [form, runSimulation])

  // 실시간 백엔드 자동 배치 동기화 상태 체크 (진행 중이면 완료 시 자동 새로고침)
  useEffect(() => {
    let timerId = null
    let cancelled = false

    async function checkSyncStatus() {
      try {
        const res = await fetch(`${API_BASE}/api/admin/sync/status`)
        if (!res.ok || cancelled) return
        const data = await res.json()
        setSyncStatus((prev) => {
          if (prev?.running && !data.running && data.scoreCount > 0) {
            runSimulation(form)
          }
          return data
        })
        if (data.running && !cancelled) {
          timerId = setTimeout(checkSyncStatus, 5000)
        }
      } catch {}
    }

    checkSyncStatus()
    return () => {
      cancelled = true
      if (timerId) clearTimeout(timerId)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const triggerAutoSyncNow = async () => {
    try {
      await fetch(`${API_BASE}/api/admin/sync/auto-now?months=2`, { method: 'POST' })
      setSyncStatus((prev) => ({ ...(prev || {}), running: true }))
      setTimeout(() => runSimulation(form), 6000)
    } catch {}
  }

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

  const updateField = (key, value) => setForm((prev) => ({ ...prev, [key]: value }))
  const resetProfile = () => {
    setForm(DEFAULT_FORM)
    setSelectedId(null)
    setAssistantMsg('조건을 기본값으로 되돌렸어요.')
  }

  const budget = result?.budget
  const complexes = result?.topComplexes || []
  const selectedComplex = complexes.find((c) => c.complexId === selectedId) || null

  // 단지 선택 시 브이월드 공동주택 공시가격 & 예상 재산세 조회
  useEffect(() => {
    if (!selectedComplex) return
    const key = `${selectedComplex.complexId}-${selectedComplex.areaType}`
    if (publicPriceMap[key]) return
    let cancelled = false
    fetch(`${API_BASE}/api/complexes/${selectedComplex.complexId}/public-price?areaType=${selectedComplex.areaType || 84}`)
      .then((r) => (r.ok ? r.json() : null))
      .then((data) => {
        if (!cancelled && data) {
          setPublicPriceMap((prev) => ({ ...prev, [key]: data }))
        }
      })
      .catch(() => {})
    return () => {
      cancelled = true
    }
  }, [selectedComplex, publicPriceMap])

  // 단지 선택 시 카카오 로컬 카테고리(대형마트·병원·학원가) 실시간 인프라 조회
  useEffect(() => {
    if (!selectedComplex || selectedComplex.lat == null || selectedComplex.lng == null) return
    const id = selectedComplex.complexId
    if (infraMap[id]) return
    let cancelled = false
    fetch(`${API_BASE}/api/complexes/${id}/infra?lat=${selectedComplex.lat}&lng=${selectedComplex.lng}`)
      .then((r) => (r.ok ? r.json() : null))
      .then((data) => {
        if (!cancelled && data) {
          setInfraMap((prev) => ({ ...prev, [id]: data }))
        }
      })
      .catch(() => {})
    return () => {
      cancelled = true
    }
  }, [selectedComplex, infraMap])

  // 단지 선택 시 Gemini 실시간 웹/뉴스 검색 기반 호재·이슈 요약 조회
  useEffect(() => {
    if (!selectedComplex) return
    const id = selectedComplex.complexId
    if (newsMap[id]) return
    let cancelled = false
    fetch(
      `${API_BASE}/api/complexes/${id}/news-catalyst?umdNm=${encodeURIComponent(selectedComplex.umdNm || '')}&aptName=${encodeURIComponent(selectedComplex.aptName || '')}`
    )
      .then((r) => (r.ok ? r.json() : null))
      .then((data) => {
        if (!cancelled && data) {
          setNewsMap((prev) => ({ ...prev, [id]: data }))
        }
      })
      .catch(() => {})
    return () => {
      cancelled = true
    }
  }, [selectedComplex, newsMap])

  const regionLabel = REGION_OPTIONS.find((r) => r.value === form.regionPrefix)?.label || '수도권 전체'
  const areaLabel = AREA_OPTIONS.find((a) => a.value === form.areaFilter)?.label || '전체 평형'

  return (
    <div className="min-h-screen flex flex-col bg-[#F5F7FA] text-slate-900">
      {/* 1. 콤팩트 상단 헤더 (모바일/PC 공통) */}
      <header className="bg-white border-b border-slate-200/80 sticky top-0 z-30">
        <div className="max-w-[1440px] mx-auto px-3 sm:px-4 h-13 py-2 flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <img src="/favicon.svg" alt="ZIPPIN" className="w-7 h-7 sm:w-8 sm:h-8 rounded-xl shadow-sm shrink-0" />
            <div className="flex items-baseline gap-1.5 truncate">
              <span className="font-black text-base tracking-tight text-slate-900">집핀</span>
              <span className="text-[10px] font-extrabold tracking-widest text-blue-600">ZIPPIN</span>
            </div>
          </div>

          <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
            {user ? (
              <div className="flex items-center gap-1.5 pl-1.5 pr-1.5 py-1 rounded-xl bg-slate-50 border border-slate-200">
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
                <span className="text-xs font-bold text-slate-800 max-w-[64px] sm:max-w-[90px] truncate">
                  {user.nickname}
                </span>
                {saveStatus === 'saved' && (
                  <span className="hidden sm:inline-flex items-center gap-0.5 text-[10px] font-semibold text-emerald-600 bg-emerald-50 px-1.5 py-0.5 rounded-md">
                    <CheckCircle2 className="w-3 h-3" />
                    저장됨
                  </span>
                )}
                <button
                  onClick={handleLogout}
                  title="로그아웃"
                  className="p-1 rounded-lg text-slate-400 hover:text-slate-700 transition"
                >
                  <LogOut className="w-3.5 h-3.5" />
                </button>
              </div>
            ) : (
              <button
                onClick={handleKakaoLogin}
                disabled={authLoading}
                className="px-2.5 sm:px-3 py-1.5 rounded-xl text-xs font-extrabold bg-[#FEE500] hover:bg-[#F5DC00] disabled:opacity-60 text-[#191919] flex items-center gap-1 shadow-sm transition"
              >
                <svg className="w-3.5 h-3.5 shrink-0" viewBox="0 0 24 24" fill="currentColor">
                  <path d="M12 3C6.48 3 2 6.58 2 11c0 2.83 1.87 5.32 4.68 6.72-.2.74-.73 2.68-.84 3.1-.13.52.19.51.4.37.17-.11 2.62-1.78 3.68-2.5.68.1 1.37.15 2.08.15 5.52 0 10-3.58 10-8s-4.48-8-10-8z" />
                </svg>
                <span>{authLoading ? '로그인...' : '로그인'}</span>
              </button>
            )}

            <button
              onClick={() => setShowFilters((v) => !v)}
              className={`px-2.5 sm:px-3 py-1.5 rounded-xl text-xs font-bold flex items-center gap-1 border transition ${
                showFilters
                  ? 'bg-blue-600 border-blue-600 text-white'
                  : 'bg-white border-slate-200 text-slate-700 hover:bg-slate-50'
              }`}
            >
              <SlidersHorizontal className="w-3.5 h-3.5" />
              <span>직접 설정</span>
            </button>

            <button
              onClick={() => setShowSync(true)}
              title="공공 API 실거래가 동기화"
              className="p-1.5 sm:p-2 rounded-xl bg-white border border-slate-200 text-slate-500 hover:text-blue-600 hover:border-blue-200 transition"
            >
              <Database className="w-4 h-4" />
            </button>
          </div>
        </div>
      </header>

      {/* 2. 상단 검색 + 예산 요약 바 (모바일에서도 콤팩트하게) */}
      <section className="bg-white border-b border-slate-200/80">
        <div className="max-w-[1440px] mx-auto px-3 sm:px-4 py-3 space-y-2.5">
          {/* 대화형 검색창 + 최대 예산 요약 */}
          <div className="flex flex-col lg:flex-row lg:items-center gap-2.5">
            <form
              onSubmit={(e) => {
                e.preventDefault()
                handleChatSubmit()
              }}
              className="flex-1 flex gap-1.5"
            >
              <input
                value={chatInput}
                onChange={(e) => setChatInput(e.target.value)}
                placeholder='말로 검색: 예) "현금 1억, 연봉 6천, 신혼 서울 20평대"'
                className="flex-1 min-w-0 px-3.5 py-2.5 rounded-xl bg-[#F5F7FA] border border-slate-200 focus:bg-white focus:border-blue-500 focus:ring-2 focus:ring-blue-500/15 focus:outline-none text-sm text-slate-900 placeholder:text-slate-400 transition"
              />
              <button
                type="submit"
                disabled={loading}
                className="px-4 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white font-bold text-sm flex items-center gap-1.5 shadow-sm shrink-0 transition"
              >
                <Send className="w-3.5 h-3.5" />
                <span>찾기</span>
              </button>
            </form>

            {budget && (
              <div className="flex items-center justify-between lg:justify-start gap-3 bg-blue-50/90 border border-blue-100 rounded-xl px-3.5 py-2 shrink-0">
                <div>
                  <div className="text-[10px] font-bold text-blue-600">
                    {form.yearsLater === 0 ? '현재 기준' : `${form.yearsLater}년 뒤`} 최대 매수 예산
                  </div>
                  <div className="text-base sm:text-lg font-black text-slate-900 leading-tight">
                    {formatMoney(budget.maxPurchaseBudgetManwon)}
                  </div>
                  <div className="text-[10px] text-slate-500 font-medium">
                    대출 {formatMoney(budget.maxLoanManwon)} · {budget.appliedLoanRule}
                  </div>
                </div>
                <div className="h-9 w-px bg-blue-200/80" />
                <div className="text-right shrink-0">
                  <div className="text-[10px] text-slate-500">월 원리금 (30년)</div>
                  <div className="text-xs sm:text-sm font-extrabold text-slate-800">
                    약 {budget.estimatedMonthlyPaymentManwon}만 원
                  </div>
                </div>
              </div>
            )}
          </div>

          {/* 현재 조건 요약 칩 (클릭하면 직접 설정 열림) + 예시 문구 가로 스크롤 */}
          <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar pb-0.5 text-xs">
            <button
              type="button"
              onClick={() => setShowFilters((v) => !v)}
              className="px-2.5 py-1 rounded-full bg-blue-50 border border-blue-200 text-blue-700 font-bold whitespace-nowrap shrink-0"
            >
              현금 {formatMoney(form.cashManwon)} · 연봉 {formatMoney(form.annualIncomeManwon)}
            </button>
            <button
              type="button"
              onClick={() => setShowFilters((v) => !v)}
              className="px-2.5 py-1 rounded-full bg-slate-100 text-slate-700 font-semibold whitespace-nowrap shrink-0"
            >
              {regionLabel} · {areaLabel}
            </button>
            {form.firstTimeBuyer && (
              <span className="px-2 py-1 rounded-full bg-emerald-50 text-emerald-700 font-semibold whitespace-nowrap shrink-0">
                생애최초
              </span>
            )}
            {form.policyLoanEligible && (
              <span className="px-2 py-1 rounded-full bg-violet-50 text-violet-700 font-semibold whitespace-nowrap shrink-0">
                신혼·특례
              </span>
            )}
            <button
              onClick={resetProfile}
              title="조건 초기화"
              className="p-1.5 rounded-full text-slate-400 hover:text-slate-700 hover:bg-slate-100 shrink-0 transition"
            >
              <RotateCcw className="w-3.5 h-3.5" />
            </button>
            <span className="hidden md:inline text-slate-300 mx-1">|</span>
            {EXAMPLE_PROMPTS.map((p) => (
              <button
                key={p}
                onClick={() => handleChatSubmit(p)}
                className="hidden md:inline-block px-2.5 py-1 rounded-full bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-600 text-[11px] font-medium whitespace-nowrap shrink-0 transition"
              >
                “{p}”
              </button>
            ))}
          </div>

          {assistantMsg && (
            <p className="text-[11px] sm:text-xs text-slate-500 flex items-center gap-1.5 truncate">
              <Sparkles className="w-3.5 h-3.5 text-blue-600 shrink-0" />
              <span className="truncate">{assistantMsg}</span>
            </p>
          )}

          {syncStatus?.running && (
            <div className="flex items-center gap-2 px-3 py-1.5 rounded-xl bg-blue-50 border border-blue-200 text-blue-700 text-xs font-semibold">
              <RefreshCw className="w-3.5 h-3.5 animate-spin shrink-0" />
              <span>국토부 최신 실거래가를 실시간 수집하고 있어요. 완료되면 자동으로 새로고침됩니다!</span>
            </div>
          )}
        </div>
      </section>

      {/* 3. 직접 설정 패널 (대화형 없이도 숫자/슬라이더/지역/평형 바로 조절) */}
      {showFilters && (
        <div className="bg-slate-50 border-b border-slate-200 px-3 sm:px-4 py-3.5">
          <div className="max-w-[1440px] mx-auto space-y-3 text-xs">
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
              {/* 보유 현금 */}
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
                      onChange={(e) => updateField('cashManwon', Math.max(0, Number(e.target.value) || 0))}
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
                  onChange={(e) => updateField('cashManwon', Number(e.target.value))}
                  className="w-full accent-blue-600"
                />
                <div className="flex gap-1">
                  {[5000, 10000, 20000, 30000].map((v) => (
                    <button
                      key={v}
                      type="button"
                      onClick={() => updateField('cashManwon', v)}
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

              {/* 세전 연봉 */}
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
                      onChange={(e) => updateField('annualIncomeManwon', Math.max(0, Number(e.target.value) || 0))}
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
                  onChange={(e) => updateField('annualIncomeManwon', Number(e.target.value))}
                  className="w-full accent-blue-600"
                />
                <div className="flex gap-1">
                  {[4000, 6000, 8000, 12000].map((v) => (
                    <button
                      key={v}
                      type="button"
                      onClick={() => updateField('annualIncomeManwon', v)}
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

              {/* 월 저축액 */}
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
                      onChange={(e) => updateField('monthlySavingManwon', Math.max(0, Number(e.target.value) || 0))}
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
                  onChange={(e) => updateField('monthlySavingManwon', Number(e.target.value))}
                  className="w-full accent-emerald-600"
                />
                <div className="flex gap-1">
                  {[50, 100, 200, 300].map((v) => (
                    <button
                      key={v}
                      type="button"
                      onClick={() => updateField('monthlySavingManwon', v)}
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

            {/* 지역 · 평형 · 우대조건 */}
            <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-3">
              <div className="flex items-center gap-1">
                <span className="text-slate-400 font-semibold mr-1">지역</span>
                {REGION_OPTIONS.map((r) => (
                  <button
                    key={r.value}
                    type="button"
                    onClick={() => updateField('regionPrefix', r.value)}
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

              <div className="flex items-center gap-1">
                <span className="text-slate-400 font-semibold mr-1">평형</span>
                {AREA_OPTIONS.map((a) => (
                  <button
                    key={a.value}
                    type="button"
                    onClick={() => updateField('areaFilter', a.value)}
                    className={`px-2.5 py-1 rounded-lg font-bold transition ${
                      form.areaFilter === a.value
                        ? 'bg-slate-900 text-white'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {a.label}
                  </button>
                ))}
              </div>

              <div className="flex flex-wrap items-center gap-3 ml-auto">
                <label className="flex items-center gap-1.5 cursor-pointer font-semibold text-slate-700">
                  <input
                    type="checkbox"
                    checked={form.firstTimeBuyer}
                    onChange={(e) => updateField('firstTimeBuyer', e.target.checked)}
                    className="accent-blue-600 w-3.5 h-3.5"
                  />
                  생애최초 (LTV 80%)
                </label>
                <button
                  type="button"
                  onClick={() => updateField('mode', form.mode === 'RESIDENCE' ? 'INVESTMENT' : 'RESIDENCE')}
                  className="px-2.5 py-1 rounded-lg bg-blue-50 text-blue-700 font-bold"
                >
                  {form.mode === 'RESIDENCE' ? '실거주 우선' : '투자(저평가) 우선'}
                </button>
              </div>
            </div>

            {/* 최신 주택금융 대출 정책 선택 */}
            <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-1.5">
              <span className="text-slate-400 font-semibold mr-1">대출 정책</span>
              {POLICY_OPTIONS.map((p) => {
                const active = (form.loanPolicyCode || (form.policyLoanEligible ? 'NEWBORN_SPECIAL' : 'STANDARD_MORTGAGE')) === p.code
                return (
                  <button
                    key={p.code}
                    type="button"
                    onClick={() => {
                      setForm((prev) => ({
                        ...prev,
                        loanPolicyCode: p.code,
                        policyLoanEligible: p.code !== 'STANDARD_MORTGAGE',
                      }))
                    }}
                    className={`px-2.5 py-1 rounded-lg font-bold transition ${
                      active
                        ? 'bg-violet-600 text-white shadow-sm'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {p.label}
                  </button>
                )
              })}
            </div>

            {/* 네이버부동산 스타일 상세 단지 필터 (세대수 · 역세권 · 주차 · 연식 · 초품아) */}
            <div className="bg-white p-3 rounded-xl border border-slate-200 flex flex-wrap items-center gap-x-4 gap-y-2">
              <div className="flex items-center gap-1">
                <span className="text-slate-400 font-semibold mr-0.5">세대수</span>
                {[
                  { v: 0, l: '전체' },
                  { v: 300, l: '300+' },
                  { v: 500, l: '500+' },
                  { v: 1000, l: '1000+' },
                ].map((o) => (
                  <button
                    key={o.v}
                    type="button"
                    onClick={() => updateField('minHouseholds', o.v)}
                    className={`px-2 py-1 rounded-lg font-bold transition ${
                      form.minHouseholds === o.v
                        ? 'bg-blue-600 text-white'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {o.l}
                  </button>
                ))}
              </div>

              <div className="flex items-center gap-1">
                <span className="text-slate-400 font-semibold mr-0.5">역세권</span>
                {[
                  { v: 0, l: '전체' },
                  { v: 400, l: '도보 5분' },
                  { v: 800, l: '도보 10분' },
                  { v: 1200, l: '도보 15분' },
                ].map((o) => (
                  <button
                    key={o.v}
                    type="button"
                    onClick={() => updateField('maxSubwayDistM', o.v)}
                    className={`px-2 py-1 rounded-lg font-bold transition ${
                      form.maxSubwayDistM === o.v
                        ? 'bg-blue-600 text-white'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {o.l}
                  </button>
                ))}
              </div>

              <div className="flex items-center gap-1">
                <span className="text-slate-400 font-semibold mr-0.5">주차</span>
                {[
                  { v: 0, l: '전체' },
                  { v: 1.0, l: '1.0대+' },
                  { v: 1.2, l: '1.2대+' },
                  { v: 1.5, l: '1.5대+' },
                ].map((o) => (
                  <button
                    key={o.v}
                    type="button"
                    onClick={() => updateField('minParking', o.v)}
                    className={`px-2 py-1 rounded-lg font-bold transition ${
                      form.minParking === o.v
                        ? 'bg-blue-600 text-white'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {o.l}
                  </button>
                ))}
              </div>

              <div className="flex items-center gap-1">
                <span className="text-slate-400 font-semibold mr-0.5">연식</span>
                {[
                  { v: 0, l: '전체' },
                  { v: 10, l: '10년 이내' },
                  { v: 20, l: '20년 이내' },
                ].map((o) => (
                  <button
                    key={o.v}
                    type="button"
                    onClick={() => updateField('maxBuildAge', o.v)}
                    className={`px-2 py-1 rounded-lg font-bold transition ${
                      form.maxBuildAge === o.v
                        ? 'bg-blue-600 text-white'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {o.l}
                  </button>
                ))}
              </div>

              <label className="flex items-center gap-1.5 cursor-pointer font-bold text-indigo-700 ml-auto">
                <input
                  type="checkbox"
                  checked={!!form.elemOnly}
                  onChange={(e) => updateField('elemOnly', e.target.checked)}
                  className="accent-indigo-600 w-3.5 h-3.5"
                />
                초품아만 보기
              </label>
            </div>
          </div>
        </div>
      )}

      {/* 4. 모바일 전용 [지도 보기 | 목록 보기] 전환 바 */}
      <div className="lg:hidden bg-white border-b border-slate-200 px-3 py-2 flex items-center gap-2 sticky top-[52px] z-20">
        <button
          type="button"
          onClick={() => setMobileTab('MAP')}
          className={`flex-1 py-2 rounded-xl text-xs font-extrabold flex items-center justify-center gap-1.5 transition ${
            mobileTab === 'MAP'
              ? 'bg-blue-600 text-white shadow-sm'
              : 'bg-slate-100 text-slate-600'
          }`}
        >
          <MapIcon className="w-3.5 h-3.5" />
          <span>지도 보기</span>
        </button>
        <button
          type="button"
          onClick={() => setMobileTab('LIST')}
          className={`flex-1 py-2 rounded-xl text-xs font-extrabold flex items-center justify-center gap-1.5 transition ${
            mobileTab === 'LIST'
              ? 'bg-blue-600 text-white shadow-sm'
              : 'bg-slate-100 text-slate-600'
          }`}
        >
          <List className="w-3.5 h-3.5" />
          <span>추천 목록 ({complexes.length})</span>
        </button>
      </div>

      {/* 5. 메인 영역: PC는 좌측 지도 + 우측 목록 / 모바일은 탭 전환 */}
      <div className="flex-1 max-w-[1440px] w-full mx-auto p-3 sm:p-4 grid grid-cols-1 lg:grid-cols-12 gap-3 sm:gap-4">
        {/* 좌측: 연도별 시뮬레이션 탭 + 지도 */}
        <main
          className={`lg:col-span-7 flex flex-col gap-2.5 ${
            mobileTab === 'MAP' ? 'flex' : 'hidden lg:flex'
          } h-[calc(100vh-14rem)] min-h-[460px] lg:h-[calc(100vh-12.5rem)]`}
        >
          {/* 연도별 예산 탭 */}
          {result?.milestones && (
            <div className="bg-white rounded-2xl p-1.5 border border-slate-200/80 shadow-sm grid grid-cols-4 gap-1.5 shrink-0">
              {result.milestones.map((m) => {
                const active = form.yearsLater === m.yearsLater
                return (
                  <button
                    key={m.yearsLater}
                    onClick={() => updateField('yearsLater', m.yearsLater)}
                    className={`py-1.5 px-2 sm:px-3 rounded-xl text-left transition ${
                      active
                        ? 'bg-blue-600 text-white shadow-sm'
                        : 'bg-slate-50 text-slate-700 hover:bg-slate-100'
                    }`}
                  >
                    <div className={`text-[10px] font-semibold ${active ? 'text-blue-100' : 'text-slate-500'}`}>
                      {m.yearsLater === 0 ? '지금' : `${m.yearsLater}년 뒤`}
                    </div>
                    <div className="text-xs sm:text-sm font-extrabold truncate">
                      {formatMoney(m.maxPurchaseBudgetManwon)}
                    </div>
                  </button>
                )
              })}
            </div>
          )}

          {/* 지도 컨테이너 */}
          <div className="flex-1 bg-white rounded-2xl p-1.5 border border-slate-200/80 shadow-sm relative min-h-[360px]">
            {loading && complexes.length === 0 && (
              <div className="absolute inset-0 z-30 bg-white/80 backdrop-blur-[2px] flex flex-col items-center justify-center p-6 text-center rounded-2xl gap-2">
                <RefreshCw className="w-6 h-6 text-blue-600 animate-spin" />
                <div className="text-sm font-bold text-slate-800">맞춤 아파트를 찾고 있어요...</div>
                {slowNotice && (
                  <p className="text-xs text-slate-500 max-w-xs">
                    무료 서버가 잠에서 깨어나는 중입니다 (최초 1회 약 20~40초 소요).
                  </p>
                )}
              </div>
            )}

            {error && (
              <div className="absolute inset-0 z-30 bg-white/95 backdrop-blur-sm flex items-center justify-center p-6 text-center rounded-2xl">
                <div className="max-w-xs space-y-3">
                  <div className="text-slate-900 font-bold text-sm">{error}</div>
                  <button
                    type="button"
                    onClick={() => runSimulation(form)}
                    className="px-4 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold inline-flex items-center gap-1.5 shadow-sm"
                  >
                    <RefreshCw className="w-3.5 h-3.5" />
                    다시 불러오기
                  </button>
                </div>
              </div>
            )}

            <MapView complexes={complexes} selectedId={selectedId} onSelect={setSelectedId} />

            {/* 모바일 지도 하단 선택 단지 미리보기 카드 (호갱노노 스타일) */}
            {selectedComplex && (
              <div className="lg:hidden absolute bottom-3 left-3 right-3 z-20 bg-white rounded-2xl p-3.5 shadow-xl border border-slate-200">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <span className="px-1.5 py-0.5 rounded-md bg-blue-600 text-white text-[10px] font-extrabold">
                        {selectedComplex.rank}위
                      </span>
                      <span className="font-extrabold text-sm text-slate-900 truncate">
                        {selectedComplex.aptName}
                      </span>
                    </div>
                    <div className="text-[11px] text-slate-500 mt-0.5">
                      {selectedComplex.umdNm} · {toPyeongLabel(selectedComplex.areaType)} · 가치 {selectedComplex.totalScore}점
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => setSelectedId(null)}
                    className="p-1 text-slate-400 hover:text-slate-700"
                  >
                    <X className="w-4 h-4" />
                  </button>
                </div>
                <div className="flex items-center justify-between mt-2.5 pt-2 border-t border-slate-100">
                  <div>
                    <div className="text-base font-black text-blue-600">
                      {formatMoney(selectedComplex.projectedPriceManwon || selectedComplex.recentAvgPriceManwon)}
                    </div>
                    <div className="text-[11px] text-slate-500">
                      월 대출금 약 {selectedComplex.estimatedMonthlyPaymentManwon}만 원
                    </div>
                  </div>
                  <a
                    href={selectedComplex.naverSearchUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="px-3 py-1.5 rounded-xl bg-emerald-50 text-emerald-700 text-xs font-bold flex items-center gap-1"
                  >
                    네이버 매물 <ExternalLink className="w-3 h-3" />
                  </a>
                </div>
              </div>
            )}
          </div>
        </main>

        {/* 우측: 추천 아파트 TOP 목록 */}
        <section
          className={`lg:col-span-5 bg-white rounded-2xl p-3.5 sm:p-4 border border-slate-200/80 shadow-sm flex-col ${
            mobileTab === 'LIST' ? 'flex' : 'hidden lg:flex'
          } lg:h-[calc(100vh-12.5rem)]`}
        >
          <div className="flex items-center justify-between mb-3 shrink-0">
            <div>
              <h2 className="font-extrabold text-base text-slate-900">
                추천 아파트 TOP {complexes.length}
              </h2>
              <p className="text-xs text-slate-400">
                {form.mode === 'INVESTMENT' ? '저평가 · 가치상승 기준' : '역세권 · 살기 좋은 기준'}
              </p>
            </div>
            {loading ? (
              <span className="text-xs font-bold text-blue-600 flex items-center gap-1">
                <RefreshCw className="w-3 h-3 animate-spin" />
                불러오는 중
              </span>
            ) : (
              <button
                type="button"
                onClick={() => runSimulation(form)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-blue-600 hover:bg-blue-50 transition"
                title="새로고침"
              >
                <RefreshCw className="w-3.5 h-3.5" />
              </button>
            )}
          </div>

          <div className="flex-1 overflow-y-auto space-y-2.5 pr-0.5">
            {/* 로딩 스켈레톤 */}
            {loading && complexes.length === 0 && (
              <div className="space-y-3">
                {[1, 2, 3].map((i) => (
                  <div key={i} className="p-4 rounded-2xl border border-slate-100 bg-slate-50 animate-pulse space-y-2.5">
                    <div className="h-4 bg-slate-200 rounded w-1/2" />
                    <div className="h-3 bg-slate-200 rounded w-2/3" />
                    <div className="h-12 bg-slate-200/70 rounded-xl" />
                  </div>
                ))}
                {slowNotice && (
                  <p className="text-center text-xs text-slate-500 pt-2">
                    무료 서버가 깨어나는 중입니다. 잠시만 기다려 주세요...
                  </p>
                )}
              </div>
            )}

            {/* 빈 결과 안내 */}
            {!loading && !error && complexes.length === 0 && (
              <div className="py-10 px-4 text-center space-y-3">
                <div className="text-sm font-bold text-slate-700">
                  {syncStatus?.running
                    ? '국토부 최신 실거래가를 지금 수집하고 있어요!'
                    : `현재 조건(${formatMoney(budget?.maxPurchaseBudgetManwon)} 이하 · ${regionLabel})에 맞는 실거래 단지가 없어요.`}
                </div>
                <p className="text-xs text-slate-500">
                  {syncStatus?.running
                    ? '잠시만 기다리시면 수도권 핵심 15개 구의 실제 거래가가 자동으로 표시됩니다.'
                    : '예산/지역 조건을 넓히거나, 최신 실거래가 자동 배치를 바로 실행해 보세요.'}
                </p>
                <div className="flex flex-wrap justify-center gap-2 pt-1">
                  <button
                    type="button"
                    onClick={resetProfile}
                    className="px-3.5 py-2 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-bold"
                  >
                    조건 초기화
                  </button>
                  <button
                    type="button"
                    onClick={triggerAutoSyncNow}
                    className="px-3.5 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold"
                  >
                    최신 실거래가 자동 수집
                  </button>
                </div>
              </div>
            )}

            {/* 단지 카드 목록 */}
            {complexes.map((c) => {
              const isSelected = c.complexId === selectedId
              const walkMin = toWalkMin(c.nearestSubwayDistM)
              return (
                <div
                  key={`${c.complexId}-${c.areaType}`}
                  onClick={() => {
                    setSelectedId(c.complexId)
                    setMobileTab('MAP')
                  }}
                  className={`p-3.5 sm:p-4 rounded-2xl border cursor-pointer transition ${
                    isSelected
                      ? 'bg-blue-50/60 border-blue-500 ring-2 ring-blue-500/15'
                      : 'bg-white border-slate-200/90 hover:border-blue-300 hover:shadow-sm'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2 mb-2">
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5">
                        <span
                          className={`px-2 py-0.5 rounded-lg text-[11px] font-extrabold shrink-0 ${
                            c.rank <= 3
                              ? 'bg-blue-600 text-white'
                              : 'bg-slate-100 text-slate-700'
                          }`}
                        >
                          {c.rank}위
                        </span>
                        <span className="font-extrabold text-[15px] text-slate-900 truncate">
                          {c.aptName}
                        </span>
                      </div>
                      <div className="text-xs text-slate-500 mt-1">
                        {c.umdNm} · {toPyeongLabel(c.areaType)}({c.areaType}㎡) · {c.buildYear || '-'}년 준공
                      </div>
                    </div>
                    <div className="text-right shrink-0">
                      <div className="text-base font-black text-blue-600">
                        {formatMoney(c.projectedPriceManwon || c.recentAvgPriceManwon)}
                      </div>
                      <div className="text-[11px] font-bold text-slate-500">
                        {c.latestDealYm ? `${c.latestDealYm} 실거래 · ` : ''}가치 {c.totalScore}점
                      </div>
                    </div>
                  </div>

                  {/* 호재 태그 (GTX/철도 · 초품아 · 재건축 · 대단지 등) */}
                  {c.catalystTags && c.catalystTags.length > 0 && (
                    <div className="flex flex-wrap gap-1 mb-2">
                      {c.catalystTags.map((tag) => (
                        <span
                          key={tag}
                          className="px-2 py-0.5 rounded-md bg-indigo-50 border border-indigo-200/70 text-indigo-700 text-[10px] font-extrabold"
                        >
                          ★ {tag}
                        </span>
                      ))}
                    </div>
                  )}

                  {/* 배지 */}
                  <div className="flex flex-wrap gap-1.5 text-[11px] mb-2.5">
                    {c.dropRateFromPeak != null && c.dropRateFromPeak > 0 && (
                      <span className="px-2 py-0.5 rounded-full bg-rose-50 text-rose-600 font-semibold">
                        최고가보다 {c.dropRateFromPeak}% 저렴
                      </span>
                    )}
                    {c.nearestSubwayName && (
                      <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium flex items-center gap-1">
                        <Train className="w-3 h-3 text-slate-500" />
                        {c.nearestSubwayName} {walkMin ? `도보 ${walkMin}분` : ''}
                      </span>
                    )}
                    {c.totalHouseholds && (
                      <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium flex items-center gap-1">
                        <Building2 className="w-3 h-3 text-slate-500" />
                        {c.totalHouseholds.toLocaleString()}세대
                      </span>
                    )}
                    {c.parkingPerHousehold && (
                      <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium flex items-center gap-1">
                        <Car className="w-3 h-3 text-slate-500" />
                        주차 {c.parkingPerHousehold}대
                      </span>
                    )}
                    {c.far && (
                      <span className="px-2 py-0.5 rounded-full bg-amber-50 text-amber-800 font-semibold">
                        용적률 {Math.round(c.far)}%
                      </span>
                    )}
                  </div>

                  {/* 5대 가치 점수 미니 바 */}
                  <div className="grid grid-cols-5 gap-1.5 text-[10px] text-center mb-2.5 bg-slate-50 rounded-xl p-2 border border-slate-100">
                    {[
                      { label: '저평가', val: c.scorePrice },
                      { label: '입지·호재', val: c.scoreLocation },
                      { label: '상품·재건축', val: c.scoreProduct },
                      { label: '방어력', val: c.scoreDefense },
                      { label: '학군·인프라', val: c.scoreInfra },
                    ].map((s) => (
                      <div key={s.label}>
                        <div className="text-slate-400 font-medium truncate">{s.label}</div>
                        <div className="font-extrabold text-slate-800">{s.val != null ? Math.round(s.val) : '-'}</div>
                      </div>
                    ))}
                  </div>

                  {/* AI 요약 */}
                  <p className="text-xs text-slate-600 leading-relaxed bg-[#F8FAFC] rounded-xl p-2.5 border border-slate-100 mb-2.5">
                    {c.aiBriefing}
                  </p>

                  {/* 브이월드 공시가격 & 예상 재산세 (선택된 단지) */}
                  {isSelected && publicPriceMap[`${c.complexId}-${c.areaType}`]?.available && (
                    <div className="mb-2 px-3 py-2 rounded-xl bg-amber-50/80 border border-amber-200/70 flex items-center justify-between text-[11px]">
                      <span className="font-bold text-amber-900">
                        🏛️ {publicPriceMap[`${c.complexId}-${c.areaType}`].standardYear} 공시가격{' '}
                        {formatMoney(publicPriceMap[`${c.complexId}-${c.areaType}`].officialPriceManwon)}
                      </span>
                      <span className="font-extrabold text-amber-700">
                        예상 재산세 연 약 {publicPriceMap[`${c.complexId}-${c.areaType}`].estimatedPropertyTaxManwon}만 원
                      </span>
                    </div>
                  )}

                  {/* 카카오 로컬 실시간 생활 인프라 (반경 1km 마트·병원·학원가) */}
                  {isSelected && infraMap[c.complexId]?.available && (
                    <div className="mb-2 px-3 py-2 rounded-xl bg-sky-50/80 border border-sky-200/70 flex flex-wrap items-center justify-between gap-2 text-[11px] font-bold text-sky-900">
                      <span>🛒 대형마트 {infraMap[c.complexId].martCount}곳</span>
                      <span>🏥 병원 {infraMap[c.complexId].hospitalCount}곳</span>
                      <span>🎓 학원가 {infraMap[c.complexId].academyCount}곳</span>
                    </div>
                  )}

                  {/* 네이버 뉴스 + Gemini 실시간 최신 호재 요약 */}
                  {isSelected && newsMap[c.complexId]?.available && (
                    <div className="mb-2.5 px-3 py-2 rounded-xl bg-violet-50/80 border border-violet-200/70 text-[11px] text-violet-950 leading-relaxed space-y-1.5">
                      <div>
                        <span className="font-extrabold text-violet-700 mr-1">📰 최신 호재·뉴스:</span>
                        {newsMap[c.complexId].summary}
                      </div>
                      {newsMap[c.complexId].articles?.length > 0 && (
                        <div className="pt-1 border-t border-violet-200/60 space-y-0.5">
                          {newsMap[c.complexId].articles.slice(0, 2).map((a, idx) => (
                            <a
                              key={idx}
                              href={a.link}
                              target="_blank"
                              rel="noreferrer"
                              onClick={(e) => e.stopPropagation()}
                              className="block text-[10px] text-violet-700 hover:underline truncate"
                            >
                              · {a.title}
                            </a>
                          ))}
                        </div>
                      )}
                    </div>
                  )}

                  {/* 하단 */}
                  <div className="flex items-center justify-between text-xs pt-0.5">
                    <span className="text-slate-500">
                      월 대출금 <strong className="text-slate-900">약 {c.estimatedMonthlyPaymentManwon}만 원</strong>
                    </span>
                    <a
                      href={c.naverSearchUrl}
                      target="_blank"
                      rel="noreferrer"
                      onClick={(e) => e.stopPropagation()}
                      className="px-2.5 py-1.5 rounded-xl bg-emerald-50 hover:bg-emerald-100 text-emerald-700 font-bold flex items-center gap-1 transition"
                    >
                      네이버 부동산 확인 <ExternalLink className="w-3 h-3" />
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
