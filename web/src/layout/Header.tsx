import { Info, SquareTerminal } from 'lucide-react'
import { useEffect, useRef, type ReactNode } from 'react'
import { routeHref, useRoute, type Page } from './route'
import { ThemeToggle } from './ThemeToggle'

const PAGES: { page: Page; label: string }[] = [
  { page: 'analysis', label: 'Saúde do projeto' },
  { page: 'before-install', label: 'Qual versão instalar' },
  { page: 'package-check', label: 'Esse pacote existe?' },
  { page: 'compromised', label: 'Pacotes maliciosos' },
  { page: 'vulnerabilities', label: 'Vulnerabilidades recentes' },
]

export function Header({ children }: { children?: ReactNode }) {
  const route = useRoute()
  const nav = useRef<HTMLElement>(null)

  // Abaixo de 1280 px a barra de abas rola de lado; sem isso, a aba aberta pode ficar fora da tela. Repete quando a fonte
  // termina de carregar, porque a Geist é mais larga que a fonte de reserva e empurra a aba de novo para fora.
  useEffect(() => {
    let active = true
    const show = () => {
      if (!active) return
      nav.current?.querySelector('[aria-current="page"]')?.scrollIntoView?.({ block: 'nearest', inline: 'nearest' })
    }
    show()
    void document.fonts?.ready.then(show)
    return () => {
      active = false
    }
  }, [route.page])

  return (
    <header className="header">
      <div className="header-inner">
        <a className="brand" href={routeHref('home')} aria-current={route.page === 'home' ? 'page' : undefined}>
          <PlumbBob />
          Prumo
        </a>
        <nav ref={nav} className="header-nav" aria-label="Ferramentas">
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
        <a
          className="icon-button"
          href={routeHref('skill')}
          aria-label="Skill para o Claude Code"
          title="Skill para o Claude Code"
          aria-current={route.page === 'skill' ? 'page' : undefined}
        >
          <SquareTerminal size={18} aria-hidden="true" />
        </a>
        <a
          className="icon-button"
          href={routeHref('about')}
          aria-label="Sobre o Prumo"
          title="Sobre o Prumo"
          aria-current={route.page === 'about' ? 'page' : undefined}
        >
          <Info size={18} aria-hidden="true" />
        </a>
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
