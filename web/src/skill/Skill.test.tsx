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

  it('abre pela aba do cabeçalho e fica marcada como aberta', async () => {
    const user = userEvent.setup()
    render(<App />)

    const tabs = () => within(screen.getByRole('navigation', { name: 'Ferramentas' }))
    const skill = tabs().getByRole('link', { name: 'Skill para o Claude' })
    expect(skill).toHaveAttribute('href', '#/skill-claude-code')

    await user.click(skill)

    expect(await screen.findByRole('heading', { level: 1, name: 'Skill para o Claude Code' })).toBeInTheDocument()
    // Cada tela monta o próprio cabeçalho, então a aba é buscada de novo depois de trocar.
    expect(tabs().getByRole('link', { name: 'Skill para o Claude' })).toHaveAttribute('aria-current', 'page')
    expect(tabs().getAllByRole('link').filter((tab) => tab.hasAttribute('aria-current'))).toHaveLength(1)
  })

  it('mostra os comandos de instalação do bash e do PowerShell, baixando os três arquivos da main', () => {
    window.location.hash = '#/skill-claude-code'
    render(<App />)

    const bash = screen.getByRole('figure', { name: 'Comandos para o bash' })
    expect(bash).toHaveTextContent(`curl -fsSL ${RAW}/SKILL.md -o ~/.claude/skills/prumo/SKILL.md`)
    expect(bash).toHaveTextContent(`${RAW}/scripts/node-minimo.js -o ~/.claude/skills/prumo/scripts/node-minimo.js`)
    expect(bash).toHaveTextContent(`${RAW}/scripts/na-faixa.js -o ~/.claude/skills/prumo/scripts/na-faixa.js`)

    const powershell = screen.getByRole('figure', { name: 'Comandos para o PowerShell' })
    expect(powershell).toHaveTextContent('New-Item -ItemType Directory -Force "$HOME\\.claude\\skills\\prumo\\scripts"')
    expect(powershell).toHaveTextContent(`curl.exe -fsSL ${RAW}/SKILL.md -o "$HOME\\.claude\\skills\\prumo\\SKILL.md"`)
    expect(powershell).toHaveTextContent(
      `curl.exe -fsSL ${RAW}/scripts/na-faixa.js -o "$HOME\\.claude\\skills\\prumo\\scripts\\na-faixa.js"`,
    )

    for (const link of within(screen.getByRole('main')).getAllByRole('link')) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noreferrer')
    }
  })

  it('avisa que o código é aberto, com o link da skill e o das issues', () => {
    window.location.hash = '#/skill-claude-code'
    render(<App />)

    const section = screen.getByRole('region', { name: 'Código aberto' })
    expect(section).toHaveTextContent('O código do Prumo é aberto, sob a licença MIT, e o da skill também.')
    expect(within(section).getByRole('link', { name: /Ver o código da skill/ })).toHaveAttribute(
      'href',
      'https://github.com/vsalescode/prumo/tree/main/skill/prumo',
    )
    expect(within(section).getByRole('link', { name: /Abrir uma issue/ })).toHaveAttribute(
      'href',
      'https://github.com/vsalescode/prumo/issues',
    )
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
