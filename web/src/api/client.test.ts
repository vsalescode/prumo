import { describe, expect, it, vi } from 'vitest'
import { report } from '../test/fixtures'
import { analyze, ApiError } from './client'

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
