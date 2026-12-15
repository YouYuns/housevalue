import React from 'react'
import { ExternalLink, Building2, Train, Car, Star, Sparkles } from 'lucide-react'
import { formatMoney, formatArea, toWalkMin } from '../utils/format'
import TradeHistoryChart from './TradeHistoryChart'

export default function ComplexCard({
  complex: c,
  isSelected,
  onSelect,
  areaBasis = 'supply',
  areaUnit = 'pyeong',
  isBookmarked = false,
  onToggleBookmark,
  workplaceQuery = '',
  tradeHistory,
  publicPrice,
  infra,
  news,
}) {
  const walkMin = toWalkMin(c.nearestSubwayDistM)

  return (
    <div
      onClick={onSelect}
      className={`p-3.5 sm:p-4 rounded-2xl border cursor-pointer transition ${
        isSelected
          ? 'bg-blue-50/60 border-blue-500 ring-2 ring-blue-500/15'
          : 'bg-white border-slate-200/90 hover:border-blue-300 hover:shadow-sm'
      }`}
    >
      {/* 상단: 순위 · 단지명 · 시세 · 거래월 */}
      <div className="flex items-start justify-between gap-2 mb-2">
        <div className="min-w-0">
          <div className="flex items-center gap-1.5">
            <span
              className={`px-2 py-0.5 rounded-lg text-[11px] font-extrabold shrink-0 ${
                c.rank <= 3 ? 'bg-blue-600 text-white' : 'bg-slate-100 text-slate-700'
              }`}
            >
              {c.rank}위
            </span>
            <span className="font-extrabold text-[15px] text-slate-900 truncate">{c.aptName}</span>
            {onToggleBookmark && (
              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation()
                  onToggleBookmark(c)
                }}
                title={isBookmarked ? '찜 해제' : '관심 단지 찜하기'}
                className={`p-1 rounded-lg transition shrink-0 ${
                  isBookmarked
                    ? 'text-amber-500 bg-amber-50'
                    : 'text-slate-300 hover:text-amber-500 hover:bg-slate-100'
                }`}
              >
                <Star className={`w-3.5 h-3.5 ${isBookmarked ? 'fill-amber-400' : ''}`} />
              </button>
            )}
          </div>
          <div className="text-xs text-slate-500 mt-1">
            {c.umdNm} · <span className="font-semibold text-slate-700">{formatArea(c.areaType, areaBasis, areaUnit)}</span> · {c.buildYear || '-'}년 준공
          </div>
        </div>
        <div className="text-right shrink-0">
          <div className="text-base font-black text-blue-600">
            {formatMoney(c.projectedPriceManwon || c.recentAvgPriceManwon)}
          </div>
          <div className="text-[11px] font-bold text-slate-500 flex items-center justify-end gap-1">
            <span>{c.latestDealYm ? `${c.latestDealYm} 실거래 · ` : ''}가치 {c.totalScore}점</span>
            {c.dataConfidencePct != null && (
              <span
                className={`px-1.5 py-0.5 rounded text-[9px] font-extrabold ${
                  c.dataConfidencePct >= 80
                    ? 'bg-emerald-50 text-emerald-700'
                    : 'bg-amber-50 text-amber-700'
                }`}
                title={`반영 데이터: ${(c.dataSourcesUsed || []).join(', ')}`}
              >
                신뢰도 {c.dataConfidencePct}%
              </span>
            )}
          </div>
        </div>
      </div>

      {/* 핵심 스펙 배지 (기본: 핵심 3개만 깔끔하게 노출, 클릭 시 전체 확장) */}
      <div className="flex flex-wrap gap-1.5 text-[11px] mb-2">
        {c.avmPredictedPriceManwon != null && c.avmPredictedPriceManwon > 0 && (
          <span
            title="LightGBM 5-Fold 머신러닝 AVM 모델이 입지·연식·세대수·학군·호재를 학습해 산출한 AI 적정 시세"
            className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full font-bold ${
              (c.avmUndervaluedPct ?? 0) >= 3
                ? 'bg-emerald-50 text-emerald-700 border border-emerald-200/80'
                : (c.avmUndervaluedPct ?? 0) <= -5
                ? 'bg-amber-50 text-amber-700 border border-amber-200/80'
                : 'bg-indigo-50 text-indigo-700 border border-indigo-200/80'
            }`}
          >
            <Sparkles className="w-3 h-3 shrink-0" />
            <span>
              AI 적정가 {formatMoney(c.avmPredictedPriceManwon)}
              {c.avmUndervaluedPct != null && c.avmUndervaluedPct >= 3
                ? ` (${c.avmUndervaluedPct.toFixed(1)}% 저평가)`
                : c.avmUndervaluedPct != null && c.avmUndervaluedPct <= -5
                ? ` (+${Math.abs(c.avmUndervaluedPct).toFixed(1)}% 상단)`
                : ' (적정)'}
            </span>
          </span>
        )}
        {c.workDistM != null && (
          <span className="px-2 py-0.5 rounded-full bg-indigo-50 text-indigo-700 font-bold">
            💼 {workplaceQuery || '직장'} 약 {c.estimatedCommuteMin}분 ({(c.workDistM / 1000).toFixed(1)}km)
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

        {/* 상세 펼침 시에만 추가 스펙 배지 노출 */}
        {isSelected && c.dropRateFromPeak != null && c.dropRateFromPeak > 0 && (
          <span className="px-2 py-0.5 rounded-full bg-rose-50 text-rose-600 font-semibold">
            최고가보다 {c.dropRateFromPeak}% 저렴
          </span>
        )}
        {isSelected && c.parkingPerHousehold && (
          <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium flex items-center gap-1">
            <Car className="w-3 h-3 text-slate-500" />
            주차 {c.parkingPerHousehold}대
          </span>
        )}
        {isSelected && c.far && (
          <span className="px-2 py-0.5 rounded-full bg-amber-50 text-amber-800 font-semibold">
            용적률 {Math.round(c.far)}%
          </span>
        )}
        {isSelected && c.hallType && (
          <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 font-medium">
            {c.hallType}
          </span>
        )}
        {isSelected && c.undergroundParkingRatio != null && c.undergroundParkingRatio >= 50 && (
          <span className="px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 font-semibold">
            지하주차 {Math.round(c.undergroundParkingRatio)}%
          </span>
        )}
        {isSelected && c.evChargerCount != null && c.evChargerCount > 0 && (
          <span className="px-2 py-0.5 rounded-full bg-teal-50 text-teal-700 font-semibold">
            ⚡ 전기차 {c.evChargerCount}기
          </span>
        )}
      </div>

      {/* 호재 태그 · 5대 점수판 · AI 브리핑은 클릭(선택) 시 깔끔하게 확장 */}
      {isSelected && c.catalystTags?.length > 0 && (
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

      {isSelected && (
        <>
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

          <p className="text-xs text-slate-600 leading-relaxed bg-[#F8FAFC] rounded-xl p-2.5 border border-slate-100 mb-2.5">
            {c.aiBriefing}
          </p>
        </>
      )}

      {/* 선택 시 5년 실거래가 추이 차트 */}
      {isSelected && tradeHistory && <TradeHistoryChart data={tradeHistory} />}

      {/* 선택 시 점수 산출 근거 & 반영 데이터 투명 공개 */}
      {isSelected && (
        <div className="mb-2 px-3 py-2.5 rounded-xl bg-slate-50 border border-slate-200/80 text-[11px] space-y-1.5">
          <div className="flex items-center justify-between font-extrabold text-slate-800">
            <span>📊 점수 산출 근거 (신뢰도 {c.dataConfidencePct ?? 70}%)</span>
            {c.tradeCount6m != null && (
              <span className="text-[10px] font-semibold text-slate-500">최근 6개월 거래 {c.tradeCount6m}건</span>
            )}
          </div>
          <div className="grid grid-cols-2 gap-x-2 gap-y-1 text-[10px] text-slate-600">
            <div>· 5년 최고가: <strong className="text-slate-800">{formatMoney(c.peakPrice5yManwon)}</strong></div>
            <div>· 전세가율: <strong className="text-slate-800">{c.jeonseRatio != null ? `${c.jeonseRatio}%` : '수집 중'}</strong></div>
            <div>· 초등학교: <strong className="text-slate-800">{c.nearestElemDistM != null ? `${c.nearestElemDistM}m` : '-'}</strong></div>
            <div>· 지하철: <strong className="text-slate-800">{c.nearestSubwayName ? `${c.nearestSubwayName} ${c.nearestSubwayDistM}m` : '-'}</strong></div>
          </div>
          {c.aiCatalystSummary && (
            <div className="text-[10px] text-indigo-700 bg-indigo-50/70 rounded-lg px-2 py-1 font-medium">
              💡 지역 뉴스 호재: {c.aiCatalystSummary}
            </div>
          )}
          {c.dataSourcesUsed?.length > 0 && (
            <div className="flex flex-wrap gap-1 pt-0.5">
              {c.dataSourcesUsed.map((src) => (
                <span key={src} className="px-1.5 py-0.5 rounded bg-white border border-slate-200 text-[9px] font-semibold text-slate-600">
                  ✓ {src}
                </span>
              ))}
            </div>
          )}
        </div>
      )}

      {/* 선택 시 상세 실시간 정보 (공시가격/재산세 · 카카오 인프라 · 네이버 뉴스) */}
      {isSelected && publicPrice?.available && (
        <div className="mb-2 px-3 py-2 rounded-xl bg-amber-50/80 border border-amber-200/70 flex items-center justify-between text-[11px]">
          <span className="font-bold text-amber-900">
            🏛️ {publicPrice.standardYear} 공시가격 {formatMoney(publicPrice.officialPriceManwon)}
          </span>
          <span className="font-extrabold text-amber-700">
            예상 재산세 연 약 {publicPrice.estimatedPropertyTaxManwon}만 원
          </span>
        </div>
      )}

      {isSelected && infra?.available && (
        <div className="mb-2 px-3 py-2 rounded-xl bg-sky-50/80 border border-sky-200/70 flex flex-wrap items-center justify-between gap-2 text-[11px] font-bold text-sky-900">
          <span>🛒 대형마트 {infra.martCount}곳</span>
          <span>🏥 병원 {infra.hospitalCount}곳</span>
          <span>🎓 학원가 {infra.academyCount}곳</span>
        </div>
      )}

      {isSelected && news?.available && (
        <div className="mb-2.5 px-3 py-2 rounded-xl bg-violet-50/80 border border-violet-200/70 text-[11px] text-violet-950 leading-relaxed space-y-1.5">
          <div>
            <span className="font-extrabold text-violet-700 mr-1">📰 뉴스 · 블로그 임장 · 카페 평판:</span>
            {news.summary}
          </div>
          {news.articles?.length > 0 && (
            <div className="pt-1 border-t border-violet-200/60 space-y-0.5">
              {news.articles.slice(0, 2).map((a, idx) => (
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

      {/* 하단: 접힘 시 상세 보기 힌트 / 펼침 시 네이버 부동산 바로가기 */}
      <div className="flex items-center justify-between text-xs pt-1 border-t border-slate-100/80 mt-1">
        <span className="text-[11px] text-slate-500">
          {c.estimatedMonthlyPaymentManwon > 0 ? (
            <>월 대출금 <strong className="text-slate-800">약 {c.estimatedMonthlyPaymentManwon}만 원</strong></>
          ) : (
            <span className="text-slate-400">단지 클릭 시 5년 시세·상세 분석</span>
          )}
        </span>
        {isSelected ? (
          <div className="flex items-center gap-1.5">
            <a
              href={c.naverSearchUrl}
              target="_blank"
              rel="noreferrer"
              onClick={(e) => e.stopPropagation()}
              className="px-2.5 py-1 rounded-lg bg-emerald-50 hover:bg-emerald-100 text-emerald-700 text-[11px] font-bold flex items-center gap-1 transition"
            >
              네이버 부동산 <ExternalLink className="w-3 h-3" />
            </a>
            <button
              type="button"
              onClick={(e) => {
                e.stopPropagation()
                onSelect()
              }}
              className="px-2 py-1 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-600 text-[11px] font-bold transition"
            >
              접기 ▴
            </button>
          </div>
        ) : (
          <span className="text-[11px] font-bold text-blue-600">
            상세 · 시세 차트 ▾
          </span>
        )}
      </div>
    </div>
  )
}
