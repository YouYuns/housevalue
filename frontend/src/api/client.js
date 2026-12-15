export const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')

async function requestJson(path, options = {}) {
  const res = await fetch(`${API_BASE}${path}`, options)
  const data = await res.json().catch(() => null)
  if (!res.ok) {
    const msg = data?.error || data?.message || `서버 응답 오류 (${res.status})`
    throw new Error(msg)
  }
  return data
}

export const api = {
  simulate(payload, signal) {
    return requestJson('/api/simulate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      signal,
    })
  },

  chatSimulate(message, currentForm) {
    return requestJson('/api/chat-simulate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ message, currentForm }),
    })
  },

  getSyncStatus() {
    return requestJson('/api/admin/sync/status')
  },

  triggerAutoSync(months = 2) {
    return requestJson(`/api/admin/sync/auto-now?months=${months}`, { method: 'POST' })
  },

  getPublicPrice(complexId, areaType = 84) {
    return requestJson(`/api/complexes/${complexId}/public-price?areaType=${areaType}`)
  },

  getNearbyInfra(complexId, lat, lng) {
    return requestJson(`/api/complexes/${complexId}/infra?lat=${lat}&lng=${lng}`)
  },

  getNewsCatalyst(complexId, umdNm, aptName) {
    const q = `umdNm=${encodeURIComponent(umdNm || '')}&aptName=${encodeURIComponent(aptName || '')}`
    return requestJson(`/api/complexes/${complexId}/news-catalyst?${q}`)
  },

  getTradeHistory(complexId, areaType) {
    return requestJson(`/api/complexes/${complexId}/trade-history?areaType=${areaType}`)
  },

  getKakaoConfig() {
    return requestJson('/api/auth/kakao/config')
  },

  kakaoCallback(code, redirectUri) {
    return requestJson('/api/auth/kakao/callback', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ code, redirectUri }),
    })
  },

  getMe(token) {
    return requestJson('/api/auth/me', {
      headers: { Authorization: `Bearer ${token}` },
    })
  },

  saveProfile(token, profile, lastChatSummary) {
    return requestJson('/api/auth/profile', {
      method: 'PUT',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({ profile, lastChatSummary }),
    })
  },

  getBookmarks(token) {
    return requestJson('/api/bookmarks', {
      headers: { Authorization: `Bearer ${token}` },
    })
  },

  saveBookmark(token, complex) {
    return requestJson('/api/bookmarks', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify(complex),
    })
  },

  deleteBookmark(token, complexId, areaType) {
    return requestJson(`/api/bookmarks/${complexId}/${areaType}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${token}` },
    })
  },

  recordVisit() {
    return requestJson('/api/stats/visit', { method: 'POST' })
  },

  getVisitStats() {
    return requestJson('/api/stats/visit')
  },

  searchComplexes(q) {
    return requestJson(`/api/complexes/search?q=${encodeURIComponent(q)}`)
  },
}
