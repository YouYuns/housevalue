import React, { useState } from 'react'
import { Database, X, Loader2, CheckCircle2, AlertCircle } from 'lucide-react'

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')

const PRESET_DISTRICTS = [
  { code: '11680', name: '서울 강남구' },
  { code: '11440', name: '서울 마포구' },
  { code: '11620', name: '서울 관악구' },
  { code: '11350', name: '서울 노원구' },
  { code: '41135', name: '성남 분당구' },
  { code: '41117', name: '수원 영통구' },
]

export default function SyncModal({ onClose, onSynced }) {
  const [sggCd, setSggCd] = useState('11680')
  const [dealYmd, setDealYmd] = useState('202610')
  const [loading, setLoading] = useState(false)
  const [logs, setLogs] = useState([])

  const addLog = (ok, text) => setLogs((prev) => [...prev, { ok, text }])

  const runFullSync = async () => {
    setLoading(true)
    setLogs([])
    try {
      const r1 = await fetch(`${API_BASE}/api/admin/sync/trades?sggCd=${sggCd}&dealYmd=${dealYmd}`, { method: 'POST' })
      if (!r1.ok) throw new Error(await r1.text())
      const d1 = await r1.json()
      addLog(true, `매매 실거래가 적재: 신규 ${d1.inserted}건 / 스킵 ${d1.skipped}건`)

      const r2 = await fetch(`${API_BASE}/api/admin/sync/rents?sggCd=${sggCd}&dealYmd=${dealYmd}`, { method: 'POST' })
      if (r2.ok) {
        const d2 = await r2.json()
        addLog(true, `전월세 실거래가 적재: 신규 ${d2.inserted}건 / 스킵 ${d2.skipped}건`)
      }

      const r3 = await fetch(`${API_BASE}/api/admin/sync/geocode?limit=50`, { method: 'POST' })
      if (r3.ok) {
        const d3 = await r3.json()
        addLog(true, `좌표 변환: ${d3.message} (${d3.inserted}건)`)
      }

      const r4 = await fetch(`${API_BASE}/api/admin/sync/scores`, { method: 'POST' })
      if (r4.ok) {
        const d4 = await r4.json()
        addLog(true, `5대 스코어 재계산 완료 (${d4.updatedRows}개 단지·평형)`)
      }

      onSynced()
    } catch (err) {
      addLog(false, `오류: ${err.message}`)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="fixed inset-0 z-[2000] bg-slate-950/80 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="bg-slate-900 border border-slate-700 rounded-2xl max-w-md w-full p-5 shadow-2xl">
        <div className="flex items-center justify-between mb-4">
          <div className="flex items-center gap-2 font-bold text-white">
            <Database className="w-5 h-5 text-emerald-400" />
            <span>공공 API → Supabase DB 동기화</span>
          </div>
          <button onClick={onClose} className="text-slate-400 hover:text-white">
            <X className="w-5 h-5" />
          </button>
        </div>

        <p className="text-xs text-slate-400 mb-4 leading-relaxed">
          국토부 실거래가 API를 호출해 Supabase PostgreSQL에 데이터를 적재하고 5대 가치 점수를 즉시 재계산합니다.
        </p>

        <div className="space-y-3 mb-4">
          <div>
            <label className="text-xs text-slate-300 block mb-1">시군구 선택 (LAWD_CD 5자리)</label>
            <div className="flex flex-wrap gap-1.5 mb-2">
              {PRESET_DISTRICTS.map((d) => (
                <button
                  key={d.code}
                  onClick={() => setSggCd(d.code)}
                  className={`px-2 py-1 rounded text-xs border ${
                    sggCd === d.code
                      ? 'bg-emerald-500/20 border-emerald-400 text-emerald-300'
                      : 'bg-slate-800 border-slate-700 text-slate-300'
                  }`}
                >
                  {d.name}
                </button>
              ))}
            </div>
            <input
              value={sggCd}
              onChange={(e) => setSggCd(e.target.value)}
              className="w-full bg-slate-800 border border-slate-700 rounded-lg px-3 py-1.5 text-sm text-white"
              placeholder="예: 11680"
            />
          </div>

          <div>
            <label className="text-xs text-slate-300 block mb-1">계약년월 (YYYYMM)</label>
            <input
              value={dealYmd}
              onChange={(e) => setDealYmd(e.target.value)}
              className="w-full bg-slate-800 border border-slate-700 rounded-lg px-3 py-1.5 text-sm text-white"
              placeholder="예: 202610"
            />
          </div>
        </div>

        <button
          disabled={loading}
          onClick={runFullSync}
          className="w-full py-2.5 rounded-xl bg-emerald-500 hover:bg-emerald-400 disabled:opacity-50 text-slate-950 font-bold text-sm flex items-center justify-center gap-2 transition"
        >
          {loading ? <Loader2 className="w-4 h-4 animate-spin" /> : <Database className="w-4 h-4" />}
          {loading ? '동기화 실행 중...' : '실거래가 수집 + 점수 재계산 실행'}
        </button>

        {logs.length > 0 && (
          <div className="mt-4 space-y-1.5 bg-slate-950 rounded-xl p-3 border border-slate-800 max-h-40 overflow-y-auto">
            {logs.map((l, idx) => (
              <div key={idx} className="flex items-start gap-2 text-xs">
                {l.ok ? (
                  <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0 mt-0.5" />
                ) : (
                  <AlertCircle className="w-4 h-4 text-rose-400 shrink-0 mt-0.5" />
                )}
                <span className={l.ok ? 'text-slate-200' : 'text-rose-300'}>{l.text}</span>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  )
}
