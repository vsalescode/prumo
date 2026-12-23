import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import type { CurrentReleases, ProductReleases } from '../api/types'
import { formatMonthYear, formatSupportEnd } from './format'
import { forgetReleases } from './useReleases'

function product(overrides: Partial<ProductReleases>): ProductReleases {
  return {
    product: 'X',
    name: 'X',
    category: 'LANGUAGE',
    usesLts: false,
    recommended: { cycle: '1', latest: '1.0.0', latestReleaseDate: null, releaseDate: null, lts: false, eolDate: null },
    newest: null,
    oldestSupported: null,
    url: 'https://endoflife.date/x',
    ...overrides,
  }
}

const releases: CurrentReleases = {
  updatedAt: '2026-12-23T10:15:00Z',
  complete: true,
  warnings: [],
  products: [
    product({
      product: 'NODEJS',
      name: 'Node.js',
      usesLts: true,
      recommended: { cycle: '26', latest: '26.15.1', latestReleaseDate: null, releaseDate: null, lts: true, eolDate: '2029-04-30' },
      oldestSupported: '22',
      url: 'https://endoflife.date/nodejs',
    }),
    product({
      product: 'JAVA',
      name: 'Java (Eclipse Temurin)',
      usesLts: true,
      recommended: { cycle: '25', latest: '25.0.1+8', latestReleaseDate: null, releaseDate: null, lts: true, eolDate: '2031-09-30' },
      newest: { cycle: '27', latest: '27.0.1.1+4', latestReleaseDate: null, releaseDate: null, lts: false, eolDate: '2027-03-09' },
      oldestSupported: '8',
    }),
    product({ product: 'REACT', name: 'React', category: 'FRAMEWORK', recommended: { cycle: '19', latest: '19.3.1', latestReleaseDate: null, releaseDate: null, lts: false, eolDate: null } }),
  ],
}

function mockApi(status: number, body: object) {
  const fetchMock = vi.fn(() => Promise.resolve(new Response(JSON.stringify(body), { status })))
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

describe('formatação das datas de suporte', () => {
  it('mostra mês e ano sem errar o mês pelo fuso', () => {
    expect(formatMonthYear('2027-03-01')).toMatch(/mar.*2027/)
    expect(formatSupportEnd('2029-04-30')).toMatch(/abr.*2029/)
    expect(formatSupportEnd(null)).toBe('sem data prevista')
  })
})

describe('aba Antes de instalar', () => {
  beforeEach(() => forgetReleases())
  afterEach(() => {
    window.location.hash = ''
  })

  it('agrupa por categoria e indica a LTS, a mais nova e a mais antiga com suporte', async () => {
    mockApi(200, releases)
    window.location.hash = '#/antes-de-instalar'
    render(<App />)

    const languages = (await screen.findByRole('heading', { name: 'Linguagens' })).closest('section')!
    const node = within(languages).getByRole('rowheader', { name: /Node.js/ }).closest('tr')!
    expect(within(node).getByText('26.15.1')).toBeInTheDocument()
    expect(within(node).getByText('LTS')).toBeInTheDocument()
    expect(within(node).getByText(/abr.*2029/)).toBeInTheDocument()
    expect(within(node).getByText('a mesma')).toBeInTheDocument()
    expect(within(node).getByText('22')).toBeInTheDocument()

    const java = within(languages).getByRole('rowheader', { name: /Java/ }).closest('tr')!
    expect(within(java).getByText('27.0.1.1+4')).toBeInTheDocument()

    const frameworks = screen.getByRole('heading', { name: 'Frameworks' }).closest('section')!
    const react = within(frameworks).getByRole('rowheader', { name: /React/ }).closest('tr')!
    expect(within(react).getByText('sem data prevista')).toBeInTheDocument()
    expect(within(react).getByText('só a indicada')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Bancos de dados' })).not.toBeInTheDocument()

    expect(screen.getByRole('link', { name: 'Antes de instalar' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: 'Antes de instalar' })).toHaveAttribute('href', '#/antes-de-instalar')
  })

  it('mostra o aviso da API quando o painel ainda não foi montado e tenta de novo', async () => {
    const user = userEvent.setup()
    const fetchMock = mockApi(503, { title: 'Versões indisponíveis', detail: 'As versões ainda estão sendo carregadas.' })
    window.location.hash = '#/antes-de-instalar'
    render(<App />)

    expect(await screen.findByText('Versões indisponíveis')).toBeInTheDocument()
    expect(screen.getByText('As versões ainda estão sendo carregadas.')).toBeInTheDocument()

    fetchMock.mockImplementation(() => Promise.resolve(new Response(JSON.stringify(releases), { status: 200 })))
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('heading', { name: 'Linguagens' })).toBeInTheDocument()
  })

  it('avisa que uma versão nova pode mudar comportamento e remover recursos', async () => {
    mockApi(200, releases)
    window.location.hash = '#/antes-de-instalar'
    render(<App />)

    expect(await screen.findByText(/não é a anterior com melhorias e compatibilidade garantida/)).toBeInTheDocument()
    expect(screen.getByText(/notas de lançamento e o guia de migração/)).toBeInTheDocument()
  })

  it('avisa quando um produto com LTS está sem LTS com suporte', async () => {
    mockApi(200, {
      ...releases,
      products: [product({ product: 'DJANGO', name: 'Django', category: 'FRAMEWORK', usesLts: true, newest: null })],
    })
    window.location.hash = '#/antes-de-instalar'
    render(<App />)

    const django = (await screen.findByRole('rowheader', { name: /Django/ })).closest('tr')!
    expect(within(django).getByText('Sem LTS com suporte agora')).toBeInTheDocument()
    expect(within(django).queryByText('LTS')).not.toBeInTheDocument()
  })

  it('mostra o aviso de painel incompleto e não reaproveita essa resposta ao voltar para a aba', async () => {
    const incomplete = { ...releases, complete: false, warnings: ['Não deu para carregar Go agora.'] }
    const fetchMock = mockApi(200, incomplete)
    window.location.hash = '#/antes-de-instalar'
    const first = render(<App />)

    expect(await screen.findByText('Painel incompleto')).toBeInTheDocument()
    expect(screen.getByText('Não deu para carregar Go agora.')).toBeInTheDocument()
    first.unmount()

    render(<App />)
    await screen.findByText('Painel incompleto')
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('reaproveita o painel completo por 30 minutos e depois busca de novo', async () => {
    const now = vi.spyOn(Date, 'now').mockReturnValue(Date.parse('2026-12-23T10:00:00Z'))
    const fetchMock = mockApi(200, releases)
    window.location.hash = '#/antes-de-instalar'
    const first = render(<App />)
    await screen.findByRole('heading', { name: 'Linguagens' })
    first.unmount()

    now.mockReturnValue(Date.parse('2026-12-23T10:20:00Z'))
    const second = render(<App />)
    expect(screen.getByRole('heading', { name: 'Linguagens' })).toBeInTheDocument()
    second.unmount()
    expect(fetchMock).toHaveBeenCalledTimes(1)

    now.mockReturnValue(Date.parse('2026-12-23T10:31:00Z'))
    render(<App />)
    await screen.findByRole('heading', { name: 'Linguagens' })
    expect(fetchMock).toHaveBeenCalledTimes(2)
    now.mockRestore()
  })
})
