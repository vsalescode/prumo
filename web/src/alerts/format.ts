import type { AlertEcosystem, CompromisedPackage } from '../api/types'

export const ALERT_ECOSYSTEM_LABEL: Record<AlertEcosystem, string> = { NPM: 'npm', MAVEN: 'Maven', PYPI: 'PyPI' }

/**
 * Faixa do GitHub em texto curto: "= 3.0.6" vira "3.0.6", ">= 0" vira "todas", ">= 2.1.1, < 3.3.0" vira
 * "≥ 2.1.1, < 3.3.0".
 */
export function formatRange(range: string | null): string {
  if (range === null || /^\s*>=?\s*0(\.0)*\s*$/.test(range)) return 'todas'
  const exact = /^\s*=\s*(\S+)\s*$/.exec(range)
  if (exact) return exact[1]
  return range.replace(/>=/g, '≥').replace(/<=/g, '≤').replace(/\s+/g, ' ').trim()
}

export function formatRanges(ranges: string[]): string {
  return ranges.map(formatRange).join(', ')
}

const RELATIVE = new Intl.RelativeTimeFormat('pt-BR', { numeric: 'auto' })

/** Data de publicação: relativa na última semana ("há 3 horas"), absoluta antes disso. */
export function formatPublished(iso: string | null, now = Date.now()): string {
  if (iso === null) return 'data desconhecida'
  const date = new Date(iso)
  const minutes = Math.round((now - date.getTime()) / 60_000)
  if (minutes < 60) return RELATIVE.format(-Math.max(1, minutes), 'minute')
  const hours = Math.round(minutes / 60)
  if (hours < 24) return RELATIVE.format(-hours, 'hour')
  const days = Math.round(hours / 24)
  if (days < 7) return RELATIVE.format(-days, 'day')
  return date.toLocaleDateString('pt-BR', { day: 'numeric', month: 'short', year: 'numeric' })
}

/** A publicação mais antiga da lista, ou null se nenhum alerta tem data. */
export function oldestPublished(items: { publishedAt: string | null }[]): string | null {
  let oldest: string | null = null
  for (const { publishedAt } of items) {
    if (publishedAt !== null && (oldest === null || Date.parse(publishedAt) < Date.parse(oldest))) oldest = publishedAt
  }
  return oldest
}

/** Dia da publicação ("20 de dezembro"), com o ano só quando não é o ano corrente. */
export function formatDay(iso: string, now = new Date()): string {
  const date = new Date(iso)
  const sameYear = date.getFullYear() === now.getFullYear()
  return date.toLocaleDateString('pt-BR', { day: 'numeric', month: 'long', ...(sameYear ? {} : { year: 'numeric' }) })
}

export function formatTime(iso: string): string {
  return new Date(iso).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
}

/** Por que o Prumo trata o pacote como sequestrado: a idade e o tamanho do histórico no registro. */
export function historyNote(pkg: CompromisedPackage): string | null {
  if (pkg.versionCount === null) return null
  const versions = `${pkg.versionCount} ${pkg.versionCount === 1 ? 'versão publicada' : 'versões publicadas'}`
  if (pkg.packageSince === null) return `${versions} no registro`
  const since = new Date(pkg.packageSince).toLocaleDateString('pt-BR', { month: 'short', year: 'numeric' })
  return `No registro desde ${since}, ${versions}`
}
