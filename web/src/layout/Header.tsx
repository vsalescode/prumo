import type { ReactNode } from 'react'
import { routeHref, useRoute, type Page } from './route'
import { ThemeToggle } from './ThemeToggle'

const PAGES: { page: Page; label: string }[] = [
  { page: 'analysis', label: 'Saúde do projeto' },
  { page: 'before-install', label: 'Qual versão instalar' },
  { page: 'compromised', label: 'Pacotes maliciosos' },
  { page: 'vulnerabilities', label: 'Vulnerabilidades recentes' },
]

export function Header({ children }: { children?: ReactNode }) {
  const route = useRoute()
  return (
    <header className="header">
      <div className="header-inner">
        <a className="brand" href={routeHref('home')} aria-current={route.page === 'home' ? 'page' : undefined}>
          <PlumbBob />
          Prumo
        </a>
        <nav className="header-nav" aria-label="Ferramentas">
          {PAGES.map(({ page, label }) => (
            <a
              key={page}
              // As abas de alertas mantêm o ecossistema escolhido ao trocar de uma para a outra.
              href={routeHref(page, route.ecosystem)}
              className="header-link"
              aria-current={route.page === page ? 'page' : undefined}
            >
              {label}
            </a>
          ))}
        </nav>
        <div className="header-content">{children}</div>
        <ThemeToggle />
      </div>
    </header>
  )
}

function PlumbBob() {
  return (
    <svg className="brand-mark" viewBox="0 0 16 20" aria-hidden="true">
      <path d="M8 0v7" stroke="currentColor" strokeWidth="1.5" />
      <path d="M4.5 7h7L8 19.5z" fill="currentColor" />
    </svg>
  )
}
