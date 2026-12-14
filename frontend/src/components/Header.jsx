import React from 'react'
import { LogOut, CheckCircle2, Menu, Users } from 'lucide-react'

export default function Header({
  user,
  authLoading,
  saveStatus,
  onLogin,
  onLogout,
  onOpenDrawer,
  bookmarkCount = 0,
  visitStats = null,
}) {
  return (
    <header className="bg-white border-b border-slate-200/80 sticky top-0 z-30">
      <div className="max-w-[1440px] mx-auto px-3 sm:px-4 h-13 py-2 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 min-w-0">
          <button
            type="button"
            onClick={onOpenDrawer}
            title="찜한 단지 · 비교 메뉴 열기"
            className="relative p-1.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-slate-700 transition shrink-0"
          >
            <Menu className="w-4 h-4" />
            {bookmarkCount > 0 && (
              <span className="absolute -top-1.5 -right-1.5 min-w-[16px] h-4 px-1 rounded-full bg-amber-500 text-white text-[9px] font-black flex items-center justify-center shadow-sm">
                {bookmarkCount}
              </span>
            )}
          </button>
          <img
            src="/favicon.svg"
            alt="ZIPPIN"
            className="w-7 h-7 sm:w-8 sm:h-8 rounded-xl shadow-sm shrink-0"
          />
          <div className="flex items-baseline gap-1.5 truncate">
            <span className="font-black text-base tracking-tight text-slate-900">집핀</span>
            <span className="text-[10px] font-extrabold tracking-widest text-blue-600">ZIPPIN</span>
          </div>
        </div>

        <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
          {visitStats && (
            <div
              title={`오늘 방문자 ${visitStats.todayCount.toLocaleString()}명 · 누적 방문자 ${visitStats.totalCount.toLocaleString()}명`}
              className="flex items-center gap-1.5 px-2.5 py-1 rounded-xl bg-slate-50 border border-slate-200/80 text-[11px] font-semibold text-slate-600"
            >
              <Users className="w-3.5 h-3.5 text-blue-500 shrink-0" />
              <span>
                오늘 <b className="text-slate-900">{visitStats.todayCount.toLocaleString()}</b>
              </span>
              <span className="text-slate-300">·</span>
              <span className="hidden xs:inline sm:inline">
                누적 <b className="text-slate-900">{visitStats.totalCount.toLocaleString()}</b>
              </span>
            </div>
          )}
          {user ? (
            <div className="flex items-center gap-1.5 pl-1.5 pr-1.5 py-1 rounded-xl bg-slate-50 border border-slate-200">
              {user.profileImageUrl ? (
                <img
                  src={user.profileImageUrl}
                  alt={user.nickname}
                  className="w-6 h-6 rounded-full object-cover"
                />
              ) : (
                <div className="w-6 h-6 rounded-full bg-[#FEE500] text-[#191919] text-[11px] font-black flex items-center justify-center">
                  {user.nickname?.slice(0, 1)}
                </div>
              )}
              <span className="text-xs font-bold text-slate-800 max-w-[64px] sm:max-w-[90px] truncate">
                {user.nickname}
              </span>
              {saveStatus === 'saved' && (
                <span className="hidden sm:inline-flex items-center gap-0.5 text-[10px] font-semibold text-emerald-600 bg-emerald-50 px-1.5 py-0.5 rounded-md">
                  <CheckCircle2 className="w-3 h-3" />
                  저장됨
                </span>
              )}
              <button
                type="button"
                onClick={onLogout}
                title="로그아웃"
                className="p-1 rounded-lg text-slate-400 hover:text-slate-700 transition"
              >
                <LogOut className="w-3.5 h-3.5" />
              </button>
            </div>
          ) : (
            <button
              type="button"
              onClick={onLogin}
              disabled={authLoading}
              className="px-2.5 sm:px-3 py-1.5 rounded-xl text-xs font-extrabold bg-[#FEE500] hover:bg-[#F5DC00] disabled:opacity-60 text-[#191919] flex items-center gap-1 shadow-sm transition"
            >
              <svg className="w-3.5 h-3.5 shrink-0" viewBox="0 0 24 24" fill="currentColor">
                <path d="M12 3C6.48 3 2 6.58 2 11c0 2.83 1.87 5.32 4.68 6.72-.2.74-.73 2.68-.84 3.1-.13.52.19.51.4.37.17-.11 2.62-1.78 3.68-2.5.68.1 1.37.15 2.08.15 5.52 0 10-3.58 10-8s-4.48-8-10-8z" />
              </svg>
              <span>{authLoading ? '로그인...' : '로그인'}</span>
            </button>
          )}
        </div>
      </div>
    </header>
  )
}
