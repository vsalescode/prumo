import { useCallback, useEffect, useState } from 'react'
import { ApiError, getAlerts } from '../api/client'
import type { AlertEcosystem, AlertKind, AlertReports } from '../api/types'

type State<K extends AlertKind> =
  | { status: 'loading' }
  | { status: 'error'; error: ApiError }
  | { status: 'ready'; report: AlertReports[K] }

/**
 * Respostas já recebidas nesta visita. Voltar para uma aba já vista não espera a rede; a API atualiza a cópia
 * dela a cada 15 minutos, e recarregar a página busca de novo.
 */
const seen = new Map<string, AlertReports[AlertKind]>()

export function useAlerts<K extends AlertKind>(kind: K, ecosystem: AlertEcosystem): State<K> & { retry: () => void } {
  const key = `${kind}|${ecosystem}`
  const [errors, setErrors] = useState<Record<string, ApiError>>({})
  // Muda quando chega uma resposta, para a tela ler de novo o que está em seen.
  const [, setReceived] = useState(0)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    if (seen.has(key)) return
    const controller = new AbortController()
    getAlerts(kind, ecosystem, controller.signal).then(
      (report) => {
        seen.set(key, report)
        setReceived((n) => n + 1)
      },
      (error: unknown) => {
        if (controller.signal.aborted) return
        const apiError = error instanceof ApiError ? error : new ApiError('server', 'Os alertas não carregaram', 'Algo deu errado. Tente de novo.')
        setErrors((current) => ({ ...current, [key]: apiError }))
      },
    )
    return () => controller.abort()
  }, [kind, ecosystem, key, attempt])

  const retry = useCallback(() => {
    setErrors((current) => {
      const next = { ...current }
      delete next[key]
      return next
    })
    setAttempt((n) => n + 1)
  }, [key])

  const report = seen.get(key) as AlertReports[K] | undefined
  const error = errors[key]
  const state: State<K> = report ? { status: 'ready', report } : error ? { status: 'error', error } : { status: 'loading' }
  return { ...state, retry }
}

/** Só para os testes: esquece o que foi buscado. */
export function forgetAlerts() {
  seen.clear()
}
