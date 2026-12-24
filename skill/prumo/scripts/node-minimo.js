// Lê o package-lock.json e diz, para cada versão principal do Node, a menor versão que satisfaz o "engines" de
// todos os pacotes instalados, ou quais pacotes a bloqueiam.
// Uso: node node-minimo.js [caminho/do/package-lock.json] [--todos]
// Usa o semver que vem dentro do npm da própria instalação do Node, então não instala nada.
const fs = require('fs')
const path = require('path')

function loadSemver() {
  const prefix = path.dirname(process.execPath)
  const candidates = [
    path.join(prefix, 'node_modules', 'npm', 'node_modules', 'semver'), // Windows
    path.join(prefix, '..', 'lib', 'node_modules', 'npm', 'node_modules', 'semver'), // Linux e macOS
  ]
  for (const candidate of candidates) {
    try {
      return require(candidate)
    } catch {
      // tenta o próximo
    }
  }
  return null
}

const semver = loadSemver()
if (!semver) {
  console.error('Não achei o semver do npm. Leia os intervalos de "engines.node" do lockfile à mão.')
  process.exit(2)
}

const args = process.argv.slice(2)
const showAll = args.includes('--todos')
const lockPath = path.resolve(args.find((a) => !a.startsWith('--')) || 'package-lock.json')
if (!fs.existsSync(lockPath)) {
  console.error(`Não achei ${lockPath}. Passe o caminho do package-lock.json do projeto.`)
  process.exit(2)
}
const lock = JSON.parse(fs.readFileSync(lockPath, 'utf8'))
if (!lock.packages) {
  console.error('Lockfile sem o campo "packages" (lockfileVersion 1). Rode com um lockfile da versão 2 ou 3.')
  process.exit(2)
}

const deps = Object.entries(lock.packages)
  .filter(([key, info]) => key && info.engines && typeof info.engines.node === 'string' && !info.optional)
  .map(([key, info]) => ({ name: key.replace(/^.*node_modules\//, ''), range: info.engines.node, dev: Boolean(info.dev) }))

// A menor versão dentro da versão principal que o intervalo aceita, ou null se ele não aceita nenhuma.
function minInMajor(range, major) {
  let parsed
  try {
    parsed = new semver.Range(range)
  } catch {
    return undefined // intervalo que o semver não entende: fica de fora
  }
  let best = null
  for (const set of parsed.set) {
    const comparators = set.map((c) => c.value).filter(Boolean).join(' ')
    const bounded = `${comparators} >=${major}.0.0 <${major + 1}.0.0-0`.trim()
    const min = semver.minVersion(bounded)
    if (min && semver.satisfies(min, bounded) && (!best || semver.lt(min, best))) best = min
  }
  return best
}

// Para cada versão principal, a menor versão aceita por todos, ou os pacotes que não aceitam nenhuma.
function report(scope) {
  const lines = []
  let restricted = false
  for (let major = 14; major <= 30; major++) {
    let floor = semver.parse(`${major}.0.0`)
    const blockers = []
    for (const dep of scope) {
      const min = minInMajor(dep.range, major)
      if (min === undefined) continue
      if (min === null) blockers.push(dep)
      else if (semver.gt(min, floor)) floor = min
    }
    if (blockers.length || floor.version !== `${major}.0.0`) restricted = true
    if (blockers.length) {
      const shown = showAll ? blockers : blockers.slice(0, 3)
      const list = shown.map((d) => `${d.name} (${d.range})`).join(', ')
      lines.push(`  Node ${major}: não serve; ${blockers.length} pacote(s) não aceitam${showAll ? ': ' : ', ex.: '}${list}`)
    } else {
      lines.push(`  Node ${major}: serve a partir da ${floor.version}`)
    }
  }
  console.log(restricted ? lines.join('\n') : '  nenhum pacote restringe a versão do Node')
}

console.log(`${deps.length} pacotes declaram engines.node (os opcionais, como binários de outra plataforma, ficam de fora).`)
console.log('\nTodas as dependências, inclusive as de desenvolvimento (vale para instalar, testar e fazer o build):')
report(deps)
console.log('\nSó as dependências de produção (vale para rodar o código publicado em Node):')
report(deps.filter((d) => !d.dev))
