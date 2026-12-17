import { ArrowUp, CalendarX2, CircleArrowUp, CircleCheck, CircleHelp, CircleAlert, Info, OctagonAlert, TriangleAlert, type LucideIcon } from 'lucide-react'
import type { Risk } from './assess'
import { RISK_LABEL } from './labels'

const ICON: Record<Risk, LucideIcon> = {
  critical: OctagonAlert,
  high: TriangleAlert,
  medium: CircleAlert,
  'end-of-life': CalendarX2,
  low: Info,
  unrated: Info,
  major: CircleArrowUp,
  minor: ArrowUp,
  patch: ArrowUp,
  unknown: CircleHelp,
  'up-to-date': CircleCheck,
}

/** Etiqueta de estado: o ícone leva a cor e o texto fica na cor do texto, então nunca depende só da cor. */
export function RiskBadge({ risk }: { risk: Risk }) {
  const Icon = ICON[risk]
  return (
    <span className={`risk risk-${risk}`}>
      <Icon size={15} strokeWidth={2.25} aria-hidden="true" className="risk-icon" />
      {RISK_LABEL[risk]}
    </span>
  )
}
