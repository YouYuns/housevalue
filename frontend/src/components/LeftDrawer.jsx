import React, { useEffect, useState } from 'react'
import { X, Star, Trash2, Scale, ExternalLink, SlidersHorizontal, RotateCcw } from 'lucide-react'
import {
  REGION_OPTIONS,
  AREA_OPTIONS,
  getAreaOptionLabel,
  POLICY_OPTIONS,
  MODE_OPTIONS,
  WORKPLACE_OPTIONS,
  formatMoney,
  formatArea,
  toWalkMin,
} from '../utils/format'

const HOUSEHOLD_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 300, l: '300+' },
  { v: 500, l: '500+' },
  { v: 1000, l: '1000+' },
]

const SUBWAY_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 400, l: '5분' },
  { v: 800, l: '10분' },
  { v: 1200, l: '15분' },
]

const PARKING_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 1.0, l: '1.0대+' },
  { v: 1.2, l: '1.2대+' },
  { v: 1.5, l: '1.5대+' },
]

const AGE_OPTIONS = [
  { v: 0, l: '전체' },
  { v: 10, l: '10년↓' },
  { v: 20, l: '20년↓' },
]

/**
 * 통합 좌측 슬라이드 드로어 (열렸다 닫혔다 하는 메뉴):
 * - 탭 1: ⚙️ 맞춤 필터 (자금 · 지역 · 평형 · 직장 · 대출정책 · 상세조건)
 * - 탭 2: ⭐ 찜 · 비교 (내 관심 단지 목록 + 최대 3개 나란히 비교표)
 */
export default function LeftDrawer({
  open,
  initialTab = 'FILTER',
  onClose,
  user,
  onLogin,
  form,
  onUpdateField,
  onSelectPolicy,
  onResetProfile,
  areaBasis = 'supply',
  onChangeAreaBasis,
  areaUnit = 'pyeong',
  onChangeAreaUnit,
  bookmarks,
  onRemoveBookmark,
  onSelectBookmark,
}) {
  const [mainTab, setMainTab] = useState(initialTab) // 'FILTER' | 'BOOKMARK'
  const [bmSubTab, setBmSubTab] = useState('LIST') // 'LIST' | 'COMPARE'

  useEffect(() => {
    if (open) setMainTab(initialTab)
  }, [open, initialTab])

  const activePolicyCode =
    form.loanPolicyCode || (form.policyLoanEligible ? 'NEWBORN_SPECIAL' : 'STANDARD_MORTGAGE')
  const compareItems = bookmarks.slice(0, 3)

  return (
    <>
      {/* 반투명 배경 (클릭 시 닫힘) */}
      <div
        onClick={onClose}
        className={`fixed inset-0 z-40 bg-slate-900/35 backdrop-blur-[1px] transition-opacity duration-200 ${
          open ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
      />

      {/* 왼쪽에서 부드럽게 슬라이드되는 통합 사이드 메뉴 */}
      <aside
        className={`fixed top-0 left-0 bottom-0 z-50 w-[370px] max-w-[90vw] bg-white shadow-2xl border-r border-slate-200 flex flex-col transform transition-transform duration-250 ease-out ${
          open ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {/* 상단 헤더 */}
        <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between shrink-0">
          <div className="flex items-center gap-2">
            <img src="/favicon.svg" alt="ZIPPIN" className="w-6 h-6 rounded-lg" />
            <span className="font-black text-sm text-slate-900">집핀 메뉴</span>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100 transition"
            title="닫기"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* 메인 2탭: 맞춤 필터 / 찜·비교 */}
        <div className="px-3 pt-2.5 pb-2 border-b border-slate-100 shrink-0">
          <div className="grid grid-cols-2 gap-1 bg-slate-100 p-1 rounded-xl text-xs font-extrabold">
            <button
              type="button"
              onClick={() => setMainTab('FILTER')}
              className={`py-2 rounded-lg flex items-center justify-center gap-1.5 transition ${
                mainTab === 'FILTER' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <SlidersHorizontal className="w-3.5 h-3.5" />
              <span>맞춤 필터</span>
            </button>
            <button
              type="button"
              onClick={() => setMainTab('BOOKMARK')}
              className={`py-2 rounded-lg flex items-center justify-center gap-1.5 transition ${
                mainTab === 'BOOKMARK' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <Star className="w-3.5 h-3.5 text-amber-500 fill-amber-400" />
              <span>찜 · 비교 ({bookmarks.length})</span>
            </button>
          </div>
        </div>

        {/* 본문 스크롤 영역 */}
        <div className="flex-1 overflow-y-auto p-3.5 space-y-3.5 text-xs">
          {mainTab === 'FILTER' ? (
            <>
              {/* 1. 자금 조건 */}
              <div className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-extrabold text-slate-400 uppercase tracking-wider">자금 조건</span>
                  {onResetProfile && (
                    <button
                      type="button"
                      onClick={onResetProfile}
                      className="text-[11px] font-bold text-slate-400 hover:text-slate-700 flex items-center gap-1"
                    >
                      <RotateCcw className="w-3 h-3" />
                      초기화
                    </button>
                  )}
                </div>

                {/* 보유 현금 */}
                <div className="bg-slate-50 p-3 rounded-xl border border-slate-200/80 space-y-1.5">
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-slate-700">보유 현금</span>
                    <div className="flex items-center gap-1">
                      <input
                        type="number"
                        min={0}
                        max={300000}
                        step={500}
                        value={form.cashManwon}
                        onChange={(e) => onUpdateField('cashManwon', Math.max(0, Number(e.target.value) || 0))}
                        className="w-20 text-right px-2 py-0.5 rounded-lg border border-slate-200 bg-white font-bold text-blue-600"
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
                  <div className="grid grid-cols-4 gap-1">
                    {[5000, 10000, 20000, 30000].map((v) => (
                      <button
                        key={v}
                        type="button"
                        onClick={() => onUpdateField('cashManwon', v)}
                        className={`py-1 rounded-lg font-semibold ${
                          form.cashManwon === v ? 'bg-blue-600 text-white' : 'bg-white text-slate-600 border border-slate-200/70'
                        }`}
                      >
                        {formatMoney(v)}
                      </button>
                    ))}
                  </div>
                </div>

                {/* 세전 연봉 */}
                <div className="bg-slate-50 p-3 rounded-xl border border-slate-200/80 space-y-1.5">
                  <div className="flex items-center justify-between">
                    <span className="font-bold text-slate-700">세전 연봉 (부부합산)</span>
                    <div className="flex items-center gap-1">
                      <input
                        type="number"
                        min={0}
                        max={100000}
                        step={500}
                        value={form.annualIncomeManwon}
                        onChange={(e) => onUpdateField('annualIncomeManwon', Math.max(0, Number(e.target.value) || 0))}
                        className="w-20 text-right px-2 py-0.5 rounded-lg border border-slate-200 bg-white font-bold text-blue-600"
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
                  <div className="grid grid-cols-4 gap-1">
                    {[4000, 6000, 8000, 12000].map((v) => (
                      <button
                        key={v}
                        type="button"
                        onClick={() => onUpdateField('annualIncomeManwon', v)}
                        className={`py-1 rounded-lg font-semibold ${
                          form.annualIncomeManwon === v ? 'bg-blue-600 text-white' : 'bg-white text-slate-600 border border-slate-200/70'
                        }`}
                      >
                        {formatMoney(v)}
                      </button>
                    ))}
                  </div>
                </div>
              </div>

              {/* 2. 대출 정책 */}
              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <span className="text-[11px] font-extrabold text-slate-400">대출 정책</span>
                  <label className="flex items-center gap-1.5 cursor-pointer font-bold text-slate-700">
                    <input
                      type="checkbox"
                      checked={form.firstTimeBuyer}
                      onChange={(e) => onUpdateField('firstTimeBuyer', e.target.checked)}
                      className="accent-blue-600 w-3.5 h-3.5"
                    />
                    생애최초
                  </label>
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {POLICY_OPTIONS.map((p) => (
                    <button
                      key={p.code}
                      type="button"
                      onClick={() => onSelectPolicy(p.code)}
                      className={`px-2.5 py-1.5 rounded-lg font-bold transition ${
                        activePolicyCode === p.code
                          ? 'bg-violet-600 text-white shadow-sm'
                          : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                      }`}
                    >
                      {p.label}
                    </button>
                  ))}
                </div>
                {activePolicyCode !== 'STANDARD_MORTGAGE' && (
                  <p className="text-[11px] leading-snug text-amber-700 bg-amber-50 border border-amber-200/80 rounded-lg px-2.5 py-1.5">
                    ※ 정책대출은 주택가액 상한(신생아 9억 · 보금자리/신혼 6억 · 생애최초 5억)이 적용됩니다. 10억 이상 상급지는 <b>시중 주담대</b>를 선택하세요.
                  </p>
                )}
              </div>

              {/* 3. 지역 & 평형 */}
              <div className="space-y-2.5">
                <div className="space-y-1.5">
                  <span className="text-[11px] font-extrabold text-slate-400">지역</span>
                  <div className="grid grid-cols-4 gap-1">
                    {REGION_OPTIONS.map((r) => (
                      <button
                        key={r.value}
                        type="button"
                        onClick={() => onUpdateField('regionPrefix', r.value)}
                        className={`py-1.5 rounded-lg font-bold transition ${
                          form.regionPrefix === r.value
                            ? 'bg-slate-900 text-white'
                            : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                        }`}
                      >
                        {r.label}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-extrabold text-slate-400">면적</span>
                    <div className="flex items-center gap-1.5">
                      {onChangeAreaBasis && (
                        <div className="inline-flex rounded-lg bg-slate-100 p-0.5 border border-slate-200/80 text-[10px] font-extrabold">
                          <button
                            type="button"
                            onClick={() => onChangeAreaBasis('supply')}
                            className={`px-2 py-0.5 rounded-md transition ${
                              areaBasis === 'supply'
                                ? 'bg-blue-600 text-white shadow-sm'
                                : 'text-slate-500 hover:text-slate-800'
                            }`}
                          >
                            공급
                          </button>
                          <button
                            type="button"
                            onClick={() => onChangeAreaBasis('exclusive')}
                            className={`px-2 py-0.5 rounded-md transition ${
                              areaBasis === 'exclusive'
                                ? 'bg-blue-600 text-white shadow-sm'
                                : 'text-slate-500 hover:text-slate-800'
                            }`}
                          >
                            전용
                          </button>
                        </div>
                      )}
                      {onChangeAreaUnit && (
                        <div className="inline-flex rounded-lg bg-slate-100 p-0.5 border border-slate-200/80 text-[10px] font-extrabold">
                          <button
                            type="button"
                            onClick={() => onChangeAreaUnit('pyeong')}
                            className={`px-2 py-0.5 rounded-md transition ${
                              areaUnit === 'pyeong'
                                ? 'bg-slate-900 text-white shadow-sm'
                                : 'text-slate-500 hover:text-slate-800'
                            }`}
                          >
                            평
                          </button>
                          <button
                            type="button"
                            onClick={() => onChangeAreaUnit('sqm')}
                            className={`px-2 py-0.5 rounded-md transition ${
                              areaUnit === 'sqm'
                                ? 'bg-slate-900 text-white shadow-sm'
                                : 'text-slate-500 hover:text-slate-800'
                            }`}
                          >
                            ㎡
                          </button>
                        </div>
                      )}
                    </div>
                  </div>
                  <p className="text-[10px] text-slate-400 leading-snug">
                    ※ 공급면적은 국토부 전용면적 기준 평균 전용률(75%) 환산값입니다.
                  </p>
                  <div className="flex flex-wrap gap-1">
                    {AREA_OPTIONS.map((a) => {
                      const label = getAreaOptionLabel(a, areaBasis, areaUnit)
                      return (
                        <button
                          key={a.value}
                          type="button"
                          onClick={() => onUpdateField('areaFilter', a.value)}
                          className={`px-2.5 py-1.5 rounded-lg font-bold transition ${
                            form.areaFilter === a.value
                              ? 'bg-slate-900 text-white'
                              : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                          }`}
                        >
                          {label}
                        </button>
                      )
                    })}
                  </div>
                </div>
              </div>

              {/* 4. 내 직장 위치 */}
              <div className="space-y-1.5">
                <span className="text-[11px] font-extrabold text-slate-400">💼 내 직장 위치 (출퇴근 거리 반영)</span>
                <div className="flex flex-wrap gap-1">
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
                </div>
                <input
                  type="text"
                  value={form.workplaceQuery || ''}
                  onChange={(e) => onUpdateField('workplaceQuery', e.target.value)}
                  placeholder="직접 입력 (예: 용산역, 삼성역, 합정역)"
                  className="w-full px-3 py-1.5 rounded-lg border border-slate-200 bg-slate-50 focus:bg-white focus:border-indigo-500 focus:outline-none text-xs"
                />
              </div>

              {/* 5. 평가 기준 */}
              <div className="space-y-1.5">
                <span className="text-[11px] font-extrabold text-slate-400">추천 목적</span>
                <div className="grid grid-cols-2 gap-1.5">
                  {MODE_OPTIONS.map((m) => (
                    <button
                      key={m.value}
                      type="button"
                      onClick={() => onUpdateField('mode', m.value)}
                      className={`py-1.5 px-2 rounded-lg font-bold transition text-center ${
                        (form.mode || 'RESIDENCE') === m.value
                          ? 'bg-blue-600 text-white shadow-sm'
                          : 'bg-blue-50 text-blue-700 hover:bg-blue-100'
                      }`}
                    >
                      {m.label}
                    </button>
                  ))}
                </div>
              </div>

              {/* 6. 단지 상세 조건 */}
              <div className="space-y-2 pt-1 border-t border-slate-100">
                <span className="text-[11px] font-extrabold text-slate-400">단지 상세 필터</span>
                <DrawerChipRow label="세대수" options={HOUSEHOLD_OPTIONS} value={form.minHouseholds} onChange={(v) => onUpdateField('minHouseholds', v)} />
                <DrawerChipRow label="역세권" options={SUBWAY_OPTIONS} value={form.maxSubwayDistM} onChange={(v) => onUpdateField('maxSubwayDistM', v)} />
                <DrawerChipRow label="주차" options={PARKING_OPTIONS} value={form.minParking} onChange={(v) => onUpdateField('minParking', v)} />
                <DrawerChipRow label="연식" options={AGE_OPTIONS} value={form.maxBuildAge} onChange={(v) => onUpdateField('maxBuildAge', v)} />
                <label className="flex items-center gap-2 cursor-pointer font-bold text-indigo-700 pt-0.5">
                  <input
                    type="checkbox"
                    checked={!!form.elemOnly}
                    onChange={(e) => onUpdateField('elemOnly', e.target.checked)}
                    className="accent-indigo-600 w-3.5 h-3.5"
                  />
                  초품아(초등학교 도보권)만 보기
                </label>
              </div>
            </>
          ) : !user ? (
            <div className="py-12 px-4 text-center space-y-3">
              <Star className="w-9 h-9 text-amber-400 mx-auto" />
              <div className="text-sm font-extrabold text-slate-800">로그인 후 이용해 주세요</div>
              <p className="text-xs text-slate-500 leading-relaxed">
                카카오 로그인을 하면 찜한 단지와 비교표가 계정에 저장되어 PC와 모바일 어디서나 그대로 볼 수 있어요.
              </p>
              <button
                type="button"
                onClick={() => {
                  onClose()
                  onLogin?.()
                }}
                className="w-full py-2.5 rounded-xl bg-[#FEE500] hover:bg-[#F5DC00] text-[#191919] text-xs font-extrabold shadow-sm transition"
              >
                카카오로 3초 로그인하기
              </button>
            </div>
          ) : (
            <div className="space-y-3">
              <div className="grid grid-cols-2 gap-1 bg-slate-100 p-1 rounded-xl text-[11px] font-bold">
                <button
                  type="button"
                  onClick={() => setBmSubTab('LIST')}
                  className={`py-1.5 rounded-lg flex items-center justify-center gap-1 transition ${
                    bmSubTab === 'LIST' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-600'
                  }`}
                >
                  <Star className="w-3 h-3" />
                  <span>찜 목록 ({bookmarks.length})</span>
                </button>
                <button
                  type="button"
                  onClick={() => setBmSubTab('COMPARE')}
                  className={`py-1.5 rounded-lg flex items-center justify-center gap-1 transition ${
                    bmSubTab === 'COMPARE' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-600'
                  }`}
                >
                  <Scale className="w-3 h-3" />
                  <span>나란히 비교 ({compareItems.length})</span>
                </button>
              </div>

              {bookmarks.length === 0 ? (
                <div className="py-10 px-4 text-center space-y-2">
                  <Star className="w-8 h-8 text-slate-200 mx-auto" />
                  <div className="text-xs font-bold text-slate-600">아직 찜한 단지가 없어요</div>
                  <p className="text-[11px] text-slate-400 leading-relaxed">
                    추천 아파트 카드의 ☆ 버튼을 눌러 마음에 드는 단지를 담아 보세요!
                  </p>
                </div>
              ) : bmSubTab === 'LIST' ? (
                bookmarks.map((b) => {
                  const key = `${b.complexId}-${b.areaType}`
                  const walk = toWalkMin(b.nearestSubwayDistM)
                  return (
                    <div
                      key={key}
                      onClick={() => {
                        onSelectBookmark(b)
                        onClose()
                      }}
                      className="p-3 rounded-xl border border-slate-200 hover:border-blue-300 hover:bg-blue-50/40 cursor-pointer transition space-y-1.5"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="font-extrabold text-sm text-slate-900 truncate">{b.aptName}</div>
                          <div className="text-[11px] text-slate-500">
                            {b.umdNm} · {formatArea(b.areaType, areaUnit)}
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation()
                            onRemoveBookmark(key)
                          }}
                          className="p-1 rounded-lg text-slate-400 hover:text-rose-600 hover:bg-rose-50 transition shrink-0"
                          title="찜 삭제"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                      <div className="flex items-center justify-between text-xs pt-1 border-t border-slate-100">
                        <span className="font-black text-blue-600">
                          {formatMoney(b.projectedPriceManwon || b.recentAvgPriceManwon)}
                        </span>
                        <span className="text-[11px] font-bold text-slate-600">
                          가치 {b.totalScore}점 {walk ? `· 역 도보 ${walk}분` : ''}
                        </span>
                      </div>
                    </div>
                  )
                })
              ) : (
                <div className="space-y-2">
                  {compareItems.length < 2 && (
                    <p className="text-[11px] text-amber-700 bg-amber-50 border border-amber-200/70 rounded-xl px-2.5 py-2 font-semibold">
                      2개 이상 찜하면 나란히 비교할 수 있어요! (최대 3개)
                    </p>
                  )}
                  <div className="overflow-x-auto">
                    <table className="w-full text-[11px] border-collapse">
                      <thead>
                        <tr className="border-b border-slate-200">
                          <th className="py-1.5 pr-1 text-left text-slate-400 font-semibold w-14">항목</th>
                          {compareItems.map((c) => (
                            <th key={`${c.complexId}-${c.areaType}`} className="py-1.5 px-1 text-center font-extrabold text-slate-900">
                              <div className="truncate max-w-[82px] mx-auto">{c.aptName}</div>
                              <div className="text-[9px] text-slate-400 font-medium">{c.areaType}㎡</div>
                            </th>
                          ))}
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100 text-center">
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">실거래가</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 font-black text-blue-600">
                              {formatMoney(c.recentAvgPriceManwon)}
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">월 대출금</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 font-bold text-slate-800">
                              {c.estimatedMonthlyPaymentManwon ? `${c.estimatedMonthlyPaymentManwon}만` : '-'}
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">종합점수</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 font-extrabold text-slate-900">
                              {c.totalScore}점
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">입지·호재</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 font-bold text-slate-700">
                              {Math.round(c.scoreLocation || 0)}
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">상품·위상</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 font-bold text-slate-700">
                              {Math.round(c.scoreProduct || 0)}
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">학군·상권</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 font-bold text-slate-700">
                              {Math.round(c.scoreInfra || 0)}
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">세대수</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 text-slate-700">
                              {c.totalHouseholds ? `${c.totalHouseholds.toLocaleString()}` : '-'}
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">역세권</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5 text-slate-700">
                              {c.nearestSubwayDistM ? `${c.nearestSubwayDistM}m` : '-'}
                            </td>
                          ))}
                        </tr>
                        <tr>
                          <td className="py-1.5 text-left text-slate-500 font-semibold">매물</td>
                          {compareItems.map((c) => (
                            <td key={c.complexId + '-' + c.areaType} className="py-1.5">
                              <a
                                href={c.naverSearchUrl}
                                target="_blank"
                                rel="noreferrer"
                                className="inline-flex items-center gap-0.5 text-emerald-700 font-bold hover:underline"
                              >
                                네이버 <ExternalLink className="w-2.5 h-2.5" />
                              </a>
                            </td>
                          ))}
                        </tr>
                      </tbody>
                    </table>
                  </div>
                </div>
              )}
            </div>
          )}
        </div>

        {/* 하단 적용 버튼 (필터 탭일 때) */}
        {mainTab === 'FILTER' && (
          <div className="p-3 border-t border-slate-200 bg-white shrink-0">
            <button
              type="button"
              onClick={onClose}
              className="w-full py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-extrabold shadow-sm transition"
            >
              적용된 조건으로 지도 보기
            </button>
          </div>
        )}
      </aside>
    </>
  )
}

function DrawerChipRow({ label, options, value, onChange }) {
  return (
    <div className="flex items-center justify-between gap-2">
      <span className="text-slate-500 font-semibold shrink-0 w-10">{label}</span>
      <div className="flex-1 grid grid-cols-4 gap-1">
        {options.map((o) => (
          <button
            key={o.v}
            type="button"
            onClick={() => onChange(o.v)}
            className={`py-1 rounded-lg font-bold transition text-[11px] ${
              value === o.v
                ? 'bg-blue-600 text-white'
                : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
            }`}
          >
            {o.l}
          </button>
        ))}
      </div>
    </div>
  )
}
