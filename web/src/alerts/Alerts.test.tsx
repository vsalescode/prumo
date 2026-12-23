import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import type { CompromisedPackage, CompromisedReport, VulnerabilitiesReport } from '../api/types'
import { forgetAlerts } from './useAlerts'

function pkg(overrides: Partial<CompromisedPackage>): CompromisedPackage {
  return {
    advisoryId: 'GHSA-aaaa',
    name: 'x',
    affectedRanges: ['>= 0'],
    kind: 'MALICIOUS',
    summary: 'Malware in x',
    details: null,
    publishedAt: '2026-12-22T12:00:00Z',
    url: 'https://github.com/advisories/GHSA-aaaa',
    packageSince: null,
    versionCount: null,
    ...overrides,
  }
}

const compromised: CompromisedReport = {
  ecosystem: 'PYPI',
  updatedAt: '2026-12-23T10:15:00Z',
  complete: true,
  warnings: [],
  packages: [
    pkg({ advisoryId: 'GHSA-3qrm', name: 'wsebetvsex', affectedRanges: ['= 1.2.0'], details: 'This package is a credential and wallet stealer.' }),
    pkg({
      advisoryId: 'GHSA-pym',
      name: 'pymilvus',
      kind: 'HIJACKED',
      affectedRanges: ['= 3.0.6'],
      details: 'An injected block prepended to pymilvus/__init__.py executes on import.',
      packageSince: '2019-06-16T07:50:40Z',
      versionCount: 154,
    }),
    pkg({ advisoryId: 'GHSA-gen', name: 'termtint', affectedRanges: ['= 1.0.0', '= 1.0.1'] }),
  ],
}

const vulnerabilities: VulnerabilitiesReport = {
  ecosystem: 'NPM',
  updatedAt: '2026-12-23T10:15:00Z',
  complete: true,
  warnings: [],
  vulnerabilities: [
    {
      id: 'GHSA-q57w-g8rw-8595',
      cveId: 'CVE-2026-86600',
      summary: 'Snowflake drivers: Workload identity attestation generated before login host validation',
      severity: 'HIGH',
      cvssScore: 8.2,
      publishedAt: '2026-12-22T19:45:53Z',
      url: 'https://github.com/advisories/GHSA-q57w-g8rw-8595',
      packages: [{ name: 'snowflake-sdk', affectedRange: '>= 2.1.1, < 3.3.0', fixedIn: '3.3.0' }],
    },
    {
      id: 'GHSA-crit',
      cveId: null,
      summary: 'Remote code execution in parser',
      severity: 'CRITICAL',
      cvssScore: null,
      publishedAt: '2026-12-22T10:00:00Z',
      url: null,
      packages: [{ name: 'parser', affectedRange: '< 1.0.0', fixedIn: null }],
    },
  ],
}

/** Responde pela URL pedida e guarda as chamadas. */
function mockApi(responses: Record<string, { status: number; body: object }>) {
  const fetchMock = vi.fn((input: RequestInfo | URL) => {
    const url = String(input)
    const match = Object.entries(responses).find(([path]) => url.includes(path))
    if (!match) return Promise.reject(new Error('sem resposta para ' + url))
    return Promise.resolve(new Response(JSON.stringify(match[1].body), { status: match[1].status }))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

describe('abas de alertas', () => {
  beforeEach(() => {
    forgetAlerts()
    // A data dos alertas leva o ano quando ele não é o corrente: o relógio fica fixo para o texto não mudar na virada.
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-23T12:00:00Z'))
  })
  afterEach(() => {
    vi.useRealTimers()
    window.location.hash = ''
  })

  it('destaca a versão sequestrada e recolhe os pacotes criados para atacar', async () => {
    mockApi({ '/alerts/compromised?ecosystem=PYPI': { status: 200, body: compromised } })
    window.location.hash = '#/pacotes-maliciosos?ecossistema=pypi'
    render(<App />)

    expect(await screen.findByRole('heading', { name: 'pymilvus' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: /Versões sequestradas/ })).toHaveTextContent('1')
    expect(screen.getByText(/No registro desde .* 2019, 154 versões publicadas/)).toBeInTheDocument()
    expect(screen.getByText(/executes on import/)).toHaveAttribute('lang', 'en')
    expect(screen.getByRole('radio', { name: 'PyPI' })).toBeChecked()
    expect(screen.getByRole('link', { name: 'Pacotes maliciosos' })).toHaveAttribute('aria-current', 'page')
    // A aba diz como a lista é feita, quantos alertas traz e desde quando.
    expect(
      screen.getByText(
        'O Prumo busca no GitHub só os alertas mais recentes, até 100 por ecossistema. Nesta lista estão 3 alertas do PyPI, ' +
          'publicados desde 22 de dezembro. Se houver alertas mais antigos que esses, eles ficam de fora.',
      ),
    ).toBeInTheDocument()

    const group = screen.getByText('Criados para atacar', { selector: 'summary' }).closest('details')!
    expect(group).not.toHaveAttribute('open')
    expect(within(group).getByText('1.0.0, 1.0.1')).toBeInTheDocument()
    // Sem análise própria, entra o texto padrão traduzido.
    expect(within(group).getByText(/O alerta não traz análise própria/)).toBeInTheDocument()
  })

  it('diz quando não há versão sequestrada', async () => {
    mockApi({ '/alerts/compromised': { status: 200, body: { ...compromised, ecosystem: 'NPM', packages: [compromised.packages[0]] } } })
    window.location.hash = '#/pacotes-maliciosos'
    render(<App />)

    expect(await screen.findByText(/Nenhuma versão sequestrada nos alertas do npm/)).toBeInTheDocument()
  })

  it('conta alertas, não pacotes, e trata o singular', async () => {
    // Um alerta só, com dois pacotes do ecossistema.
    const packages = [pkg({ name: 'a' }), pkg({ name: 'b' })]
    mockApi({ '/alerts/compromised': { status: 200, body: { ...compromised, ecosystem: 'NPM', packages } } })
    window.location.hash = '#/pacotes-maliciosos'
    render(<App />)

    expect(await screen.findByText(/Nesta lista está 1 alerta do npm, publicado em 22 de dezembro\./)).toBeInTheDocument()
  })

  it('não fala em data quando os alertas vêm sem ela', async () => {
    mockApi({ '/alerts/compromised': { status: 200, body: { ...compromised, ecosystem: 'NPM', packages: [pkg({ publishedAt: null })] } } })
    window.location.hash = '#/pacotes-maliciosos'
    render(<App />)

    expect(await screen.findByText(/Nesta lista está 1 alerta do npm\.$/)).toBeInTheDocument()
  })

  it('não mostra a linha de cobertura com a lista vazia', async () => {
    mockApi({ '/alerts/compromised': { status: 200, body: { ...compromised, ecosystem: 'NPM', packages: [] } } })
    window.location.hash = '#/pacotes-maliciosos'
    render(<App />)

    await screen.findByText(/Nenhuma versão sequestrada nos alertas do npm/)
    expect(screen.queryByText(/O Prumo busca no GitHub/)).not.toBeInTheDocument()
  })

  it('troca de ecossistema pela URL', async () => {
    const user = userEvent.setup()
    const fetchMock = mockApi({
      'ecosystem=NPM': { status: 200, body: { ...compromised, ecosystem: 'NPM', packages: [] } },
      'ecosystem=MAVEN': { status: 200, body: { ...compromised, ecosystem: 'MAVEN', packages: [] } },
    })
    window.location.hash = '#/pacotes-maliciosos'
    render(<App />)
    await screen.findByText(/nos alertas do npm/)

    await user.click(screen.getByRole('radio', { name: 'Maven' }))

    expect(await screen.findByText(/nos alertas do Maven/)).toBeInTheDocument()
    expect(window.location.hash).toBe('#/pacotes-maliciosos?ecossistema=maven')
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('filtra as vulnerabilidades por gravidade', async () => {
    const user = userEvent.setup()
    mockApi({ '/alerts/vulnerabilities?ecosystem=NPM': { status: 200, body: vulnerabilities } })
    window.location.hash = '#/vulnerabilidades-recentes'
    render(<App />)

    const table = await screen.findByRole('table')
    expect(within(table).getAllByRole('row')).toHaveLength(3)
    expect(within(table).getByText('CVE-2026-86600')).toBeInTheDocument()
    expect(within(table).getByText('CVSS 8.2')).toBeInTheDocument()
    expect(within(table).getByText('≥ 2.1.1, < 3.3.0')).toBeInTheDocument()
    expect(within(table).getByText('sem correção publicada', { exact: false })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Críticas/ }))

    const rows = within(screen.getByRole('table')).getAllByRole('row')
    expect(rows).toHaveLength(2)
    expect(rows[1]).toHaveTextContent('Remote code execution in parser')
  })

  it('mostra o aviso da API e tenta de novo', async () => {
    const user = userEvent.setup()
    mockApi({
      '/alerts/vulnerabilities': {
        status: 503,
        body: { title: 'Alertas indisponíveis', detail: 'Os alertas ainda estão sendo carregados. Tente de novo em alguns segundos.' },
      },
    })
    window.location.hash = '#/vulnerabilidades-recentes'
    render(<App />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Os alertas ainda estão sendo carregados')

    mockApi({ '/alerts/vulnerabilities': { status: 200, body: vulnerabilities } })
    await user.click(within(alert).getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('table')).toBeInTheDocument()
  })

  it('avisa quando a lista ficou para trás', async () => {
    mockApi({
      '/alerts/vulnerabilities': {
        status: 200,
        body: { ...vulnerabilities, complete: false, warnings: ['Esta lista é de 40 minutos atrás.'] },
      },
    })
    window.location.hash = '#/vulnerabilidades-recentes'
    render(<App />)

    expect(await screen.findByRole('status')).toHaveTextContent('Esta lista é de 40 minutos atrás.')
  })

  it('volta para a análise sem perder o que foi colado', async () => {
    const user = userEvent.setup()
    mockApi({ '/alerts/compromised': { status: 200, body: { ...compromised, packages: [] } } })
    window.location.hash = '#/saude-do-projeto'
    render(<App />)
    await user.type(screen.getByLabelText('Manifesto'), 'abc')
    expect(screen.getByLabelText('Manifesto')).toHaveValue('abc')

    await user.click(screen.getByRole('link', { name: 'Pacotes maliciosos' }))
    await screen.findByRole('heading', { name: 'Pacotes maliciosos' })
    await user.click(screen.getByRole('link', { name: 'Saúde do projeto' }))

    expect(await screen.findByLabelText('Manifesto')).toHaveValue('abc')
  })
})

describe('rodapé das abas', () => {
  beforeEach(() => forgetAlerts())
  afterEach(() => {
    window.location.hash = ''
  })

  it('diz que os dados são públicos e que a classificação é do Prumo', async () => {
    mockApi({ '/alerts/compromised': { status: 200, body: compromised } })
    window.location.hash = '#/pacotes-maliciosos'
    render(<App />)

    const footer = await screen.findByRole('contentinfo')
    expect(footer).toHaveTextContent('Todos os dados desta página são públicos')
    expect(footer).toHaveTextContent('O Prumo só reúne e repassa essas informações')
    expect(footer).toHaveTextContent('A separação entre versão sequestrada e pacote criado para atacar é do Prumo')
  })

  it('na aba de vulnerabilidades fica só a frase da fonte', async () => {
    mockApi({ '/alerts/vulnerabilities': { status: 200, body: vulnerabilities } })
    window.location.hash = '#/vulnerabilidades-recentes'
    render(<App />)

    const footer = await screen.findByRole('contentinfo')
    expect(footer).toHaveTextContent('Todos os dados desta página são públicos')
    expect(footer).not.toHaveTextContent('separação')
  })
})
