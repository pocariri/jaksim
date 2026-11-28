// /login 로그인 (Figma 폰 9:3, 폰 오류 9:33, PC 9:66)
// - 서버 오류(틀린 비밀번호 등)는 응답의 message를 카드 제목 아래 Alert로 그대로 보여 준다.
// - 성공하면 원래 가려던 주소(location.state.from)로, 없으면 /groups로 간다.
// - 이미 로그인했으면 /groups로 보낸다.
import { useMutation } from '@tanstack/react-query'
import { useRef, useState, type FormEvent } from 'react'
import { Navigate, useLocation } from 'react-router'
import { login } from '../api/auth'
import { Alert } from '../components/Alert'
import { AuthChecking, AuthScreen } from '../components/AuthScreen'
import { Button } from '../components/Button'
import { Input } from '../components/Input'
import { redirectTarget, useMeQuery, useSetLoggedIn } from '../lib/authRedirect'

interface FieldErrors {
  loginId?: string
  password?: string
}

export default function LoginPage() {
  const location = useLocation()
  const me = useMeQuery()
  const setLoggedIn = useSetLoggedIn()

  const [loginId, setLoginId] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<FieldErrors>({})
  const loginIdRef = useRef<HTMLInputElement>(null)
  const passwordRef = useRef<HTMLInputElement>(null)

  const mutation = useMutation({ mutationFn: login, onSuccess: setLoggedIn })

  if (me.data) return <Navigate to={redirectTarget(location.state)} replace />
  if (me.isPending) return <AuthChecking />

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (mutation.isPending) return
    const next: FieldErrors = {}
    if (loginId.trim() === '') next.loginId = '아이디를 입력해 주세요.'
    if (password === '') next.password = '비밀번호를 입력해 주세요.'
    setErrors(next)
    if (next.loginId) return loginIdRef.current?.focus()
    if (next.password) return passwordRef.current?.focus()
    mutation.mutate({ loginId, password })
  }

  return (
    <AuthScreen
      title="로그인"
      onSubmit={handleSubmit}
      switchText="아직 계정이 없나요?"
      switchLabel="가입하기"
      switchTo="/signup"
      switchState={location.state}
    >
      {mutation.isError && (
        // 같은 오류가 다시 나도 화면 낭독기가 다시 읽도록 보낼 때마다 새로 그린다.
        <Alert key={mutation.submittedAt}>{mutation.error.message}</Alert>
      )}
      <Input
        ref={loginIdRef}
        label="아이디"
        name="loginId"
        value={loginId}
        onValueChange={(value) => {
          setLoginId(value)
          setErrors((prev) => ({ ...prev, loginId: undefined }))
        }}
        error={errors.loginId}
        placeholder="아이디를 입력해 주세요"
        autoComplete="username"
        autoCapitalize="none"
        autoCorrect="off"
        spellCheck={false}
      />
      <Input
        ref={passwordRef}
        type="password"
        label="비밀번호"
        name="password"
        value={password}
        onValueChange={(value) => {
          setPassword(value)
          setErrors((prev) => ({ ...prev, password: undefined }))
        }}
        error={errors.password}
        placeholder="비밀번호를 입력해 주세요"
        autoComplete="current-password"
      />
      <Button type="submit" className="w-full" loading={mutation.isPending}>
        로그인
      </Button>
    </AuthScreen>
  )
}
