import React, { useState } from 'react'
import { formatMoney } from '../utils/format'

/**
 * 단지·평형별 최근 5년 실거래가 추이 경량 SVG 차트 + 최근 실거래 내역
 */
export default function TradeHistoryChart({ data }) {
  const [hoverIdx, setHoverIdx] = useState(null)

  if (!data || !data.available || !data.monthly?.length) {
    return null
  }

  const points = data.monthly.map((m) => ({
    ym: m.ym,
    price: Number(m.avg_price || 0),
    count: Number(m.deal_count || 1),
  }))

  const prices = points.map((p) => p.price)
  const minP = Math.min(...prices)
  const maxP = Math.max(...prices)
  const range = Math.max(1000, maxP - minP)
  const padMin = minP - range * 0.12
  const padMax = maxP + range * 0.12
  const span = padMax - padMin

  const W = 320
  const H = 96
  const padX = 8
  const padY = 10

  const coords = points.map((p, i) => {
    const x =
      points.length === 1
        ? W / 2
        : padX + (i / (points.length - 1)) * (W - padX * 2)
    const y = padY + (1 - (p.price - padMin) / span) * (H - padY * 2)
    return { ...p, x, y }
  })

  const linePath = coords
    .map((pt, i) => `${i === 0 ? 'M' : 'L'} ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`)
    .join(' ')

  const areaPath =
    coords.length > 1
      ? `${linePath} L ${coords[coords.length - 1].x.toFixed(1)} ${H} L ${coords[0].x.toFixed(1)} ${H} Z`
      : ''

  const activePt = hoverIdx != null ? coords[hoverIdx] : coords[coords.length - 1]
  const firstYm = points[0]?.ym
  const lastYm = points[points.length - 1]?.ym
  const totalDeals = points.reduce((acc, p) => acc + p.count, 0)

  if (points.length === 1) {
    return (
      <div
        className="mb-2 px-3 py-2 rounded-xl bg-slate-50 border border-slate-200/80 text-[11px] space-y-1"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between">
          <span className="font-extrabold text-slate-700">최근 실거래 이력 (최근 1~5년 · {totalDeals}건)</span>
          <span className="font-bold text-blue-600">
            {lastYm} · {formatMoney(points[0].price)}
          </span>
        </div>
        <p className="text-[10px] text-slate-400">
          해당 평형은 최근 수집 기간 내 1개 월({lastYm}) 거래만 확인되어 2개월 이상 거래 누적 시 추이 그래프가 표시됩니다.
        </p>
      </div>
    )
  }

  return (
    <div
      className="mb-2 px-3 py-2.5 rounded-xl bg-white border border-slate-200/90 space-y-2"
      onClick={(e) => e.stopPropagation()}
    >
      <div className="flex items-center justify-between text-[11px]">
        <span className="font-extrabold text-slate-800">
          실거래가 추이 ({firstYm} ~ {lastYm} · {totalDeals}건)
        </span>
        <span className="font-bold text-blue-600">
          {activePt?.ym} · {formatMoney(activePt?.price)}
        </span>
      </div>

      <div className="relative">
        <svg viewBox={`0 0 ${W} ${H}`} className="w-full h-24 overflow-visible">
          <defs>
            <linearGradient id="zippinPriceGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="#2563eb" stopOpacity="0.22" />
              <stop offset="100%" stopColor="#2563eb" stopOpacity="0.01" />
            </linearGradient>
          </defs>

          {/* 최고/최저 기준선 */}
          <line x1={padX} y1={padY} x2={W - padX} y2={padY} stroke="#e2e8f0" strokeDasharray="3 3" />
          <line x1={padX} y1={H - padY} x2={W - padX} y2={H - padY} stroke="#e2e8f0" strokeDasharray="3 3" />

          {areaPath && <path d={areaPath} fill="url(#zippinPriceGrad)" />}
          {coords.length > 1 && (
            <path d={linePath} fill="none" stroke="#2563eb" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
          )}

          {coords.map((pt, idx) => (
            <g key={pt.ym}>
              <circle
                cx={pt.x}
                cy={pt.y}
                r={hoverIdx === idx || (hoverIdx == null && idx === coords.length - 1) ? 3.8 : 2}
                fill={hoverIdx === idx ? '#1d4ed8' : '#2563eb'}
                stroke="#ffffff"
                strokeWidth="1.2"
              />
              <circle
                cx={pt.x}
                cy={pt.y}
                r={10}
                fill="transparent"
                className="cursor-pointer"
                onMouseEnter={() => setHoverIdx(idx)}
                onMouseLeave={() => setHoverIdx(null)}
              />
            </g>
          ))}
        </svg>

        <div className="flex items-center justify-between text-[9px] text-slate-400 font-medium mt-0.5">
          <span>{firstYm}</span>
          <span>최저 {formatMoney(minP)} ~ 최고 {formatMoney(maxP)}</span>
          <span>{lastYm}</span>
        </div>
      </div>

      {data.recentDeals?.length > 0 && (
        <div className="pt-1.5 border-t border-slate-100 space-y-1">
          <div className="text-[10px] font-bold text-slate-500">최근 실거래 내역</div>
          {data.recentDeals.slice(0, 3).map((d, idx) => (
            <div key={idx} className="flex items-center justify-between text-[10px] text-slate-600">
              <span>
                {d.deal_date} · {d.floor ? `${d.floor}층` : '-'} · {d.exclu_use_ar}㎡
              </span>
              <strong className="text-slate-900">{formatMoney(Number(d.deal_amount))}</strong>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
