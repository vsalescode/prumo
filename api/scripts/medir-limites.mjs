// Mede os limites da verificação de pacotes (ADR 0012): idade e downloads de pacotes legítimos contra os malwares
// publicados no GitHub Advisory numa janela de datas.
//
// Uso, a partir da raiz do repositório:
//   node api/scripts/medir-limites.mjs --de 2027-01-05 --ate 2027-01-18 [--saida arquivo.json]
//
// Legítimos: as dependências do web/package-lock.json e 150 nomes de cada lista de populares
// (api/src/main/resources/popular), espaçados entre os 1.000 últimos, que são os menos baixados.
// Malwares: todos os alertas type=malware do npm e do PyPI publicados entre --de e --ate, com os nomes repetidos
// juntados.
//
// Como cada número é contado:
// - idade: dias desde a primeira publicação. No npm é o time.created do registro; no PyPI, o upload mais antigo. Nos
//   legítimos, conta até o dia da medição; nos malwares, até a publicação do alerta, que é quando alguém instalaria;
// - downloads: os da última semana na API do npm. Pacote sem contagem entra como zero, como na regra do Prumo;
// - malware que o npm trocou pelo aviso de segurança (latest terminando em -security) fica fora da conta de downloads,
//   e malware que o registro apagou fica fora da conta de idade.
//
// O resumo sai no terminal e no arquivo de --saida (padrão: docs/medicoes/limites-<data>.json), com a data, a janela,
// o tamanho de cada amostra e os números. Downloads de semana de feriado distorcem a conta.

import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { parseArgs } from 'node:util'

const ROOT = resolve(import.meta.dirname, '../..')
const HEADERS = { 'User-Agent': 'prumo-medicao' }
const TAIL = 1_000
const TAIL_SAMPLE = 150
const NEW_DAYS = 30
const FEW_DOWNLOADS = 1_000
const DAY = 86_400_000

const { values: args } = parseArgs({
  options: { de: { type: 'string' }, ate: { type: 'string' }, saida: { type: 'string' } },
})
const DATE = /^\d{4}-\d{2}-\d{2}$/
if (!DATE.test(args.de ?? '') || !DATE.test(args.ate ?? '') || args.de > args.ate) {
  console.error('uso: node api/scripts/medir-limites.mjs --de AAAA-MM-DD --ate AAAA-MM-DD [--saida arquivo.json]')
  process.exit(1)
}
const measuredAt = new Date()
const output = resolve(args.saida ?? `${ROOT}/docs/medicoes/limites-${measuredAt.toISOString().slice(0, 10)}.json`)

const sleep = (ms) => new Promise((done) => setTimeout(done, ms))

// GET com novas tentativas para 429 e 5xx. Devolve null no 404.
async function getJson(url, extraHeaders = {}) {
  for (let attempt = 1; attempt <= 6; attempt++) {
    const response = await fetch(url, { headers: { ...HEADERS, ...extraHeaders } }).catch(() => null)
    if (response?.status === 404) return null
    if (response?.ok) return { body: await response.json(), headers: response.headers }
    await sleep(response?.status === 429 ? 2_000 * attempt : 1_000)
  }
  throw new Error(`falhou depois de 6 tentativas: ${url}`)
}

async function pool(items, size, fn) {
  const out = []
  let next = 0
  await Promise.all(
    Array.from({ length: size }, async () => {
      while (next < items.length) {
        const index = next++
        out[index] = await fn(items[index])
      }
    }),
  )
  return out
}

const listNames = (file) =>
  readFileSync(file, 'utf8')
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line && !line.startsWith('#'))

// count nomes espaçados por igual entre os últimos `tail` da lista.
function spacedTail(names, tail, count) {
  const last = names.slice(-tail)
  const step = last.length / count
  return Array.from({ length: Math.min(count, last.length) }, (_, i) => last[Math.floor(i * step)])
}

function legitimateSample() {
  const lock = JSON.parse(readFileSync(`${ROOT}/web/package-lock.json`, 'utf8'))
  const front = [
    ...new Set(
      Object.keys(lock.packages)
        .filter(Boolean)
        .map((key) => key.split('node_modules/').pop()),
    ),
  ]
  const popular = `${ROOT}/api/src/main/resources/popular`
  return [
    ...front.map((name) => ({ eco: 'npm', name, group: 'front' })),
    ...spacedTail(listNames(`${popular}/npm.txt`), TAIL, TAIL_SAMPLE).map((name) => ({
      eco: 'npm',
      name,
      group: 'cauda-npm',
    })),
    ...spacedTail(listNames(`${popular}/pypi.txt`), TAIL, TAIL_SAMPLE).map((name) => ({
      eco: 'pypi',
      name,
      group: 'cauda-pypi',
    })),
  ]
}

async function malwareSample() {
  const found = new Map()
  for (const [ghEcosystem, eco] of [
    ['npm', 'npm'],
    ['pip', 'pypi'],
  ]) {
    let url =
      `https://api.github.com/advisories?type=malware&ecosystem=${ghEcosystem}` +
      `&published=${args.de}..${args.ate}&per_page=100`
    while (url) {
      const page = await getJson(url, { Accept: 'application/vnd.github+json' })
      for (const advisory of page?.body ?? []) {
        for (const vulnerability of advisory.vulnerabilities ?? []) {
          const name = vulnerability.package?.name
          // Fica o alerta mais antigo de cada nome, que marca quando o malware foi descoberto: a API devolve do mais
          // novo para o mais antigo, então cada alerta seguinte sobrescreve o anterior.
          if (name) found.set(`${eco}:${name}`, { eco, name, alertAt: advisory.published_at })
        }
      }
      url = page?.headers.get('link')?.match(/<([^>]+)>;\s*rel="next"/)?.[1]
    }
  }
  return [...found.values()]
}

const encodeNpm = (name) => (name.startsWith('@') ? `@${encodeURIComponent(name.slice(1))}` : encodeURIComponent(name))

async function registryInfo(pkg) {
  if (pkg.eco === 'npm') {
    const doc = (await getJson(`https://registry.npmjs.org/${encodeNpm(pkg.name)}`))?.body
    if (!doc) return { ...pkg, exists: false }
    const placeholder = String(doc['dist-tags']?.latest ?? '').endsWith('-security')
    return { ...pkg, exists: true, createdAt: doc.time?.created ?? null, placeholder }
  }
  const doc = (await getJson(`https://pypi.org/pypi/${encodeURIComponent(pkg.name)}/json`))?.body
  if (!doc) return { ...pkg, exists: false }
  const uploads = Object.values(doc.releases ?? {})
    .flat()
    .map((file) => file.upload_time_iso_8601)
    .filter(Boolean)
    .sort()
  return { ...pkg, exists: true, createdAt: uploads[0] ?? null }
}

// Downloads da semana no npm: sem escopo em lotes de 100, com escopo um por um (a API não aceita escopo em lote).
async function weeklyDownloads(names) {
  const counts = new Map()
  const unscoped = names.filter((name) => !name.startsWith('@'))
  for (let i = 0; i < unscoped.length; i += 100) {
    const batch = unscoped.slice(i, i + 100)
    const body = (await getJson(`https://api.npmjs.org/downloads/point/last-week/${batch.join(',')}`))?.body
    for (const name of batch) {
      const count = batch.length === 1 ? body?.downloads : body?.[name]?.downloads
      counts.set(name, count ?? 0)
    }
    await sleep(600)
  }
  for (const name of names.filter((name) => name.startsWith('@'))) {
    const body = (await getJson(`https://api.npmjs.org/downloads/point/last-week/${name}`))?.body
    counts.set(name, body?.downloads ?? 0)
    await sleep(400)
  }
  return counts
}

const ageDays = (from, to) => (Date.parse(to) - Date.parse(from)) / DAY
const share = (part, total) => ({ total, count: part, percent: total ? Math.round((1000 * part) / total) / 10 : null })

const legitimate = await pool(legitimateSample(), 8, registryInfo)
const malware = await pool(await malwareSample(), 8, registryInfo)
const npmAlive = [...legitimate, ...malware].filter((pkg) => pkg.eco === 'npm' && pkg.exists && !pkg.placeholder)
const downloads = await weeklyDownloads([...new Set(npmAlive.map((pkg) => pkg.name))])
for (const pkg of npmAlive) pkg.weekly = downloads.get(pkg.name) ?? 0

const summary = {
  medidoEm: measuredAt.toISOString(),
  janelaDosAlertas: { de: args.de, ate: args.ate },
  limites: { novoDias: NEW_DAYS, poucosDownloads: FEW_DOWNLOADS },
  legitimos: {},
  malware: {},
}
for (const group of ['front', 'cauda-npm', 'cauda-pypi']) {
  const all = legitimate.filter((pkg) => pkg.group === group)
  const dated = all.filter((pkg) => pkg.exists && pkg.createdAt)
  const counted = all.filter((pkg) => pkg.weekly !== undefined)
  summary.legitimos[group] = {
    amostra: all.length,
    semData: all.length - dated.length,
    menosDe30Dias: share(dated.filter((pkg) => ageDays(pkg.createdAt, measuredAt) < NEW_DAYS).length, dated.length),
    ...(counted.length && {
      menosDe1000Downloads: share(counted.filter((pkg) => pkg.weekly < FEW_DOWNLOADS).length, counted.length),
    }),
  }
}
for (const eco of ['npm', 'pypi']) {
  const all = malware.filter((pkg) => pkg.eco === eco)
  const dated = all.filter((pkg) => pkg.exists && pkg.createdAt)
  const entry = {
    pacotes: all.length,
    apagadosDoRegistro: all.filter((pkg) => !pkg.exists).length,
    menosDe30DiasNoAlerta: share(
      dated.filter((pkg) => ageDays(pkg.createdAt, pkg.alertAt) < NEW_DAYS).length,
      dated.length,
    ),
  }
  if (eco === 'npm') {
    const alive = all.filter((pkg) => pkg.weekly !== undefined)
    entry.trocadosPeloAvisoDeSeguranca = all.filter((pkg) => pkg.placeholder).length
    entry.noArMenosDe1000Downloads = share(alive.filter((pkg) => pkg.weekly < FEW_DOWNLOADS).length, alive.length)
    entry.maiorDownloadNoAr = alive.reduce((max, pkg) => Math.max(max, pkg.weekly), 0)
  }
  summary.malware[eco] = entry
}

mkdirSync(dirname(output), { recursive: true })
writeFileSync(output, `${JSON.stringify(summary, null, 2)}\n`)
console.log(JSON.stringify(summary, null, 2))
console.log(`\nresumo gravado em ${output}`)
