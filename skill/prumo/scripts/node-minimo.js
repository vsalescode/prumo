// Lê o package-lock.json (ou o pnpm-lock.yaml) e diz, para cada versão principal do Node, a menor versão que
// satisfaz o "engines" de todos os pacotes instalados, ou quais pacotes a bloqueiam.
// Uso: node node-minimo.js [caminho/do/package-lock.json ou pnpm-lock.yaml] [--todos] [--ate=N]
// --ate=N leva a lista até o Node N (a versão mais nova lançada), mesmo que nenhum intervalo cite essa versão.
// Usa o semver que vem dentro do npm da própria instalação do Node, então não instala nada.
const fs = require('fs')
const path = require('path')

function loadSemver() {
  const prefix = path.dirname(process.execPath)
  const candidates = [
    path.join(prefix, 'node_modules', 'npm', 'node_modules', 'semver'), // Windows
    path.join(prefix, '..', 'lib', 'node_modules', 'npm', 'node_modules', 'semver'), // Linux e macOS
    '/usr/share/nodejs/semver', // Node e npm instalados pelo apt (Debian, Ubuntu)
    '/usr/share/nodejs/npm/node_modules/semver',
  ]
  try {
    candidates.push(require.resolve('semver', { paths: [process.cwd()] })) // o do próprio projeto, se tiver
  } catch {
    // o projeto não tem semver
  }
  for (const candidate of candidates) {
    try {
      const semver = require(candidate)
      if (typeof semver.minVersion === 'function') return semver // versões antigas não têm minVersion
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
const ateArg = args.find((a) => a.startsWith('--ate='))
const ate = ateArg ? Number(ateArg.slice('--ate='.length)) : 0
if (ateArg && !(Number.isInteger(ate) && ate > 0)) {
  console.error(`"${ateArg}" não é uma versão principal do Node. Use, por exemplo, --ate=26.`)
  process.exit(2)
}
const lockArg = args.find((a) => !a.startsWith('--'))
const lockPath = path.resolve(lockArg || (fs.existsSync('pnpm-lock.yaml') && !fs.existsSync('package-lock.json') ? 'pnpm-lock.yaml' : 'package-lock.json'))
if (!fs.existsSync(lockPath)) {
  console.error(`Não achei ${lockPath}. Passe o caminho do package-lock.json ou do pnpm-lock.yaml do projeto.`)
  process.exit(2)
}

// npm: cada pacote do lockfile traz o engines e as marcas dev e optional.
function readNpmLock(text) {
  const lock = JSON.parse(text)
  if (!lock.packages) {
    console.error('Lockfile sem o campo "packages" (lockfileVersion 1). Rode com um lockfile da versão 2 ou 3.')
    process.exit(2)
  }
  return Object.entries(lock.packages)
    .filter(([key, info]) => key && info.engines && typeof info.engines.node === 'string' && !info.optional)
    .map(([key, info]) => ({
      name: key.replace(/^.*node_modules\//, ''),
      range: info.engines.node,
      // devOptional: o npm marca assim o pacote que é de desenvolvimento por um caminho e opcional por outro
      dev: Boolean(info.dev || info.devOptional),
    }))
}

// pnpm (lockfile 9): o engines fica em "packages", e as ligações entre pacotes em "snapshots". O pnpm não marca o
// que é de desenvolvimento, então o script segue as dependências de produção de cada importer (o projeto e, num
// workspace, cada pacote dele) e chama de desenvolvimento o que não foi alcançado. Lê o YAML por linhas, no formato
// que o pnpm grava, para não depender de biblioteca.
function readPnpmLock(text) {
  const version = (text.match(/^lockfileVersion:\s*'?([\d.]+)/m) || [])[1]
  if (!version || Number(version) < 9) {
    console.error(`O script lê o pnpm-lock.yaml da versão 9 (pnpm 9 e 10); este é da versão ${version || 'desconhecida'}. Leia os engines à mão.`)
    process.exit(2)
  }
  const unquote = (k) => k.replace(/^'(.*)'$|^"(.*)"$/, '$1$2')
  const splitKey = (key) => {
    const at = key.indexOf('@', 1)
    return { name: key.slice(0, at), version: key.slice(at + 1) }
  }
  const stripPeers = (v) => v.replace(/\(.*$/, '')
  // A chave de uma dependência. Um alias grava o pacote real no valor ("string-width-cjs: string-width@4.2.3"), e aí
  // o valor já é a chave; senão, a chave é o nome com a versão.
  const target = (dep, v) => {
    const value = stripPeers(unquote(v))
    return /^(@[^/@]+\/)?[^@/]+@/.test(value) ? value : `${unquote(dep)}@${value}`
  }
  const packages = new Map() // nome@versão -> intervalo do engines.node
  const optional = new Set() // nome@versão que só entram como opcionais, como os binários de outra plataforma
  const links = new Map() // nome@versão -> [nome@versão]
  const roots = [] // nome@versão das dependências de produção dos importers
  let section = null
  let current = null
  let field = null
  let importerField = null
  let importerDep = null
  for (const line of text.split(/\r?\n/)) {
    if (/^\S/.test(line)) {
      section = line.replace(/:.*$/, '')
      current = null
      continue
    }
    const indent = line.match(/^ */)[0].length
    const body = line.trim()
    if (!body) continue
    if (section === 'importers') {
      if (indent === 4) importerField = body.replace(/:$/, '')
      else if (indent === 6) importerDep = unquote(body.replace(/:$/, ''))
      else if (indent === 8 && body.startsWith('version:') && /^(dependencies|optionalDependencies)$/.test(importerField)) {
        const v = body.slice('version:'.length).trim()
        if (!v.startsWith('link:')) roots.push(target(importerDep, v))
      }
    } else if (section === 'packages' || section === 'snapshots') {
      if (indent === 2) {
        current = stripPeers(unquote(body.replace(/:( \{\})?$/, '')))
        field = null
        if (section === 'packages') packages.set(current, null)
        else if (!links.has(current)) links.set(current, [])
      } else if (current && indent === 4) {
        field = body.replace(/:.*$/, '')
        const node = section === 'packages' && body.match(/^engines:.*\bnode:\s*(?:'([^']*)'|"([^"]*)"|([^,}]+))/)
        if (node) packages.set(current, (node[1] ?? node[2] ?? node[3]).trim())
        // O pnpm marca em snapshots o que só entra como opcional; o npm deixa esses de fora, e o script também.
        if (section === 'snapshots' && body === 'optional: true') optional.add(current)
      } else if (current && indent === 6 && section === 'snapshots' && /^(dependencies|optionalDependencies)$/.test(field)) {
        const [dep, v] = body.split(/:\s+/)
        links.get(current).push(target(dep, v))
      }
    }
  }
  const prod = new Set()
  const queue = [...roots]
  while (queue.length) {
    const key = queue.pop()
    if (prod.has(key)) continue
    prod.add(key)
    queue.push(...(links.get(key) || []))
  }
  return [...packages]
    .filter(([key, range]) => range && !optional.has(key))
    .map(([key, range]) => ({ name: splitKey(key).name, range, dev: !prod.has(key) }))
}

const lockText = fs.readFileSync(lockPath, 'utf8')
const deps = /\.ya?ml$/.test(lockPath) ? readPnpmLock(lockText) : readNpmLock(lockText)

// A menor versão dentro da versão principal que o intervalo aceita, ou null se ele não aceita nenhuma.
function minInMajor(range, major) {
  let parsed
  try {
    parsed = new semver.Range(range)
  } catch {
    return undefined // intervalo que o semver não entende: fica de fora
  }
  let best = null
  // Cada conjunto do intervalo (separado por ||) tem seu próprio mínimo; vale o menor deles.
  for (const set of parsed.set) {
    const comparators = set.map((c) => c.value).filter(Boolean).join(' ')
    const bounded = `${comparators} >=${major}.0.0 <${major + 1}.0.0-0`.trim()
    const min = semver.minVersion(bounded)
    if (min && semver.satisfies(min, bounded) && (!best || semver.lt(min, best))) best = min
  }
  return best
}

// A maior versão principal que algum intervalo cita, a do Node que roda o script ou a do --ate, a que for maior.
// Acima dela os intervalos não dizem nada novo, e listar Node 27, 28 e 29 daria a entender que essas versões já
// existem. Um limite superior como "<27.0.0-0" (o que o semver faz de "^26.1.0") cita o 26, e não o 27.
function topMajor(list) {
  let top = Math.max(Number(process.versions.node.split('.')[0]), ate)
  for (const dep of list) {
    let parsed
    try {
      parsed = new semver.Range(dep.range)
    } catch {
      continue
    }
    for (const set of parsed.set) {
      for (const c of set) {
        if (!c.semver) continue
        const v = c.semver
        const cited = c.operator === '<' && v.minor === 0 && v.patch === 0 ? v.major - 1 : v.major
        if (cited > top) top = cited
      }
    }
  }
  return top
}

// Os pacotes, com o intervalo de cada um. Sem --todos, mostra três e diz quantos ficaram de fora.
function listDeps(list) {
  const shown = showAll ? list : list.slice(0, 3)
  const text = shown.map((d) => `${d.name} (${d.range})`).join(', ')
  return list.length > shown.length ? `${text} e mais ${list.length - shown.length}` : text
}

// Para cada versão principal, a menor versão aceita por todos, ou os pacotes que não aceitam nenhuma.
// O candidato vencedor é testado contra o intervalo de cada pacote: o maior dos mínimos pode cair fora de um
// intervalo fechado (ex.: ">=18.0.0 <18.5.0" com ">=18.10.0").
function report(scope) {
  const lines = []
  let restricted = false
  let lastServes = false
  const top = topMajor(scope)
  for (let major = 14; major <= top; major++) {
    const valid = scope.filter((dep) => minInMajor(dep.range, major) !== undefined)
    const blockers = []
    const candidates = [semver.parse(`${major}.0.0`)]
    for (const dep of valid) {
      const min = minInMajor(dep.range, major)
      if (min === null) blockers.push(dep)
      else candidates.push(min)
    }
    candidates.sort(semver.compare)
    const fits = (v) => valid.every((dep) => semver.satisfies(v, dep.range))
    const floor = blockers.length ? null : candidates.find(fits)
    if (!floor || floor.version !== `${major}.0.0`) restricted = true
    lastServes = Boolean(floor)
    if (blockers.length) {
      lines.push(`  Node ${major}: não serve; ${blockers.length} pacote(s) não aceitam: ${listDeps(blockers)}`)
    } else if (!floor) {
      const highest = candidates[candidates.length - 1]
      const conflicting = valid.filter((dep) => !semver.satisfies(highest, dep.range))
      lines.push(`  Node ${major}: não serve; nenhuma versão é aceita por todos ao mesmo tempo; recusam o maior candidato: ${listDeps(conflicting)}`)
    } else if (floor.version === `${major}.0.0`) {
      lines.push(`  Node ${major}: serve a partir da ${floor.version}`)
    } else {
      // Quem puxou o mínimo para cima dentro dessa versão principal.
      const setters = valid.filter((dep) => semver.eq(minInMajor(dep.range, major), floor))
      lines.push(`  Node ${major}: serve a partir da ${floor.version}, exigida por ${listDeps(setters)}`)
    }
  }
  if (lastServes) {
    const hint = ate ? '' : ' Para ver as versões que já saíram, passe --ate= com a mais nova da rota de versões do Prumo.'
    lines.push(`  Acima do Node ${top}: nenhum intervalo cita versões mais novas.${hint}`)
  }
  console.log(restricted ? lines.join('\n') : '  nenhum pacote restringe a versão do Node')
}

console.log(`${deps.length} pacotes declaram engines.node (os opcionais, como binários de outra plataforma, ficam de fora).`)
const unreadable = deps.filter((d) => semver.validRange(d.range) === null)
if (unreadable.length) {
  console.log(`Ficaram de fora ${unreadable.length} pacote(s) com intervalo que o semver não entende; confira à mão:`)
  for (const d of unreadable) console.log(`  ${d.name} ("${d.range}")`)
}
console.log('\nTodas as dependências, inclusive as de desenvolvimento (vale para instalar, testar e fazer o build):')
report(deps)
console.log('\nSó as dependências de produção (vale para rodar o código publicado em Node):')
report(deps.filter((d) => !d.dev))
