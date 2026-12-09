import { useEffect, useState, useCallback, useRef } from 'react'
import { api } from '../api/client'
import { AUTH_TOKEN_KEY } from '../utils/format'

export function useKakaoAuth({ form, setForm, assistantMsg, setAssistantMsg, setError }) {
  const [user, setUser] = useState(null)
  const [authLoading, setAuthLoading] = useState(false)
  const [saveStatus, setSaveStatus] = useState('idle') // 'idle' | 'saving' | 'saved'
  const skipNextSaveRef = useRef(false)

  const syncProfileToServer = useCallback(async (profileToSave, summaryText) => {
    const token = localStorage.getItem(AUTH_TOKEN_KEY)
    if (!token) return
    setSaveStatus('saving')
    try {
      await api.saveProfile(token, profileToSave, summaryText)
      setSaveStatus('saved')
    } catch {
      setSaveStatus('idle')
    }
  }, [])

  // 카카오 OAuth 콜백 처리 및 기존 세션 복원
  useEffect(() => {
    const params = new URLSearchParams(window.location.search)
    const code = params.get('code')

    async function initAuth() {
      if (code && window.location.pathname.includes('/auth/kakao/callback')) {
        setAuthLoading(true)
        try {
          const redirectUri = `${window.location.origin}/auth/kakao/callback`
          const data = await api.kakaoCallback(code, redirectUri)
          window.history.replaceState({}, '', '/')

          localStorage.setItem(AUTH_TOKEN_KEY, data.token)
          setUser(data.user)
          if (data.user?.profile) {
            skipNextSaveRef.current = true
            setForm((prev) => ({ ...prev, ...data.user.profile }))
            setAssistantMsg(`${data.user.nickname}님 반가워요! 저장해 둔 내 조건을 불러왔어요.`)
            setSaveStatus('saved')
          } else {
            await syncProfileToServer(form, assistantMsg)
            setAssistantMsg(`${data.user.nickname}님 환영해요! 현재 조건을 계정에 저장했어요.`)
          }
        } catch (e) {
          setError(e.message)
          window.history.replaceState({}, '', '/')
        } finally {
          setAuthLoading(false)
        }
        return
      }

      const token = localStorage.getItem(AUTH_TOKEN_KEY)
      if (!token) return
      try {
        const data = await api.getMe(token)
        setUser(data.user)
        if (data.user?.profile) {
          skipNextSaveRef.current = true
          setForm((prev) => ({ ...prev, ...data.user.profile }))
          setSaveStatus('saved')
        }
      } catch {
        localStorage.removeItem(AUTH_TOKEN_KEY)
      }
    }

    initAuth()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // 로그인 상태에서 조건 변경 시 DB 자동 저장 (800ms 디바운스)
  useEffect(() => {
    if (!user) return
    if (skipNextSaveRef.current) {
      skipNextSaveRef.current = false
      return
    }
    const timer = setTimeout(() => {
      syncProfileToServer(form, assistantMsg)
    }, 800)
    return () => clearTimeout(timer)
  }, [form, user, assistantMsg, syncProfileToServer])

  const login = async () => {
    setAuthLoading(true)
    setError(null)
    try {
      const data = await api.getKakaoConfig()
      if (!data.configured || !data.clientId) {
        throw new Error('서버에 KAKAO_REST_API_KEY가 아직 설정되지 않았습니다.')
      }
      const redirectUri = `${window.location.origin}/auth/kakao/callback`
      window.location.href =
        `https://kauth.kakao.com/oauth/authorize?client_id=${encodeURIComponent(data.clientId)}` +
        `&redirect_uri=${encodeURIComponent(redirectUri)}&response_type=code`
    } catch (e) {
      setError(e.message)
      setAuthLoading(false)
    }
  }

  const logout = () => {
    localStorage.removeItem(AUTH_TOKEN_KEY)
    setUser(null)
    setSaveStatus('idle')
  }

  return { user, authLoading, saveStatus, login, logout }
}
