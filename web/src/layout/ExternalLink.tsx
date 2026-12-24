import { ArrowUpRight } from 'lucide-react'
import type { ReactNode } from 'react'

/** Link para fora do Prumo: abre em outra aba e leva a seta que avisa isso. */
export function ExternalLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <a className="about-link" href={href} target="_blank" rel="noreferrer">
      {children}
      <ArrowUpRight size={14} aria-hidden="true" />
    </a>
  )
}
