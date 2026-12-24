import { useEffect, useState } from 'react'
import type { AlertEcosystem } from '../api/types'

export type Page =
  | 'home'
  | 'analysis'
  | 'before-install'
  | 'package-check'
  | 'compromised'
  | 'vulnerabilities'
  | 'about'
  | 'skill'

/** Páginas que mostram um ecossistema por vez e guardam a escolha na URL. */
export const ECOSYSTEM_PAGES: Page[] = ['compromised', 'vulnerabilities']

export interface Route {
  page: Page
  ecosystem: AlertEcosystem
}

/** Caminho de cada página no hash da URL, para o link abrir na aba certa e o voltar do navegador funcionar. */
export const PAGE_PATH: Record<Page, string> = {
  home: '#/',
  analysis: '#/saude-do-projeto',
  'before-install': '#/qual-versao-instalar',
  'package-check': '#/esse-pacote-existe',
  compromised: '#/pacotes-maliciosos',
  vulnerabilities: '#/vulnerabilidades-recentes',
  about: '#/sobre',
  skill: '#/skill-claude-code',
}

/** Caminhos dos nomes antigos das abas, para link já compartilhado continuar abrindo a aba certa. */
const OLD_PATH: Record<string, Page> = {
  '#/antes-de-instalar': 'before-install',
  '#/comprometidos': 'compromised',
  '#/vulnerabilidades': 'vulnerabilities',
}

const ECOSYSTEM_PARAM: Record<AlertEcosystem, string> = { NPM: 'npm', MAVEN: 'maven', PYPI: 'pypi' }

export function parseRoute(hash: string): Route {
  const [path, query = ''] = hash.split('?')
  const page = (Object.keys(PAGE_PATH) as Page[]).find((p) => PAGE_PATH[p] === path) ?? OLD_PATH[path] ?? 'home'
  const param = new URLSearchParams(query).get('ecossistema')
  const ecosystem = (Object.keys(ECOSYSTEM_PARAM) as AlertEcosystem[]).find((e) => ECOSYSTEM_PARAM[e] === param) ?? 'NPM'
  return { page, ecosystem }
}

export function routeHref(page: Page, ecosystem?: AlertEcosystem): string {
  if (!ECOSYSTEM_PAGES.includes(page) || !ecosystem) return PAGE_PATH[page]
  return `${PAGE_PATH[page]}?ecossistema=${ECOSYSTEM_PARAM[ecosystem]}`
}

/** Troca um endereço antigo pelo novo na barra, sem criar entrada no histórico. */
function replaceOldPath() {
  const [path, query] = window.location.hash.split('?')
  const page = OLD_PATH[path]
  if (page) window.history.replaceState(null, '', PAGE_PATH[page] + (query ? `?${query}` : ''))
}

export function useRoute(): Route {
  const [route, setRoute] = useState(() => {
    replaceOldPath()
    return parseRoute(window.location.hash)
  })
  useEffect(() => {
    const update = () => {
      replaceOldPath()
      setRoute(parseRoute(window.location.hash))
    }
    window.addEventListener('hashchange', update)
    return () => window.removeEventListener('hashchange', update)
  }, [])
  return route
}
