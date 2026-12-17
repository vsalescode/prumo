import type { ReactNode } from 'react'
import { ThemeToggle } from './ThemeToggle'

export function Header({ children }: { children?: ReactNode }) {
  return (
    <header className="header">
      <div className="header-inner">
        <span className="brand">
          <PlumbBob />
          Prumo
        </span>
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
