import type { Verdict } from '../api/types'
import { VERDICT } from './labels'

/** Etiqueta do veredito: o ícone leva a cor e o texto diz o veredito, então nunca depende só da cor. */
export function VerdictBadge({ verdict }: { verdict: Verdict }) {
  const { label, Icon } = VERDICT[verdict]
  return (
    <span className={`risk verdict-${verdict.toLowerCase()}`}>
      <Icon size={15} strokeWidth={2.25} aria-hidden="true" className="risk-icon" />
      {label}
    </span>
  )
}
