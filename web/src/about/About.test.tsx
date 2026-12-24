import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import App from '../App'

describe('página sobre', () => {
  afterEach(() => {
    window.location.hash = ''
  })

  it('abre pelo botão ao lado do tema e fica marcada como aberta', async () => {
    const user = userEvent.setup()
    render(<App />)

    const about = screen.getByRole('link', { name: 'Sobre o Prumo' })
    expect(about).toHaveAttribute('href', '#/sobre')
    expect(about).not.toHaveAttribute('aria-current')

    await user.click(about)

    expect(await screen.findByRole('heading', { level: 1, name: 'Sobre o Prumo' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Sobre o Prumo' })).toHaveAttribute('aria-current', 'page')
    // A página fica fora das abas: nenhuma delas aparece como aberta.
    const tabs = within(screen.getByRole('navigation', { name: 'Ferramentas' })).getAllByRole('link')
    expect(tabs.filter((tab) => tab.hasAttribute('aria-current'))).toEqual([])
  })

  it('mostra como o projeto foi feito e quem fez, com os links abrindo em outra aba', () => {
    window.location.hash = '#/sobre'
    render(<App />)

    expect(screen.getByRole('heading', { level: 2, name: 'Como foi feito' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: 'Quem fez' })).toBeInTheDocument()
    expect(screen.getByText('João Victor Sales da Silva')).toBeInTheDocument()

    const main = screen.getByRole('main')
    expect(within(main).getByRole('link', { name: 'Código no GitHub' })).toHaveAttribute(
      'href',
      'https://github.com/vsalescode/prumo',
    )
    const contact = ['github.com/vsalescode', 'linkedin.com/in/vsalescode', 'vsalescode.pages.dev']
    for (const name of contact) {
      const link = within(main).getByRole('link', { name })
      expect(link).toHaveAttribute('href', expect.stringContaining(name))
    }
    for (const link of within(main).getAllByRole('link')) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noreferrer')
    }
  })
})
