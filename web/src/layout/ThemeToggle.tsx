import { Moon, Sun } from 'lucide-react'
import { useState } from 'react'

type Theme = 'light' | 'dark'

// O index.html já aplica o tema antes do React carregar, para não piscar; aqui só lemos o que ficou.
function currentTheme(): Theme {
  return document.documentElement.dataset.theme === 'dark' ? 'dark' : 'light'
}

export function ThemeToggle() {
  const [theme, setTheme] = useState<Theme>(currentTheme)
  const next: Theme = theme === 'dark' ? 'light' : 'dark'

  function toggle() {
    document.documentElement.dataset.theme = next
    try {
      localStorage.setItem('prumo-theme', next)
    } catch {
      // Sem localStorage (modo privado em alguns navegadores): o tema vale só nesta visita.
    }
    setTheme(next)
  }

  return (
    <button type="button" className="icon-button" onClick={toggle} aria-label={next === 'dark' ? 'Usar tema escuro' : 'Usar tema claro'}>
      {theme === 'dark' ? <Sun size={18} aria-hidden="true" /> : <Moon size={18} aria-hidden="true" />}
    </button>
  )
}
