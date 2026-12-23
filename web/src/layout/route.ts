import { useEffect, useState } from 'react'
import type { AlertEcosystem } from '../api/types'

export type Page = 'analysis' | 'before-install' | 'compromised' | 'vulnerabilities'

/** Páginas que mostram um ecossistema por vez e guardam a escolha na URL. */
export const ECOSYSTEM_PAGES: Page[] = ['compromised', 'vulnerabilities']

export interface Route {
  page: Page
  ecosystem: AlertEcosystem
}

/** Caminho de cada página no hash da URL, para o link abrir na aba certa e o voltar do navegador funcionar. */
export const PAGE_PATH: Record<Page, string> = {
  analysis: '#/',
  'before-install': '#/antes-de-instalar',
  compromised: '#/comprometidos',
  vulnerabilities: '#/vulnerabilidades',
}

const ECOSYSTEM_PARAM: Record<AlertEcosystem, string> = { NPM: 'npm', MAVEN: 'maven', PYPI: 'pypi' }

export function parseRoute(hash: string): Route {
  const [path, query = ''] = hash.split('?')
  const page = (Object.keys(PAGE_PATH) as Page[]).find((p) => p !== 'analysis' && PAGE_PATH[p] === path) ?? 'analysis'
  const param = new URLSearchParams(query).get('ecossistema')
  const ecosystem = (Object.keys(ECOSYSTEM_PARAM) as AlertEcosystem[]).find((e) => ECOSYSTEM_PARAM[e] === param) ?? 'NPM'
  return { page, ecosystem }
}

export function routeHref(page: Page, ecosystem?: AlertEcosystem): string {
  if (!ECOSYSTEM_PAGES.includes(page) || !ecosystem) return PAGE_PATH[page]
  return `${PAGE_PATH[page]}?ecossistema=${ECOSYSTEM_PARAM[ecosystem]}`
}

export function useRoute(): Route {
  const [route, setRoute] = useState(() => parseRoute(window.location.hash))
  useEffect(() => {
    const update = () => setRoute(parseRoute(window.location.hash))
    window.addEventListener('hashchange', update)
    return () => window.removeEventListener('hashchange', update)
  }, [])
  return route
}
