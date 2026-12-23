// Leitor do texto colado na verificação de pacotes: tira os nomes de uma lista, de um comando de instalação, de um
// requirements.txt ou de um trecho de package.json, do jeito que uma IA ou um tutorial costuma escrever.

import type { CheckEcosystem } from '../api/types'

export interface ParsedNames {
  /** Nomes válidos, sem versão e sem repetidos, na ordem em que apareceram. */
  names: string[]
  /** Trechos que pareciam nome, mas o registro não aceitaria: a tela mostra para a pessoa conferir. */
  ignored: string[]
}

/** Teto do npm para o nome, o mesmo que a API usa nos dois registros. */
const MAX_NAME_LENGTH = 214

// Mesmas regras da API: um nome que ela recusaria derruba a lista inteira com 400.
const NPM_NAME = /^(@[a-z0-9][a-z0-9._~-]*\/)?[a-z0-9][a-z0-9._~-]*$/i
const PYPI_NAME = /^[A-Za-z0-9]([A-Za-z0-9._-]*[A-Za-z0-9])?$/

/** Palavras dos comandos de instalação, que não são nomes de pacote. */
const COMMAND_WORDS = new Set([
  'npm', 'pnpm', 'yarn', 'bun', 'npx', 'pip', 'pip3', 'pipx', 'uv', 'poetry', 'python', 'python3', 'py',
  '-m', 'install', 'i', 'add', 'sudo',
])

/** Opções que levam um valor em seguida, como `-r requirements.txt`: o valor também não é nome. */
const OPTIONS_WITH_VALUE = new Set([
  '-r', '--requirement', '-c', '--constraint', '-e', '--editable', '-i', '--index-url', '--extra-index-url',
  '-f', '--find-links', '-t', '--target', '--prefix', '--registry', '--tag',
])

/** Chaves de um package.json que não são dependências. */
const PACKAGE_JSON_KEYS = new Set([
  'name', 'version', 'description', 'main', 'type', 'scripts', 'dependencies', 'devDependencies',
  'peerDependencies', 'optionalDependencies', 'engines', 'license', 'private', 'author', 'repository',
])

export function parseNames(text: string, ecosystem: CheckEcosystem): ParsedNames {
  const names: string[] = []
  const ignored: string[] = []
  const seen = new Set<string>()
  const ignoredSeen = new Set<string>()

  for (const token of lines(text).flatMap((line) => tokens(line, ecosystem))) {
    const name = withoutVersion(token, ecosystem)
    if (name !== null && isValidName(name, ecosystem)) {
      const key = normalize(name, ecosystem)
      if (!seen.has(key)) {
        seen.add(key)
        names.push(name)
      }
    } else if (!ignoredSeen.has(token)) {
      ignoredSeen.add(token)
      ignored.push(token)
    }
  }
  return { names, ignored }
}

/** Mesma normalização da API: no PyPI, PEP 503; no npm, só a caixa. Dois nomes iguais aqui são o mesmo pacote. */
export function normalize(name: string, ecosystem: CheckEcosystem): string {
  const lower = name.trim().toLowerCase()
  return ecosystem === 'PYPI' ? lower.replace(/[-_.]+/g, '-') : lower
}

function isValidName(name: string, ecosystem: CheckEcosystem): boolean {
  if (name.length === 0 || name.length > MAX_NAME_LENGTH) return false
  return (ecosystem === 'NPM' ? NPM_NAME : PYPI_NAME).test(name)
}

/** Linhas com conteúdo, sem cercas de código, comentários, prompt de terminal e marcadores de lista. */
function lines(text: string): string[] {
  return text
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line !== '' && !line.startsWith('```') && !line.startsWith('#') && !line.startsWith('//'))
    .map((line) => line.replace(/^(\$|>)\s+/, '').replace(/^([-*•]|\d+[.)])\s+/, ''))
}

/** Candidatos a nome de uma linha, já sem as palavras do comando e as opções. */
function tokens(line: string, ecosystem: CheckEcosystem): string[] {
  const jsonEntry = /^"([^"]+)"\s*:\s*"[^"]*"/.exec(line)
  if (jsonEntry) {
    return PACKAGE_JSON_KEYS.has(jsonEntry[1]) ? [] : [jsonEntry[1]]
  }
  if (/^"[^"]+"\s*:/.test(line) || /^[{}[\]],?$/.test(line)) return []

  // Comentário no fim da linha, como no requirements.txt. Nome de pacote não tem " #".
  // Nenhuma regex daqui começa por `\s*` ou `\s+`, nem varre até o fim da linha a partir de cada `[`: o texto colado
  // pode ser enorme, e uma regex que recomeça em cada espaço leva segundos numa linha de 40 mil caracteres.
  const comment = line.search(/\s#/)
  return commands(comment === -1 ? line : line.slice(0, comment)).flatMap((command) => commandTokens(command, ecosystem))
}

/**
 * Os comandos de uma linha encadeada, como `npm i a && npm i b` ou `pip install x; pip install y`. O `;` só separa
 * quando a linha começa por uma ferramenta: no requirements.txt ele abre o marcador de ambiente.
 */
function commands(content: string): string[] {
  const parts = content.split(/&&|\|\|?/)
  const firstWord = unquote(content.trimStart().split(/\s/, 1)[0]).toLowerCase()
  return COMMAND_WORDS.has(firstWord) ? parts.flatMap((part) => part.split(';')) : parts
}

function commandTokens(command: string, ecosystem: CheckEcosystem): string[] {
  let content = command
  if (ecosystem === 'PYPI') {
    // Marcador de ambiente, extras e faixa de versão podem ter vírgula e espaço (`Django>=4,<5`,
    // `requests[socks,security]`): saem antes de separar os nomes.
    content = content
      .replace(/;.*$/, '')
      .replace(/\[[^[\]]*\]/g, '')
      .replace(/(===|==|>=|<=|~=|!=|>|<)\s*[^\s,]*(\s*,\s*(===|==|>=|<=|~=|!=|>|<)\s*[^\s,]*)*/g, '')
  }
  const words = content.split(/[\s,]+/).map(unquote).filter((word) => word !== '')
  const result: string[] = []
  let commandEnded = !COMMAND_WORDS.has(words[0]?.toLowerCase() ?? '')
  for (let i = 0; i < words.length; i++) {
    const word = words[i]
    if (!commandEnded && COMMAND_WORDS.has(word.toLowerCase())) continue
    commandEnded = true
    if (OPTIONS_WITH_VALUE.has(word)) {
      i++
    } else if (!word.startsWith('-')) {
      result.push(word)
    }
  }
  return result
}

function unquote(word: string): string {
  return word.replace(/^["'`]+|["'`;]+$/g, '')
}

/**
 * O nome sem a versão (`lodash@4`, `@types/node@20`, `requests==2.31`, `requests[socks]>=2`),
 * ou `null` para o que é caminho, link ou repositório, e não nome.
 */
function withoutVersion(token: string, ecosystem: CheckEcosystem): string | null {
  if (token.includes('://') || token.startsWith('.') || /\.(txt|whl|tgz|tar\.gz|zip)$/i.test(token)) return null
  if (ecosystem === 'NPM') {
    const versionAt = token.indexOf('@', token.startsWith('@') ? 1 : 0)
    const name = versionAt === -1 ? token : token.slice(0, versionAt)
    // "usuario/repo" sem @ na frente é atalho do GitHub, não pacote do registro.
    if (name.includes('/') && !name.startsWith('@')) return null
    return name
  }
  if (token.includes('/')) return null
  return token.split(/[[=<>!~;@\s]/, 1)[0]
}
