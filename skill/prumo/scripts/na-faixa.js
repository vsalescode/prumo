// Diz se uma versão está dentro das faixas afetadas de um alerta, no formato que o Prumo devolve (o do GitHub):
// ">= 2.1.1, < 3.3.0", "= 3.0.6", ">= 0". Com mais de uma faixa, a versão é afetada se cair em qualquer uma.
// Uma versão solta ("5.6.1", como no detail do sinal COMPROMISED_VERSIONS) vale como "= 5.6.1".
// Uso: node na-faixa.js <npm|maven|pypi> <versão> "<faixa>" ["<faixa>" ...]
// Saída: uma linha por faixa e uma conclusão. Código 0 quando deu para comparar, 2 quando não deu.
const fs = require('fs')
const path = require('path')
const { execFileSync } = require('child_process')

function fail(message) {
  console.error(message)
  process.exit(2)
}

// npm: o semver que vem dentro do npm, como no node-minimo.js.
function loadSemver() {
  const prefix = path.dirname(process.execPath)
  const candidates = [
    path.join(prefix, 'node_modules', 'npm', 'node_modules', 'semver'),
    path.join(prefix, '..', 'lib', 'node_modules', 'npm', 'node_modules', 'semver'),
    '/usr/share/nodejs/semver',
    '/usr/share/nodejs/npm/node_modules/semver',
  ]
  try {
    candidates.push(require.resolve('semver', { paths: [process.cwd()] }))
  } catch {
    // o projeto não tem semver
  }
  for (const candidate of candidates) {
    try {
      const semver = require(candidate)
      if (typeof semver.compare === 'function') return semver
    } catch {
      // tenta o próximo
    }
  }
  return null
}

// Maven: o ComparableVersion do próprio Maven, que fica no maven-artifact da instalação ou do wrapper.
function findMavenArtifact() {
  const roots = []
  const home = process.env.HOME || process.env.USERPROFILE
  if (home) roots.push(path.join(home, '.m2', 'wrapper', 'dists'))
  if (process.env.MAVEN_HOME) roots.push(path.join(process.env.MAVEN_HOME, 'lib'))
  for (const dir of (process.env.PATH || '').split(path.delimiter)) {
    for (const name of ['mvn', 'mvn.cmd']) {
      const bin = path.join(dir, name)
      if (!fs.existsSync(bin)) continue
      const binDir = path.dirname(fs.realpathSync(bin))
      roots.push(path.join(binDir, '..', 'lib'), path.join(binDir, '..', 'libexec', 'lib')) // libexec: Homebrew
    }
  }
  const found = []
  const walk = (dir, depth) => {
    let entries
    try {
      entries = fs.readdirSync(dir, { withFileTypes: true })
    } catch {
      return
    }
    for (const entry of entries) {
      const full = path.join(dir, entry.name)
      // No Maven do apt, os jars de lib/ são links para /usr/share/java; o statSync segue o link.
      const isFile = entry.isFile() || (entry.isSymbolicLink() && fs.statSync(full, { throwIfNoEntry: false })?.isFile())
      if (isFile && /^maven-artifact-.*\.jar$/.test(entry.name)) found.push(full)
      else if (entry.isDirectory() && depth > 0) walk(full, depth - 1)
    }
  }
  for (const root of roots) walk(root, 4)
  return found[0] || null
}

function javaBin() {
  const exe = process.platform === 'win32' ? 'java.exe' : 'java'
  if (process.env.JAVA_HOME) {
    const bin = path.join(process.env.JAVA_HOME, 'bin', exe)
    if (fs.existsSync(bin)) return bin
  }
  return 'java'
}

function mavenComparator() {
  const jar = findMavenArtifact()
  if (!jar) fail('Não achei o maven-artifact do Maven. Rode um ./mvnw ou mvn uma vez para ele baixar, ou compare à mão.')
  const java = javaBin()
  return (a, b) => {
    let out
    try {
      out = execFileSync(java, ['-cp', jar, 'org.apache.maven.artifact.versioning.ComparableVersion', a, b], {
        encoding: 'utf8',
      })
    } catch {
      fail('Não consegui rodar o java para comparar as versões. Confira o JAVA_HOME.')
    }
    // A saída traz uma linha como "   11.0.27 < 11.0.29".
    const line = out.split('\n').find((l) => /\s(<|>|==)\s/.test(l))
    if (!line) fail(`Saída inesperada do comparador do Maven:\n${out}`)
    if (line.includes(' < ')) return -1
    if (line.includes(' > ')) return 1
    return 0
  }
}

// PyPI: a ordem do PEP 440 para os casos comuns. O que não se encaixa é recusado em vez de comparado no chute.
function parsePep440(raw) {
  const v = raw.trim().toLowerCase().replace(/^v/, '')
  const m = v.match(
    /^(\d+(?:\.\d+)*)(?:[-_.]?(a|alpha|b|beta|c|rc|pre|preview)[-_.]?(\d*))?(?:[-_.]?(?:post|rev|r)[-_.]?(\d*))?(?:[-_.]?dev[-_.]?(\d*))?$/,
  )
  if (!m) fail(`Não sei comparar a versão do PyPI "${raw}" (época, versão local ou formato fora do comum). Compare à mão.`)
  const preKind = { a: 0, alpha: 0, b: 1, beta: 1, c: 2, rc: 2, pre: 2, preview: 2 }
  return {
    release: m[1].split('.').map(Number),
    pre: m[2] === undefined ? null : [preKind[m[2]], Number(m[3] || 0)],
    post: m[4] === undefined ? null : Number(m[4] || 0),
    dev: m[5] === undefined ? null : Number(m[5] || 0),
  }
}

function comparePep440(a, b) {
  const x = parsePep440(a)
  const y = parsePep440(b)
  const len = Math.max(x.release.length, y.release.length)
  for (let i = 0; i < len; i++) {
    const d = (x.release[i] || 0) - (y.release[i] || 0)
    if (d) return Math.sign(d)
  }
  // Na mesma versão base: 1.0.dev1 < 1.0a1 < 1.0 < 1.0.post1.
  const stage = (p) => (p.pre === null && p.post === null && p.dev !== null ? -1 : p.pre ? 0 : 1)
  if (stage(x) !== stage(y)) return Math.sign(stage(x) - stage(y))
  if (x.pre && y.pre) {
    if (x.pre[0] !== y.pre[0]) return Math.sign(x.pre[0] - y.pre[0])
    if (x.pre[1] !== y.pre[1]) return Math.sign(x.pre[1] - y.pre[1])
  }
  const post = (p) => (p.post === null ? -1 : p.post)
  if (post(x) !== post(y)) return Math.sign(post(x) - post(y))
  const dev = (p) => (p.dev === null ? Infinity : p.dev)
  if (dev(x) !== dev(y)) return dev(x) < dev(y) ? -1 : 1
  return 0
}

const [ecosystem, version, ...ranges] = process.argv.slice(2)
if (!ecosystem || !version || ranges.length === 0) {
  fail('Uso: node na-faixa.js <npm|maven|pypi> <versão> "<faixa>" ["<faixa>" ...]')
}

let compare
switch (ecosystem.toLowerCase()) {
  case 'npm': {
    const semver = loadSemver()
    if (!semver) fail('Não achei o semver do npm. Compare à mão.')
    if (!semver.valid(version)) fail(`"${version}" não é uma versão do npm.`)
    // Um limite curto como "2.0" vira "2.0.0"; qualquer outro limite que o semver não entende para o script.
    compare = (a, b) => {
      const bound = semver.valid(b) || (/^\d+(\.\d+)?$/.test(b) ? semver.coerce(b).version : null)
      if (!bound) fail(`"${b}" não é uma versão do npm.`)
      return semver.compare(a, bound)
    }
    break
  }
  case 'maven':
    compare = mavenComparator()
    break
  case 'pypi':
    compare = comparePep440
    break
  default:
    fail(`Ecossistema "${ecosystem}" desconhecido. Use npm, maven ou pypi.`)
}

// Uma faixa é uma lista de condições separadas por vírgula; todas precisam valer.
function inRange(range) {
  const parts = range.split(',').map((p) => p.trim()).filter(Boolean)
  // Uma faixa vazia não diz nada; tratar como afetada daria um alarme sem base.
  if (!parts.length) fail('Faixa vazia. Passe a faixa como a API devolve, como ">= 2.1.1, < 3.3.0".')
  for (const part of parts) {
    // Sem operador, só uma faixa de uma condição: numa lista com vírgula, "1.0" sozinho seria ambíguo.
    const m = part.match(/^(>=|<=|>|<|=)\s*(\S+)$/) || (parts.length === 1 ? part.match(/^()(\S+)$/) : null)
    if (!m) fail(`Não entendi a faixa "${range}". O formato esperado é como ">= 2.1.1, < 3.3.0".`)
    const op = m[1] || '='
    const bound = m[2]
    // ">= 0" é o "desde sempre" do GitHub, e vale para qualquer versão.
    if (op === '>=' && bound === '0') continue
    const d = compare(version, bound)
    const ok = { '>=': d >= 0, '<=': d <= 0, '>': d > 0, '<': d < 0, '=': d === 0 }[op]
    if (!ok) return false
  }
  return true
}

let affected = false
for (const range of ranges) {
  const hit = inRange(range)
  affected = affected || hit
  console.log(`  ${hit ? 'dentro' : 'fora  '}  ${range}`)
}
console.log(affected ? `A versão ${version} está numa faixa afetada.` : `A versão ${version} não está em nenhuma faixa afetada.`)
