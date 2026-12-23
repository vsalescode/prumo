import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { dependency, report, vulnerability } from './test/fixtures'

function respondWith(status: number, body: object, headers: Record<string, string> = {}) {
  vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response(JSON.stringify(body), { status, headers }))))
}

const sample = report(
  [
    dependency({ coordinate: 'lodash' }),
    dependency({ coordinate: 'react', update: 'MAJOR', declaredVersion: '17.0.2', latestVersion: '19.1.0', score: 75 }),
    dependency({
      coordinate: 'minimist',
      declaredVersion: '1.2.5',
      latestVersion: '1.2.8',
      update: 'PATCH',
      score: 37,
      vulnerabilities: [vulnerability({ severity: 'CRITICAL', aliases: ['CVE-2021-44906'], fixedIn: '1.2.6', summary: 'Poluição de protótipo' })],
    }),
  ],
  { score: 59, grade: 'F' },
)

describe('App', () => {
  beforeEach(() => {
    window.location.hash = '#/saude-do-projeto'
  })
  afterEach(() => {
    window.location.hash = ''
  })

  it('cola um exemplo, analisa e mostra o que atualizar primeiro', async () => {
    const user = userEvent.setup()
    respondWith(200, sample)
    render(<App />)

    await user.click(screen.getByRole('button', { name: 'package.json antigo' }))
    expect(screen.getByRole('radio', { name: 'package.json' })).toBeChecked()
    await user.click(screen.getByRole('button', { name: 'Analisar package.json' }))

    expect(await screen.findByRole('heading', { name: 'Atualize primeiro' })).toBeInTheDocument()
    expect(screen.getByText('59')).toBeInTheDocument()
    expect(screen.getByLabelText('Conceito F')).toBeInTheDocument()
    expect(screen.getByText(/Limitada a 59 por uma vulnerabilidade crítica/)).toBeInTheDocument()
    expect(within(screen.getByRole('complementary')).getByText(/Analisado às/)).toBeInTheDocument()

    const rows = within(screen.getAllByRole('table')[0]).getAllByRole('row').slice(1)
    expect(rows[0]).toHaveTextContent('minimist')
    expect(rows[0]).toHaveTextContent('Crítica')
    expect(rows[0]).toHaveTextContent('−63')
    expect(rows[1]).toHaveTextContent('react')

    expect(screen.getByText('Em dia', { selector: 'summary' })).toBeInTheDocument()
  })

  it('abre a linha para mostrar a vulnerabilidade', async () => {
    const user = userEvent.setup()
    respondWith(200, sample)
    render(<App />)

    await user.type(screen.getByLabelText('Manifesto'), '{{}')
    await user.click(screen.getByRole('button', { name: /^Analisar/ }))
    const toggle = await screen.findByRole('button', { name: /minimist/ })

    expect(screen.queryByText('Poluição de protótipo')).not.toBeVisible()
    await user.click(toggle)
    expect(toggle).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByText('Poluição de protótipo')).toBeVisible()
    expect(screen.getByRole('link', { name: /Ver no OSV/ })).toHaveAttribute('href', expect.stringContaining('osv.dev'))
  })

  it('mostra só as vulnerabilidades mais graves até pedir para ver todas', async () => {
    const user = userEvent.setup()
    const many = ['LOW', 'CRITICAL', 'MEDIUM', 'HIGH', 'MEDIUM'].map((severity, i) =>
      vulnerability({ id: `GHSA-${i}`, aliases: [`CVE-2024-000${i}`], severity: severity as 'LOW', summary: `Falha ${severity} ${i}` }),
    )
    respondWith(200, report([dependency({ coordinate: 'log4j', score: 0, vulnerabilities: many })], { score: 0, grade: 'F' }))
    render(<App />)

    await user.type(screen.getByLabelText('Manifesto'), '{{}')
    await user.click(screen.getByRole('button', { name: /^Analisar/ }))
    await user.click(await screen.findByRole('button', { name: /log4j/ }))

    const items = () => screen.getAllByRole('listitem').filter((li) => li.className === 'detail-item')
    expect(items().map((li) => li.textContent)).toEqual([
      expect.stringContaining('CVE-2024-0001'),
      expect.stringContaining('CVE-2024-0003'),
      expect.stringContaining('CVE-2024-0002'),
    ])
    await user.click(screen.getByRole('button', { name: 'Ver mais 2 vulnerabilidades' }))
    expect(items()).toHaveLength(5)
  })

  it('junta as herdadas num grupo que aponta o parent', async () => {
    const user = userEvent.setup()
    const inherited = (coordinate: string) =>
      dependency({ coordinate, declaredVersion: null, versionStatus: 'INHERITED', resolvedVersion: null, update: 'UNKNOWN', score: null })
    respondWith(
      200,
      report(
        [
          dependency({ coordinate: 'org.springframework.boot:spring-boot-starter-parent', scope: 'parent', declaredVersion: '3.2.0', update: 'MAJOR', score: 75 }),
          inherited('org.springframework.boot:spring-boot-starter-webmvc'),
          inherited('org.postgresql:postgresql'),
          dependency({ coordinate: 'com.acme:util', declaredVersion: '${util.version}', versionStatus: 'UNRESOLVED', resolvedVersion: null, update: 'UNKNOWN', score: null }),
        ],
        { type: 'MAVEN', score: 75, grade: 'C' },
      ),
    )
    render(<App />)

    await user.type(screen.getByLabelText('Manifesto'), '<project/>')
    await user.click(screen.getByRole('button', { name: /^Analisar/ }))

    const group = (await screen.findByText('Versão herdada', { selector: 'summary' })).closest('details')!
    expect(group).not.toHaveAttribute('open')
    expect(within(group).getAllByRole('row').slice(1)).toHaveLength(2)
    expect(group).toHaveTextContent('Para atualizá-las, atualize o parent spring-boot-starter-parent 3.2.0.')

    const unknown = screen.getByText('Sem informação', { selector: 'summary' }).closest('details')!
    expect(within(unknown).getAllByRole('row').slice(1)).toHaveLength(1)
    expect(unknown).toHaveTextContent('util')
  })

  it('filtra pelo estado escolhido', async () => {
    const user = userEvent.setup()
    respondWith(200, sample)
    render(<App />)

    await user.type(screen.getByLabelText('Manifesto'), '{{}')
    await user.click(screen.getByRole('button', { name: /^Analisar/ }))
    await user.click(await screen.findByRole('button', { name: /Vulneráveis/ }))

    const rows = within(screen.getByRole('table')).getAllByRole('row').slice(1)
    expect(rows).toHaveLength(1)
    expect(rows[0]).toHaveTextContent('minimist')
  })

  it('mostra quanto esperar quando passa do limite de análises', async () => {
    const user = userEvent.setup()
    respondWith(429, { title: 'Muitas análises seguidas', detail: 'x' }, { 'Retry-After': '30' })
    render(<App />)

    await user.type(screen.getByLabelText('Manifesto'), '<project/>')
    await user.click(screen.getByRole('button', { name: /^Analisar/ }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Muitas análises seguidas')
    expect(alert).toHaveTextContent('Você pode analisar de novo em 30 s.')
    expect(screen.getByRole('button', { name: 'Analisar pom.xml' })).toBeDisabled()
  })

  it('avisa quando o relatório saiu incompleto', async () => {
    const user = userEvent.setup()
    respondWith(200, report([dependency()], { complete: false, warnings: ['O OSV.dev não respondeu; vulnerabilidades ficaram de fora.'] }))
    render(<App />)

    await user.type(screen.getByLabelText('Manifesto'), '{{}')
    await user.click(screen.getByRole('button', { name: /^Analisar/ }))

    const status = await screen.findByRole('status')
    expect(status).toHaveTextContent('Relatório parcial')
    expect(status).toHaveTextContent('O OSV.dev não respondeu')
  })
})
