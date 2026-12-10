import React, { useState } from 'react'
import { X, Star, Trash2, Scale, ExternalLink } from 'lucide-react'
import { formatMoney, formatArea, toWalkMin } from '../utils/format'

/**
 * 좌측 슬라이드 드로어 (열렸다 닫혔다 하는 메뉴):
 * - 탭 1: ⭐ 찜한 단지 목록 (클릭 시 지도로 이동)
 * - 탭 2: ⚖️ 찜한 단지 최대 3개 나란히 비교표
 */
export default function LeftDrawer({
  open,
  onClose,
  user,
  onLogin,
  bookmarks,
  onRemoveBookmark,
  onSelectBookmark,
  areaUnit = 'pyeong',
}) {
  const [tab, setTab] = useState('LIST') // 'LIST' | 'COMPARE'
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

      {/* 왼쪽에서 부드럽게 슬라이드되는 사이드 메뉴 */}
      <aside
        className={`fixed top-0 left-0 bottom-0 z-50 w-[330px] max-w-[88vw] bg-white shadow-2xl border-r border-slate-200 flex flex-col transform transition-transform duration-250 ease-out ${
          open ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {/* 상단 헤더 */}
        <div className="px-4 py-3.5 border-b border-slate-200 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Star className="w-4 h-4 text-amber-500 fill-amber-400" />
            <h2 className="font-extrabold text-sm text-slate-900">
              내 관심 단지 ({bookmarks.length})
            </h2>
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

        {/* 탭 전환: 찜 목록 / 나란히 비교 */}
        <div className="px-3 pt-3 pb-2 border-b border-slate-100">
          <div className="grid grid-cols-2 gap-1 bg-slate-100 p-1 rounded-xl text-xs font-bold">
            <button
              type="button"
              onClick={() => setTab('LIST')}
              className={`py-1.5 rounded-lg flex items-center justify-center gap-1 transition ${
                tab === 'LIST' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-600'
              }`}
            >
              <Star className="w-3.5 h-3.5" />
              <span>찜 목록 ({bookmarks.length})</span>
            </button>
            <button
              type="button"
              onClick={() => setTab('COMPARE')}
              className={`py-1.5 rounded-lg flex items-center justify-center gap-1 transition ${
                tab === 'COMPARE' ? 'bg-white text-blue-600 shadow-sm' : 'text-slate-600'
              }`}
            >
              <Scale className="w-3.5 h-3.5" />
              <span>나란히 비교 ({compareItems.length})</span>
            </button>
          </div>
        </div>

        {/* 본문 */}
        <div className="flex-1 overflow-y-auto p-3 space-y-2.5">
          {!user ? (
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
          ) : bookmarks.length === 0 ? (
            <div className="py-12 px-4 text-center space-y-2">
              <Star className="w-8 h-8 text-slate-200 mx-auto" />
              <div className="text-xs font-bold text-slate-600">아직 찜한 단지가 없어요</div>
              <p className="text-[11px] text-slate-400 leading-relaxed">
                추천 아파트 카드의 ☆ 버튼을 눌러 마음에 드는 단지를 담아 두면, 여기에서 한눈에 비교할 수 있어요!
              </p>
            </div>
          ) : tab === 'LIST' ? (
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
                          <div className="truncate max-w-[78px] mx-auto">{c.aptName}</div>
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
                      <td className="py-1.5 text-left text-slate-500 font-semibold">주차</td>
                      {compareItems.map((c) => (
                        <td key={c.complexId + '-' + c.areaType} className="py-1.5 text-slate-700">
                          {c.parkingPerHousehold ? `${c.parkingPerHousehold}대` : '-'}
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
      </aside>
    </>
  )
}
