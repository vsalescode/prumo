import { CircleAlert, RotateCcw, TriangleAlert } from 'lucide-react'
import type { ReactNode } from 'react'
import type { ApiError } from '../api/client'
import type { AlertEcosystem } from '../api/types'
import { Header } from '../layout/Header'
import { routeHref, type Page } from '../layout/route'
import { ALERT_ECOSYSTEM_LABEL, formatTime } from './format'

const ECOSYSTEMS: AlertEcosystem[] = ['NPM', 'MAVEN', 'PYPI']

interface Props {
  page: Exclude<Page, 'analysis'>
  title: string
  lede: ReactNode
  ecosystem: AlertEcosystem
  state: { status: 'loading' } | { status: 'error'; error: ApiError } | { status: 'ready'; updatedAt: string; warnings: string[] }
  onRetry: () => void
  /** Frase a mais no rodapé, sobre o que o Prumo acrescenta aos dados públicos. */
  sourceNote?: ReactNode
  children?: ReactNode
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

        {state.status === 'loading' && <Skeleton />}

        {state.status === 'error' && (
          <div className="alert" role="alert">
            <CircleAlert size={18} className="alert-icon" aria-hidden="true" />
            <div>
              <p className="alert-title">{state.error.title}</p>
              <p className="alert-body">{state.error.message}</p>
            </div>
            <button type="button" className="button button-secondary" onClick={onRetry}>
              <RotateCcw size={15} aria-hidden="true" />
              Tentar de novo
            </button>
          </div>
        )}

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

function Skeleton() {
  return (
    <div className="skeleton" aria-busy="true" aria-live="polite">
      <span className="visually-hidden">Carregando os alertas</span>
      {Array.from({ length: 6 }, (_, i) => (
        <div key={i} className="skeleton-row" aria-hidden="true">
          <span className="skeleton-bar" style={{ width: `${28 + ((i * 17) % 30)}%` }} />
          <span className="skeleton-bar skeleton-bar-short" />
        </div>
      ))}
    </div>
  )
}
