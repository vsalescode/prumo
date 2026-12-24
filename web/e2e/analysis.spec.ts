import { expect, test, type Page } from '@playwright/test'

const report = {
  id: '00000000-0000-0000-0000-000000000000',
  type: 'NPM',
  analyzedAt: '2026-12-16T14:32:00Z',
  score: 59,
  grade: 'F',
  complete: true,
  summary: { total: 3, upToDate: 1, outdated: 2, vulnerable: 1, endOfLife: 0, unknown: 0 },
  warnings: [],
  dependencies: [
    {
      coordinate: 'react',
      scope: 'compile',
      declaredVersion: '17.0.2',
      versionStatus: 'DECLARED',
      resolvedVersion: '17.0.2',
      latestVersion: '19.1.0',
      update: 'MAJOR',
      vulnerabilities: [],
      support: null,
      score: 75,
    },
    {
      coordinate: 'minimist',
      scope: 'compile',
      declaredVersion: '1.2.5',
      versionStatus: 'DECLARED',
      resolvedVersion: '1.2.5',
      latestVersion: '1.2.8',
      update: 'PATCH',
      vulnerabilities: [
        {
          id: 'GHSA-xvch-5gv4-984h',
          summary: 'Prototype Pollution in minimist',
          severity: 'CRITICAL',
          aliases: ['CVE-2021-44906'],
          fixedIn: '1.2.6',
          fixedWithinRange: false,
          url: 'https://osv.dev/vulnerability/GHSA-xvch-5gv4-984h',
        },
      ],
      support: null,
      score: 37,
    },
    {
      coordinate: 'lodash',
      scope: 'compile',
      declaredVersion: '4.17.21',
      versionStatus: 'DECLARED',
      resolvedVersion: '4.17.21',
      latestVersion: '4.17.21',
      update: 'NONE',
      vulnerabilities: [],
      support: null,
      score: 100,
    },
  ],
}

async function mockApi(page: Page, status = 200, body: object = report, headers: Record<string, string> = {}) {
  await page.route('**/api/v1/analyses', (route) =>
    route.fulfill({ status, contentType: status === 200 ? 'application/json' : 'application/problem+json', headers, body: JSON.stringify(body) }),
  )
}

test('cola um exemplo, analisa e abre a vulnerabilidade', async ({ page }) => {
  await mockApi(page)
  await page.goto('/#/saude-do-projeto')

  await page.getByRole('button', { name: 'package.json antigo' }).click()
  await page.getByRole('button', { name: 'Analisar package.json' }).click()

  await expect(page.getByRole('heading', { name: 'Atualize primeiro' })).toBeVisible()
  await expect(page.getByLabel('Conceito F')).toBeVisible()
  await expect(page.getByText(/Limitada a 59 por uma vulnerabilidade crítica/)).toBeVisible()

  const toggle = page.getByRole('button', { name: /minimist/ })
  await toggle.click()
  await expect(page.getByText('Prototype Pollution in minimist')).toBeVisible()
  await expect(page.getByRole('link', { name: /Ver no OSV/ })).toHaveAttribute('href', /osv\.dev/)

  await page.getByRole('button', { name: /Nova análise/ }).click()
  await expect(page.getByRole('textbox', { name: 'Manifesto' })).toHaveValue(/"minimist"/)
})

test('o resumo do relatório cabe inteiro no cabeçalho acima de 1280 px', async ({ page, isMobile }) => {
  test.skip(isMobile, 'Largura de computador')
  // Acima de 1280 px o cabeçalho para de crescer, e as seis abas não deixam espaço para o resumo na mesma linha.
  await page.setViewportSize({ width: 1440, height: 900 })
  await mockApi(page)
  await page.goto('/#/saude-do-projeto')
  await page.getByRole('button', { name: 'package.json antigo' }).click()
  await page.getByRole('button', { name: 'Analisar package.json' }).click()

  const meta = page.locator('.report-meta')
  await expect(meta).toContainText('3 dependências')
  // O resumo esconde o que não cabe de dois jeitos: corta na largura ou manda o item para uma segunda linha, que a altura
  // fixa esconde. Os dois precisam caber.
  const size = await meta.evaluate((el) => ({ w: el.clientWidth, sw: el.scrollWidth, h: el.clientHeight, sh: el.scrollHeight }))
  expect(size.w).toBeGreaterThanOrEqual(size.sw)
  expect(size.h).toBeGreaterThanOrEqual(size.sh)
})

test('mostra a mensagem da API quando o manifesto é inválido', async ({ page }) => {
  await mockApi(page, 400, { title: 'Manifesto inválido', detail: 'O pom.xml não pode ter DOCTYPE.' })
  await page.goto('/#/saude-do-projeto')

  await page.getByRole('textbox', { name: 'Manifesto' }).fill('<!DOCTYPE x><project/>')
  await page.getByRole('button', { name: 'Analisar pom.xml' }).click()

  const alert = page.getByRole('alert')
  await expect(alert).toContainText('Manifesto inválido')
  await expect(alert).toContainText('O pom.xml não pode ter DOCTYPE.')
  await expect(alert).toBeInViewport()
})

test('troca o tema e lembra a escolha', async ({ page }) => {
  await page.goto('/#/saude-do-projeto')
  const before = await page.evaluate(() => document.documentElement.dataset.theme)

  await page.getByRole('button', { name: /Usar tema/ }).click()
  await page.reload()

  expect(await page.evaluate(() => document.documentElement.dataset.theme)).not.toBe(before)
})

test('abre Pacotes maliciosos pela tela inicial e troca de ecossistema', async ({ page }) => {
  const compromised = (ecosystem: string, name: string) => ({
    ecosystem,
    updatedAt: '2026-12-23T10:15:00Z',
    complete: true,
    warnings: [],
    packages: [
      {
        advisoryId: 'GHSA-3qrm-jmpj-x547',
        name,
        affectedRanges: ['= 3.0.6'],
        kind: 'HIJACKED',
        summary: `Malicious code in ${name}`,
        details: 'An injected block runs on import.',
        publishedAt: '2026-12-22T12:30:47Z',
        url: 'https://github.com/advisories/GHSA-3qrm-jmpj-x547',
        packageSince: '2019-06-16T07:50:40Z',
        versionCount: 154,
      },
    ],
  })
  await page.route('**/api/v1/alerts/compromised?ecosystem=NPM', (route) => route.fulfill({ json: compromised('NPM', 'chalk') }))
  await page.route('**/api/v1/alerts/compromised?ecosystem=PYPI', (route) => route.fulfill({ json: compromised('PYPI', 'pymilvus') }))
  await page.goto('/')

  // Da tela inicial, pelo caminho da lista, e não pelo cabeçalho.
  await page.getByRole('main').getByRole('link', { name: /Pacotes maliciosos/ }).click()
  await expect(page.getByRole('heading', { name: 'chalk' })).toBeVisible()

  await page.getByRole('radio', { name: 'PyPI' }).click()
  await expect(page.getByRole('heading', { name: 'pymilvus' })).toBeVisible()
  await expect(page).toHaveURL(/#\/pacotes-maliciosos\?ecossistema=pypi$/)
  await expect(page.getByText(/No registro desde .* 2019, 154 versões publicadas/)).toBeVisible()

  await page.goBack()
  await expect(page.getByRole('heading', { name: 'chalk' })).toBeVisible()
})
