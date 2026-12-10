import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { AppRoutes } from './App'
import { AuthProvider } from './auth/AuthProvider'
import { device, fakeFetch, loggedIn, loggedOut, page, run, series, summary, user } from './test/fakeBackend'

function renderApp(routes: Parameters<typeof fakeFetch>[0], path = '/devices', session = loggedIn()) {
  const backend = fakeFetch({ ...session, ...routes })
  render(
    <AuthProvider baseUrl="http://api.test" fetchImpl={backend.impl}>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </AuthProvider>,
  )
  return backend
}

async function logIn(user = userEvent.setup()) {
  await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
  await user.type(screen.getByLabelText('Password'), 'secret-password')
  await user.click(screen.getByRole('button', { name: 'Log in' }))
  return user
}

const checkLogin = (_url: URL, init: RequestInit) => {
  const form = new URLSearchParams(String(init.body))
  const token = (init.headers as Record<string, string>)['X-XSRF-TOKEN']
  return form.get('password') === 'secret-password' && token === 'token-1'
    ? { status: 200, body: user }
    : { status: 401, body: { status: 401, detail: 'Invalid email or password' } }
}

describe('App', () => {
  it('sends logged-out visitors to the login page and rejects a wrong password', async () => {
    renderApp({ 'POST /api/v1/auth/login': () => ({ status: 401, body: { status: 401 } }) }, '/devices', loggedOut())
    await logIn()
    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong email or password')
  })

  it('logs in, returns to the requested page and logs out', async () => {
    const backend = renderApp(
      {
        'POST /api/v1/auth/login': checkLogin,
        'POST /api/v1/auth/logout': () => ({ status: 204, body: null }),
        'GET /api/v1/devices': page([device]),
        'GET /api/v1/devices/d1': device,
        'GET /api/v1/devices/d1/runs': page([]),
        'GET /api/v1/devices/d1/latest': { runId: null, sample: null },
      },
      '/devices/d1',
      loggedOut(),
    )
    const user = await logIn()
    expect(await screen.findByRole('heading', { name: 'lab-pi' })).toBeInTheDocument()
    expect(screen.getByText('ada@example.com')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Log out' }))
    expect(await screen.findByRole('button', { name: 'Log in' })).toBeInTheDocument()
    expect(backend.calls.some((c) => c.init.method === 'POST' && c.url.pathname === '/api/v1/auth/logout')).toBe(true)
  })

  it('restores an existing session and lists devices', async () => {
    renderApp({ 'GET /api/v1/devices': page([device]) })
    expect(await screen.findByRole('link', { name: 'lab-pi' })).toHaveAttribute('href', '/devices/d1')
    expect(screen.getByText('rpi4')).toBeInTheDocument()
  })

  it('registers an account and logs straight in', async () => {
    const backend = renderApp(
      {
        'POST /api/v1/auth/register': () => ({ status: 201, body: user }),
        'POST /api/v1/auth/login': checkLogin,
        'GET /api/v1/devices': page([]),
      },
      '/register',
      loggedOut(),
    )
    const u = userEvent.setup()
    await u.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await u.type(screen.getByLabelText('Password'), 'secret-password')
    await u.type(screen.getByLabelText('Repeat password'), 'secret-password')
    await u.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByText(/No devices yet/)).toBeInTheDocument()
    const register = backend.calls.find((c) => c.url.pathname === '/api/v1/auth/register')!
    expect(JSON.parse(String(register.init.body))).toEqual({ email: 'ada@example.com', password: 'secret-password' })
  })

  it('checks the repeated password before registering', async () => {
    const backend = renderApp({}, '/register', loggedOut())
    const u = userEvent.setup()
    await u.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await u.type(screen.getByLabelText('Password'), 'secret-password')
    await u.type(screen.getByLabelText('Repeat password'), 'other-password')
    await u.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Passwords do not match')
    expect(backend.calls.some((c) => c.url.pathname === '/api/v1/auth/register')).toBe(false)
  })

  it('explains an email that is already registered', async () => {
    renderApp(
      { 'POST /api/v1/auth/register': () => ({ status: 409, body: { status: 409, detail: 'Email is already registered' } }) },
      '/register',
      loggedOut(),
    )
    const u = userEvent.setup()
    await u.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await u.type(screen.getByLabelText('Password'), 'secret-password')
    await u.type(screen.getByLabelText('Repeat password'), 'secret-password')
    await u.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('An account with this email already exists')
  })

  it('shows a new API key once after registering a device', async () => {
    renderApp({
      'GET /api/v1/devices': page([]),
      'POST /api/v1/devices': () => ({ status: 201, body: { device: { ...device, name: 'new-pi' }, apiKey: 'tlm_secret' } }),
    })
    const u = userEvent.setup()
    await screen.findByText(/No devices yet/)
    await u.type(screen.getByLabelText('Name'), 'new-pi')
    await u.click(screen.getByRole('button', { name: 'Register' }))
    const notice = await screen.findByRole('status')
    expect(notice).toHaveTextContent('tlm_secret')
    expect(notice).toHaveTextContent('shown only once')
  })

  it('shows device runs and the latest sample with its used-memory basis', async () => {
    renderApp(
      {
        'GET /api/v1/devices': page([device]),
        'GET /api/v1/devices/d1': device,
        'GET /api/v1/devices/d1/runs': page([run('r1', 'fixed'), run('r2', 'adaptive')]),
        'GET /api/v1/devices/d1/latest': {
          runId: 'r1',
          sample: {
            sequenceNumber: 3,
            measuredAt: '2026-12-10T08:00:45Z',
            receivedAt: '2026-12-10T08:01:00Z',
            elapsedMs: 45000,
            intervalMs: 15000,
            cpuUsagePct: 12.5,
            memoryTotalBytes: 1024,
            memoryFreeBytes: 512,
            memoryAvailableBytes: null,
            uptimeSeconds: 10,
            interfaces: [{ name: 'eth0', rxBytes: 1, txBytes: 2 }],
          },
        },
      },
      '/devices/d1',
    )
    const user = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'lab-pi' })).toBeInTheDocument()
    expect(await screen.findByText('Used memory (incl. cache/buffers)')).toBeInTheDocument()
    expect(screen.getByText('12.5 %')).toBeInTheDocument()

    const compare = screen.getByRole('button', { name: 'Compare selected runs' })
    expect(compare).toBeDisabled()
    await user.click(screen.getByLabelText('Select fixed run for comparison'))
    await user.click(screen.getByLabelText('Select adaptive run for comparison'))
    expect(compare).toBeEnabled()
  })

  it('shows run configuration, summary and a chart', async () => {
    const backend = renderApp(
      {
        'GET /api/v1/devices': page([]),
        'GET /api/v1/runs/r2': run('r2', 'adaptive'),
        'GET /api/v1/runs/r2/summary': summary('r2', 'adaptive', 180, 30),
        'GET /api/v1/runs/r2/series': series(),
      },
      '/runs/r2',
    )
    expect(await screen.findByText('20 s → 10 s → 5 s')).toBeInTheDocument()
    expect(await screen.findByTestId('metric-chart')).toBeInTheDocument()
    expect(screen.getByText(/Raw samples at their measured times/)).toBeInTheDocument()
    const seriesCall = backend.calls.find((c) => c.url.pathname.endsWith('/series'))!
    expect(seriesCall.url.searchParams.get('axis')).toBe('time')
    expect(Number(seriesCall.url.searchParams.get('maxPoints'))).toBeLessThanOrEqual(2000)
  })

  it('compares a fixed and an adaptive run aligned by elapsed time', async () => {
    const backend = renderApp(
      {
        'GET /api/v1/devices': page([]),
        'GET /api/v1/runs/r1': run('r1', 'fixed'),
        'GET /api/v1/runs/r2': run('r2', 'adaptive'),
        'GET /api/v1/runs/r1/summary': summary('r1', 'fixed', 240, 34.6),
        'GET /api/v1/runs/r2/summary': summary('r2', 'adaptive', 180, 35.1),
        'GET /api/v1/runs/r1/series': series('elapsed'),
        'GET /api/v1/runs/r2/series': series('elapsed'),
      },
      '/compare?a=r2&b=r1',
    )
    const headline = (await screen.findByRole('heading', { name: 'Headline' })).closest('section')!
    expect(within(headline).getByText('25.0 %')).toBeInTheDocument()
    expect(within(headline).getByText('+0.5 pp')).toBeInTheDocument()
    const columns = screen.getAllByRole('columnheader').map((h) => h.textContent)
    expect(columns).toEqual(['', 'fixed run (fixed)', 'adaptive run (adaptive)'])
    await screen.findByTestId('metric-chart')
    const seriesCalls = backend.calls.filter((c) => c.url.pathname.endsWith('/series'))
    expect(seriesCalls.map((c) => c.url.searchParams.get('axis'))).toEqual(['elapsed', 'elapsed'])
  })
})
