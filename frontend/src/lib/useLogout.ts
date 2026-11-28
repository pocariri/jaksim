// 로그아웃. 폰 머리말(AppHeader)과 PC 사이드바(Sidebar)가 함께 쓴다.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { logout } from '../api/auth'

export function useLogout() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()

  return useMutation({
    mutationFn: logout,
    // 성공(204)이든 이미 로그아웃된 401이든, 서버에 닿지 못했든 이 기기에서는 로그아웃한 것으로 보고
    // 저장해 둔 데이터를 모두 지운 뒤 로그인 화면으로 보낸다.
    onSettled: () => {
      queryClient.clear()
      navigate('/login', { replace: true })
    },
  })
}
