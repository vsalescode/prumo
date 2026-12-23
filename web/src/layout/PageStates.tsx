import { CircleAlert, RotateCcw } from 'lucide-react'
import type { ApiError } from '../api/client'

/** Linhas cinzas no lugar da lista enquanto a resposta não chega. */
export function Skeleton({ label }: { label: string }) {
  return (
    <div className="skeleton" aria-busy="true" aria-live="polite">
      <span className="visually-hidden">{label}</span>
      {Array.from({ length: 6 }, (_, i) => (
        <div key={i} className="skeleton-row" aria-hidden="true">
          <span className="skeleton-bar" style={{ width: `${28 + ((i * 17) % 30)}%` }} />
          <span className="skeleton-bar skeleton-bar-short" />
        </div>
      ))}
    </div>
  )
}

/** A página não carregou: o que houve e um botão para tentar de novo. */
export function LoadError({ error, onRetry }: { error: ApiError; onRetry: () => void }) {
  return (
    <div className="alert" role="alert">
      <CircleAlert size={18} className="alert-icon" aria-hidden="true" />
      <div>
        <p className="alert-title">{error.title}</p>
        <p className="alert-body">{error.message}</p>
      </div>
      <button type="button" className="button button-secondary" onClick={onRetry}>
        <RotateCcw size={15} aria-hidden="true" />
        Tentar de novo
      </button>
    </div>
  )
}
