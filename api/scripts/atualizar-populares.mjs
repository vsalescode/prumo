// Gera as listas de pacotes populares que a verificação usa para acusar nome parecido com um pacote famoso.
//
// Uso, a partir da raiz do repositório: node api/scripts/atualizar-populares.mjs
//
// npm: os nomes do pacote npm-high-impact (MIT), que reúne os pacotes com 1 milhão de downloads por semana ou 500
// dependentes. O script baixa o pacote do registro, confere o hash, lê a lista como texto e apaga o que baixou.
// PyPI: os 15 mil projetos mais baixados no mês passado, pela consulta pública às estatísticas de download do PyPI
// no servidor de demonstração do ClickHouse.
//
// Os arquivos saem em api/src/main/resources/popular, um nome por linha, do mais popular para o menos, com a fonte
// e a data no cabeçalho (linhas com #).

import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

const OUT = resolve(import.meta.dirname, '../src/main/resources/popular')
const PYPI_TOTAL = 15_000
// O servidor de demonstração devolve no máximo 10 mil linhas por consulta.
const PYPI_PAGE = 10_000

async function npmNames() {
  const meta = await (await fetch('https://registry.npmjs.org/npm-high-impact/latest')).json()
  const tarball = Buffer.from(await (await fetch(meta.dist.tarball)).arrayBuffer())
  // O registro publica o sha512 do pacote; o que chegou tem de bater antes de ser aberto.
  const [algorithm, expected] = meta.dist.integrity.split('-')
  if (algorithm !== 'sha512' || createHash('sha512').update(tarball).digest('base64') !== expected) {
    throw new Error('o pacote npm-high-impact baixado não confere com o hash publicado no registro')
  }
  const dir = mkdtempSync(join(tmpdir(), 'prumo-populares-'))
  try {
    writeFileSync(join(dir, 'pacote.tgz'), tarball)
    execFileSync('tar', ['-xzf', 'pacote.tgz'], { cwd: dir })
    // A lista é lida como texto, sem executar o código do pacote: lib/top.js é um array de nomes entre aspas simples.
    const source = readFileSync(join(dir, 'package', 'lib', 'top.js'), 'utf8')
    const names = [...source.slice(source.indexOf('['), source.lastIndexOf(']')).matchAll(/'([^'\\\n]+)'/g)].map((m) => m[1])
    if (names.length < 10_000) throw new Error(`lista do npm-high-impact veio estranha: ${names.length} nomes`)
    const license = readFileSync(join(dir, 'package', 'license'), 'utf8').trim().split(/\r?\n/)
    return { version: meta.version, license, names }
  } finally {
    rmSync(dir, { recursive: true, force: true })
  }
}

async function pypiNames() {
  const now = new Date()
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
    const body = await response.json()
    if (!response.ok || body.exception || !Array.isArray(body.data) || body.data.length === 0) {
      throw new Error(`consulta ao ClickHouse falhou (${response.status}): ${body.exception ?? 'sem linhas'}`)
    }
    names.push(...body.data.map((row) => row.project))
  }
  if (names.length !== PYPI_TOTAL) throw new Error(`esperava ${PYPI_TOTAL} projetos do PyPI, vieram ${names.length}`)
  return { month: month.slice(0, 7), names }
}

function write(file, header, names) {
  const lines = [...header.map((line) => (line ? `# ${line}` : '#')), ...names]
  writeFileSync(join(OUT, file), lines.join('\n') + '\n')
  console.log(`${file}: ${names.length} nomes`)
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
