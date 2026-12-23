import { ExternalLink } from 'lucide-react'

/** Link para o alerta no GitHub Advisory Database. */
export function SourceLink({ url }: { url: string }) {
  return (
    <a href={url} target="_blank" rel="noreferrer" className="detail-link">
      Ver no GitHub <ExternalLink size={13} aria-hidden="true" />
      <span className="visually-hidden">(abre em nova aba)</span>
    </a>
  )
}
