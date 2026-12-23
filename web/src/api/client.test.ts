import { describe, expect, it, vi } from 'vitest'
import { report } from '../test/fixtures'
import { analyze, ApiError, checkPackages } from './client'

function stubFetch(response: Response | Error) {
  const fetchMock = vi.fn(() => (response instanceof Error ? Promise.reject(response) : Promise.resolve(response)))
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function problem(status: number, body: object, headers: Record<string, string> = {}) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/problem+json', ...headers } })
}

async function captureError(promise: Promise<unknown>): Promise<ApiError> {
  const error = await promise.catch((e: unknown) => e)
  if (!(error instanceof ApiError)) throw new Error('esperava ApiError')
  return error
}

describe('analyze', () => {
  it('envia o tipo e o conteúdo e devolve o relatório', async () => {
    const fetchMock = stubFetch(new Response(JSON.stringify(report([])), { status: 200 }))

    const result = await analyze('NPM', '{"dependencies":{}}')

    expect(result.grade).toBe('B')
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/analyses', expect.objectContaining({ method: 'POST', body: '{"type":"NPM","content":"{\\"dependencies\\":{}}"}' }))
  })

  it('usa a mensagem da API quando o manifesto é inválido', async () => {
    stubFetch(problem(400, { title: 'Manifesto inválido', detail: 'O pom.xml não pode ter DOCTYPE.' }))

    const error = await captureError(analyze('MAVEN', '<!DOCTYPE x>'))

    expect(error.kind).toBe('invalid')
    expect(error.title).toBe('Manifesto inválido')
    expect(error.message).toBe('O pom.xml não pode ter DOCTYPE.')
  })

  it('lê o Retry-After no 429', async () => {
    stubFetch(problem(429, { title: 'Muitas análises seguidas', detail: 'x' }, { 'Retry-After': '42' }))

    const error = await captureError(analyze('NPM', '{}'))

    expect(error.kind).toBe('rate-limited')
    expect(error.retryAfterSeconds).toBe(42)
  })

  it('não expõe o erro interno quando o servidor falha', async () => {
    stubFetch(new Response('stack trace', { status: 500 }))

    const error = await captureError(analyze('NPM', '{}'))

    expect(error.kind).toBe('server')
    expect(error.message).not.toContain('stack')
  })

  it('avisa quando não consegue falar com a API', async () => {
    stubFetch(new TypeError('Failed to fetch'))

    const error = await captureError(analyze('NPM', '{}'))

    expect(error.kind).toBe('network')
  })
})

describe('checkPackages', () => {
  it('envia o ecossistema e os nomes e devolve um veredito por nome', async () => {
    const body = { ecosystem: 'NPM', packages: [{ name: 'lodahs', verdict: 'NOT_FOUND', signals: [], suggestion: 'lodash', unavailable: [] }] }
    const fetchMock = stubFetch(new Response(JSON.stringify(body), { status: 200 }))

    const result = await checkPackages('NPM', ['lodahs'])

    expect(result.packages[0].suggestion).toBe('lodash')
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/package-checks', expect.objectContaining({ method: 'POST', body: '{"ecosystem":"NPM","names":["lodahs"]}' }))
  })

  it('usa a mensagem da API quando a lista é recusada', async () => {
    stubFetch(problem(400, { title: 'Lista de pacotes inválida', detail: 'nome repetido: typing-extensions' }))

    const error = await captureError(checkPackages('PYPI', ['Typing_Extensions', 'typing-extensions']))

    expect(error.kind).toBe('invalid')
    expect(error.message).toBe('nome repetido: typing-extensions')
  })

  it('fala de verificação, não de análise, quando a API não manda texto', async () => {
    stubFetch(new Response('', { status: 429, headers: { 'Retry-After': '10' } }))
    const limited = await captureError(checkPackages('NPM', ['chalk']))
    stubFetch(new Response('', { status: 400 }))
    const invalid = await captureError(checkPackages('NPM', ['chalk']))
    stubFetch(new Response('', { status: 502 }))
    const failed = await captureError(checkPackages('NPM', ['chalk']))

    expect(limited.title).toBe('Muitas verificações seguidas')
    expect(limited.retryAfterSeconds).toBe(10)
    expect(invalid.title).toBe('Lista de pacotes inválida')
    expect(failed.title).toBe('A verificação falhou')
  })
})

