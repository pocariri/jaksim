// 실시간 알림 구독(contracts/api.md "실시간 알림 (SSE)", research.md 5번).
// GET /api/groups/{groupId}/events를 EventSource로 열어 두고, 그 그룹의 조회(groupQueryKey로 시작하는 today, board,
// 이후의 exemptions)를 다시 불러온다.
// - `changed`를 받으면 다시 불러온다. 짧은 시간에 여러 번 오면 한 번으로 묶는다(REFRESH_DELAY_MS).
// - 연결이 다시 열리면(브라우저의 자동 재연결이든 직접 다시 연 것이든) 끊긴 동안의 변화를 받으려고 다시 불러온다.
//   맨 처음 연결이 오류 없이 열린 때는 화면이 방금 불러왔으므로 부르지 않는다.
// - 브라우저의 자동 재연결에만 기대지 않는다. 200이 아닌 응답 등으로 연결이 닫히면(readyState CLOSED)
//   REOPEN_DELAY_MS 뒤 GET /api/auth/me로 세션을 확인하고 다시 연다. 401이면 전역 401 처리가 로그인 화면으로 보낸다.
// - 다시 불러오기는 invalidateQueries라서 기존 데이터를 그대로 보여 주며 조용히 바뀐다(isPending이 되지 않는다).
//   화면 낭독기에 따로 알리지 않고 포커스도 건드리지 않는다.
// - 화면을 떠나거나 groupId가 바뀌거나 enabled가 꺼지면 연결, 예약된 다시 열기, 세션 확인 요청을 모두 정리한다.
//   effect 한 번에 연결 하나만 만들고 정리에서 닫으므로 StrictMode의 이중 실행에서도 연결은 하나만 남는다.
// - 뒤로·앞으로 가기 캐시(bfcache)에 들어가면 연결을 닫고, 돌아오면 다시 열어 다시 불러온다.
// - 연결 상태(LiveConnection)를 돌려준다. 화면은 'connected'와 'reconnecting'일 때만 표시를 둔다.
//   'connecting': 맨 처음 연결을 여는 중(또는 연결하지 않음). 짧은 순간에 "다시 연결하는 중"이 번쩍이지 않게 따로 둔다.
//                 INITIAL_GRACE_MS 안에 열리지 않으면 'reconnecting'으로 본다.
//   'connected': open을 받은 뒤.
//   'reconnecting': open 뒤나 처음 연결 중에 error가 난 때부터 다시 open을 받을 때까지. 브라우저가 스스로 다시 잇는 중
//                 (readyState CONNECTING)과 직접 다시 여는 대기·세션 확인 중을 모두 여기에 넣는다.
//                 bfcache에서 돌아와 다시 여는 중도 여기에 든다.
// - 탭이 뒤에 있다가 앞으로 올 때는 따로 하지 않는다. 연결이 살아 있으면 알림을 계속 받고, 끊겼으면 위의 다시 열기가
//   처리한다. 그 밖에는 TanStack Query의 refetchOnWindowFocus(staleTime 30초가 지난 데이터)가 받쳐 준다.
import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { checkSession } from './auth'
import { ApiError } from './client'
import { groupQueryKey } from './groups'

/** 연결이 닫힌 뒤 직접 다시 열기까지 기다리는 시간. 서버가 보내는 `retry: 2000`과 같게 둔다. */
const REOPEN_DELAY_MS = 2000
/** `changed`가 몰려 올 때 묶는 시간. SC-003(3초 안 반영) 안에 넉넉히 든다. */
const REFRESH_DELAY_MS = 300
/** 맨 처음 연결이 이 시간 안에 열리지 않으면 'reconnecting'으로 본다. */
const INITIAL_GRACE_MS = 3000

/** 실시간 연결 상태. 위의 설명 참고. */
export type LiveConnection = 'connecting' | 'connected' | 'reconnecting'

export function groupEventsUrl(groupId: number): string {
  return `/api/groups/${groupId}/events`
}

/**
 * 그룹의 실시간 알림을 받아 그 그룹의 조회를 다시 불러온다.
 * @param groupId 연결할 그룹. null이면 연결하지 않는다.
 * @param enabled 그룹을 볼 수 있는 상태(데이터를 받았고 403·404가 아님)일 때만 true로 준다.
 */
export function useGroupEvents(groupId: number | null, enabled: boolean): LiveConnection {
  const queryClient = useQueryClient()
  const [connection, setConnection] = useState<LiveConnection>('connecting')

  useEffect(() => {
    if (groupId === null || !enabled) return

    let disposed = false
    let source: EventSource | null = null
    let reopenTimer: ReturnType<typeof setTimeout> | undefined
    let refreshTimer: ReturnType<typeof setTimeout> | undefined
    let sessionCheck: AbortController | null = null
    // 아직 한 번도 오류가 없었으면 다음 open은 "맨 처음 연결"이다.
    let firstOpen = true
    // 맨 처음 연결이 오래 열리지 않으면 'reconnecting'으로 바꾼다.
    let graceTimer: ReturnType<typeof setTimeout> | undefined = setTimeout(() => {
      graceTimer = undefined
      if (!disposed) setConnection((current) => (current === 'connecting' ? 'reconnecting' : current))
    }, INITIAL_GRACE_MS)
    const clearGrace = () => {
      clearTimeout(graceTimer)
      graceTimer = undefined
    }

    // 묶어서 한 번 다시 불러온다. 이미 불러오는 중이면 그 요청을 취소하고 새로 부른다(옛 응답이 이기지 않게).
    const scheduleRefresh = () => {
      if (refreshTimer !== undefined) return
      refreshTimer = setTimeout(() => {
        refreshTimer = undefined
        void queryClient.invalidateQueries({ queryKey: groupQueryKey(groupId) })
      }, REFRESH_DELAY_MS)
    }

    const open = () => {
      const eventSource = new EventSource(groupEventsUrl(groupId))
      source = eventSource

      eventSource.addEventListener('open', () => {
        if (source !== eventSource) return
        clearGrace()
        setConnection('connected')
        if (firstOpen) {
          firstOpen = false
          return
        }
        scheduleRefresh()
      })

      eventSource.addEventListener('changed', scheduleRefresh)

      eventSource.addEventListener('error', () => {
        if (source !== eventSource) return
        firstOpen = false
        clearGrace()
        // CONNECTING(브라우저가 다시 잇는 중)이든 CLOSED(직접 다시 열 차례)이든 다시 연결하는 중이다.
        setConnection('reconnecting')
        // CONNECTING이면 브라우저가 스스로 다시 잇는 중이다. 닫혔을 때만 직접 다시 연다.
        if (eventSource.readyState !== EventSource.CLOSED) return
        source = null
        scheduleReopen()
      })
    }

    const scheduleReopen = () => {
      if (disposed || reopenTimer !== undefined) return
      reopenTimer = setTimeout(() => {
        reopenTimer = undefined
        void reopen()
      }, REOPEN_DELAY_MS)
    }

    const reopen = async () => {
      const controller = new AbortController()
      sessionCheck = controller
      try {
        await checkSession(controller.signal)
      } catch (error) {
        if (disposed || controller.signal.aborted) return
        // 401: 전역 401 처리가 로그인 화면으로 보낸다. 이 화면은 곧 사라지므로 다시 열지 않는다.
        if (error instanceof ApiError && error.status === 401) return
        // 서버에 닿지 못함·5xx 등: 세션 탓이 아니므로 그대로 다시 열어 본다. 또 닫히면 다시 기다린다.
      } finally {
        if (sessionCheck === controller) sessionCheck = null
      }
      if (disposed) return
      open()
    }

    const stop = () => {
      source?.close()
      source = null
      clearTimeout(reopenTimer)
      reopenTimer = undefined
      sessionCheck?.abort()
    }

    // 뒤로·앞으로 가기 캐시(bfcache)에 들어가면 화면이 얼어 있는 동안 서버 연결을 붙잡지 않게 닫고,
    // 돌아오면 다시 연다. 다시 열린 연결의 open에서 다시 불러온다.
    const handlePageHide = (event: PageTransitionEvent) => {
      if (event.persisted) stop()
    }
    const handlePageShow = (event: PageTransitionEvent) => {
      if (!event.persisted || disposed || source !== null) return
      firstOpen = false
      setConnection('reconnecting')
      open()
    }
    window.addEventListener('pagehide', handlePageHide)
    window.addEventListener('pageshow', handlePageShow)

    open()

    return () => {
      disposed = true
      stop()
      clearGrace()
      clearTimeout(refreshTimer)
      // 다음 연결(groupId가 바뀌거나 다시 켜짐)은 다시 "맨 처음 연결"부터 시작한다.
      setConnection('connecting')
      window.removeEventListener('pagehide', handlePageHide)
      window.removeEventListener('pageshow', handlePageShow)
    }
  }, [groupId, enabled, queryClient])

  return groupId === null || !enabled ? 'connecting' : connection
}
