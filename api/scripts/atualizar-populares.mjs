// Gera as listas de pacotes populares que a verificação usa para acusar nome parecido com um pacote famoso.
//
// Uso, a partir da raiz do repositório: node api/scripts/atualizar-populares.mjs
//
// npm: os nomes do pacote npm-high-impact (MIT), que reúne os pacotes com 1 milhão de downloads por semana ou 500
// dependentes, na versão fixada abaixo. O script baixa o pacote, confere o hash fixado, lê a lista como texto e apaga
// o que baixou.
// PyPI: os 15 mil projetos mais baixados no mês passado, pela consulta pública às estatísticas de download do PyPI
// no servidor de demonstração do ClickHouse.
//
// Os arquivos saem em api/src/main/resources/popular, um nome por linha, do mais popular para o menos, com a fonte
// e a data no cabeçalho (linhas com #).

import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { existsSync, lstatSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

const OUT = resolve(import.meta.dirname, '../src/main/resources/popular')
// Versão fixada do npm-high-impact e o sha512 dela, como o registro publica em dist.integrity. Para atualizar a lista,
// troque os três campos pela versão nova e confira o que entrou e saiu na saída do script.
const NPM_HIGH_IMPACT = {
  version: '1.14.0',
  tarball: 'https://registry.npmjs.org/npm-high-impact/-/npm-high-impact-1.14.0.tgz',
  sha512: 'FNj2WFIotQzT3l8owcQ8HRKWn4Aw93RjPF9JvvOjShkzdYu3BxHC2LlK99Q/EQtOm3AjNsjv7n1SjRR8zu8aZA==',
}
// Nome válido no npm, com escopo opcional. Os antigos podem ter maiúscula (JSONStream) e até começar com hífen (o
// pacote "-").
const NPM_NAME = /^(@[a-z0-9][a-z0-9._~-]*\/)?[a-z0-9-][a-z0-9._~-]*$/i
const PYPI_TOTAL = 15_000
// O servidor de demonstração devolve no máximo 10 mil linhas por consulta.
const PYPI_PAGE = 10_000

async function npmNames() {
  const response = await fetch(NPM_HIGH_IMPACT.tarball)
  if (!response.ok) throw new Error(`download do npm-high-impact falhou: HTTP ${response.status}`)
  const tarball = Buffer.from(await response.arrayBuffer())
  // O hash fica fixo aqui, e não vem do registro: uma versão nova só entra quando alguém muda os dois de propósito.
  if (createHash('sha512').update(tarball).digest('base64') !== NPM_HIGH_IMPACT.sha512) {
    throw new Error('o pacote npm-high-impact baixado não confere com o hash fixado no script')
  }
  const dir = mkdtempSync(join(tmpdir(), 'prumo-populares-'))
  try {
    writeFileSync(join(dir, 'pacote.tgz'), tarball)
    execFileSync('tar', ['-xzf', 'pacote.tgz'], { cwd: dir })
    const source = readRegularFile(join(dir, 'package', 'lib', 'top.js'))
    const license = readRegularFile(join(dir, 'package', 'license')).trim().split(/\r?\n/)
    // A lista é lida como texto, sem executar o código do pacote: lib/top.js é um array de nomes entre aspas simples.
    const names = [...source.slice(source.indexOf('['), source.lastIndexOf(']')).matchAll(/'([^'\\\n]+)'/g)].map((m) => m[1])
    if (names.length < 10_000) throw new Error(`lista do npm-high-impact veio estranha: ${names.length} nomes`)
    const invalid = names.filter((name) => !NPM_NAME.test(name))
    if (invalid.length > 0) throw new Error(`nomes que o npm não aceita na lista: ${invalid.slice(0, 5).join(', ')}`)
    return { version: NPM_HIGH_IMPACT.version, license, names }
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

/** Lê um arquivo extraído do pacote, recusando link: um tarball montado à mão poderia apontar para um arquivo local. */
function readRegularFile(path) {
  if (!lstatSync(path).isFile()) throw new Error(`${path} no pacote não é um arquivo comum`)
  return readFileSync(path, 'utf8')
}

async function pypiNames() {
  const now = new Date()
  // Os dados de um mês ainda chegam nos primeiros dias do seguinte; antes disso o ranking sairia torto, sem erro.
  if (now.getUTCDate() < 3) throw new Error('rode a partir do dia 3: os downloads do mês passado ainda estão chegando')
  const month = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - 1, 1)).toISOString().slice(0, 10)
  const names = []
  for (let offset = 0; offset < PYPI_TOTAL; offset += PYPI_PAGE) {
    const limit = Math.min(PYPI_PAGE, PYPI_TOTAL - offset)
    const query = `SELECT project, SUM(count) AS downloads FROM pypi.pypi_downloads_per_month
      WHERE month = '${month}' GROUP BY project ORDER BY downloads DESC, project LIMIT ${limit} OFFSET ${offset}`
    const response = await fetch('https://sql-clickhouse.clickhouse.com/?user=demo&default_format=JSON', {
      method: 'POST',
      body: query,
    })
    // Em erro o ClickHouse responde texto puro, mesmo pedindo JSON: lê como texto para não perder a mensagem.
    const text = await response.text()
    if (!response.ok) throw new Error(`consulta ao ClickHouse falhou (HTTP ${response.status}): ${text.slice(0, 500)}`)
    const body = JSON.parse(text)
    if (body.exception || !Array.isArray(body.data) || body.data.length === 0) {
      throw new Error(`consulta ao ClickHouse falhou: ${body.exception ?? 'sem linhas'}`)
    }
    names.push(...body.data.map((row) => row.project))
  }
  if (names.length !== PYPI_TOTAL) throw new Error(`esperava ${PYPI_TOTAL} projetos do PyPI, vieram ${names.length}`)
  return { month: month.slice(0, 7), names }
}

function write(file, header, names) {
  const path = join(OUT, file)
  // O que entrou e saiu em relação à lista anterior, para quem atualiza conferir antes do commit.
  const before = existsSync(path) ? new Set(readFileSync(path, 'utf8').split('\n').filter((l) => l && !l.startsWith('#'))) : new Set()
  const after = new Set(names)
  const added = names.filter((name) => !before.has(name))
  const removed = [...before].filter((name) => !after.has(name))
  const lines = [...header.map((line) => (line ? `# ${line}` : '#')), ...names]
  writeFileSync(path, lines.join('\n') + '\n')
  console.log(`${file}: ${names.length} nomes, ${added.length} entraram, ${removed.length} saíram`)
  if (added.length > 0) console.log(`  entraram: ${added.slice(0, 20).join(', ')}${added.length > 20 ? ', ...' : ''}`)
}

mkdirSync(OUT, { recursive: true })
const today = new Date().toISOString().slice(0, 10)
const npm = await npmNames()
write(
  'npm.txt',
  [
    `Pacotes populares do npm, gerado em ${today} por api/scripts/atualizar-populares.mjs.`,
    `Fonte: npm-high-impact ${npm.version} (https://github.com/wooorm/npm-high-impact), 1 milhão de downloads por semana ou 500 dependentes.`,
    'Licença da lista, copiada do pacote:',
    '',
    ...npm.license,
  ],
  npm.names,
)
const pypi = await pypiNames()
write(
  'pypi.txt',
  [
    `Projetos mais baixados do PyPI em ${pypi.month}, gerado em ${today} por api/scripts/atualizar-populares.mjs.`,
    'Fonte: estatísticas públicas de download do PyPI no servidor de demonstração do ClickHouse',
    '(https://sql-clickhouse.clickhouse.com, tabela pypi.pypi_downloads_per_month).',
  ],
  pypi.names,
)
