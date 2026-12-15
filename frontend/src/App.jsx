import React, { useEffect, useState, useCallback, useRef } from 'react'
import {
  Send,
  Sparkles,
  ExternalLink,
  RotateCcw,
  Map as MapIcon,
  List,
  RefreshCw,
  X,
  Share2,
  Search,
  Check,
} from 'lucide-react'
import Header from './components/Header'
import ComplexCard from './components/ComplexCard'
import MapView from './components/MapView'
import LeftDrawer from './components/LeftDrawer'
import { useKakaoAuth } from './hooks/useKakaoAuth'
import { api } from './api/client'
import {
  STORAGE_KEY,
  AUTH_TOKEN_KEY,
  DEFAULT_FORM,
  EXAMPLE_PROMPTS,
  REGION_OPTIONS,
  AREA_OPTIONS,
  getAreaOptionLabel,
  MODE_OPTIONS,
  formatMoney,
  toPyeongLabel,
} from './utils/format'

function parseFormFromUrl() {
  try {
    const sp = new URLSearchParams(window.location.search)
    if (!sp.has('cash') && !sp.has('mode') && !sp.has('region')) return null
    const next = { ...DEFAULT_FORM }
    if (sp.has('cash')) next.cashManwon = Math.max(0, Number(sp.get('cash')) || DEFAULT_FORM.cashManwon)
    if (sp.has('income')) next.annualIncomeManwon = Math.max(0, Number(sp.get('income')) || DEFAULT_FORM.annualIncomeManwon)
    if (sp.has('policy')) {
      next.loanPolicyCode = sp.get('policy')
      next.policyLoanEligible = next.loanPolicyCode !== 'STANDARD_MORTGAGE'
    }
    if (sp.has('region')) next.regionPrefix = sp.get('region') || ''
    if (sp.has('area')) next.areaFilter = sp.get('area') || 'ALL'
    if (sp.has('mode')) next.mode = sp.get('mode') || 'RESIDENCE'
    if (sp.has('hh')) next.minHouseholds = Math.max(0, Number(sp.get('hh')) || 0)
    if (sp.has('work')) next.workplaceQuery = sp.get('work') || ''
    return next
  } catch {
    return null
  }
}

export default function App() {
  // 비로그인 신규 접속 시 항상 기본값(또는 공유 URL 조건)으로 시작, 로그인 시에만 DB 프로필 복원
  const [form, setForm] = useState(() => parseFormFromUrl() || DEFAULT_FORM)
  const [hasCustomized, setHasCustomized] = useState(() => Boolean(parseFormFromUrl()))
  const [searchMode, setSearchMode] = useState('AI') // 'AI' | 'COMPLEX'
  const [complexSearchResult, setComplexSearchResult] = useState(null) // { query, complexes }
  const [copiedShare, setCopiedShare] = useState(false)
  const [privacyOpen, setPrivacyOpen] = useState(false)

  const [chatInput, setChatInput] = useState('')
  const [lastUserQuery, setLastUserQuery] = useState('')
  const [lastParsedTags, setLastParsedTags] = useState([])
  const [assistantMsg, setAssistantMsg] = useState(
    '가진 돈, 연봉, 아이 계획, 출퇴근·투자 성향 등을 문장으로 편하게 입력해 보세요.'
  )
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [drawerTab, setDrawerTab] = useState('FILTER') // 'FILTER' | 'BOOKMARK'
  const [loginPromptOpen, setLoginPromptOpen] = useState(false)
  const [areaBasis, setAreaBasis] = useState('supply') // 'supply' | 'exclusive'
  const [areaUnit, setAreaUnit] = useState('pyeong') // 'pyeong' | 'sqm'
  const [bookmarks, setBookmarks] = useState([])
  const [mobileTab, setMobileTab] = useState('MAP')
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(false)
  const [slowNotice, setSlowNotice] = useState(false)
  const [selectedId, setSelectedId] = useState(null)
  const [error, setError] = useState(null)
  const [syncStatus, setSyncStatus] = useState(null)
  const [visitStats, setVisitStats] = useState(null)

  // 오늘/누적 방문자 수 기록 (브라우저 세션·일별 1회 중복 방지)
  useEffect(() => {
    const todayKey = `zippin_visit_${new Date().toISOString().slice(0, 10)}`
    const alreadyCounted = sessionStorage.getItem(todayKey)
    const req = alreadyCounted ? api.getVisitStats() : api.recordVisit()
    req
      .then((d) => {
        if (d && typeof d.todayCount === 'number') {
          setVisitStats(d)
          if (!alreadyCounted) sessionStorage.setItem(todayKey, '1')
        }
      })
      .catch(() => {})
  }, [])

  const [publicPriceMap, setPublicPriceMap] = useState({})
  const [tradeHistoryMap, setTradeHistoryMap] = useState({})
  const [infraMap, setInfraMap] = useState({})
  const [newsMap, setNewsMap] = useState({})
  const abortRef = useRef(null)

  const auth = useKakaoAuth({
    form,
    setForm,
    assistantMsg,
    setAssistantMsg,
    setError,
  })

  // 로그인 시 DB에서 내 찜 목록 불러오기 / 로그아웃 시 초기화
  useEffect(() => {
    if (!auth.user) {
      setBookmarks([])
      return
    }
    const token = localStorage.getItem(AUTH_TOKEN_KEY)
    if (!token) return
    api
      .getBookmarks(token)
      .then((d) => setBookmarks(d?.bookmarks || []))
      .catch(() => {})
  }, [auth.user])

  const toggleBookmark = useCallback(
    async (complex) => {
      const token = localStorage.getItem(AUTH_TOKEN_KEY)
      if (!auth.user || !token) {
        setLoginPromptOpen(true)
        return
      }
      const key = `${complex.complexId}-${complex.areaType}`
      const exists = bookmarks.some((b) => `${b.complexId}-${b.areaType}` === key)
      if (exists) {
        setBookmarks((prev) => prev.filter((b) => `${b.complexId}-${b.areaType}` !== key))
        api.deleteBookmark(token, complex.complexId, complex.areaType).catch(() => {})
      } else {
        setBookmarks((prev) => [complex, ...prev].slice(0, 30))
        api.saveBookmark(token, complex).catch(() => {})
      }
    },
    [auth.user, bookmarks]
  )

  const removeBookmark = useCallback((key) => {
    const token = localStorage.getItem(AUTH_TOKEN_KEY)
    const [cid, at] = key.split('-')
    setBookmarks((prev) => prev.filter((b) => `${b.complexId}-${b.areaType}` !== key))
    if (token && cid && at) {
      api.deleteBookmark(token, Number(cid), Number(at)).catch(() => {})
    }
  }, [])

  // 비로그인 상태에서는 이전 브라우저 저장값으로 덮어쓰지 않고 항상 초기화 유지
  useEffect(() => {
    if (!auth.user) {
      try {
        localStorage.removeItem(STORAGE_KEY)
        localStorage.removeItem('zippin_last_result_v1')
      } catch {}
    }
  }, [auth.user])

  const runSimulation = useCallback(async (payload, retryCount = 0) => {
    if (abortRef.current) abortRef.current.abort()
    const controller = new AbortController()
    abortRef.current = controller

    setLoading(true)
    setError(null)
    setSlowNotice(false)

    const slowTimer = setTimeout(() => setSlowNotice(true), 4000)
    const timeoutTimer = setTimeout(() => controller.abort(), 65000)

    try {
      const data = await api.simulate(payload, controller.signal)
      setResult(data)
      try {
        localStorage.setItem('zippin_last_result_v1', JSON.stringify(data))
      } catch {}
    } catch (e) {
      if (abortRef.current !== controller) return
      if (retryCount < 1) {
        clearTimeout(slowTimer)
        clearTimeout(timeoutTimer)
        return runSimulation(payload, retryCount + 1)
      }
      setError('데이터 연결이 일시적으로 지연되고 있어요. [다시 불러오기]를 눌러주세요.')
    } finally {
      clearTimeout(slowTimer)
      clearTimeout(timeoutTimer)
      if (abortRef.current === controller) {
        setLoading(false)
        setSlowNotice(false)
      }
    }
  }, [])

  const firstLoadRef = useRef(true)
  useEffect(() => {
    if (firstLoadRef.current) {
      firstLoadRef.current = false
      runSimulation(form)
      return
    }
    const timer = setTimeout(() => runSimulation(form), 200)
    return () => clearTimeout(timer)
  }, [form, runSimulation])

  // 백엔드 실시간 배치 상태 모니터링
  useEffect(() => {
    let timerId = null
    let cancelled = false

    async function checkSyncStatus() {
      try {
        const data = await api.getSyncStatus()
        if (cancelled) return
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

  const budget = result?.budget
  const complexes = complexSearchResult ? complexSearchResult.complexes : (result?.topComplexes || [])
  const selectedComplex =
    complexes.find((c) => `${c.complexId}-${c.areaType}` === selectedId) || null

  // 선택된 단지의 부가 정보(공시가격/재산세 · 카카오 인프라 · 네이버 뉴스) 지연 로딩
  useEffect(() => {
    if (!selectedComplex) return
    const { complexId, areaType, lat, lng, umdNm, aptName } = selectedComplex
    const priceKey = `${complexId}-${areaType}`
    let cancelled = false

    if (!tradeHistoryMap[priceKey] && areaType) {
      api
        .getTradeHistory(complexId, areaType)
        .then((d) => !cancelled && d && setTradeHistoryMap((p) => ({ ...p, [priceKey]: d })))
        .catch(() => {})
    }
    if (!publicPriceMap[priceKey]) {
      api
        .getPublicPrice(complexId, areaType || 84)
        .then((d) => !cancelled && d && setPublicPriceMap((p) => ({ ...p, [priceKey]: d })))
        .catch(() => {})
    }
    if (!infraMap[complexId] && lat != null && lng != null) {
      api
        .getNearbyInfra(complexId, lat, lng)
        .then((d) => !cancelled && d && setInfraMap((p) => ({ ...p, [complexId]: d })))
        .catch(() => {})
    }
    if (!newsMap[complexId]) {
      api
        .getNewsCatalyst(complexId, umdNm, aptName)
        .then((d) => !cancelled && d && setNewsMap((p) => ({ ...p, [complexId]: d })))
        .catch(() => {})
    }

    return () => {
      cancelled = true
    }
  }, [selectedComplex, publicPriceMap, tradeHistoryMap, infraMap, newsMap])

  const handleComplexSearch = async (textOverride) => {
    const q = (textOverride ?? chatInput).trim()
    if (q.length < 2) {
      setError('단지명을 2글자 이상 입력해 주세요. (예: 마포그랑자이, 상계주공6)')
      return
    }
    setLoading(true)
    setError(null)
    try {
      const data = await api.searchComplexes(q)
      setComplexSearchResult({ query: q, complexes: data.complexes || [] })
      setSelectedId(null)
      if ((data.complexes || []).length === 0) {
        setAssistantMsg(`"${q}"에 해당하는 단지를 찾지 못했어요. 다른 이름으로 검색해 보세요.`)
      } else {
        setAssistantMsg(`"${q}" 단지 검색 결과 ${data.complexes.length}개 평형을 찾았어요.`)
      }
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const handleShareLink = async () => {
    try {
      const params = new URLSearchParams()
      params.set('cash', String(form.cashManwon))
      params.set('income', String(form.annualIncomeManwon))
      params.set('policy', form.loanPolicyCode || 'STANDARD_MORTGAGE')
      if (form.regionPrefix) params.set('region', form.regionPrefix)
      if (form.areaFilter && form.areaFilter !== 'ALL') params.set('area', form.areaFilter)
      if (form.mode && form.mode !== 'RESIDENCE') params.set('mode', form.mode)
      if (form.minHouseholds) params.set('hh', String(form.minHouseholds))
      if (form.workplaceQuery) params.set('work', form.workplaceQuery)
      const shareUrl = `${window.location.origin}${window.location.pathname}?${params.toString()}`
      await navigator.clipboard.writeText(shareUrl)
      setCopiedShare(true)
      setTimeout(() => setCopiedShare(false), 2200)
    } catch {}
  }

  const handleChatSubmit = async (textOverride) => {
    const text = (textOverride ?? chatInput).trim()
    if (!text) return
    setComplexSearchResult(null)
    setHasCustomized(true)
    setLoading(true)
    setError(null)
    setLastUserQuery(text)
    try {
      const data = await api.chatSimulate(text, form)
      setForm(data.updatedForm)
      setResult(data.simulation)
      setAssistantMsg(data.assistantReply)
      setLastParsedTags(data.changedTags || [])
      setSelectedId(null)
      setChatInput('')
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const triggerAutoSyncNow = async () => {
    try {
      await api.triggerAutoSync(2)
      setSyncStatus((prev) => ({ ...(prev || {}), running: true }))
      setTimeout(() => runSimulation(form), 6000)
    } catch {}
  }

  const updateField = (key, value) => {
    setComplexSearchResult(null)
    setHasCustomized(true)
    setForm((prev) => ({ ...prev, [key]: value }))
    if (['regionPrefix', 'areaFilter', 'mode', 'workplaceQuery', 'minHouseholds'].includes(key)) {
      setSelectedId(null)
    }
  }
  const selectPolicy = (code) => {
    setComplexSearchResult(null)
    setHasCustomized(true)
    setForm((prev) => ({
      ...prev,
      loanPolicyCode: code,
      policyLoanEligible: code !== 'STANDARD_MORTGAGE',
    }))
  }
  const resetProfile = () => {
    setComplexSearchResult(null)
    setHasCustomized(false)
    setForm(DEFAULT_FORM)
    setSelectedId(null)
    setLastUserQuery('')
    setLastParsedTags([])
    setAssistantMsg('조건을 기본값으로 되돌렸어요.')
  }

  const regionLabel = REGION_OPTIONS.find((r) => r.value === form.regionPrefix)?.label || '수도권 전체'
  const areaOpt = AREA_OPTIONS.find((a) => a.value === form.areaFilter) || AREA_OPTIONS[0]
  const areaLabel = getAreaOptionLabel(areaOpt, areaBasis, areaUnit)
  const activeMode = MODE_OPTIONS.find((m) => m.value === form.mode) || MODE_OPTIONS[0]

  return (
    <div className="min-h-screen flex flex-col bg-[#F5F7FA] text-slate-900">
      <Header
        user={auth.user}
        authLoading={auth.authLoading}
        saveStatus={auth.saveStatus}
        onLogin={auth.login}
        onLogout={auth.logout}
        onOpenDrawer={() => {
          setDrawerTab('FILTER')
          setDrawerOpen(true)
        }}
        bookmarkCount={bookmarks.length}
        visitStats={visitStats}
      />

      <LeftDrawer
        open={drawerOpen}
        initialTab={drawerTab}
        onClose={() => setDrawerOpen(false)}
        user={auth.user}
        onLogin={auth.login}
        form={form}
        onUpdateField={updateField}
        onSelectPolicy={selectPolicy}
        onResetProfile={resetProfile}
        areaBasis={areaBasis}
        onChangeAreaBasis={setAreaBasis}
        areaUnit={areaUnit}
        onChangeAreaUnit={setAreaUnit}
        bookmarks={bookmarks}
        onRemoveBookmark={removeBookmark}
        onSelectBookmark={(b) => {
          setSelectedId(`${b.complexId}-${b.areaType}`)
          setMobileTab('MAP')
        }}
      />

      {/* 비로그인 시 찜하기 로그인 유도 모달 */}
      {loginPromptOpen && (
        <div
          onClick={() => setLoginPromptOpen(false)}
          className="fixed inset-0 z-50 bg-slate-900/45 backdrop-blur-[1px] flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="bg-white rounded-2xl max-w-xs w-full p-5 shadow-2xl border border-slate-200 text-center space-y-3"
          >
            <div className="text-base font-extrabold text-slate-900">로그인이 필요한 기능이에요</div>
            <p className="text-xs text-slate-500 leading-relaxed">
              관심 단지 찜하기와 나란히 비교는 카카오 로그인 후 계정에 안전하게 저장됩니다.
            </p>
            <div className="flex flex-col gap-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  setLoginPromptOpen(false)
                  auth.login()
                }}
                className="w-full py-2.5 rounded-xl bg-[#FEE500] hover:bg-[#F5DC00] text-[#191919] text-xs font-extrabold shadow-sm transition"
              >
                카카오로 3초 로그인
              </button>
              <button
                type="button"
                onClick={() => setLoginPromptOpen(false)}
                className="w-full py-2 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-600 text-xs font-bold transition"
              >
                나중에 할게요
              </button>
            </div>
          </div>
        </div>
      )}

      {/* 상단 검색 + 예산 요약 바 */}
      <section className="bg-white border-b border-slate-200/80">
        <div className="max-w-[1440px] mx-auto px-3 sm:px-4 py-3 space-y-2.5">
          <div className="flex flex-col lg:flex-row lg:items-center gap-2.5">
            <form
              onSubmit={(e) => {
                e.preventDefault()
                if (searchMode === 'COMPLEX') {
                  handleComplexSearch()
                } else {
                  handleChatSubmit()
                }
              }}
              className="flex-1 flex gap-1.5"
            >
              <div className="inline-flex rounded-xl bg-slate-100 p-1 border border-slate-200 text-xs font-extrabold shrink-0">
                <button
                  type="button"
                  onClick={() => {
                    setSearchMode('AI')
                    setComplexSearchResult(null)
                  }}
                  className={`px-2.5 py-1.5 rounded-lg transition ${
                    searchMode === 'AI' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  AI 추천
                </button>
                <button
                  type="button"
                  onClick={() => setSearchMode('COMPLEX')}
                  className={`px-2.5 py-1.5 rounded-lg transition ${
                    searchMode === 'COMPLEX' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  단지 검색
                </button>
              </div>
              <input
                value={chatInput}
                onChange={(e) => setChatInput(e.target.value)}
                placeholder={
                  searchMode === 'COMPLEX'
                    ? '단지명 직접 검색: 예) 마포그랑자이, 올림픽파크포레온, 상계주공6'
                    : '말로 검색: 예) "현금 3억 3천, 신생아 특례, 서울 공급 20평대(전용 59㎡)"'
                }
                className="flex-1 min-w-0 px-3.5 py-2.5 rounded-xl bg-[#F5F7FA] border border-slate-200 focus:bg-white focus:border-blue-500 focus:ring-2 focus:ring-blue-500/15 focus:outline-none text-sm text-slate-900 placeholder:text-slate-400 transition"
              />
              <button
                type="submit"
                disabled={loading}
                className="px-4 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white font-bold text-sm flex items-center gap-1.5 shadow-sm shrink-0 transition"
              >
                {searchMode === 'COMPLEX' ? <Search className="w-3.5 h-3.5" /> : <Send className="w-3.5 h-3.5" />}
                <span>{searchMode === 'COMPLEX' ? '조회' : '찾기'}</span>
              </button>
            </form>

            {budget && (
              <div className="flex items-center justify-between lg:justify-start gap-3 bg-blue-50/90 border border-blue-100 rounded-xl px-3.5 py-2 shrink-0">
                <div>
                  <div className="text-[10px] font-bold text-blue-600 flex items-center gap-1.5">
                    <span>
                      {form.yearsLater === 0 ? '현재 기준' : `${form.yearsLater}년 뒤`} 최대 매수 가능 집값
                    </span>
                    {!auth.user && !hasCustomized && (
                      <span className="px-1.5 py-0.5 rounded bg-blue-100 text-blue-700 text-[9px] font-extrabold">
                        예시 조건
                      </span>
                    )}
                  </div>
                  <div className="text-base sm:text-lg font-black text-slate-900 leading-tight">
                    {formatMoney(budget.maxPurchaseBudgetManwon)}
                  </div>
                  <div className="text-[10px] text-slate-500 font-medium">
                    현금 {formatMoney(form.cashManwon)} + 대출 {formatMoney(budget.maxLoanManwon)} · {budget.appliedLoanRule}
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

          {/* 현재 조건 칩 + 예시 검색어 */}
          <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar pb-0.5 text-xs">
            <button
              type="button"
              onClick={() => {
                setDrawerTab('FILTER')
                setDrawerOpen(true)
              }}
              className="px-2.5 py-1 rounded-full bg-blue-50 border border-blue-200 text-blue-700 font-bold whitespace-nowrap shrink-0"
            >
              현금 {formatMoney(form.cashManwon)} · 연봉 {formatMoney(form.annualIncomeManwon)}
            </button>
            <button
              type="button"
              onClick={() => {
                setDrawerTab('FILTER')
                setDrawerOpen(true)
              }}
              className="px-2.5 py-1 rounded-full bg-slate-100 text-slate-700 font-semibold whitespace-nowrap shrink-0"
            >
              {regionLabel} · {areaLabel}
            </button>
            <button
              type="button"
              onClick={handleShareLink}
              className={`px-2.5 py-1 rounded-full border font-bold whitespace-nowrap shrink-0 inline-flex items-center gap-1 transition ${
                copiedShare
                  ? 'bg-emerald-50 border-emerald-300 text-emerald-700'
                  : 'bg-white border-slate-200 text-slate-600 hover:border-blue-300 hover:text-blue-600'
              }`}
              title="현재 내 조건 URL 복사해서 공유하기"
            >
              {copiedShare ? <Check className="w-3 h-3" /> : <Share2 className="w-3 h-3" />}
              <span>{copiedShare ? '링크 복사됨!' : '조건 공유'}</span>
            </button>
            {form.firstTimeBuyer && (
              <span className="px-2 py-1 rounded-full bg-emerald-50 text-emerald-700 font-semibold whitespace-nowrap shrink-0">
                생애최초
              </span>
            )}
            {form.policyLoanEligible && (
              <span className="px-2 py-1 rounded-full bg-violet-50 text-violet-700 font-semibold whitespace-nowrap shrink-0">
                정책대출
              </span>
            )}
            {form.workplaceQuery && (
              <button
                type="button"
                onClick={() => {
                  setDrawerTab('FILTER')
                  setDrawerOpen(true)
                }}
                className="px-2 py-1 rounded-full bg-indigo-50 text-indigo-700 font-bold whitespace-nowrap shrink-0"
              >
                💼 직장: {form.workplaceQuery}
              </button>
            )}
            <button
              type="button"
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
                type="button"
                onClick={() => handleChatSubmit(p)}
                className="hidden md:inline-block px-2.5 py-1 rounded-full bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-600 text-[11px] font-medium whitespace-nowrap shrink-0 transition"
              >
                “{p}”
              </button>
            ))}
          </div>

          {lastUserQuery ? (
            <div className="bg-slate-50 border border-slate-200/80 rounded-xl px-3 py-2 space-y-1.5">
              <div className="flex items-start justify-between gap-2">
                <div className="text-xs text-slate-800 leading-snug">
                  <span className="inline-block px-1.5 py-0.5 rounded bg-slate-900 text-white text-[10px] font-bold mr-1.5 align-middle">
                    내 질문
                  </span>
                  <span className="font-semibold">“{lastUserQuery}”</span>
                </div>
                <button
                  type="button"
                  onClick={() => {
                    setLastUserQuery('')
                    setLastParsedTags([])
                  }}
                  className="text-slate-400 hover:text-slate-600 shrink-0"
                  title="질문 닫기"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
              <div className="flex items-start gap-1.5 text-xs text-blue-700 leading-relaxed">
                <Sparkles className="w-3.5 h-3.5 text-blue-600 shrink-0 mt-0.5" />
                <span>{assistantMsg}</span>
              </div>
              {lastParsedTags.length > 0 && (
                <div className="flex flex-wrap items-center gap-1 pt-0.5">
                  {lastParsedTags.map((tag) => (
                    <span
                      key={tag}
                      className="px-2 py-0.5 rounded-full bg-blue-50 border border-blue-200/70 text-blue-700 text-[10px] font-bold"
                    >
                      ✓ {tag}
                    </span>
                  ))}
                  <span className="px-2 py-0.5 rounded-full bg-indigo-50 border border-indigo-200/70 text-indigo-700 text-[10px] font-bold">
                    가중치: {activeMode.label} ({activeMode.desc})
                  </span>
                </div>
              )}
            </div>
          ) : (
            assistantMsg && (
              <p className="text-[11px] sm:text-xs text-slate-500 flex items-center gap-1.5 truncate">
                <Sparkles className="w-3.5 h-3.5 text-blue-600 shrink-0" />
                <span className="truncate">{assistantMsg}</span>
              </p>
            )
          )}

          {syncStatus?.running && (
            <div className="flex items-center gap-2 px-3 py-1.5 rounded-xl bg-blue-50 border border-blue-200 text-blue-700 text-xs font-semibold">
              <RefreshCw className="w-3.5 h-3.5 animate-spin shrink-0" />
              <span>국토부 최신 실거래가를 실시간 수집하고 있어요. 완료되면 자동으로 새로고침됩니다!</span>
            </div>
          )}
        </div>
      </section>

      {/* 모바일 전용(768px 미만) [지도 보기 | 목록 보기] 전환 바 */}
      <div className="md:hidden bg-white border-b border-slate-200 px-3 py-2 flex items-center gap-2 sticky top-[52px] z-20">
        <button
          type="button"
          onClick={() => setMobileTab('MAP')}
          className={`flex-1 py-2 rounded-xl text-xs font-extrabold flex items-center justify-center gap-1.5 transition ${
            mobileTab === 'MAP' ? 'bg-blue-600 text-white shadow-sm' : 'bg-slate-100 text-slate-600'
          }`}
        >
          <MapIcon className="w-3.5 h-3.5" />
          <span>지도 보기</span>
        </button>
        <button
          type="button"
          onClick={() => setMobileTab('LIST')}
          className={`flex-1 py-2 rounded-xl text-xs font-extrabold flex items-center justify-center gap-1.5 transition ${
            mobileTab === 'LIST' ? 'bg-blue-600 text-white shadow-sm' : 'bg-slate-100 text-slate-600'
          }`}
        >
          <List className="w-3.5 h-3.5" />
          <span>추천 목록 ({complexes.length})</span>
        </button>
      </div>

      {/* 메인 콘텐츠 (768px 이상부터 좌측 지도 + 우측 추천 목록 나란히 표시) */}
      <div className="flex-1 max-w-[1440px] w-full mx-auto p-3 sm:p-4 grid grid-cols-1 md:grid-cols-12 gap-3 sm:gap-4">
        {/* 좌측: 카카오맵 (전체 높이 활용) */}
        <main
          className={`md:col-span-7 flex flex-col gap-2.5 ${
            mobileTab === 'MAP' ? 'flex' : 'hidden md:flex'
          } h-[calc(100vh-14rem)] min-h-[460px] md:h-[calc(100vh-12rem)]`}
        >
          <div className="flex-1 bg-white rounded-2xl p-1.5 border border-slate-200/80 shadow-sm relative min-h-[360px]">
            {loading && complexes.length === 0 && (
              <div className="absolute inset-0 z-30 bg-white/80 backdrop-blur-[2px] flex flex-col items-center justify-center p-6 text-center rounded-2xl gap-2">
                <RefreshCw className="w-6 h-6 text-blue-600 animate-spin" />
                <div className="text-sm font-bold text-slate-800">맞춤 아파트를 찾고 있어요...</div>
                {slowNotice && (
                  <p className="text-xs text-slate-500 max-w-xs">
                    실시간 시세와 입지 점수를 계산하고 있습니다. 잠시만 기다려 주세요.
                  </p>
                )}
              </div>
            )}

            {error && complexes.length === 0 && (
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

            <MapView complexes={complexes} selectedId={selectedId} onSelect={setSelectedId} areaBasis={areaBasis} areaUnit={areaUnit} />

            {/* 모바일 하단 선택 단지 미리보기 카드 */}
            {selectedComplex && (
              <div className="md:hidden absolute bottom-3 left-3 right-3 z-20 bg-white rounded-2xl p-3.5 shadow-xl border border-slate-200">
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
                      {selectedComplex.umdNm} · {toPyeongLabel(selectedComplex.areaType, areaBasis, areaUnit)} · 가치 {selectedComplex.totalScore}점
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
                    네이버 부동산 <ExternalLink className="w-3 h-3" />
                  </a>
                </div>
              </div>
            )}
          </div>
        </main>

        {/* 우측: 추천 아파트 TOP 목록 */}
        <section
          className={`md:col-span-5 bg-white rounded-2xl p-3.5 sm:p-4 border border-slate-200/80 shadow-sm flex-col ${
            mobileTab === 'LIST' ? 'flex' : 'hidden md:flex'
          } md:h-[calc(100vh-12rem)]`}
        >
          <div className="flex items-center justify-between mb-2 shrink-0">
            <div>
              <h2 className="font-extrabold text-base text-slate-900">
                추천 아파트 TOP {complexes.length}
              </h2>
              <p className="text-[11px] text-slate-400">
                {activeMode.desc}
              </p>
            </div>
            <div className="flex items-center gap-1.5">
              <div className="inline-flex rounded-lg bg-slate-100 p-0.5 border border-slate-200/80 text-[10px] font-extrabold">
                <button
                  type="button"
                  onClick={() => setAreaBasis('supply')}
                  className={`px-1.5 py-0.5 rounded-md transition ${
                    areaBasis === 'supply' ? 'bg-blue-600 text-white shadow-sm' : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  공급
                </button>
                <button
                  type="button"
                  onClick={() => setAreaBasis('exclusive')}
                  className={`px-1.5 py-0.5 rounded-md transition ${
                    areaBasis === 'exclusive' ? 'bg-blue-600 text-white shadow-sm' : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  전용
                </button>
              </div>
              <div className="inline-flex rounded-lg bg-slate-100 p-0.5 border border-slate-200/80 text-[10px] font-extrabold">
                <button
                  type="button"
                  onClick={() => setAreaUnit('pyeong')}
                  className={`px-1.5 py-0.5 rounded-md transition ${
                    areaUnit === 'pyeong' ? 'bg-slate-900 text-white shadow-sm' : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  평
                </button>
                <button
                  type="button"
                  onClick={() => setAreaUnit('sqm')}
                  className={`px-1.5 py-0.5 rounded-md transition ${
                    areaUnit === 'sqm' ? 'bg-slate-900 text-white shadow-sm' : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  ㎡
                </button>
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
          </div>

          {/* 목적별 1클릭 맞춤 추천 탭 (5대 목적) */}
          <div className="grid grid-cols-5 gap-1 bg-slate-100 p-1 rounded-xl mb-3 shrink-0">
            {[
              { value: 'RESIDENCE', icon: '🏠', label: '실거주' },
              { value: 'STEP_UP', icon: '🔄', label: '갈아타기' },
              { value: 'FAMILY_EDU', icon: '👶', label: '학군' },
              { value: 'COMMUTE', icon: '🚇', label: '출퇴근' },
              { value: 'INVESTMENT', icon: '📈', label: '미래가치' },
            ].map((tab) => {
              const active = (form.mode || 'RESIDENCE') === tab.value
              return (
                <button
                  key={tab.value}
                  type="button"
                  onClick={() => updateField('mode', tab.value)}
                  className={`py-1.5 px-1 rounded-lg text-[11px] font-extrabold transition flex items-center justify-center gap-1 ${
                    active
                      ? 'bg-white text-blue-600 shadow-sm'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  <span>{tab.icon}</span>
                  <span className="truncate">{tab.label}</span>
                </button>
              )
            })}
          </div>

          <div className="flex-1 overflow-y-auto space-y-2.5 pr-0.5">
            {loading && complexes.length === 0 && (
              <div className="space-y-3">
                {[1, 2, 3].map((i) => (
                  <div key={i} className="p-4 rounded-2xl border border-slate-100 bg-slate-50 animate-pulse space-y-2.5">
                    <div className="h-4 bg-slate-200 rounded w-1/2" />
                    <div className="h-3 bg-slate-200 rounded w-2/3" />
                    <div className="h-12 bg-slate-200/70 rounded-xl" />
                  </div>
                ))}
              </div>
            )}

            {!loading && !error && complexes.length === 0 && (
              <div className="py-10 px-4 text-center space-y-3">
                <div className="text-sm font-bold text-slate-700">
                  {syncStatus?.running
                    ? '국토부 최신 실거래가를 지금 수집하고 있어요!'
                    : `현재 조건(${formatMoney(budget?.maxPurchaseBudgetManwon)} 이하 · ${regionLabel})에 맞는 실거래 단지가 없어요.`}
                </div>
                <p className="text-xs text-slate-500">
                  예산/지역/세대수 조건을 넓히거나 최신 실거래가 자동 수집을 실행해 보세요.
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

            {complexSearchResult && (
              <div className="mb-2.5 px-3 py-2 rounded-xl bg-indigo-50 border border-indigo-200 flex items-center justify-between gap-2 text-xs">
                <span className="font-bold text-indigo-800 truncate">
                  🔍 “{complexSearchResult.query}” 단지 검색 결과 ({complexSearchResult.complexes.length}건)
                </span>
                <button
                  type="button"
                  onClick={() => {
                    setComplexSearchResult(null)
                    setSearchMode('AI')
                  }}
                  className="px-2 py-0.5 rounded-lg bg-white border border-indigo-200 text-indigo-700 font-bold text-[11px] hover:bg-indigo-100 shrink-0"
                >
                  추천으로 돌아가기
                </button>
              </div>
            )}

            {complexes.map((c) => {
              const itemKey = `${c.complexId}-${c.areaType}`
              return (
                <ComplexCard
                  key={itemKey}
                  complex={c}
                  isSelected={itemKey === selectedId}
                  areaBasis={areaBasis}
                  areaUnit={areaUnit}
                  isBookmarked={bookmarks.some((b) => `${b.complexId}-${b.areaType}` === itemKey)}
                  onToggleBookmark={toggleBookmark}
                  workplaceQuery={form.workplaceQuery}
                  tradeHistory={tradeHistoryMap[itemKey]}
                  onSelect={() => {
                    setSelectedId(itemKey)
                    setMobileTab('MAP')
                  }}
                  publicPrice={publicPriceMap[itemKey]}
                  infra={infraMap[c.complexId]}
                  news={newsMap[c.complexId]}
                />
              )
            })}
          </div>
        </section>
      </div>

      {/* 법적 면책 고지 및 개인정보처리방침 푸터 */}
      <footer className="bg-white border-t border-slate-200/80 py-3 px-4 text-[11px] text-slate-400">
        <div className="max-w-[1440px] mx-auto flex flex-col sm:flex-row items-center justify-between gap-1.5 text-center sm:text-left">
          <p>
            본 서비스의 실거래가·AI 적정가·가치 점수는 국토교통부·공공데이터 기반 참고 정보이며, 최종 매수 및 투자 판단의 책임은 이용자 본인에게 있습니다.
          </p>
          <div className="flex items-center gap-3 shrink-0">
            <button
              type="button"
              onClick={() => setPrivacyOpen(true)}
              className="font-semibold text-slate-500 hover:text-blue-600 underline underline-offset-2"
            >
              개인정보처리방침
            </button>
            <span>© 2026 집핀 ZIPPIN</span>
          </div>
        </div>
      </footer>

      {/* 개인정보처리방침 모달 */}
      {privacyOpen && (
        <div
          onClick={() => setPrivacyOpen(false)}
          className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-[1px] flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="bg-white rounded-2xl max-w-md w-full max-h-[80vh] overflow-y-auto p-5 shadow-2xl border border-slate-200 space-y-3 text-xs text-slate-600 leading-relaxed"
          >
            <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
              <h3 className="text-sm font-extrabold text-slate-900">집핀(ZIPPIN) 개인정보처리방침</h3>
              <button
                type="button"
                onClick={() => setPrivacyOpen(false)}
                className="p-1 rounded-lg text-slate-400 hover:text-slate-700"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="space-y-2">
              <p><b>1. 수집하는 정보</b>: 카카오 로그인 이용 시 닉네임·프로필 이미지 및 사용자가 직접 저장한 예산 조건·찜 목록을 수집합니다. 비로그인 이용자는 개인식별정보를 수집하지 않으며, 서비스 품질 개선을 위해 마스킹된 접속 IP 및 검색 조건 로그만 익명으로 기록됩니다.</p>
              <p><b>2. 이용 목적</b>: 맞춤형 아파트 추천, 찜 목록 동기화, 부정 접속 방지 및 통계 분석에만 사용됩니다.</p>
              <p><b>3. 보관 및 파기</b>: 회원 탈퇴 또는 삭제 요청 시 저장된 프로필과 찜 목록은 즉시 파기됩니다.</p>
              <p><b>4. 제3자 제공</b>: 이용자의 동의 없이 개인정보를 외부에 판매하거나 제공하지 않습니다.</p>
              <p><b>5. 면책 고지</b>: 제공되는 모든 부동산 시세·대출 한도·AI 적정가 분석은 참고용이며, 실제 계약 및 대출 실행 전 반드시 해당 금융기관·등기부등본을 직접 확인하시기 바랍니다.</p>
            </div>
            <button
              type="button"
              onClick={() => setPrivacyOpen(false)}
              className="w-full py-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-white font-bold text-xs"
            >
              확인
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
