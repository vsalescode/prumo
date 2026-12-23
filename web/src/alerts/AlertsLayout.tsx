import { TriangleAlert } from 'lucide-react'
import type { ReactNode } from 'react'
import type { ApiError } from '../api/client'
import type { AlertEcosystem } from '../api/types'
import { Header } from '../layout/Header'
import { LoadError, Skeleton } from '../layout/PageStates'
import { routeHref, type Page } from '../layout/route'
import { ALERT_ECOSYSTEM_LABEL, formatDay, formatTime } from './format'

const ECOSYSTEMS: AlertEcosystem[] = ['NPM', 'MAVEN', 'PYPI']

interface Props {
  page: Exclude<Page, 'home' | 'analysis' | 'before-install'>
  title: string
  lede: ReactNode
  ecosystem: AlertEcosystem
  state:
    | { status: 'loading' }
    | { status: 'error'; error: ApiError }
    | { status: 'ready'; updatedAt: string; warnings: string[]; coverage: Coverage }
  onRetry: () => void
  /** Frase a mais no rodapé, sobre o que o Prumo acrescenta aos dados públicos. */
  sourceNote?: ReactNode
  children?: ReactNode
}

/** Quantos alertas a aba tem e desde quando: a lista é só a dos mais recentes, não o histórico inteiro. */
export interface Coverage {
  count: number
  since: string | null
}

/** Moldura das abas de alertas: título, escolha do ecossistema, hora da atualização e os estados de carga. */
export function AlertsLayout({ page, title, lede, ecosystem, state, onRetry, sourceNote, children }: Props) {
  return (
    <>
      <Header />
      <main className="alerts">
        <h1 className="alerts-title">{title}</h1>
        <p className="alerts-lede">{lede}</p>

        <div className="alerts-toolbar">
          <div className="segmented" role="radiogroup" aria-label="Ecossistema">
            {ECOSYSTEMS.map((eco) => (
              <button
                key={eco}
                type="button"
                role="radio"
                aria-checked={eco === ecosystem}
                className="segmented-option segmented-option-sans"
                onClick={() => {
                  window.location.hash = routeHref(page, eco)
                }}
              >
                {ALERT_ECOSYSTEM_LABEL[eco]}
              </button>
            ))}
          </div>
          {state.status === 'ready' && (
            <p className="alerts-updated">
              Atualizado às <time dateTime={state.updatedAt}>{formatTime(state.updatedAt)}</time>, a partir do{' '}
              <a href="https://github.com/advisories" target="_blank" rel="noreferrer">
                GitHub Advisory Database
                <span className="visually-hidden"> (abre em nova aba)</span>
              </a>
            </p>
          )}
        </div>

        {state.status === 'ready' && state.coverage.count > 0 && (
          <p className="alerts-coverage">
            {coverageText(state.coverage, ALERT_ECOSYSTEM_LABEL[ecosystem])}
          </p>
        )}

        {state.status === 'ready' && state.warnings.length > 0 && (
          <div className="alert alert-warning" role="status">
            <TriangleAlert size={18} className="alert-icon" aria-hidden="true" />
            <div>
              <p className="alert-title">Lista incompleta</p>
              <ul className="alert-list">
                {state.warnings.map((w) => (
                  <li key={w}>{w}</li>
                ))}
              </ul>
            </div>
          </div>
        )}

        {state.status === 'loading' && <Skeleton label="Carregando os alertas" />}

        {state.status === 'error' && <LoadError error={state.error} onRetry={onRetry} />}

        {state.status === 'ready' && children}

        <footer className="alerts-source">
          <p>
            Todos os dados desta página são públicos. Os alertas vêm do{' '}
            <a href="https://github.com/advisories" target="_blank" rel="noreferrer">
              GitHub Advisory Database
              <span className="visually-hidden"> (abre em nova aba)</span>
            </a>{' '}
            e o histórico dos pacotes, dos registros npm, Maven Central e PyPI. O Prumo só reúne e repassa essas informações: a
            análise de cada alerta é de quem o publicou, e o link de cada um leva à fonte.
            {sourceNote && <> {sourceNote}</>}
          </p>
        </footer>
      </main>
    </>
  )
}

function coverageText({ count, since }: Coverage, ecosystemLabel: string): string {
  // Não dá para saber se o ecossistema tem mais alertas que os buscados, então o texto diz como a lista é feita em vez
  // de afirmar que ela está cortada.
  const intro = 'O Prumo busca no GitHub só os alertas mais recentes, até 100 por ecossistema.'
  const what = count === 1 ? `Nesta lista está 1 alerta do ${ecosystemLabel}` : `Nesta lista estão ${count} alertas do ${ecosystemLabel}`
  if (since === null) return `${intro} ${what}.`
  const when = count === 1 ? `publicado em ${formatDay(since)}` : `publicados desde ${formatDay(since)}`
  return `${intro} ${what}, ${when}. Se houver alertas mais antigos que esses, eles ficam de fora.`
}
