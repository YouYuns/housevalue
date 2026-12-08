import React, { useEffect, useRef } from 'react'
import L from 'leaflet'

function formatEok(manwon) {
  if (!manwon) return '-'
  const eok = Math.floor(manwon / 10000)
  const rest = Math.round((manwon % 10000) / 1000)
  if (eok === 0) return `${manwon.toLocaleString()}만`
  return rest > 0 ? `${eok}.${rest}억` : `${eok}억`
}

export default function MapView({ complexes, selectedId, onSelect }) {
  const containerRef = useRef(null)
  const mapRef = useRef(null)
  const markersRef = useRef([])

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return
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
    return () => {
      map.remove()
      mapRef.current = null
    }
  }, [])

  useEffect(() => {
    const map = mapRef.current
    if (!map) return

    markersRef.current.forEach((m) => m.remove())
    markersRef.current = []

    const valid = (complexes || []).filter((c) => c.lat != null && c.lng != null)
    if (valid.length === 0) return

    const bounds = []
    valid.forEach((c) => {
      const isSelected = c.complexId === selectedId
      const isTop3 = c.rank <= 3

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

      const icon = L.divIcon({
        className: 'custom-price-pin',
        html: `
          <div style="transform: translate(-50%, -100%);" class="whitespace-nowrap cursor-pointer transition-all">
            <div class="flex items-center gap-1.5 px-2.5 py-1.5 rounded-full shadow-md border-2 text-xs font-bold ${styleClass}">
              <span class="px-1.5 py-0.5 rounded-full text-[10px] font-extrabold ${badgeClass}">${c.rank}위</span>
              <span>${c.aptName}</span>
              <span class="${isSelected ? 'text-blue-100' : 'text-blue-600'} font-extrabold">${formatEok(c.projectedPriceManwon || c.recentAvgPriceManwon)}</span>
            </div>
          </div>
        `,
        iconSize: [0, 0],
      })

      const marker = L.marker([c.lat, c.lng], { icon })
        .addTo(map)
        .on('click', () => onSelect(c.complexId))

      markersRef.current.push(marker)
      bounds.push([c.lat, c.lng])
    })

    if (bounds.length > 0 && !selectedId) {
      map.fitBounds(bounds, { padding: [48, 48], maxZoom: 13 })
    }
  }, [complexes, selectedId, onSelect])

  useEffect(() => {
    const map = mapRef.current
    if (!map || !selectedId) return
    const target = (complexes || []).find((c) => c.complexId === selectedId)
    if (target && target.lat != null && target.lng != null) {
      map.flyTo([target.lat, target.lng], 13, { duration: 0.6 })
    }
  }, [selectedId, complexes])

  return <div ref={containerRef} className="w-full h-full rounded-2xl overflow-hidden" />
}
