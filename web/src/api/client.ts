import type {
  AlertEcosystem, AlertKind, AlertReports, AnalysisReport, CheckEcosystem, CurrentReleases, Ecosystem, PackageCheckReport,
} from './types'

// Em desenvolvimento fica vazio e o Vite repassa /api para a API local (vite.config.ts).
const BASE_URL = (import.meta.env.VITE_API_URL ?? '').replace(/\/$/, '')

export type ApiErrorKind = 'invalid' | 'rate-limited' | 'unavailable' | 'server' | 'network'

export class ApiError extends Error {
  readonly kind: ApiErrorKind
  readonly title: string
  /** Só no 429: segundos até poder pedir de novo. */
  readonly retryAfterSeconds: number | null
  /** Quando o erro chegou, para contar a espera do 429 a partir dele. */
  readonly receivedAt = Date.now()

  constructor(kind: ApiErrorKind, title: string, message: string, retryAfterSeconds: number | null = null) {
    super(message)
    this.name = 'ApiError'
    this.kind = kind
    this.title = title
    this.retryAfterSeconds = retryAfterSeconds
  }
}

/** Título e mensagem de reserva de cada erro, para quando a API não manda os seus. Mudam conforme a rota. */
interface ErrorTexts {
  invalid: [string, string]
  rateLimited: [string, string]
  server: [string, string]
}

const ANALYSIS_TEXTS: ErrorTexts = {
  invalid: ['Manifesto inválido', 'Confira o conteúdo colado e tente de novo.'],
  rateLimited: ['Muitas análises seguidas', 'Espere um pouco antes de analisar de novo.'],
  server: ['A análise falhou', 'O servidor encontrou um erro. Tente de novo em instantes.'],
}

const CHECK_TEXTS: ErrorTexts = {
  invalid: ['Lista de pacotes inválida', 'Confira os nomes e tente de novo.'],
  rateLimited: ['Muitas verificações seguidas', 'Espere um pouco antes de verificar de novo.'],
  server: ['A verificação falhou', 'O servidor encontrou um erro. Tente de novo em instantes.'],
}

export function analyze(type: Ecosystem, content: string, signal?: AbortSignal): Promise<AnalysisReport> {
  return postJson<AnalysisReport>('/api/v1/analyses', { type, content }, ANALYSIS_TEXTS, signal)
}

/** Verifica se cada pacote existe e se dá para confiar nele. Até 50 nomes, sem repetidos. */
export function checkPackages(ecosystem: CheckEcosystem, names: string[], signal?: AbortSignal): Promise<PackageCheckReport> {
  return postJson<PackageCheckReport>('/api/v1/package-checks', { ecosystem, names }, CHECK_TEXTS, signal)
}

async function postJson<T>(path: string, body: object, texts: ErrorTexts, signal?: AbortSignal): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${BASE_URL}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json, application/problem+json' },
      body: JSON.stringify(body),
      signal,
    })
  } catch (error) {
    if (signal?.aborted) throw error
    throw new ApiError('network', 'Sem conexão com a API', 'Não foi possível falar com o servidor. Confira a sua conexão e tente de novo.')
  }

  if (response.ok) return (await response.json()) as T
  throw await toApiError(response, texts)
}

/** Uma aba de alertas. A API serve uma cópia em memória, atualizada a cada 15 minutos. */
export function getAlerts<K extends AlertKind>(kind: K, ecosystem: AlertEcosystem, signal?: AbortSignal): Promise<AlertReports[K]> {
  return getSnapshot<AlertReports[K]>(`/api/v1/alerts/${kind}?ecosystem=${ecosystem}`, 'Alertas indisponíveis', signal)
}

/** O painel "Qual versão eu instalo?". Também é uma cópia em memória, montada de hora em hora. */
export function getReleases(signal?: AbortSignal): Promise<CurrentReleases> {
  return getSnapshot<CurrentReleases>('/api/v1/releases', 'Versões indisponíveis', signal)
}

/** Lê uma cópia que a API guarda em memória. O 503 quer dizer que ela ainda não foi montada. */
async function getSnapshot<T>(path: string, unavailableTitle: string, signal?: AbortSignal): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${BASE_URL}${path}`, {
      headers: { Accept: 'application/json, application/problem+json' },
      signal,
    })
  } catch (error) {
    if (signal?.aborted) throw error
    throw new ApiError('network', 'Sem conexão com a API', 'Não foi possível falar com o servidor. Confira a sua conexão e tente de novo.')
  }

  if (response.ok) return (await response.json()) as T
  if (response.status === 503) {
    const problem = await readProblem(response)
    throw new ApiError('unavailable', problem.title ?? unavailableTitle, problem.detail ?? 'Tente de novo em alguns segundos.')
  }
  throw await toApiError(response)
}

async function toApiError(response: Response, texts: ErrorTexts = ANALYSIS_TEXTS): Promise<ApiError> {
  const problem = await readProblem(response)

  if (response.status === 429) {
    const seconds = Number.parseInt(response.headers.get('Retry-After') ?? '', 10)
    return new ApiError(
      'rate-limited',
      problem.title ?? texts.rateLimited[0],
      problem.detail ?? texts.rateLimited[1],
      Number.isFinite(seconds) && seconds > 0 ? seconds : 60,
    )
  }
  if (response.status >= 400 && response.status < 500) {
    return new ApiError('invalid', problem.title ?? texts.invalid[0], problem.detail ?? texts.invalid[1])
  }
  return new ApiError('server', texts.server[0], texts.server[1])
}

async function readProblem(response: Response): Promise<{ title?: string; detail?: string }> {
  try {
    const body = (await response.json()) as { title?: unknown; detail?: unknown }
    return {
      title: typeof body.title === 'string' ? body.title : undefined,
      detail: typeof body.detail === 'string' ? body.detail : undefined,
    }
  } catch {
    return {}
  }
}
