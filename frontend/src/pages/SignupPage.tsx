// /signup 가입 (Figma 폰 9:95, 폰 오류 9:129, PC 9:166)
// - 입력 규칙(contracts/api.md, data-model.md): 아이디 영문 소문자·숫자 4~20자, 비밀번호 8~64자, 표시 이름 1~12자.
//   화면에서 먼저 확인하고, 문장은 서버의 오류 문장과 같게 둔다.
// - 이미 쓰이는 아이디(409 LOGIN_ID_TAKEN)는 아이디 칸의 오류로, 그 밖의 서버 오류는 카드 위 Alert로 서버 message를 그대로 보여 준다.
// - 가입하면 바로 로그인 상태가 되므로(201 Me) 내 정보를 넣고 원래 가려던 주소나 /groups로 간다.
import { useMutation } from '@tanstack/react-query'
import { useRef, useState, type FormEvent } from 'react'
import { Navigate, useLocation } from 'react-router'
import { signup } from '../api/auth'
import { ApiError } from '../api/client'
import { Alert } from '../components/Alert'
import { AuthChecking, AuthScreen } from '../components/AuthScreen'
import { Button } from '../components/Button'
import { Input } from '../components/Input'
import { redirectTarget, useMeQuery, useSetLoggedIn } from '../lib/authRedirect'

type Field = 'loginId' | 'password' | 'displayName'
type FieldErrors = Partial<Record<Field, string>>

const LOGIN_ID_PATTERN = /^[a-z0-9]{4,20}$/

function validate(loginId: string, password: string, displayName: string): FieldErrors {
  const errors: FieldErrors = {}
  if (loginId === '') errors.loginId = '아이디를 입력해 주세요.'
  else if (!LOGIN_ID_PATTERN.test(loginId)) errors.loginId = '아이디는 영문 소문자와 숫자 4~20자로 입력해 주세요.'
  if (password === '') errors.password = '비밀번호를 입력해 주세요.'
  else if (password.length < 8 || password.length > 64) errors.password = '비밀번호는 8~64자로 입력해 주세요.'
  if (displayName.trim() === '') errors.displayName = '표시 이름을 입력해 주세요.'
  else if (displayName.length > 12) errors.displayName = '표시 이름은 12자 이하로 입력해 주세요.'
  return errors
}

export default function SignupPage() {
  const location = useLocation()
  const me = useMeQuery()
  const setLoggedIn = useSetLoggedIn()

  const [values, setValues] = useState<Record<Field, string>>({
    loginId: '',
    password: '',
    displayName: '',
  })
  const [errors, setErrors] = useState<FieldErrors>({})
  const refs = {
    loginId: useRef<HTMLInputElement>(null),
    password: useRef<HTMLInputElement>(null),
    displayName: useRef<HTMLInputElement>(null),
  }

  const mutation = useMutation({
    mutationFn: signup,
    onSuccess: setLoggedIn,
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'LOGIN_ID_TAKEN') {
        setErrors((prev) => ({ ...prev, loginId: error.message }))
        refs.loginId.current?.focus()
      }
    },
  })

  if (me.data) return <Navigate to={redirectTarget(location.state)} replace />
  if (me.isPending) return <AuthChecking />

  function change(field: Field, value: string) {
    setValues((prev) => ({ ...prev, [field]: value }))
    setErrors((prev) => ({ ...prev, [field]: undefined }))
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (mutation.isPending) return
    const next = validate(values.loginId, values.password, values.displayName)
    setErrors(next)
    const firstInvalid = (['loginId', 'password', 'displayName'] as const).find((field) => next[field])
    if (firstInvalid) {
      refs[firstInvalid].current?.focus()
      return
    }
    mutation.mutate(values)
  }

  const formError =
    mutation.isError && !(mutation.error instanceof ApiError && mutation.error.code === 'LOGIN_ID_TAKEN')
      ? mutation.error.message
      : null

  return (
    <AuthScreen
      title="가입"
      onSubmit={handleSubmit}
      switchText="이미 계정이 있나요?"
      switchLabel="로그인"
      switchTo="/login"
      switchState={location.state}
    >
      {formError && <Alert key={mutation.submittedAt}>{formError}</Alert>}
      <Input
        ref={refs.loginId}
        label="아이디"
        name="loginId"
        value={values.loginId}
        onValueChange={(value) => change('loginId', value)}
        error={errors.loginId}
        helper="영문 소문자·숫자 4~20자"
        placeholder="아이디를 입력해 주세요"
        maxLength={20}
        autoComplete="username"
        autoCapitalize="none"
        autoCorrect="off"
        spellCheck={false}
      />
      <Input
        ref={refs.password}
        type="password"
        label="비밀번호"
        name="password"
        value={values.password}
        onValueChange={(value) => change('password', value)}
        error={errors.password}
        helper="8자 이상"
        placeholder="비밀번호를 입력해 주세요"
        maxLength={64}
        autoComplete="new-password"
      />
      <Input
        ref={refs.displayName}
        label="표시 이름"
        name="displayName"
        value={values.displayName}
        onValueChange={(value) => change('displayName', value)}
        error={errors.displayName}
        helper="친구들에게 보이는 이름, 12자까지"
        placeholder="예: 김하늘"
        maxLength={12}
        autoComplete="nickname"
      />
      <Button type="submit" className="w-full" loading={mutation.isPending}>
        가입하기
      </Button>
    </AuthScreen>
  )
}
