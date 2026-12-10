import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { AppRoutes } from './App'
import { AuthProvider } from './auth/AuthProvider'
import { device, fakeFetch, page, run, series, summary } from './test/fakeBackend'

function renderApp(routes: Parameters<typeof fakeFetch>[0], path = '/devices') {
  const backend = fakeFetch(routes)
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
  await user.type(screen.getByLabelText('Operator'), 'operator')
  await user.type(screen.getByLabelText('Password'), 'secret')
  await user.click(screen.getByRole('button', { name: 'Log in' }))
  return user
}

const authenticated = (body: unknown) => (_url: URL, init: RequestInit) => {
  const header = (init.headers as Record<string, string>).Authorization
  return header === 'Basic ' + btoa('operator:secret') ? { status: 200, body } : { status: 401, body: { status: 401 } }
}

describe('App', () => {
  it('rejects wrong credentials', async () => {
    renderApp({ 'GET /api/v1/devices': () => ({ status: 401, body: { status: 401 } }) })
    await logIn()
    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong username or password')
  })

  it('logs in and lists devices', async () => {
    renderApp({ 'GET /api/v1/devices': authenticated(page([device])) })
    await logIn()
    expect(await screen.findByRole('link', { name: 'lab-pi' })).toHaveAttribute('href', '/devices/d1')
    expect(screen.getByText('rpi4')).toBeInTheDocument()
  })

  it('shows a new API key once after registering a device', async () => {
    renderApp({
      'GET /api/v1/devices': page([]),
      'POST /api/v1/devices': () => ({ status: 201, body: { device: { ...device, name: 'new-pi' }, apiKey: 'tlm_secret' } }),
    })
    const user = await logIn()
    await screen.findByText(/No devices yet/)
    await user.type(screen.getByLabelText('Name'), 'new-pi')
    await user.click(screen.getByRole('button', { name: 'Register' }))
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
    const user = await logIn()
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
    await logIn()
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
    await logIn()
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
