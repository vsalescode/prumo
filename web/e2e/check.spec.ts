import { expect, test } from '@playwright/test'

test('abre Esse pacote existe? pela tela inicial, confere os nomes e verifica', async ({ page }) => {
  let sent: unknown = null
  await page.route('**/api/v1/package-checks', (route) => {
    sent = route.request().postDataJSON()
    return route.fulfill({
      json: {
        ecosystem: 'NPM',
        packages: [
          { name: 'express', verdict: 'ESTABLISHED', signals: [], suggestion: null, unavailable: [] },
          { name: 'expresss-validator', verdict: 'NOT_FOUND', signals: [], suggestion: 'express-validator', unavailable: [] },
        ],
      },
    })
  })
  await page.goto('/')

  await page.getByRole('main').getByRole('link', { name: /Esse pacote existe/ }).click()
  await page.getByLabel('Texto com os pacotes').fill('Claro! Instale com:\n\nnpm install express expresss-validator')
  await expect(page.getByRole('button', { name: 'Tirar expresss-validator da lista' })).toBeVisible()
  await page.getByRole('button', { name: 'Verificar 2 pacotes' }).click()

  await expect(page.getByText('Você quis dizer express-validator?')).toBeVisible()
  expect(sent).toEqual({ ecosystem: 'NPM', names: ['express', 'expresss-validator'] })
  await expect(page).toHaveURL(/#\/esse-pacote-existe$/)

  // A tabela vira blocos no celular, sem rolar de lado.
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
  expect(overflow).toBeLessThanOrEqual(0)
})
