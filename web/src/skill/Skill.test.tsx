import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from '../App'

const RAW = 'https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo'

describe('página da skill', () => {
  afterEach(() => {
    window.location.hash = ''
    vi.restoreAllMocks()
  })

  it('abre pelo botão ao lado do Sobre e fica marcada como aberta', async () => {
    const user = userEvent.setup()
    render(<App />)

    const skill = screen.getByRole('link', { name: 'Skill para o Claude Code' })
    expect(skill).toHaveAttribute('href', '#/skill-claude-code')

    await user.click(skill)

    expect(await screen.findByRole('heading', { level: 1, name: 'Skill para o Claude Code' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Skill para o Claude Code' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: 'Sobre o Prumo' })).not.toHaveAttribute('aria-current')
    const tabs = within(screen.getByRole('navigation', { name: 'Ferramentas' })).getAllByRole('link')
    expect(tabs.filter((tab) => tab.hasAttribute('aria-current'))).toEqual([])
  })

  it('mostra os comandos de instalação do bash e do PowerShell, baixando os dois arquivos da main', () => {
    window.location.hash = '#/skill-claude-code'
    render(<App />)

    const bash = screen.getByRole('figure', { name: 'Comandos para o bash' })
    expect(bash).toHaveTextContent(`curl -fsSL ${RAW}/SKILL.md -o ~/.claude/skills/prumo/SKILL.md`)
    expect(bash).toHaveTextContent(`${RAW}/scripts/node-minimo.js -o ~/.claude/skills/prumo/scripts/node-minimo.js`)

    const powershell = screen.getByRole('figure', { name: 'Comandos para o PowerShell' })
    expect(powershell).toHaveTextContent('New-Item -ItemType Directory -Force "$HOME\\.claude\\skills\\prumo\\scripts"')
    expect(powershell).toHaveTextContent(`curl.exe -fsSL ${RAW}/SKILL.md -o "$HOME\\.claude\\skills\\prumo\\SKILL.md"`)

    for (const link of within(screen.getByRole('main')).getAllByRole('link')) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noreferrer')
    }
  })

  it('copia o bloco inteiro e avisa', async () => {
    const user = userEvent.setup()
    window.location.hash = '#/skill-claude-code'
    render(<App />)
    const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue()

    const bash = screen.getByRole('figure', { name: 'Comandos para o bash' })
    await user.click(within(bash).getByRole('button', { name: 'Copiar' }))

    expect(writeText).toHaveBeenCalledWith(expect.stringMatching(/^mkdir -p ~\/\.claude\/skills\/prumo\/scripts\ncurl /))
    expect(within(bash).getByRole('button', { name: 'Copiado' })).toBeInTheDocument()
    expect(within(bash).getByRole('status')).toHaveTextContent('Comandos copiados.')
  })

  it('pede para copiar à mão quando o navegador recusa', async () => {
    const user = userEvent.setup()
    window.location.hash = '#/skill-claude-code'
    render(<App />)
    vi.spyOn(navigator.clipboard, 'writeText').mockRejectedValue(new Error('negado'))

    const powershell = screen.getByRole('figure', { name: 'Comandos para o PowerShell' })
    await user.click(within(powershell).getByRole('button', { name: 'Copiar' }))

    expect(within(powershell).getByRole('status')).toHaveTextContent('Não deu para copiar. Selecione o texto e copie à mão.')
    expect(within(powershell).getByRole('button', { name: 'Copiar' })).toBeInTheDocument()
  })
})
