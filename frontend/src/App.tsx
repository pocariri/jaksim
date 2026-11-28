// 화면 주소(plan.md "화면과 주소")
// /login, /signup             로그인, 가입 (로그인 없이 연다)
// /groups                     내 그룹 목록
// /g/:groupId                 폰 화면
// /g/:groupId/board           현황판
import { createBrowserRouter, Navigate, Outlet, RouterProvider } from 'react-router'
import { RequireAuth } from './components/RequireAuth'
import BoardPage from './pages/BoardPage'
import GroupPhonePage from './pages/GroupPhonePage'
import GroupsPage from './pages/GroupsPage'
import LoginPage from './pages/LoginPage'
import NotFoundPage from './pages/NotFoundPage'
import SignupPage from './pages/SignupPage'

/** 로그인 없이 여는 화면의 틀. 머리말이 없다. */
function PublicLayout() {
  return (
    <main className="min-h-screen">
      <Outlet />
    </main>
  )
}

const router = createBrowserRouter([
  {
    element: <PublicLayout />,
    children: [
      { path: '/login', element: <LoginPage /> },
      { path: '/signup', element: <SignupPage /> },
    ],
  },
  {
    element: <RequireAuth />,
    children: [
      { path: '/', element: <Navigate to="/groups" replace /> },
      { path: '/groups', element: <GroupsPage /> },
      { path: '/g/:groupId', element: <GroupPhonePage /> },
      { path: '/g/:groupId/board', element: <BoardPage /> },
    ],
  },
  {
    element: <PublicLayout />,
    children: [{ path: '*', element: <NotFoundPage /> }],
  },
])

export default function App() {
  return <RouterProvider router={router} />
}
