import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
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
      '#/esse-pacote-existe',
      '#/pacotes-maliciosos',
      '#/vulnerabilidades-recentes',
      '#/skill-claude-code',
    ])
    // O nome do link é só o título, e a descrição fica como explicação.
    expect(paths[0]).toHaveAccessibleName('Saúde do projeto')
    expect(paths[0]).toHaveAccessibleDescription(/Cole o pom.xml ou o package.json/)
  })

  it('vai e volta da tela inicial sem perder o que foi colado', async () => {
    const user = userEvent.setup()
    window.location.hash = '#/saude-do-projeto'
    render(<App />)
    await user.type(screen.getByLabelText('Manifesto'), 'abc')

    await user.click(screen.getByRole('link', { name: 'Prumo' }))
    await screen.findByRole('heading', { level: 1, name: 'Seu projeto está no prumo?' })
    await user.click(within(screen.getByRole('main')).getByRole('link', { name: 'Saúde do projeto' }))

    expect(await screen.findByLabelText('Manifesto')).toHaveValue('abc')
  })

  it('a marca do cabeçalho volta para a tela inicial', () => {
    window.location.hash = '#/saude-do-projeto'
    render(<App />)

    expect(screen.getByRole('link', { name: 'Prumo' })).toHaveAttribute('href', '#/')
    expect(screen.getByRole('link', { name: 'Saúde do projeto' })).toHaveAttribute('aria-current', 'page')
  })

  it.each([
    ['#/antes-de-instalar', 'Qual versão instalar'],
    ['#/comprometidos?ecossistema=pypi', 'Pacotes maliciosos'],
    ['#/comprometidos', 'Pacotes maliciosos'],
    ['#/vulnerabilidades', 'Vulnerabilidades recentes'],
  ])('o endereço antigo %s ainda abre a aba %s', (hash, tab) => {
    window.location.hash = hash
    render(<App />)

    expect(screen.getByRole('link', { name: tab })).toHaveAttribute('aria-current', 'page')
    // O endereço passa a ser o novo, e o ecossistema escolhido continua.
    expect(window.location.hash).not.toBe(hash)
    if (hash.includes('?')) expect(window.location.hash).toBe('#/pacotes-maliciosos?ecossistema=pypi')
  })

  it('um endereço desconhecido cai na tela inicial', () => {
    window.location.hash = '#/nao-existe'
    render(<App />)

    expect(screen.getByRole('heading', { level: 1, name: 'Seu projeto está no prumo?' })).toBeInTheDocument()
  })
})
