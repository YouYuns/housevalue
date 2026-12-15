import React, { useEffect, useRef, useState } from 'react'
import L from 'leaflet'
import { formatAreaShort } from '../utils/format'

const KAKAO_JS_KEY = (import.meta.env.VITE_KAKAO_JS_KEY || '').trim()

let kakaoLoadPromise = null

function loadKakaoSdk(appKey) {
  if (!appKey) return Promise.reject(new Error('Missing VITE_KAKAO_JS_KEY'))
  if (window.kakao && window.kakao.maps) {
    return new Promise((resolve) => window.kakao.maps.load(() => resolve(window.kakao.maps)))
  }
  if (kakaoLoadPromise) return kakaoLoadPromise

  kakaoLoadPromise = new Promise((resolve, reject) => {
    const script = document.createElement('script')
    script.src = `https://dapi.kakao.com/v2/maps/sdk.js?appkey=${encodeURIComponent(appKey)}&autoload=false`
    script.async = true
    script.onload = () => {
      if (window.kakao && window.kakao.maps) {
        window.kakao.maps.load(() => resolve(window.kakao.maps))
      } else {
        reject(new Error('Kakao Maps SDK loaded without kakao.maps'))
      }
    }
    script.onerror = () => reject(new Error('Failed to load Kakao Maps SDK'))
    document.head.appendChild(script)
  })
  return kakaoLoadPromise
}

function formatEok(manwon) {
  if (!manwon) return '-'
  if (manwon < 10000) return `${manwon.toLocaleString()}만`
  const roundedCheon = Math.round(manwon / 1000)
  const eok = Math.floor(roundedCheon / 10)
  const rest = roundedCheon % 10
  return rest > 0 ? `${eok}.${rest}억` : `${eok}억`
}

function escapeHtml(str) {
  return String(str || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

/**
 * 호갱노노 · 네이버부동산 스타일 2단 콤팩트 가격 핀
 * - 위: 순위 + 단지명 (말줄임)
 * - 아래: 굵은 가격 + 하단 말풍선 꼬리
 */
function buildPinHtml(c, isSelected, isTop3, areaBasis = 'supply', areaUnit = 'pyeong') {
  const name = escapeHtml(c.aptName)
  const priceText = formatEok(c.projectedPriceManwon || c.recentAvgPriceManwon)
  const areaShort = formatAreaShort(c.areaType, areaBasis, areaUnit)

  const headerBg = isSelected
    ? 'bg-blue-700 text-white'
    : isTop3
      ? 'bg-blue-600 text-white'
      : 'bg-slate-700 text-white'

  const bodyBg = isSelected
    ? 'bg-blue-600 text-white'
    : 'bg-white text-slate-900'

  const borderColor = isSelected
    ? 'border-blue-700 ring-4 ring-blue-500/30 scale-110'
    : isTop3
      ? 'border-blue-600 hover:scale-105'
      : 'border-slate-400 hover:scale-105'

  const tailColor = isSelected ? '#2563eb' : '#ffffff'
  const tailBorderColor = isSelected ? '#1d4ed8' : isTop3 ? '#2563eb' : '#94a3b8'

  const avmBadge =
    c.avmPredictedPriceManwon != null && c.avmPredictedPriceManwon > 0
      ? (c.avmUndervaluedPct ?? 0) >= 3
        ? `<div class="px-1.5 py-[1px] text-[9px] font-extrabold text-center ${
            isSelected ? 'bg-emerald-500 text-white' : 'bg-emerald-50 text-emerald-700 border-t border-emerald-100'
          }">AI ${c.avmUndervaluedPct.toFixed(1)}% 저평가</div>`
        : `<div class="px-1.5 py-[1px] text-[9px] font-bold text-center ${
            isSelected ? 'bg-blue-700/80 text-blue-100' : 'bg-slate-50 text-slate-500 border-t border-slate-100'
          }">AI 적정 ${formatEok(c.avmPredictedPriceManwon)}</div>`
      : ''

  return `
    <div class="group cursor-pointer select-none transition-transform duration-150 flex flex-col items-center">
      <div class="rounded-lg overflow-hidden shadow-lg border-[1.5px] ${borderColor} transition-transform">
        <div class="px-2 py-0.5 text-[10px] font-bold flex items-center gap-1 leading-tight ${headerBg}">
          <span class="opacity-90">${c.rank}위</span>
          <span class="max-w-[84px] truncate">${name}</span>
        </div>
        <div class="px-2 py-0.5 text-center text-[12px] font-black tracking-tight leading-snug ${bodyBg} flex items-center justify-center gap-1">
          <span>${priceText}</span>
          ${areaShort ? `<span class="text-[9px] font-bold opacity-75">${areaShort}</span>` : ''}
        </div>
        ${avmBadge}
      </div>
      <div style="width:0;height:0;border-left:5px solid transparent;border-right:5px solid transparent;border-top:6px solid ${tailBorderColor};margin-top:-1px;position:relative;">
        <div style="width:0;height:0;border-left:4px solid transparent;border-right:4px solid transparent;border-top:5px solid ${tailColor};position:absolute;top:-7px;left:-4px;"></div>
      </div>
    </div>
  `
}

export default function MapView({ complexes, selectedId, onSelect, areaBasis = 'supply', areaUnit = 'pyeong' }) {
  const containerRef = useRef(null)
  const engineRef = useRef(null) // 'kakao' | 'leaflet'
  const mapRef = useRef(null)
  const overlaysRef = useRef([])
  const userMarkerRef = useRef(null)
  const hasUserLocationRef = useRef(false)
  const prevSignatureRef = useRef('')
  const [mapReady, setMapReady] = useState(false)
  const [engine, setEngine] = useState(null)
  const [mapType, setMapType] = useState('ROADMAP') // 'ROADMAP' | 'HYBRID'
  const [locating, setLocating] = useState(false)

  const moveToUserLocation = () => {
    if (!navigator.geolocation || !mapRef.current) return
    setLocating(true)
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const { latitude: lat, longitude: lng } = pos.coords
        const map = mapRef.current
        if (!map) {
          setLocating(false)
          return
        }
        hasUserLocationRef.current = true
        const signature = withCoords.map((c) => c.pinKey).join(',')
    const listChanged = prevSignatureRef.current !== '' && prevSignatureRef.current !== signature
    prevSignatureRef.current = signature

    if (engineRef.current === 'kakao' && window.kakao?.maps) {
          const maps = window.kakao.maps
          const latLng = new maps.LatLng(lat, lng)
          map.setCenter(latLng)
          map.setLevel(5)
          if (userMarkerRef.current) userMarkerRef.current.setMap(null)
          const dot = document.createElement('div')
          dot.innerHTML =
            '<div style="width:16px;height:16px;border-radius:9999px;background:#2563eb;border:3px solid #ffffff;box-shadow:0 0 0 6px rgba(37,99,235,0.22);"></div>'
          userMarkerRef.current = new maps.CustomOverlay({
            position: latLng,
            content: dot,
            xAnchor: 0.5,
            yAnchor: 0.5,
            zIndex: 5,
          })
          userMarkerRef.current.setMap(map)
        } else if (engineRef.current === 'leaflet') {
          map.setView([lat, lng], 13)
          if (userMarkerRef.current) userMarkerRef.current.remove()
          userMarkerRef.current = L.circleMarker([lat, lng], {
            radius: 7,
            color: '#ffffff',
            weight: 3,
            fillColor: '#2563eb',
            fillOpacity: 1,
          }).addTo(map)
        }
        setLocating(false)
      },
      () => setLocating(false),
      { enableHighAccuracy: false, timeout: 6000, maximumAge: 60000 }
    )
  }

  // 1. 지도 초기화 (카카오맵 우선, 실패 시 Leaflet 폴백)
  useEffect(() => {
    let cancelled = false

    async function initMap() {
      if (!containerRef.current || mapRef.current) return

      if (KAKAO_JS_KEY) {
        try {
          const maps = await loadKakaoSdk(KAKAO_JS_KEY)
          if (cancelled || !containerRef.current) return

          const map = new maps.Map(containerRef.current, {
            center: new maps.LatLng(37.5172, 127.0473),
            level: 7,
          })
          map.addControl(new maps.ZoomControl(), maps.ControlPosition.BOTTOMRIGHT)

          mapRef.current = map
          engineRef.current = 'kakao'
          setEngine('kakao')
          setMapReady(true)
          return
        } catch (err) {
          console.warn('Kakao Map SDK unavailable, falling back to Leaflet:', err.message)
        }
      }

      if (cancelled || !containerRef.current) return
      const map = L.map(containerRef.current, {
        center: [37.5172, 127.0473],
        zoom: 11,
        zoomControl: false,
      })
      L.control.zoom({ position: 'bottomright' }).addTo(map)

      L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; OpenStreetMap',
        maxZoom: 19,
      }).addTo(map)

      mapRef.current = map
      engineRef.current = 'leaflet'
      setEngine('leaflet')
      setMapReady(true)
    }

    initMap()

    return () => {
      cancelled = true
      if (engineRef.current === 'leaflet' && mapRef.current) {
        mapRef.current.remove()
      }
      overlaysRef.current = []
      mapRef.current = null
      engineRef.current = null
    }
  }, [])

  // 1-b. 모바일 탭 전환/리사이즈 시 지도 타일 깨짐 방지
  useEffect(() => {
    if (!containerRef.current || !mapReady) return
    const ro = new ResizeObserver(() => {
      if (!mapRef.current) return
      if (engineRef.current === 'kakao') {
        mapRef.current.relayout()
      } else if (engineRef.current === 'leaflet') {
        mapRef.current.invalidateSize()
      }
    })
    ro.observe(containerRef.current)
    return () => ro.disconnect()
  }, [mapReady])

  // 1-c. 최초 로딩 시 내 현재 위치로 지도 중심 이동
  useEffect(() => {
    if (!mapReady) return
    moveToUserLocation()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [mapReady])

  // 2. 카카오맵 일반지도 / 스카이뷰 전환
  useEffect(() => {
    if (engineRef.current !== 'kakao' || !mapRef.current || !window.kakao?.maps) return
    const maps = window.kakao.maps
    mapRef.current.setMapTypeId(
      mapType === 'HYBRID' ? maps.MapTypeId.HYBRID : maps.MapTypeId.ROADMAP
    )
  }, [mapType, mapReady])

  // 3. 단지 핀 렌더링
  useEffect(() => {
    const map = mapRef.current
    if (!map || !mapReady) return

    const valid = (complexes || []).filter((c) => c.lat != null && c.lng != null)

    // 같은 단지의 여러 평형(예: 1위 20평, 2위 18평)이 겹치지 않도록 미세 오프셋 계산
    const dupCountMap = new Map()
    const withCoords = valid.map((c) => {
      const idx = dupCountMap.get(c.complexId) || 0
      dupCountMap.set(c.complexId, idx + 1)
      const lngOffset = idx === 0 ? 0 : (idx % 2 === 1 ? 1 : -1) * Math.ceil(idx / 2) * 0.00038
      const latOffset = idx === 0 ? 0 : (idx % 2 === 1 ? 0.00014 : -0.00014)
      return {
        ...c,
        pinKey: `${c.complexId}-${c.areaType}`,
        pinLat: c.lat + latOffset,
        pinLng: c.lng + lngOffset,
      }
    })

    const signature = withCoords.map((c) => c.pinKey).join(',')
    const listChanged = prevSignatureRef.current !== '' && prevSignatureRef.current !== signature
    prevSignatureRef.current = signature

    if (engineRef.current === 'kakao' && window.kakao?.maps) {
      const maps = window.kakao.maps
      overlaysRef.current.forEach((ov) => ov.setMap(null))
      overlaysRef.current = []

      if (withCoords.length === 0) return

      const bounds = new maps.LatLngBounds()
      withCoords.forEach((c) => {
        const isSelected = c.pinKey === selectedId
        const isTop3 = c.rank <= 3
        const pos = new maps.LatLng(c.pinLat, c.pinLng)
        const baseZ = isSelected ? 200 : isTop3 ? 40 - c.rank : 20 - c.rank

        const wrapper = document.createElement('div')
        wrapper.innerHTML = buildPinHtml(c, isSelected, isTop3, areaBasis, areaUnit)

        const overlay = new maps.CustomOverlay({
          position: pos,
          content: wrapper,
          xAnchor: 0.5,
          yAnchor: 1.05,
          zIndex: baseZ,
        })

        wrapper.addEventListener('mouseenter', () => overlay.setZIndex(500))
        wrapper.addEventListener('mouseleave', () => overlay.setZIndex(baseZ))
        wrapper.addEventListener('click', (e) => {
          e.stopPropagation()
          onSelect(c.pinKey)
        })

        overlay.setMap(map)
        overlaysRef.current.push(overlay)
        bounds.extend(pos)
      })

      if (listChanged || (!selectedId && !hasUserLocationRef.current)) {
        map.setBounds(bounds, 56, 56, 56, 56)
      }
      return
    }

    // Leaflet 폴백 렌더링
    if (engineRef.current === 'leaflet') {
      overlaysRef.current.forEach((m) => m.remove())
      overlaysRef.current = []

      if (withCoords.length === 0) return

      const bounds = []
      withCoords.forEach((c) => {
        const isSelected = c.pinKey === selectedId
        const isTop3 = c.rank <= 3

        const icon = L.divIcon({
          className: 'custom-price-pin',
          html: `<div style="transform: translate(-50%, -100%); width: max-content;">${buildPinHtml(c, isSelected, isTop3, areaBasis, areaUnit)}</div>`,
          iconSize: [0, 0],
        })

        const marker = L.marker([c.pinLat, c.pinLng], {
          icon,
          zIndexOffset: isSelected ? 1000 : isTop3 ? 200 - c.rank * 10 : 50 - c.rank,
        })
          .addTo(map)
          .on('click', () => onSelect(c.pinKey))

        overlaysRef.current.push(marker)
        bounds.push([c.pinLat, c.pinLng])
      })

      if (bounds.length > 0 && (listChanged || (!selectedId && !hasUserLocationRef.current))) {
        map.fitBounds(bounds, { padding: [56, 56], maxZoom: 13 })
      }
    }
  }, [complexes, selectedId, onSelect, mapReady, areaBasis, areaUnit])

  // 4. 선택된 단지로 이동
  useEffect(() => {
    const map = mapRef.current
    if (!map || !mapReady || !selectedId) return
    const target = (complexes || []).find((c) => `${c.complexId}-${c.areaType}` === selectedId)
    if (!target || target.lat == null || target.lng == null) return

    if (engineRef.current === 'kakao' && window.kakao?.maps) {
      const pos = new window.kakao.maps.LatLng(target.lat, target.lng)
      if (map.getLevel() > 5) {
        map.setLevel(4, { animate: true })
      }
      map.panTo(pos)
    } else if (engineRef.current === 'leaflet') {
      map.flyTo([target.lat, target.lng], 14, { duration: 0.5 })
    }
  }, [selectedId, complexes, mapReady])

  const fitAllComplexes = () => {
    const map = mapRef.current
    const valid = (complexes || []).filter((c) => c.lat != null && c.lng != null)
    if (!map || valid.length === 0) return

    if (engineRef.current === 'kakao' && window.kakao?.maps) {
      const bounds = new window.kakao.maps.LatLngBounds()
      valid.forEach((c) => bounds.extend(new window.kakao.maps.LatLng(c.lat, c.lng)))
      map.setBounds(bounds, 56, 56, 56, 56)
    } else if (engineRef.current === 'leaflet') {
      map.fitBounds(valid.map((c) => [c.lat, c.lng]), { padding: [56, 56], maxZoom: 13 })
    }
  }

  const validCount = (complexes || []).filter((c) => c.lat != null && c.lng != null).length

  return (
    <div className="relative w-full h-full rounded-2xl overflow-hidden bg-slate-100">
      <div ref={containerRef} className="w-full h-full" />

      {/* 좌측 상단 단지 수 배지 */}
      {validCount > 0 && (
        <div className="absolute top-3 left-3 z-20 px-2.5 py-1 rounded-xl bg-white/95 backdrop-blur border border-slate-200 shadow-sm text-[11px] font-bold text-slate-700">
          지도 표시 <span className="text-blue-600">{validCount}</span>개 단지
        </div>
      )}

      {/* 좌측 하단 내 위치 / 추천 전체 보기 버튼 */}
      <div className="absolute bottom-3 left-3 z-20 flex items-center gap-1.5">
        <button
          type="button"
          onClick={moveToUserLocation}
          title="내 현재 위치로 이동"
          className="px-2.5 py-1.5 rounded-xl bg-white/95 backdrop-blur border border-slate-200 shadow-md text-[11px] font-bold text-slate-700 hover:bg-blue-50 hover:text-blue-600 flex items-center gap-1 transition"
        >
          <span>{locating ? '위치 찾는 중...' : '📍 내 위치'}</span>
        </button>
        {validCount > 0 && (
          <button
            type="button"
            onClick={fitAllComplexes}
            title="추천 단지 전체 보기"
            className="px-2.5 py-1.5 rounded-xl bg-white/95 backdrop-blur border border-slate-200 shadow-md text-[11px] font-bold text-slate-700 hover:bg-blue-50 hover:text-blue-600 flex items-center gap-1 transition"
          >
            <span>🗺️ 추천 전체</span>
          </button>
        )}
      </div>

      {/* 우측 상단 카카오맵 일반/스카이뷰 전환 */}
      {engine === 'kakao' && (
        <div className="absolute top-3 right-3 z-20 flex bg-white/95 backdrop-blur rounded-xl shadow-md border border-slate-200 p-0.5 text-[11px] font-bold">
          <button
            type="button"
            onClick={() => setMapType('ROADMAP')}
            className={`px-2.5 py-1 rounded-lg transition-colors ${
              mapType === 'ROADMAP'
                ? 'bg-blue-600 text-white'
                : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            일반지도
          </button>
          <button
            type="button"
            onClick={() => setMapType('HYBRID')}
            className={`px-2.5 py-1 rounded-lg transition-colors ${
              mapType === 'HYBRID'
                ? 'bg-blue-600 text-white'
                : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            스카이뷰
          </button>
        </div>
      )}
    </div>
  )
}
