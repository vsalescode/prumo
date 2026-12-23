import { useCallback, useEffect, useState } from 'react'
import { ApiError, getReleases } from '../api/client'
import type { CurrentReleases } from '../api/types'

type State = { status: 'loading' } | { status: 'error'; error: ApiError } | { status: 'ready'; releases: CurrentReleases }

/**
 * A resposta já recebida nesta visita: voltar para a aba não espera a rede. Vale por 30 minutos, o mesmo tempo
 * que a API deixa guardar, e só quando veio completa; um painel incompleto é buscado de novo.
 */
const REUSE_FOR_MS = 30 * 60 * 1000
let seen: { releases: CurrentReleases; at: number } | null = null

function reusable(): CurrentReleases | null {
  if (!seen || !seen.releases.complete || Date.now() - seen.at > REUSE_FOR_MS) return null
  return seen.releases
}

export function useReleases(): State & { retry: () => void } {
  const [releases, setReleases] = useState<CurrentReleases | null>(reusable)
  const [error, setError] = useState<ApiError | null>(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    if (reusable()) return
    const controller = new AbortController()
    getReleases(controller.signal).then(
      (result) => {
        seen = { releases: result, at: Date.now() }
        setReleases(result)
      },
      (e: unknown) => {
        if (controller.signal.aborted) return
        setError(e instanceof ApiError ? e : new ApiError('server', 'As versões não carregaram', 'Algo deu errado. Tente de novo.'))
      },
    )
    return () => controller.abort()
  }, [attempt])

  const retry = useCallback(() => {
    setError(null)
    setAttempt((n) => n + 1)
  }, [])

  const state: State = releases ? { status: 'ready', releases } : error ? { status: 'error', error } : { status: 'loading' }
  return { ...state, retry }
}

/** Só para os testes: esquece o que foi buscado. */
export function forgetReleases() {
  seen = null
}
