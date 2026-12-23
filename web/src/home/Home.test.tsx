import { render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import App from '../App'

describe('tela inicial', () => {
  afterEach(() => {
    window.location.hash = ''
  })

  it('abre quando o endereço não tem aba e leva a cada uma', () => {
    render(<App />)

    expect(screen.getByRole('heading', { level: 1, name: 'Seu projeto está no prumo?' })).toBeInTheDocument()
    const paths = within(screen.getByRole('main')).getAllByRole('link')
    expect(paths.map((link) => link.getAttribute('href'))).toEqual([
      '#/saude-do-projeto',
      '#/qual-versao-instalar',
      '#/pacotes-maliciosos',
      '#/vulnerabilidades-recentes',
    ])
    expect(within(paths[0]).getByText('Saúde do projeto')).toBeInTheDocument()
  })

  it('a marca do cabeçalho volta para a tela inicial', () => {
    window.location.hash = '#/saude-do-projeto'
    render(<App />)

    expect(screen.getByRole('link', { name: 'Prumo' })).toHaveAttribute('href', '#/')
    expect(screen.getByRole('link', { name: 'Saúde do projeto' })).toHaveAttribute('aria-current', 'page')
  })

  it.each([
    ['#/antes-de-instalar', 'Qual versão instalar'],
    ['#/comprometidos', 'Pacotes maliciosos'],
    ['#/vulnerabilidades', 'Vulnerabilidades recentes'],
  ])('o endereço antigo %s ainda abre a aba %s', (hash, tab) => {
    window.location.hash = hash
    render(<App />)

    expect(screen.getByRole('link', { name: tab })).toHaveAttribute('aria-current', 'page')
  })

  it('um endereço desconhecido cai na tela inicial', () => {
    window.location.hash = '#/nao-existe'
    render(<App />)

    expect(screen.getByRole('heading', { level: 1, name: 'Seu projeto está no prumo?' })).toBeInTheDocument()
  })
})
