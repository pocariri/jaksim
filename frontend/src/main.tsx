import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { ApiError } from './api/client'

/** 4xx는 다시 보내도 결과가 같으므로 다시 시도하지 않는다. 서버에 닿지 못했거나 5xx면 한 번 더 시도한다. */
function shouldRetry(failureCount: number, error: Error): boolean {
  if (error instanceof ApiError && error.status >= 400 && error.status < 500) return false
  return failureCount < 1
}

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: shouldRetry,
      // 화면 갱신은 SSE(changed)로 받으므로 창을 다시 볼 때마다 불러오지 않아도 된다.
      // 다만 SSE가 끊겼을 수 있으니 30초가 지난 데이터는 다시 불러온다.
      staleTime: 30_000,
    },
    mutations: {
      retry: false,
    },
  },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <App />
    </QueryClientProvider>
  </StrictMode>,
)
