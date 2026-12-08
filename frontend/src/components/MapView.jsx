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

    L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png', {
      attribution: '&copy; OpenStreetMap &copy; CARTO',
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
      const badgeColor =
        c.rank <= 3
          ? 'bg-emerald-500 text-slate-950 border-emerald-200'
          : 'bg-sky-500 text-slate-950 border-sky-200'

      const icon = L.divIcon({
        className: 'custom-price-pin',
        html: `
          <div style="transform: translate(-50%, -100%);" class="whitespace-nowrap cursor-pointer transition-all ${
            isSelected ? 'scale-110 z-50' : 'hover:scale-105'
          }">
            <div class="flex items-center gap-1.5 px-2.5 py-1 rounded-full shadow-lg border-2 text-xs font-bold ${
              isSelected
                ? 'bg-amber-400 text-slate-950 border-white ring-4 ring-amber-400/40'
                : badgeColor
            }">
              <span class="px-1.5 py-0.5 rounded-full bg-slate-950/20 text-[10px]">#${c.rank}</span>
              <span>${c.aptName}</span>
              <span class="opacity-90">${formatEok(c.projectedPriceManwon || c.recentAvgPriceManwon)}</span>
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

  return <div ref={containerRef} className="w-full h-full rounded-xl overflow-hidden" />
}
