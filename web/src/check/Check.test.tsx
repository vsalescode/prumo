import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import type { PackageCheck, PackageCheckReport } from '../api/types'
import { detectEcosystem } from './usePackageCheck'

function check(overrides: Partial<PackageCheck>): PackageCheck {
  return { name: 'x', verdict: 'ESTABLISHED', signals: [], suggestion: null, unavailable: [], ...overrides }
}

const report: PackageCheckReport = {
  ecosystem: 'PYPI',
  packages: [
    check({ name: 'requests' }),
    check({ name: 'reqeusts', verdict: 'NOT_FOUND', suggestion: 'requests' }),
    check({
      name: 'flask-helper-pro',
      verdict: 'SUSPICIOUS',
      signals: [
        { kind: 'NEW', detail: '3' },
        { kind: 'LITTLE_USED', detail: null },
      ],
    }),
    check({ name: 'colorsys2', verdict: 'MALICIOUS', signals: [{ kind: 'MALWARE', detail: 'MAL-2026-1, GHSA-abcd' }] }),
    check({
      name: 'numpy',
      verdict: 'UNCHECKED',
      signals: [{ kind: 'COMPROMISED_VERSIONS', detail: '1.0.0, 1.0.1' }],
      unavailable: ['PyPI'],
    }),
  ],
}

function mockApi(status: number, body: object, headers: Record<string, string> = {}) {
  const fetchMock = vi.fn((_url: string, _init?: RequestInit) =>
    Promise.resolve(new Response(JSON.stringify(body), { status, headers })),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function sentNames(fetchMock: ReturnType<typeof mockApi>): { ecosystem: string; names: string[] } {
  return JSON.parse(fetchMock.mock.calls[0][1]?.body as string)
}

function namesList() {
  const section = screen.getByRole('region', { name: /Nomes lidos/ })
  return within(section)
    .queryAllByRole('listitem')
    .filter((item) => item.parentElement?.classList.contains('check-list'))
    .map((item) => item.textContent)
}

describe('aba Esse pacote existe?', () => {
  beforeEach(() => {
    window.location.hash = '#/esse-pacote-existe'
  })

  afterEach(() => {
    window.location.hash = ''
    vi.unstubAllGlobals()
  })

  it('lê os nomes do comando colado, troca para o PyPI e manda a lista conferida', async () => {
    const user = userEvent.setup()
    const fetchMock = mockApi(200, report)
    render(<App />)

    expect(screen.getByRole('link', { name: 'Esse pacote existe?' })).toHaveAttribute('aria-current', 'page')
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'pip install requests reqeusts flask')

    expect(screen.getByRole('radio', { name: 'PyPI' })).toHaveAttribute('aria-checked', 'true')
    expect(namesList()).toEqual(['requests', 'reqeusts', 'flask'])

    await user.click(screen.getByRole('button', { name: 'Tirar flask da lista' }))
    await user.type(screen.getByLabelText('Acrescentar pacote'), 'numpy, colorsys2{Enter}')
    expect(namesList()).toEqual(['requests', 'reqeusts', 'numpy', 'colorsys2'])

    await user.click(screen.getByRole('button', { name: 'Verificar 4 pacotes' }))

    expect(sentNames(fetchMock)).toEqual({ ecosystem: 'PYPI', names: ['requests', 'reqeusts', 'numpy', 'colorsys2'] })
    // O foco vai para o resultado, para o leitor de tela anunciar que ele chegou.
    expect(await screen.findByRole('heading', { name: 'Resultado no PyPI' })).toHaveFocus()
  })

  it('mostra o resultado do mais grave para o mais tranquilo, com os motivos em português', async () => {
    const user = userEvent.setup()
    mockApi(200, report)
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'pip install requests')
    await user.click(screen.getByRole('button', { name: 'Verificar 1 pacote' }))

    const table = await screen.findByRole('table')
    const rows = within(table).getAllByRole('row').slice(1)
    expect(rows.map((row) => within(row).getByRole('rowheader').textContent?.replace(/ \(.*\)$/, ''))).toEqual([
      'colorsys2',
      'reqeusts',
      'flask-helper-pro',
      'numpy',
      'requests',
    ])

    expect(rows[0]).toHaveTextContent('Malicioso')
    expect(within(rows[0]).getByRole('link', { name: /MAL-2026-1/ })).toHaveAttribute(
      'href',
      'https://osv.dev/vulnerability/MAL-2026-1',
    )
    expect(rows[1]).toHaveTextContent('Não existe')
    expect(rows[1]).toHaveTextContent('Você quis dizer requests?')
    // Nome que não existe não ganha link para o registro.
    expect(within(rows[1]).queryByRole('link')).toBeNull()
    expect(rows[2]).toHaveTextContent('Publicado pela primeira vez há 3 dias.')
    expect(rows[2]).toHaveTextContent('Fora dos 15 mil pacotes mais baixados do PyPI.')
    expect(rows[3]).toHaveTextContent('Não deu para conferir')
    expect(rows[3]).toHaveTextContent('PyPI não respondeu. Tente de novo em instantes.')
    // Sem o registro, ninguém sabe se a versão de hoje está entre as que tiveram malware.
    expect(rows[3]).toHaveTextContent('não deu para saber se a versão de hoje está entre elas')
    expect(rows[3]).not.toHaveTextContent('está limpa')
    expect(within(rows[4]).getByRole('link', { name: /requests/ })).toHaveAttribute('href', 'https://pypi.org/project/requests/')
  })

  it('avisa quando a lista muda depois da verificação', async () => {
    const user = userEvent.setup()
    mockApi(200, { ecosystem: 'NPM', packages: [check({ name: 'express' })] })
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'npm i express')
    await user.click(screen.getByRole('button', { name: 'Verificar 1 pacote' }))
    await screen.findByRole('table')
    expect(screen.queryByText(/A lista mudou/)).toBeNull()

    await user.type(screen.getByLabelText('Acrescentar pacote'), 'cors{Enter}')

    expect(screen.getByText(/A lista mudou depois desta verificação/)).toBeInTheDocument()
  })

  it('recusa nome que o registro não aceita e nome repetido', async () => {
    const user = userEvent.setup()
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'npm i express')

    await user.type(screen.getByLabelText('Acrescentar pacote'), 'Ex press!{Enter}')
    expect(screen.getByRole('alert')).toHaveTextContent('"press!" não é um nome que o npm aceita.')
    // "Ex" sozinho valeria, mas nada entra enquanto um dos nomes estiver errado.
    expect(namesList()).toEqual(['express'])

    await user.clear(screen.getByLabelText('Acrescentar pacote'))
    await user.type(screen.getByLabelText('Acrescentar pacote'), 'Express{Enter}')
    expect(screen.getByRole('alert')).toHaveTextContent('Express já está na lista.')
  })

  it('mostra o nome tirado quando ele volta numa lista nova, para devolver', async () => {
    const user = userEvent.setup()
    render(<App />)
    const input = screen.getByLabelText('Texto com os pacotes')
    await user.type(input, 'npm i express cors')
    await user.click(screen.getByRole('button', { name: 'Tirar cors da lista' }))

    await user.clear(input)
    await user.type(input, 'npm i cors helmet')

    expect(namesList()).toEqual(['helmet'])
    await user.click(screen.getByRole('button', { name: 'Devolver cors à lista' }))
    expect(namesList()).toEqual(['cors', 'helmet'])
  })

  it('o nome tirado continua fora ao trocar de registro', async () => {
    const user = userEvent.setup()
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'Flask_Login, requests')
    expect(namesList()).toEqual(['flask_login', 'requests'])

    await user.click(screen.getByRole('button', { name: 'Tirar flask_login da lista' }))
    await user.click(screen.getByRole('radio', { name: 'PyPI' }))

    expect(namesList()).toEqual(['requests'])
  })

  it('mostra os trechos ignorados para a pessoa conferir', async () => {
    const user = userEvent.setup()
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), '- express{Enter}- um servidor web')

    await user.click(screen.getByText('1 trecho ignorado'))

    expect(screen.getByText('um servidor web')).toBeVisible()
    expect(namesList()).toEqual(['express'])
  })

  it('não verifica mais de 50 nomes e diz quantos tirar', async () => {
    const user = userEvent.setup()
    const fetchMock = mockApi(200, report)
    render(<App />)
    const names = Array.from({ length: 52 }, (_, i) => `pacote-${i}`)
    await user.click(screen.getByLabelText('Texto com os pacotes'))
    await user.paste(`npm i ${names.join(' ')}`)

    expect(screen.getByText(/São 52 nomes, e uma verificação aceita até 50. Tire 2 da lista/)).toBeInTheDocument()
    const button = screen.getByRole('button', { name: 'Verificar 52 pacotes' })
    expect(button).toBeDisabled()

    await user.click(screen.getByRole('button', { name: 'Tirar pacote-0 da lista' }))
    await user.click(screen.getByRole('button', { name: 'Tirar pacote-1 da lista' }))
    await user.click(screen.getByRole('button', { name: 'Verificar 50 pacotes' }))

    expect(sentNames(fetchMock).names).toHaveLength(50)
  })

  it('no 429 conta a espera e trava o botão', async () => {
    const user = userEvent.setup()
    mockApi(429, { title: 'Muitas verificações seguidas' }, { 'Retry-After': '30', 'Content-Type': 'application/problem+json' })
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'npm i express')
    await user.click(screen.getByRole('button', { name: 'Verificar 1 pacote' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Muitas verificações seguidas')
    expect(alert).toHaveTextContent(/Você pode verificar de novo em 30 s/)
    expect(screen.getByRole('button', { name: 'Verificar 1 pacote' })).toBeDisabled()
  })

  it('ao cancelar, o foco volta ao botão de verificar', async () => {
    const user = userEvent.setup()
    vi.stubGlobal('fetch', vi.fn((_url: string, init?: RequestInit) =>
      new Promise((_resolve, reject) => init?.signal?.addEventListener('abort', () => reject(new DOMException('', 'AbortError')))),
    ))
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'npm i express')
    await user.click(screen.getByRole('button', { name: 'Verificar 1 pacote' }))

    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.getByRole('button', { name: 'Verificar 1 pacote' })).toHaveFocus()
  })

  it('guarda a lista ao ir a outra aba e voltar', async () => {
    const user = userEvent.setup()
    mockApi(503, {})
    render(<App />)
    await user.type(screen.getByLabelText('Texto com os pacotes'), 'npm i express')

    await user.click(screen.getByRole('link', { name: 'Qual versão instalar' }))
    await user.click(await screen.findByRole('link', { name: 'Esse pacote existe?' }))

    expect(await screen.findByLabelText('Texto com os pacotes')).toHaveValue('npm i express')
  })
})

describe('registro pelo jeito do texto', () => {
  it.each([
    ['pip install requests', 'PYPI'],
    ['requests==2.32.0\nflask>=3', 'PYPI'],
    ['[project]\ndependencies = ["httpx"]', 'PYPI'],
    ['npm install express', 'NPM'],
    ['{ "dependencies": { "react": "^19" } }', 'NPM'],
    ['express, cors', null],
    ['pip install requests e depois npm i express', null],
  ])('%s', (text, expected) => {
    expect(detectEcosystem(text)).toBe(expected)
  })
})
