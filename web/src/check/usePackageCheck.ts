import { useEffect, useMemo, useRef, useState } from 'react'
import { ApiError, checkPackages } from '../api/client'
import type { CheckEcosystem, PackageCheckReport } from '../api/types'
import { isValidName, normalize, parseNames } from './parseNames'

/** O máximo de nomes que a API aceita numa verificação. */
export const MAX_NAMES = 50

/** Depois desse tempo a tela avisa que a verificação pode demorar mais. */
const SLOW_AFTER_MS = 5000

const REGISTRY_NAME: Record<CheckEcosystem, string> = { NPM: 'npm', PYPI: 'PyPI' }

/** O resultado guarda a lista que foi verificada, para a tela saber quando ele não vale mais para a lista atual. */
export interface CheckResult {
  ecosystem: CheckEcosystem
  names: string[]
  report: PackageCheckReport
}

export interface PackageCheckState {
  text: string
  ecosystem: CheckEcosystem
  /** Os nomes que vão para a verificação: os lidos do texto, menos os tirados, mais os acrescentados. */
  names: string[]
  ignored: string[]
  /** Nomes do texto que a pessoa tirou. Ficam à vista, para um nome tirado de uma lista antiga não sumir da nova sem aviso. */
  removedNames: string[]
  result: CheckResult | null
  /** O resultado é de outra lista: a pessoa mexeu nos nomes depois de verificar. */
  stale: boolean
  loading: boolean
  slow: boolean
  error: ApiError | null
  changeText: (text: string) => void
  changeEcosystem: (ecosystem: CheckEcosystem) => void
  remove: (name: string) => void
  restore: (name: string) => void
  /** Acrescenta um ou mais nomes, separados por espaço ou vírgula. Devolve o motivo quando não acrescenta. */
  add: (input: string) => string | null
  submit: () => void
  cancel: () => void
  dismissError: () => void
}

/** O estado da aba fica no App, como o da análise: ir a outra aba e voltar não perde a lista nem o resultado. */
export function usePackageCheck(): PackageCheckState {
  const [text, setText] = useState('')
  const [ecosystem, setEcosystem] = useState<CheckEcosystem>('NPM')
  // Os tirados guardam o nome como estava e só viram chave na hora de comparar, porque a chave muda com o registro:
  // `Flask_Login` vira `flask_login` no npm e `flask-login` no PyPI.
  const [removed, setRemoved] = useState<string[]>([])
  const [added, setAdded] = useState<string[]>([])
  const [result, setResult] = useState<CheckResult | null>(null)
  const [loading, setLoading] = useState(false)
  const [slow, setSlow] = useState(false)
  const [error, setError] = useState<ApiError | null>(null)
  const controller = useRef<AbortController | null>(null)

  useEffect(() => () => controller.current?.abort(), [])

  const parsed = useMemo(() => parseNames(text, ecosystem), [text, ecosystem])

  const names = useMemo(() => {
    const skip = new Set(removed.map((n) => normalize(n, ecosystem)))
    const list: string[] = []
    // Um nome acrescentado no npm pode não valer no PyPI; ele some da lista em vez de derrubar a verificação com 400.
    for (const name of [...parsed.names, ...added.filter((n) => isValidName(n, ecosystem))]) {
      const key = normalize(name, ecosystem)
      if (skip.has(key)) continue
      skip.add(key)
      list.push(name)
    }
    return list
  }, [parsed, added, removed, ecosystem])

  const removedNames = useMemo(() => {
    const keys = new Set(removed.map((n) => normalize(n, ecosystem)))
    return parsed.names.filter((n) => keys.has(normalize(n, ecosystem)))
  }, [parsed, removed, ecosystem])

  const stale =
    result !== null &&
    (result.ecosystem !== ecosystem ||
      result.names.length !== names.length ||
      result.names.some((name, i) => name !== names[i]))

  function changeText(value: string) {
    setText(value)
    const detected = detectEcosystem(value)
    if (detected) setEcosystem(detected)
  }

  function remove(name: string) {
    const key = normalize(name, ecosystem)
    setRemoved((list) => (list.some((n) => normalize(n, ecosystem) === key) ? list : [...list, name]))
    setAdded((list) => list.filter((n) => normalize(n, ecosystem) !== key))
  }

  function restore(name: string) {
    const key = normalize(name, ecosystem)
    setRemoved((list) => list.filter((n) => normalize(n, ecosystem) !== key))
  }

  function add(input: string): string | null {
    const typed = input.split(/[\s,]+/).filter((n) => n !== '')
    if (typed.length === 0) return 'Digite o nome de um pacote.'
    const invalid = typed.filter((n) => !isValidName(n, ecosystem))
    if (invalid.length > 0) {
      const registry = REGISTRY_NAME[ecosystem]
      return invalid.length === 1
        ? `"${invalid[0]}" não é um nome que o ${registry} aceita.`
        : `Estes não são nomes que o ${registry} aceita: ${invalid.join(', ')}.`
    }
    const present = new Set(names.map((n) => normalize(n, ecosystem)))
    const fresh = typed.filter((n) => {
      const key = normalize(n, ecosystem)
      if (present.has(key)) return false
      present.add(key)
      return true
    })
    if (fresh.length === 0) return typed.length === 1 ? `${typed[0]} já está na lista.` : 'Esses nomes já estão na lista.'
    const keys = new Set(fresh.map((n) => normalize(n, ecosystem)))
    setRemoved((list) => list.filter((n) => !keys.has(normalize(n, ecosystem))))
    setAdded((list) => [...list, ...fresh])
    return null
  }

  async function submit() {
    if (names.length === 0 || names.length > MAX_NAMES) return
    const checked = names
    const checkedEcosystem = ecosystem
    controller.current?.abort()
    const current = new AbortController()
    controller.current = current
    setLoading(true)
    setSlow(false)
    setError(null)
    const slowTimer = window.setTimeout(() => setSlow(true), SLOW_AFTER_MS)
    try {
      const report = await checkPackages(checkedEcosystem, checked, current.signal)
      setResult({ ecosystem: checkedEcosystem, names: checked, report })
    } catch (e) {
      if (current.signal.aborted) return
      setError(e instanceof ApiError ? e : new ApiError('server', 'A verificação falhou', 'Algo deu errado. Tente de novo.'))
    } finally {
      window.clearTimeout(slowTimer)
      if (controller.current === current) {
        setLoading(false)
        setSlow(false)
      }
    }
  }

  function cancel() {
    controller.current?.abort()
    setLoading(false)
    setSlow(false)
  }

  return {
    text,
    ecosystem,
    names,
    ignored: parsed.ignored,
    removedNames,
    result,
    stale,
    loading,
    slow,
    error,
    changeText,
    changeEcosystem: setEcosystem,
    remove,
    restore,
    add,
    submit: () => void submit(),
    cancel,
    dismissError: () => setError(null),
  }
}

const PYPI_HINT = /\b(pip3?|pipx|uv|uvx|poetry|pdm)\s+(install|add|run)\b|^\s*\[(project|tool\.poetry)|^[A-Za-z0-9][\w.-]*\s*(==|~=|>=)/m
const NPM_HINT = /\b(npm|pnpm|yarn|bun|npx|bunx)\b|"(dev)?[dD]ependencies"\s*:/

/**
 * O registro pelo jeito do texto: `pip install` e `requirements.txt` são do PyPI, `npm install` e `package.json` são do
 * npm. Só troca quando os sinais apontam para um lado; misturado ou sem sinal, fica a escolha da pessoa.
 */
export function detectEcosystem(text: string): CheckEcosystem | null {
  const pypi = PYPI_HINT.test(text)
  const npm = NPM_HINT.test(text)
  if (pypi === npm) return null
  return pypi ? 'PYPI' : 'NPM'
}
