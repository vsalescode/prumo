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

/**
 * Depois do verbo, os argumentos são todos pacotes (`npm install a b`), ou só o primeiro é, e o resto vai para o
 * programa que ele roda (`npx create-vite meu-app`). No `create`, o primeiro é o nome curto do pacote: `npm create vite`
 * roda o `create-vite`.
 */
type PackageArguments = 'all' | 'first' | 'create'

/** Os comandos que instalam ou rodam um pacote do registro, pelas palavras que os abrem. */
const INSTALL_COMMANDS: ReadonlyArray<readonly [string, PackageArguments]> = [
  ['npm install', 'all'], ['npm i', 'all'], ['npm add', 'all'], ['npm exec', 'first'], ['npx', 'first'],
  ['npm create', 'create'], ['npm init', 'create'], ['yarn create', 'create'], ['pnpm create', 'create'],
  ['bun create', 'create'],
  ['pnpm add', 'all'], ['pnpm install', 'all'], ['pnpm i', 'all'], ['pnpm dlx', 'first'],
  ['yarn add', 'all'], ['yarn global add', 'all'], ['yarn dlx', 'first'],
  ['bun add', 'all'], ['bun install', 'all'], ['bun i', 'all'], ['bun x', 'first'], ['bunx', 'first'],
  // `toolName` já tira a versão: `pip3` e `python3.11` chegam aqui como `pip` e `python`.
  ['pip install', 'all'], ['python -m pip install', 'all'], ['py -m pip install', 'all'],
  ['uv add', 'all'], ['uv pip install', 'all'], ['uv tool install', 'all'], ['uv tool run', 'first'], ['uvx', 'first'],
  ['pipx install', 'all'], ['pipx run', 'first'], ['poetry add', 'all'], ['pdm add', 'all'],
]

/**
 * Primeiras palavras de um comando de terminal. A linha que começa por uma delas é comando, e não lista: só rende
 * nome se for um dos comandos de instalação. Assim `npm run dev`, `pip freeze` e `cd meu-app` não viram pacote.
 */
const COMMAND_STARTS = new Set([
  'npm', 'pnpm', 'yarn', 'bun', 'npx', 'bunx', 'pip', 'pipx', 'uv', 'uvx', 'poetry', 'pdm', 'python', 'py',
  'sudo', 'cd', 'git', 'curl', 'wget', 'mkdir', 'source', 'export', 'set', 'echo', 'node', 'deno', 'docker', 'conda',
  'brew', 'apt', 'apt-get', 'sh', 'bash', 'code', 'cat', 'touch', 'rm', 'cp', 'mv', 'ls', 'nvm', 'corepack',
])

/** As opções de uma ferramenta que mudam o que vem depois delas. */
interface OptionRules {
  /** Opções que levam um valor em seguida, como `-r requirements.txt`: o valor não é nome. */
  withValue: ReadonlySet<string>
  /** Opções cujo valor é o pacote que o comando roda, como `npx -p typescript tsc` ou `uvx --from httpie http`. */
  packageValue: ReadonlySet<string>
  /** Opções cujo valor é mais um pacote a instalar, como `uvx --with rich ruff`. */
  extraPackage?: ReadonlySet<string>
  /** Programas que o npx e o uvx rodam com nome diferente do pacote que os traz. */
  binaries: ReadonlyMap<string, string>
}

/**
 * Num projeto, `npx tsc` roda o tsc do typescript instalado, e o tutorial conta com isso. Consultar o pacote `tsc`, que é
 * outro, daria o veredito de um pacote que ninguém quis instalar.
 */
const JS_BINARIES: ReadonlyMap<string, string> = new Map([
  ['tsc', 'typescript'], ['tsserver', 'typescript'], ['ng', '@angular/cli'], ['vue', '@vue/cli'], ['nest', '@nestjs/cli'],
  ['cap', '@capacitor/cli'], ['ncu', 'npm-check-updates'], ['sls', 'serverless'], ['firebase', 'firebase-tools'],
  ['netlify', 'netlify-cli'], ['sequelize', 'sequelize-cli'], ['eas', 'eas-cli'],
])
const PYTHON_BINARIES: ReadonlyMap<string, string> = new Map([
  ['http', 'httpie'], ['https', 'httpie'], ['django-admin', 'django'], ['pip-compile', 'pip-tools'],
  ['pip-sync', 'pip-tools'],
])

// Cada ferramenta tem as suas: o -f do npm é --force, e o do pip é --find-links; o -w do npm leva o workspace, e o do
// pnpm não leva nada.
const NPM_OPTIONS: OptionRules = {
  withValue: new Set([
    '--registry', '--tag', '-w', '--workspace', '--prefix', '--cache', '--omit', '--include', '--loglevel',
    '--install-strategy', '--userconfig', '--before', '--cpu', '--os', '--libc', '--fetch-retries', '--fetch-timeout',
    '--proxy', '--https-proxy', '--cafile', '--save-prefix', '--location', '--script-shell',
  ]),
  packageValue: new Set(['-p', '--package']),
  binaries: JS_BINARIES,
}
const PNPM_OPTIONS: OptionRules = {
  withValue: new Set([
    '--registry', '--filter', '-F', '-C', '--dir', '--loglevel', '--reporter', '--store-dir', '--virtual-store-dir',
  ]),
  packageValue: new Set(['--package']),
  binaries: JS_BINARIES,
}
const YARN_AND_BUN_OPTIONS: OptionRules = {
  withValue: new Set(['--registry', '--cwd', '--network-timeout', '--modules-folder', '--cache-folder', '--backend']),
  packageValue: new Set(['-p', '--package']),
  binaries: JS_BINARIES,
}
const PYTHON_OPTIONS: OptionRules = {
  withValue: new Set([
    '-r', '--requirement', '-c', '--constraint', '-e', '--editable', '-i', '--index-url', '--extra-index-url', '--index',
    '-f', '--find-links', '-t', '--target', '--prefix', '--root', '--trusted-host', '--cache-dir', '--no-binary',
    '--only-binary', '-p', '--python', '--python-version', '--platform', '-G', '--group', '-E', '--extras', '--extra',
    '--optional', '--source', '--rev', '--tag', '--branch', '--timeout', '--retries', '--progress-bar',
    '--upgrade-strategy', '--proxy', '--cert', '--client-cert', '--log', '--log-file', '--src', '--implementation',
    '--abi', '--report', '--config-settings', '-C', '--exists-action', '--keyring-provider', '--resolution',
    '--prerelease', '--index-strategy', '--with-requirements',
  ]),
  packageValue: new Set(['--from', '--spec']),
  extraPackage: new Set(['--with']),
  binaries: PYTHON_BINARIES,
}

function optionsOf(tool: string): OptionRules {
  if (tool === 'npm' || tool === 'npx') return NPM_OPTIONS
  if (tool === 'pnpm') return PNPM_OPTIONS
  if (tool === 'yarn' || tool === 'bun' || tool === 'bunx') return YARN_AND_BUN_OPTIONS
  return PYTHON_OPTIONS
}

/**
 * Palavras de frase, de rótulo e de bloco de código, em português e em inglês. Um item de lista com uma delas é frase, e
 * não nome. Ficam de fora as que também são pacotes muito usados, como `next`, `react` e `typescript`.
 */
const COMMON_WORDS = new Set([
  'o', 'a', 'os', 'as', 'um', 'uma', 'uns', 'umas', 'de', 'do', 'da', 'dos', 'das', 'e', 'é', 'em', 'no', 'na', 'nos',
  'nas', 'para', 'pra', 'por', 'pelo', 'pela', 'com', 'sem', 'que', 'se', 'ou', 'ao', 'aos', 'à', 'às', 'este', 'esta',
  'estes', 'estas', 'esse', 'essa', 'esses', 'essas', 'isso', 'isto', 'aqui', 'agora', 'depois', 'antes', 'então',
  'também', 'já', 'só', 'mais', 'seu', 'sua', 'seus', 'suas', 'você', 'vocês', 'não', 'sim', 'como', 'quando', 'onde',
  'usar', 'usando', 'instale', 'instalar', 'rode', 'rodar', 'execute', 'executar', 'crie', 'criar', 'adicione',
  'adicionar', 'veja', 'precisa', 'vai', 'pronto', 'feito', 'nota', 'dica', 'importante', 'exemplo', 'obs',
  'observação', 'atenção', 'aviso', 'passo', 'uso', 'resumo', 'saída', 'resultado', 'pacote', 'pacotes', 'biblioteca',
  'bibliotecas', 'dependência', 'dependências', 'nome', 'versão', 'descrição', 'função', 'comando', 'comandos',
  'código', 'instalação', 'configuração', 'opcional', 'projeto', 'arquivo',
  'the', 'an', 'of', 'to', 'in', 'on', 'at', 'for', 'with', 'and', 'or', 'is', 'are', 'be', 'this', 'that', 'these',
  'those', 'it', 'you', 'your', 'we', 'not', 'yes', 'use', 'using', 'install', 'installing', 'run', 'then', 'now',
  'here', 'done', 'note', 'tip', 'important', 'example', 'warning', 'usage', 'step', 'output', 'result', 'package',
  'packages', 'library', 'libraries', 'dependency', 'dependencies', 'name', 'version', 'description', 'command',
  'commands', 'code', 'installation', 'setup', 'optional', 'required', 'project', 'file', 'also', 'first', 'please',
  'bash', 'sh', 'shell', 'zsh', 'powershell', 'cmd', 'console', 'terminal', 'text', 'plaintext', 'javascript', 'js',
  'python', 'copy', 'return', 'else', 'elif', 'pass', 'def', 'import', 'from', 'const', 'let', 'var', 'function',
  'class', 'if', 'true', 'false', 'null', 'none', 'undefined',
  // Categorias de uma lista de stack, como "**ORM**: prisma" e "Frontend: React, Vite".
  'frontend', 'front-end', 'backend', 'back-end', 'servidor', 'server', 'banco', 'database', 'db', 'orm', 'testes',
  'tests', 'testing', 'estilo', 'estilos', 'styling', 'roteamento', 'routing', 'autenticação', 'auth', 'validação',
  'validation', 'framework', 'cliente', 'client', 'http', 'api', 'ui', 'build', 'bundler', 'linter', 'lint',
  'formatter', 'formatação', 'formatting', 'deploy', 'cache', 'fila', 'queue', 'logs', 'logging', 'estado', 'state',
  'runtime', 'tooling', 'ferramentas', 'tools', 'infra', 'dados', 'data', 'mobile', 'web', 'desktop', 'cli', 'tipagem',
  'monitoramento', 'monitoring', 'segurança', 'security', 'utilitários', 'utils', 'outros', 'others', 'extras',
  'produção', 'production', 'desenvolvimento', 'development',
])

/** Chaves de configuração cujo valor não é pacote: `name: CI` e `uses: actions/checkout@v4` de um YAML não rendem nada. */
const VALUE_KEYS = new Set([
  'name', 'version', 'description', 'uses', 'with', 'id', 'title', 'url', 'image', 'author', 'license', 'shell',
  'runs-on', 'if', 'env', 'on', 'path',
])

/** As seções do package.json cujas chaves são nomes de pacote. */
const DEPENDENCY_SECTIONS = new Set(['dependencies', 'devDependencies', 'peerDependencies', 'optionalDependencies'])

/**
 * Campos de primeiro nível do package.json com texto. Num objeto sem a chave da seção, como `{ "express": "^4" }`, ou num
 * trecho solto, conta como dependência a chave cujo valor parece versão; estas nunca contam.
 */
const PACKAGE_JSON_FIELDS = new Set([
  'name', 'version', 'description', 'main', 'module', 'types', 'typings', 'type', 'license', 'private', 'author',
  'homepage', 'packageManager', 'sideEffects', 'browser', 'bin', 'repository', 'funding', 'unpkg', 'jsdelivr', 'exports',
])

/** Valor de dependência que parece versão: faixa, número, `*`, `latest` ou alias `npm:`. */
const VERSION_LIKE = /^(npm:|[\^~<>=*]|v?\d|[xX]$|latest$|next$)/

/**
 * Valor de dependência que não vem do registro: pacote do próprio monorepo, pasta local, repositório git ou link. Não há
 * o que procurar no registro para ele.
 */
const OUTSIDE_REGISTRY = /^(workspace:|file:|link:|portal:|patch:|git[+:]|github:|gitlab:|bitbucket:|https?:|[\w.-]+\/)/

/** Uma chave com o que vem depois dela, ou uma chave ou colchete que abre ou fecha um objeto ou uma lista. */
const JSON_PIECE = /"([^"]*)"\s*:\s*(\{|\[|"[^"]*")?|[{}[\]]/g

/** O que a leitura carrega de uma linha para a outra. */
interface Reading {
  ecosystem: CheckEcosystem
  /** Trechos que vão para os ignorados mesmo tendo forma de nome, como "Pronto" ou "use o pacote express". */
  ignored: string[]
}

export function parseNames(text: string, ecosystem: CheckEcosystem): ParsedNames {
  const names: string[] = []
  const ignored: string[] = []
  const seen = new Set<string>()
  const ignoredSeen = new Set<string>()
  const ignore = (token: string) => {
    if (!ignoredSeen.has(token)) {
      ignoredSeen.add(token)
      ignored.push(token)
    }
  }

  const reading: Reading = { ecosystem, ignored: [] }
  for (const token of candidates(text, reading)) {
    const name = withoutVersion(token, ecosystem)
    if (name !== null && isValidName(name, ecosystem)) {
      const key = normalize(name, ecosystem)
      if (!seen.has(key)) {
        seen.add(key)
        names.push(name)
      }
    } else {
      ignore(token)
    }
  }
  reading.ignored.forEach(ignore)
  return { names, ignored }
}

/** Mesma normalização da API: no PyPI, PEP 503; no npm, só a caixa. Dois nomes iguais aqui são o mesmo pacote. */
export function normalize(name: string, ecosystem: CheckEcosystem): string {
  const lower = name.trim().toLowerCase()
  return ecosystem === 'PYPI' ? lower.replace(/[-_.]+/g, '-') : lower
}

/** Se o registro aceitaria o nome, pelas mesmas regras da API. */
export function isValidName(name: string, ecosystem: CheckEcosystem): boolean {
  if (name.length === 0 || name.length > MAX_NAME_LENGTH) return false
  return (ecosystem === 'NPM' ? NPM_NAME : PYPI_NAME).test(name)
}

/**
 * Os trechos de cada linha que podem ser nome. O package.json e o pyproject.toml são lidos pelo contexto de cada linha:
 * o objeto do JSON, a seção do TOML e a lista aberta em que ela está.
 */
function candidates(text: string, reading: Reading): string[] {
  let objects: (string | null)[] = []
  let toml: TomlState = { section: null, array: null }
  // A coluna do pacote na tabela do markdown aberta, ou `null` fora de tabela.
  let tableColumn: number | null = null
  return lines(text).flatMap((line, index, all) => {
    if (!line.includes('|')) tableColumn = null
    else if (isTableSeparator(line)) return []
    else if (isTableSeparator(all[index + 1] ?? '')) {
      tableColumn = packageColumn(tableCells(line))
      return []
    } else if (tableColumn !== null) {
      return tableRowTokens(tableCells(line), tableColumn, reading)
    }
    // Cada bloco de código começa do zero: um `{` sem fechar num bloco não muda a leitura do seguinte.
    if (line.startsWith('```')) {
      objects = []
      toml = { section: null, array: null }
      return []
    }
    const fromToml = reading.ecosystem === 'PYPI' ? tomlNames(line, toml, reading) : null
    if (fromToml !== null) return fromToml
    // Dentro de um objeto ou lista, até um item solto como `"dist",` é JSON, e não item de lista.
    const isJson = /^"[^"]*"\s*:|^[{}\]]|^\[,?$/.test(line) || (objects.length > 0 && /^["{}[\]]/.test(line))
    return isJson ? packageJsonKeys(line, objects) : lineTokens(line, reading)
  })
}

function isTableSeparator(line: string): boolean {
  return /^[\s:|-]+$/.test(line) && line.includes('-') && line.includes('|')
}

/** As células de uma linha de tabela, com ou sem as barras nas pontas. */
function tableCells(line: string): string[] {
  const cells = line.split('|').map((cell) => cell.trim())
  if (line.startsWith('|')) cells.shift()
  if (line.endsWith('|')) cells.pop()
  return cells
}

/**
 * A coluna do pacote, pelo cabeçalho: "Pacote", "Package", "Biblioteca" e parecidos. Sem um deles, a primeira coluna
 * que não é numeração (`#`, `Nº`).
 */
function packageColumn(header: string[]): number {
  const named = header.findIndex((cell) =>
    /^(pacote|package|biblioteca|library|lib|depend[eê]ncia|dependency|m[oó]dulo|module|nome|name)s?$/i.test(clean(cell)),
  )
  if (named !== -1) return named
  const numbered = /^(#|n[º°o]?\.?|nº)$/i.test(clean(header[0] ?? ''))
  return numbered ? 1 : 0
}

/** Os candidatos de uma linha de tabela: o comando entre crases de qualquer coluna, ou a célula da coluna do pacote. */
function tableRowTokens(cells: string[], column: number, reading: Reading): string[] {
  const commandSpans = cells
    .flatMap((cell) => [...cell.matchAll(/`([^`]+)`/g)].map(([, span]) => clean(span)))
    .filter(isCommand)
  if (commandSpans.length > 0) return commandSpans.flatMap((span) => tokens(span, reading))
  return lineTokens(cells[column] ?? '', reading)
}

/**
 * Linhas com conteúdo e sem comentários. As cercas de código ficam, para `candidates` saber onde um bloco começa. A linha
 * que termina no sinal que a continua (barra invertida no bash, acento grave no PowerShell, circunflexo no cmd) se
 * junta à seguinte, para um comando quebrado em várias linhas ser lido inteiro.
 */
function lines(text: string): string[] {
  const joined: string[] = []
  let pending: string[] = []
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim()
    // Comentário não continua: num `# veja abaixo \`, a barra é texto.
    const isComment = line.startsWith('#') || line.startsWith('//')
    const continues = !isComment && /(^|\s)[\\`^]$/.test(line)
    pending.push(continues ? line.slice(0, -1).trim() : line)
    if (!continues) {
      joined.push(pending.join(' ').trim())
      pending = []
    }
  }
  if (pending.length > 0) joined.push(pending.join(' ').trim())
  return joined.filter((line) => line !== '' && !line.startsWith('#') && !line.startsWith('//'))
}

/**
 * Os candidatos de uma linha de texto. Numa frase, só conta o comando entre crases: "Instale com `npm i zod`.". Um rótulo
 * antes de dois-pontos, como "Dica:", "Passo 1:" ou o `run:` de um YAML, não é nome: conta o que vem depois dele.
 */
function lineTokens(line: string, reading: Reading): string[] {
  const cleaned = clean(line)
  if (isCommand(cleaned)) return tokens(cleaned, reading)
  if (line.includes('`')) {
    const commandSpans = [...line.matchAll(/`([^`]+)`/g)].map(([, span]) => clean(span)).filter(isCommand)
    if (commandSpans.length > 0) return commandSpans.flatMap((span) => tokens(span, reading))
  }
  const label = /^([^:]{1,60}):\s+(.+)$/.exec(cleaned)
  if (label) {
    const head = label[1].trim()
    if (VALUE_KEYS.has(head.toLowerCase())) return []
    if (/\s/.test(head) || isCommonWord(head) || !looksLikeName(head, reading.ecosystem)) return tokens(label[2], reading)
  }
  return tokens(cleaned, reading)
}

/**
 * A linha sem marcador de lista, sem a marcação do markdown (`**negrito**`, `*itálico*`, `__negrito__`,
 * `` `código` ``, o link `[nome](url)`), sem o que vem antes do comando (o ambiente virtual `(venv)`, o prompt `$ `,
 * `~/app$ `, `root@box:/app# `, `❯ ` ou `PS C:\app> `, o `!` e o `%` do Jupyter, o `RUN` do Dockerfile e variáveis como
 * `NODE_ENV=dev`).
 */
function clean(line: string): string {
  const cleaned = line
    .replace(/^([-*•+–◦‣]|\d+[.)])\s+/, '')
    .replace(/\[([^[\]]*)\]\([^()]*\)/g, '$1')
    .replace(/[*`]/g, '')
    .replace(/\b__|__\b/g, '')
    .replace(/^\([\w.-]*\)\s+/, '')
    .replace(/^(\S*\$|[^\s@]*@[^\s#]*#(?=\s)|[>❯➜]|PS [^>]*>|[A-Za-z]:\\[^>]*>|[!%](?=pip|uv|npm|python))\s*/, '')
    .replace(/^RUN\s+/, '')
  return withoutEnvironment(cleaned)
}

/** O comando sem as variáveis de ambiente da frente, como `NODE_ENV=dev npm i zod`. Outra linha fica como está. */
function withoutEnvironment(line: string): string {
  const variables = /^([A-Z_][A-Z0-9_]*=\S*\s+)+/.exec(line)
  if (variables === null) return line
  const rest = line.slice(variables[0].length)
  return isCommand(rest) ? rest : line
}

/**
 * As dependências de uma linha de package.json. `objects` guarda, de fora para dentro, a chave de cada objeto ou lista
 * aberto até aqui, e passa de uma linha para a outra: assim `"dev": "vite"` dentro de `scripts` não conta, e
 * `"devDependencies": { "vite": "^5" }` numa linha só, ou o arquivo inteiro minificado, conta.
 */
function packageJsonKeys(line: string, objects: (string | null)[]): string[] {
  const keys: string[] = []
  for (const [piece, key, value] of line.matchAll(JSON_PIECE)) {
    if (key === undefined) {
      if (piece === '{' || piece === '[') objects.push(null)
      else objects.pop()
    } else if (value === '{' || value === '[') {
      objects.push(key)
    } else if (value !== undefined) {
      const name = dependencyName(key, value.slice(1, -1), objects)
      if (name !== null) keys.push(name)
    }
  }
  return keys
}

/** O pacote do registro que a entrada `"chave": "valor"` instala, ou `null` se ela não é dependência do registro. */
function dependencyName(key: string, value: string, objects: (string | null)[]): string | null {
  const section = objects.length === 0 ? null : objects[objects.length - 1]
  const inSection = section !== null && DEPENDENCY_SECTIONS.has(section)
  // Fora de seção, só no primeiro nível (trecho solto ou objeto sem a chave da seção), e só com valor de versão.
  const looseEntry = objects.length <= 1 && section === null && !PACKAGE_JSON_FIELDS.has(key) && VERSION_LIKE.test(value)
  if (!inSection && !looseEntry) return null
  if (OUTSIDE_REGISTRY.test(value)) return null
  // `"react-17": "npm:react@17"` instala o react: o nome da chave é só o apelido.
  if (value.startsWith('npm:')) {
    const target = value.slice('npm:'.length)
    const versionAt = target.indexOf('@', 1)
    return versionAt === -1 ? target : target.slice(0, versionAt)
  }
  return key
}

interface TomlState {
  /** A seção aberta por último, como `project` ou `tool.poetry.dependencies`. */
  section: string | null
  /** A lista aberta numa linha e ainda não fechada: de dependências, ou outra, como `classifiers`. */
  array: 'dependencies' | 'other' | null
}

const TOML_HEADER = /^\[\[?([^\]]+)\]\]?$/
// O `(?!=)` deixa de fora `requests==2.31`, que é requisito do requirements.txt, e não atribuição.
const TOML_ASSIGNMENT = /^("[^"]+"|[\w.-]+)\s*=(?!=)\s*(.*)$/
const QUOTED = /"([^"]*)"|'([^']*)'/g
/** As seções em que cada chave é um pacote, como `requests = "^2.31"` no Poetry. */
const POETRY_TABLE = /^tool\.poetry(\.group\.[\w-]+)?\.(dev-)?dependencies$/
/** A seção de um pacote só, como `[tool.poetry.dependencies.requests]`. */
const POETRY_PACKAGE_TABLE = /^tool\.poetry(\.group\.[\w-]+)?\.(dev-)?dependencies\.("?)([\w.-]+)\3$/

/**
 * Os nomes de uma linha de pyproject.toml, ou `null` se a linha não é de TOML. Contam as listas de dependências
 * (`dependencies`, `requires`, os grupos de `optional-dependencies` e `dependency-groups`) e as chaves das tabelas do
 * Poetry. As outras linhas de uma seção, como `name = "app"` e a lista `classifiers`, não rendem nada.
 */
function tomlNames(line: string, toml: TomlState, reading: Reading): string[] | null {
  if (toml.array !== null) {
    const names = toml.array === 'dependencies' ? requirementNames(line, reading) : []
    if (closesArray(line)) toml.array = null
    return names
  }
  const header = TOML_HEADER.exec(line)
  if (header) {
    toml.section = header[1].trim()
    const packageTable = POETRY_PACKAGE_TABLE.exec(toml.section)
    return packageTable ? [packageTable[4]] : []
  }
  const assignment = TOML_ASSIGNMENT.exec(line)
  if (!assignment) return null
  const key = assignment[1].replaceAll('"', '')
  const value = assignment[2]
  if (value.startsWith('[')) {
    const isDependencies = /(^|-)dependencies$|^requires$/.test(key)
      || toml.section === 'project.optional-dependencies' || toml.section === 'dependency-groups'
    if (!closesArray(value.slice(1))) toml.array = isDependencies ? 'dependencies' : 'other'
    return isDependencies ? requirementNames(value, reading) : []
  }
  if (toml.section !== null && POETRY_TABLE.test(toml.section)) {
    // `mylib = { path = "../mylib" }` e `{ git = ... }` não vêm do registro: não há o que procurar nele.
    if (key.toLowerCase() === 'python' || /\b(path|git|url)\s*=/.test(value)) return []
    return [key]
  }
  // Fora de seção, `requests==2.31` também tem um `=`: é linha de requirements.txt, e não de TOML.
  return toml.section === null ? null : []
}

/** Os nomes dos requisitos entre aspas de um trecho de lista, como `"requests[socks]>=2; python_version>'3.8'"`. */
function requirementNames(text: string, reading: Reading): string[] {
  return [...text.matchAll(QUOTED)].flatMap(([, double, single]) => tokens(double ?? single, reading))
}

function closesArray(text: string): boolean {
  return text.replace(QUOTED, '').includes(']')
}

/** Candidatos a nome de uma linha, já sem as palavras do comando e as opções. */
function tokens(line: string, reading: Reading): string[] {
  // Comentário no fim da linha, como no requirements.txt. Nome de pacote não tem " #".
  // Nenhuma regex daqui começa por `\s*` ou `\s+`, nem varre até o fim da linha a partir de cada `[`: o texto colado
  // pode ser enorme, e uma regex que recomeça em cada espaço leva segundos numa linha de 40 mil caracteres.
  const comment = line.search(/\s#/)
  // `2>&1` sai antes de separar os comandos, porque o & dele não separa nada.
  const content = (comment === -1 ? line : line.slice(0, comment)).replace(/(^|\D)\d*>&\d*/g, '$1')
  // Numa linha que começa por comando, tudo o que vem encadeado também é comando: em `pip install x | tee log.txt`,
  // o `tee log.txt` não é lista de pacotes.
  const commandLine = isCommand(content)
  return commands(content, commandLine).flatMap((command) => commandTokens(command, reading, commandLine))
}

/** Se o trecho abre com uma ferramenta seguida de mais alguma coisa. Uma palavra sozinha, como `yarn`, é item de lista. */
function isCommand(content: string): boolean {
  const firstWords = content.trim().split(/\s+/, 2)
  return firstWords.length > 1 && COMMAND_STARTS.has(toolName(firstWords[0]))
}

/** O nome da ferramenta sem versão nem extensão: `python3.11` e `python.exe` são `python`; `pip3.12` é `pip`. */
function toolName(word: string): string {
  return unquote(word).toLowerCase().replace(/\.exe$/, '').replace(/^(python|pip)3?(\.\d+)*$/, '$1')
}

/**
 * Os comandos de uma linha encadeada, como `npm i a && npm i b` ou `pip install x; pip install y`. O `;` só separa
 * quando a linha começa por uma ferramenta: no requirements.txt ele abre o marcador de ambiente.
 */
function commands(content: string, commandLine: boolean): string[] {
  // O & sozinho separa comandos no cmd do Windows: `cd app & npm i express`.
  const parts = content.split(/&&?|\|\|?/)
  return commandLine ? parts.flatMap((part) => part.split(';')) : parts
}

function commandTokens(command: string, reading: Reading, commandLine: boolean): string[] {
  const { ecosystem } = reading
  const asCommand = commandLine || isCommand(command)
  let content = asCommand ? command : withoutDescription(command)
  if (ecosystem === 'PYPI') {
    // Marcador de ambiente, extras e faixa de versão podem ter vírgula e espaço (`Django>=4,<5`,
    // `requests[socks,security]`): saem antes de separar os nomes.
    content = content
      .replace(/;.*$/, '')
      .replace(/\[[^[\]]*\]/g, '')
      .replace(/(===|==|>=|<=|~=|!=|>|<)\s*[^\s,]*(\s*,\s*(===|==|>=|<=|~=|!=|>|<)\s*[^\s,]*)*/g, '')
  }
  // Num comando, `> log.txt` e `< entrada` mandam a saída para um arquivo: o arquivo não é pacote.
  if (asCommand) return installArguments(words(content.replace(/(^|\s)\d*(>>?|<)\s*\S*/g, ' ')))

  // Fora de comando, os itens vêm separados por vírgula ou por ` + `, e cada um tem que ser um nome só, com a versão no
  // fim ou não (`react 18`). O item de várias palavras vai inteiro para os ignorados, à vista: tanto pode ser lista
  // separada por espaço (`react react-dom vite`) quanto comando de framework (`next dev`), nome escrito como na prosa
  // (`Tailwind CSS`) ou saída de terminal, e só a pessoa sabe. Palavra comum sozinha, como "Pronto", também vai. As
  // opções são as do arquivo do ecossistema: o requirements.txt aceita `-r outros.txt`.
  const options = ecosystem === 'PYPI' ? PYTHON_OPTIONS : NPM_OPTIONS
  return content.split(/,| \+ /).flatMap((item) => {
    const itemWords = withoutTrailingVersion(packageArguments(words(item), 'all', options))
    // Nome de arquivo é o título que a IA põe antes do bloco de código, e não pacote.
    if (itemWords.length === 1 && isFileName(itemWords[0], ecosystem)) return []
    if (itemWords.length === 1 && !isCommonWord(itemWords[0])) {
      const name = ecosystem === 'NPM' ? npmNameFromProse(itemWords[0]) : itemWords[0]
      if (name !== null) return [name]
    }
    if (itemWords.length > 0) reading.ignored.push(itemWords.join(' '))
    return []
  })
}

/**
 * Nomes que a prosa escreve de outro jeito que o pacote: "Next.js" é o pacote `next`. `null` é o que não é pacote do
 * registro, como o próprio Node.js.
 */
const NPM_PROSE_NAMES: ReadonlyMap<string, string | null> = new Map([
  ['next.js', 'next'], ['nextjs', 'next'], ['vue.js', 'vue'], ['vuejs', 'vue'], ['nuxt.js', 'nuxt'], ['nuxtjs', 'nuxt'],
  ['react.js', 'react'], ['reactjs', 'react'], ['express.js', 'express'], ['expressjs', 'express'], ['three.js', 'three'],
  ['d3.js', 'd3'], ['nest.js', '@nestjs/core'], ['nestjs', '@nestjs/core'], ['node.js', null], ['nodejs', null],
])

/**
 * O nome de pacote do npm de um item de lista. O npm diferencia maiúsculas e todo pacote novo é em minúsculas: "Zod", na
 * prosa, é o `zod`, e consultar "Zod" daria um "não existe" falso. Comando e package.json ficam como estão.
 */
function npmNameFromProse(word: string): string | null {
  const lower = word.toLowerCase()
  const versionAt = lower.indexOf('@', lower.startsWith('@') ? 1 : 0)
  const bare = versionAt === -1 ? lower : lower.slice(0, versionAt)
  return NPM_PROSE_NAMES.has(bare) ? (NPM_PROSE_NAMES.get(bare) ?? null) : lower
}

/** `react 18`, `express v4` e `requests 2.31.0` são o nome seguido da versão. */
function withoutTrailingVersion(itemWords: string[]): string[] {
  const isVersion = itemWords.length === 2 && /^v?\d+(\.[\w-]+)*$/i.test(itemWords[1])
  return isVersion ? itemWords.slice(0, 1) : itemWords
}

/**
 * Arquivos que aparecem como título numa resposta. As extensões são as que pacote quase nunca tem: `chart.js`,
 * `normalize.css` e `discord.py` são pacotes de verdade, então `.js` e `.css` só contam nos nomes conhecidos, e `.py`
 * só no npm.
 */
const FILE_NAMES = new Set([
  'dockerfile', 'makefile', 'procfile', 'readme', 'license', '.env', '.gitignore', '.npmrc', 'index.js', 'main.js',
  'app.js', 'server.js', 'vite.config.js', 'webpack.config.js', 'next.config.js', 'tailwind.config.js', 'eslint.config.js',
  'main.py', 'app.py', 'setup.py', 'manage.py', '__init__.py', 'conftest.py', 'settings.py', 'wsgi.py', 'asgi.py',
  'models.py', 'views.py', 'urls.py', 'styles.css', 'index.css', 'globals.css', 'index.html',
])
const FILE_EXTENSION = /\.(json|jsonc|toml|ya?ml|lock|cfg|ini|env|md|txt|ts|tsx|jsx|mts|cts|vue|svelte)$/i

function isFileName(word: string, ecosystem: CheckEcosystem): boolean {
  const lower = word.toLowerCase()
  return FILE_NAMES.has(lower) || FILE_EXTENSION.test(lower) || (ecosystem === 'NPM' && lower.endsWith('.py'))
}

function looksLikeName(word: string, ecosystem: CheckEcosystem): boolean {
  const name = withoutVersion(word, ecosystem)
  return name !== null && isValidName(name, ecosystem)
}

function isCommonWord(word: string): boolean {
  return COMMON_WORDS.has(word.toLowerCase())
}

/** O item de lista sem a explicação que vem depois do nome: `express: servidor`, `zod - validação`, `ms (tempo)`. */
function withoutDescription(item: string): string {
  const trimmed = item.trim()
  // Frase ou título que abre uma lista, como "Instale estes pacotes:" ou "Dependencies:", não é nome nem item para a
  // pessoa conferir. Só `express:` é nome.
  if (trimmed.endsWith(':')) {
    const head = trimmed.slice(0, -1).trim()
    return /\s/.test(head) || isCommonWord(head) ? '' : head
  }
  const cut = item.search(/:\s| [-–—] | \(/)
  return cut === -1 ? item : item.slice(0, cut)
}

/** As palavras sem aspas e sem a pontuação de fim de frase: em "rode npm i express.", o pacote é `express`. */
function words(content: string): string[] {
  return content
    .split(/\s+/)
    .map((word) => withoutFinalPunctuation(unquote(word)))
    .filter((word) => word !== '')
}

function withoutFinalPunctuation(word: string): string {
  let end = word.length
  while (end > 0 && '.!?:'.includes(word[end - 1])) end--
  return word.slice(0, end)
}

/** Os pacotes de um comando de instalação, ou nenhum, se o comando não instala. */
function installArguments(words: string[]): string[] {
  const command = withoutSudo(words)
  if (command.length === 0) return []
  const tool = toolName(command[0])
  const options = optionsOf(tool)
  for (const [prefix, args] of INSTALL_COMMANDS) {
    const end = prefixEnd(command, tool, prefix.split(' '), options)
    // O verbo fecha o comando: em `pip install uv`, o uv é o pacote.
    if (end !== -1) return packageArguments(command.slice(end), args, options)
  }
  return []
}

/** As opções do sudo que levam valor, como `-u usuario`. */
const SUDO_OPTIONS_WITH_VALUE = new Set(['-u', '-g', '-C', '-D', '-U', '-p', '-r', '-t', '-T', '-h'])

function withoutSudo(words: string[]): string[] {
  if (words.length === 0 || words[0].toLowerCase() !== 'sudo') return words
  let i = 1
  while (i < words.length && words[i].startsWith('-')) i += SUDO_OPTIONS_WITH_VALUE.has(words[i]) ? 2 : 1
  return words.slice(i)
}

/**
 * Onde termina o comando `prefix` em `command`, ou -1 se não é ele. Entre as palavras do comando podem vir opções,
 * como em `npm --prefix web i zod` e `py -3 -m pip install`, e o `workspace <nome>` do yarn.
 */
function prefixEnd(command: string[], tool: string, prefix: string[], options: OptionRules): number {
  if (tool !== prefix[0]) return -1
  let i = 1
  for (const expected of prefix.slice(1)) {
    while (i < command.length && command[i].toLowerCase() !== expected) {
      const [option, inlineValue] = splitOption(command[i])
      if (option.startsWith('-')) i += options.withValue.has(option) && inlineValue === undefined ? 2 : 1
      else if (tool === 'yarn' && option.toLowerCase() === 'workspace') i += 2
      else return -1
    }
    if (i >= command.length) return -1
    i++
  }
  return i
}

function packageArguments(words: string[], args: PackageArguments, options: OptionRules): string[] {
  const result: string[] = []
  let packageOption = false
  for (let i = 0; i < words.length; i++) {
    const word = words[i]
    const [option, inlineValue] = splitOption(word)
    if (args === 'first' && options.packageValue.has(option)) {
      // O pacote veio na opção, e o argumento é o programa que ele instala.
      packageOption = true
      const value = inlineValue ?? words[++i]
      if (value !== undefined) result.push(value)
    } else if (options.extraPackage?.has(option)) {
      const value = inlineValue ?? words[++i]
      if (value !== undefined) result.push(value)
    } else if (options.withValue.has(option)) {
      if (inlineValue === undefined) i++
    } else if (!word.startsWith('-')) {
      if (args === 'first' && packageOption) break
      if (args === 'create') {
        result.push(createPackage(word))
        break
      }
      if (args === 'first') {
        result.push(options.binaries.get(word.toLowerCase()) ?? word)
        break
      }
      result.push(word)
    }
  }
  return result
}

/** O pacote que `npm create <nome>` roda: `vite@latest` é `create-vite`; `@scope` é `@scope/create`. */
function createPackage(initializer: string): string {
  const versionAt = initializer.indexOf('@', 1)
  const name = versionAt === -1 ? initializer : initializer.slice(0, versionAt)
  if (!name.startsWith('@')) return `create-${name}`
  const slash = name.indexOf('/')
  return slash === -1 ? `${name}/create` : `${name.slice(0, slash)}/create-${name.slice(slash + 1)}`
}

/** `--package=x` vira `['--package', 'x']`; uma opção sem `=` ou uma palavra comum fica sem valor. */
function splitOption(word: string): [string, string | undefined] {
  const equals = word.indexOf('=')
  return word.startsWith('--') && equals > 0 ? [word.slice(0, equals), word.slice(equals + 1)] : [word, undefined]
}

const QUOTES = `"'\``

/** A palavra sem aspas nas pontas e sem `;` no fim. Laço em vez de regex: `["']+$` recomeça em cada aspa do meio. */
function unquote(word: string): string {
  let start = 0
  let end = word.length
  while (start < end && QUOTES.includes(word[start])) start++
  while (end > start && (QUOTES.includes(word[end - 1]) || word[end - 1] === ';')) end--
  return word.slice(start, end)
}

/**
 * O nome sem a versão (`lodash@4`, `@types/node@20`, `requests==2.31`, `requests[socks]>=2`),
 * ou `null` para o que é caminho, link, repositório ou frase, e não nome.
 */
function withoutVersion(token: string, ecosystem: CheckEcosystem): string | null {
  if (/\s/.test(token) || token.includes('://') || token.startsWith('.')) return null
  if (/\.(txt|whl|tgz|tar\.gz|zip)$/i.test(token)) return null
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
