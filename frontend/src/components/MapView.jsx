import React, { useEffect, useRef, useState } from 'react'
import L from 'leaflet'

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
  const eok = Math.floor(manwon / 10000)
  const rest = Math.round((manwon % 10000) / 1000)
  if (eok === 0) return `${manwon.toLocaleString()}만`
  return rest > 0 ? `${eok}.${rest}억` : `${eok}억`
}

function buildPinHtml(c, isSelected, isTop3) {
  const styleClass = isSelected
    ? 'bg-blue-600 text-white border-blue-700 ring-4 ring-blue-500/30 scale-110'
    : isTop3
      ? 'bg-white text-slate-900 border-blue-500 hover:bg-blue-50'
      : 'bg-white text-slate-800 border-slate-300 hover:bg-slate-50'

  const badgeClass = isSelected
    ? 'bg-white text-blue-600'
    : isTop3
      ? 'bg-blue-600 text-white'
      : 'bg-slate-200 text-slate-700'

  const priceText = formatEok(c.projectedPriceManwon || c.recentAvgPriceManwon)
  const priceClass = isSelected ? 'text-blue-100' : 'text-blue-600'

  return `
    <div class="whitespace-nowrap cursor-pointer transition-transform duration-150 select-none">
      <div class="flex items-center gap-1.5 px-2.5 py-1.5 rounded-full shadow-md border-2 text-xs font-bold ${styleClass}">
        <span class="px-1.5 py-0.5 rounded-full text-[10px] font-extrabold ${badgeClass}">${c.rank}위</span>
        <span>${c.aptName}</span>
        <span class="${priceClass} font-extrabold">${priceText}</span>
      </div>
    </div>
  `
}

export default function MapView({ complexes, selectedId, onSelect }) {
  const containerRef = useRef(null)
  const engineRef = useRef(null) // 'kakao' | 'leaflet'
  const mapRef = useRef(null)
  const overlaysRef = useRef([])
  const [mapReady, setMapReady] = useState(false)
  const [engine, setEngine] = useState(null)
  const [mapType, setMapType] = useState('ROADMAP') // 'ROADMAP' | 'HYBRID'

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
        zoomControl: true,
      })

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

    if (engineRef.current === 'kakao' && window.kakao?.maps) {
      const maps = window.kakao.maps
      overlaysRef.current.forEach((ov) => ov.setMap(null))
      overlaysRef.current = []

      if (valid.length === 0) return

      const bounds = new maps.LatLngBounds()
      valid.forEach((c) => {
        const isSelected = c.complexId === selectedId
        const isTop3 = c.rank <= 3
        const pos = new maps.LatLng(c.lat, c.lng)

        const wrapper = document.createElement('div')
        wrapper.innerHTML = buildPinHtml(c, isSelected, isTop3)
        wrapper.addEventListener('click', (e) => {
          e.stopPropagation()
          onSelect(c.complexId)
        })

        const overlay = new maps.CustomOverlay({
          position: pos,
          content: wrapper,
          xAnchor: 0.5,
          yAnchor: 1.15,
          zIndex: isSelected ? 100 : isTop3 ? 20 : 10,
        })
        overlay.setMap(map)
        overlaysRef.current.push(overlay)
        bounds.extend(pos)
      })

      if (!selectedId) {
        map.setBounds(bounds, 48, 48, 48, 48)
      }
      return
    }

    // Leaflet 폴백 렌더링
    if (engineRef.current === 'leaflet') {
      overlaysRef.current.forEach((m) => m.remove())
      overlaysRef.current = []

      if (valid.length === 0) return

      const bounds = []
      valid.forEach((c) => {
        const isSelected = c.complexId === selectedId
        const isTop3 = c.rank <= 3

        const icon = L.divIcon({
          className: 'custom-price-pin',
          html: `<div style="transform: translate(-50%, -100%);">${buildPinHtml(c, isSelected, isTop3)}</div>`,
          iconSize: [0, 0],
        })

        const marker = L.marker([c.lat, c.lng], { icon })
          .addTo(map)
          .on('click', () => onSelect(c.complexId))

        overlaysRef.current.push(marker)
        bounds.push([c.lat, c.lng])
      })

      if (bounds.length > 0 && !selectedId) {
        map.fitBounds(bounds, { padding: [48, 48], maxZoom: 13 })
      }
    }
  }, [complexes, selectedId, onSelect, mapReady])

  // 4. 선택된 단지로 이동
  useEffect(() => {
    const map = mapRef.current
    if (!map || !mapReady || !selectedId) return
    const target = (complexes || []).find((c) => c.complexId === selectedId)
    if (!target || target.lat == null || target.lng == null) return

    if (engineRef.current === 'kakao' && window.kakao?.maps) {
      const pos = new window.kakao.maps.LatLng(target.lat, target.lng)
      if (map.getLevel() > 5) {
        map.setLevel(4, { animate: true })
      }
      map.panTo(pos)
    } else if (engineRef.current === 'leaflet') {
      map.flyTo([target.lat, target.lng], 13, { duration: 0.6 })
    }
  }, [selectedId, complexes, mapReady])

  return (
    <div className="relative w-full h-full rounded-2xl overflow-hidden">
      <div ref={containerRef} className="w-full h-full" />
      {engine === 'kakao' && (
        <div className="absolute top-3 right-3 z-20 flex bg-white/95 backdrop-blur rounded-xl shadow-md border border-slate-200 p-1 text-xs font-bold">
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
