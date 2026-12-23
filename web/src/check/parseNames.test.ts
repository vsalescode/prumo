import { describe, expect, it } from 'vitest'
import { normalize, parseNames } from './parseNames'

describe('parseNames no npm', () => {
  it('lê um nome por linha e separados por vírgula', () => {
    expect(parseNames('lodash\nexpress, chalk\n\n  zod  ', 'NPM').names).toEqual(['lodash', 'express', 'chalk', 'zod'])
  })

  it('tira as palavras e as opções dos comandos de instalação', () => {
    const text = [
      'npm install express cors',
      'npm i -D typescript @types/node',
      'yarn add react@18 react-dom@^18.3.1',
      'pnpm add --save-exact vite',
      '$ bun add hono',
      'npx create-vite',
    ].join('\n')

    expect(parseNames(text, 'NPM').names).toEqual([
      'express', 'cors', 'typescript', '@types/node', 'react', 'react-dom', 'vite', 'hono', 'create-vite',
    ])
  })

  it('não tira nome de comando que não instala', () => {
    const text = [
      'npm init -y',
      'npm run dev',
      'cd meu-app',
      'git clone https://github.com/x/y',
      'node index.js',
      'yarn',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['yarn'], ignored: [] })
  })

  it('pega só o pacote que o npx e o dlx rodam, e não os argumentos dele', () => {
    const text = 'npx create-react-app meu-app\npnpm dlx degit user/repo pasta\nnpx -y -p typescript tsc --init\nbunx cowsay oi'

    expect(parseNames(text, 'NPM')).toEqual({ names: ['create-react-app', 'degit', 'typescript', 'cowsay'], ignored: [] })
  })

  it('consulta o pacote create- que os comandos create e init rodam', () => {
    const text = [
      'npm create vite@latest meu-app -- --template react',
      'npm init vite',
      'npm init -y',
      'yarn create react-app x',
      'pnpm create @tanstack/start',
      'bun create @scope',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({
      names: ['create-vite', 'create-react-app', '@tanstack/create-start', '@scope/create'],
      ignored: [],
    })
  })

  it('consulta o pacote que traz o programa que o npx roda, e não um pacote de mesmo nome', () => {
    expect(parseNames('npx tsc --init\nnpx ng new app\npnpm dlx ncu -u\nnpx vite', 'NPM').names)
      .toEqual(['typescript', '@angular/cli', 'npm-check-updates', 'vite'])
    expect(parseNames('uvx http GET example.com\npipx run pip-compile', 'PYPI').names).toEqual(['httpie', 'pip-tools'])
  })

  it('lê o pacote com nome de ferramenta logo depois do verbo', () => {
    expect(parseNames('npm install -g yarn pnpm\nsudo npm i npm@latest', 'NPM').names).toEqual(['yarn', 'pnpm', 'npm'])
  })

  it('pula o valor só das opções que levam valor naquela ferramenta', () => {
    const text = [
      'npm i -f lodash',
      'npm i -w packages/web --registry https://r.example.com axios',
      'pnpm add -w -D zod --filter web',
      'npx --package=typescript tsc',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['lodash', 'axios', 'zod', 'typescript'], ignored: [] })
  })

  it('lê a lista que uma IA escreve, com negrito, código e explicação depois do nome', () => {
    const text = [
      'Você vai precisar destes pacotes:',
      '- **express**: framework web',
      '- `cors` - libera outras origens',
      '1. __dotenv__ — lê o .env',
      '* *zod* (validação)',
      'Depois rode:',
      '~/meu-app$ npm i helmet',
      'PS C:\\app> npm i morgan',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['express', 'cors', 'dotenv', 'zod', 'helmet', 'morgan'], ignored: [] })
  })

  it('lê só a primeira coluna de uma tabela do markdown, sem o cabeçalho', () => {
    const text = [
      '| Pacote | Função |',
      '|:---|---:|',
      '| **express** | servidor |',
      '| `zod` | validação |',
      '| `npm i helmet` | cabeçalhos |',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['express', 'zod', 'helmet'], ignored: [] })
  })

  it('acha a coluna do pacote pelo cabeçalho, mesmo numerada ou por categoria', () => {
    const numbered = '| # | Pacote | Uso |\n|---|---|---|\n| 1 | express | servidor |\n| 2 | zod | validação |'
    const byCategory = '| Categoria | Package |\n|---|---|\n| Servidor | express |'
    const noHeaderName = '| # | Item |\n|---|---|\n| 1 | cors |'

    expect(parseNames(numbered, 'NPM')).toEqual({ names: ['express', 'zod'], ignored: [] })
    expect(parseNames(byCategory, 'NPM')).toEqual({ names: ['express'], ignored: [] })
    expect(parseNames(noHeaderName, 'NPM')).toEqual({ names: ['cors'], ignored: [] })
  })

  it('prefere o comando entre crases de qualquer coluna e lê a tabela sem barras nas pontas', () => {
    const withCommand = '| Biblioteca | Instalação |\n|---|---|\n| React Router | `npm i react-router-dom` |'
    const bare = 'Pacote | Função\n--- | ---\nexpress | servidor\n\nnpm i ms | grep x'

    expect(parseNames(withCommand, 'NPM')).toEqual({ names: ['react-router-dom'], ignored: [] })
    expect(parseNames(bare, 'NPM')).toEqual({ names: ['express', 'ms'], ignored: [] })
  })

  it('manda para os ignorados o item de várias palavras, sem tirar nomes dele', () => {
    const text = [
      'react react-dom vite, axios',
      'Use o pacote express para o servidor',
      'next dev',
      '- Tailwind CSS',
      'found 0 vulnerabilities',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({
      names: ['axios'],
      ignored: ['react react-dom vite', 'Use o pacote express para o servidor', 'next dev', 'Tailwind CSS', 'found 0 vulnerabilities'],
    })
  })

  it('lê no npm o nome da prosa em minúsculas e pelo nome do pacote', () => {
    const text = '- Zod\n- Express 4\n- Next.js 14\n- Vue.js\n- Node.js'

    expect(parseNames(text, 'NPM')).toEqual({ names: ['zod', 'express', 'next', 'vue'], ignored: ['Node.js'] })
    expect(parseNames('npm i JSONStream', 'NPM').names).toEqual(['JSONStream'])
    expect(parseNames('- Django\n- Flask', 'PYPI').names).toEqual(['Django', 'Flask'])
  })

  it('lê o nome seguido da versão', () => {
    expect(parseNames('- react 18\n- express v4\n+ zod 3.23.8', 'NPM').names).toEqual(['react', 'express', 'zod'])
    expect(parseNames('requests 2.31.0\nSuccessfully installed urllib3-2.0.4 idna-3.6', 'PYPI')).toEqual({
      names: ['requests'],
      ignored: ['Successfully installed urllib3-2.0.4 idna-3.6'],
    })
  })

  it('lê o que vem depois de um rótulo, e não o rótulo', () => {
    const text = [
      'Importante: rode npm i zod antes',
      'Dica: express, cors',
      'Passo 1: npm install helmet',
      'Note: this is required',
      '**Dependencies:**',
      'Usage:',
      'express: framework web',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({
      names: ['express', 'cors', 'helmet'],
      ignored: ['rode npm i zod antes', 'this is required'],
    })
  })

  it('lê a lista de stack pela categoria, sem tomar a categoria por pacote', () => {
    const text = [
      '- **ORM**: prisma',
      '- **Frontend:** React, Vite',
      '- **Validação**: zod',
      'Backend: Express 4 + cors',
      '- **cors**: middleware',
      '- **helmet**: cabeçalhos de segurança',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({
      names: ['prisma', 'react', 'vite', 'zod', 'express', 'cors', 'helmet'],
      ignored: [],
    })
  })

  it('não toma por pacote o nome de arquivo que abre um bloco de código', () => {
    const text = '**package.json**\nindex.ts:\nDockerfile\nmain.py\nchart.js\nnormalize.css'

    expect(parseNames(text, 'NPM')).toEqual({ names: ['chart.js', 'normalize.css'], ignored: [] })
    expect(parseNames('pyproject.toml:\nmain.py\ndiscord.py', 'PYPI').names).toEqual(['discord.py'])
  })

  it('não tira nome de YAML de CI, de cópia de resposta nem de linha de código', () => {
    const text = [
      '- run: npm ci',
      '- uses: actions/checkout@v4',
      'name: CI',
      'bash',
      'Copy code',
      'npm install express',
      'Pronto.',
      'else:',
      'return',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['express'], ignored: ['bash', 'Copy code', 'Pronto', 'return'] })
  })

  it('tira a pontuação de fim de frase, os marcadores + e – e o link do markdown', () => {
    const text = 'Rode npm install express.\n+ zod.\n– ms!\n- [helmet](https://www.npmjs.com/package/helmet)'

    expect(parseNames(text, 'NPM')).toEqual({ names: ['zod', 'ms', 'helmet'], ignored: ['Rode npm install express'] })
  })

  it('pula as outras opções do npm que levam valor e o redirecionamento de saída', () => {
    const text = 'npm install --omit dev express\nnpm i --loglevel silent zod > log.txt 2>&1;\npnpm add --reporter silent ms | grep warn'

    expect(parseNames(text, 'NPM')).toEqual({ names: ['express', 'zod', 'ms'], ignored: [] })
  })

  it('lê o comando com opção antes do verbo, com sudo e com workspace do yarn', () => {
    const text = [
      'npm --prefix web i zod',
      'pnpm --filter web add hono',
      'pnpm -C api add --save-dev vitest',
      'yarn workspace web add ms',
      'sudo -u root npm i -g pm2',
      'cd app & npm i express',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['zod', 'hono', 'vitest', 'ms', 'pm2', 'express'], ignored: [] })
  })

  it('tira o prompt de root e o de terminais com tema', () => {
    const text = 'root@box:/app# npm i zod\n❯ pnpm add hono\n➜  app git:(main) npm i ms'

    expect(parseNames(text, 'NPM')).toEqual({ names: ['zod', 'hono'], ignored: ['app git:(main) npm i ms'] })
    expect(parseNames('!pip install pandas\n%pip install numpy', 'PYPI').names).toEqual(['pandas', 'numpy'])
  })

  it('lê o comando depois do RUN, de variáveis de ambiente e no meio de uma frase entre crases', () => {
    const text = [
      'RUN npm ci && npm i sharp',
      'NODE_ENV=dev CI=1 npm i zod',
      'Instale com `npm install helmet` e depois rode `npm run dev`.',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['sharp', 'zod', 'helmet'], ignored: [] })
  })

  it('separa os comandos encadeados na mesma linha', () => {
    const text = 'npm i express && npm i -D vitest || yarn add zod; pnpm add hono | npm i ms'

    expect(parseNames(text, 'NPM')).toEqual({ names: ['express', 'vitest', 'zod', 'hono', 'ms'], ignored: [] })
  })

  it('tira a versão sem confundir o @ do escopo', () => {
    expect(parseNames('@types/node@20.11.0, lodash@latest, @scope/pkg', 'NPM').names)
      .toEqual(['@types/node', 'lodash', '@scope/pkg'])
  })

  it('lê as dependências de um trecho de package.json', () => {
    const text = [
      '```json',
      '{',
      '  "name": "meu-app",',
      '  "dependencies": {',
      '    "express": "^4.19.2",',
      '    "@prisma/client": "5.0.0"',
      '  }',
      '}',
      '```',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['express', '@prisma/client'], ignored: [] })
  })

  it('lê do package.json só as seções de dependências', () => {
    const text = [
      '{',
      '  "name": "meu-app",',
      '  "homepage": "https://example.com",',
      '  "bugs": { "url": "https://example.com/issues" },',
      '  "scripts": {',
      '    "dev": "vite",',
      '    "build": "tsc -b && vite build"',
      '  },',
      '  "files": ["dist"],',
      '  "devDependencies": { "vite": "^5", "vitest": "^2" },',
      '  "peerDependencies": {',
      '    "react": ">=18"',
      '  }',
      '}',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['vite', 'vitest', 'react'], ignored: [] })
  })

  it('lê o package.json minificado e o trecho solto de dependências', () => {
    const minified = '{"name":"x","scripts":{"test":"jest"},"dependencies":{"lodash":"^4"},"version":"1.0.0"}'

    expect(parseNames(minified, 'NPM').names).toEqual(['lodash'])
    expect(parseNames('"express": "^4.19.2",\n"version": "1.0.0",\n"zod": "^3"', 'NPM').names).toEqual(['express', 'zod'])
  })

  it('não toma por dependência os itens de lista do package.json, um por linha', () => {
    const text = [
      '{',
      '  "files": [',
      '    "dist",',
      '    "src"',
      '  ],',
      '  "eslintConfig": {',
      '    "extends": [',
      '      "react-app"',
      '    ]',
      '  },',
      '  "dependencies": { "a": "^1" }',
      '}',
    ].join('\n')

    expect(parseNames(text, 'NPM')).toEqual({ names: ['a'], ignored: [] })
  })

  it('lê o objeto de dependências colado sem a chave da seção', () => {
    expect(parseNames('{\n  "express": "^4",\n  "zod": "^3",\n  "homepage": "https://x.dev"\n}', 'NPM').names)
      .toEqual(['express', 'zod'])
  })

  it('pula a dependência que não vem do registro e lê o pacote do alias npm:', () => {
    const text = JSON.stringify({
      dependencies: {
        '@acme/ui': 'workspace:*',
        'react-17': 'npm:react@17',
        legacy: 'npm:@scope/old@1',
        fork: 'github:me/fork',
        loc: 'file:../loc',
        short: 'me/repo',
        lodash: 'latest',
      },
    })

    expect(parseNames(text, 'NPM')).toEqual({ names: ['react', '@scope/old', 'lodash'], ignored: [] })
  })

  it('começa cada bloco de código do zero no package.json', () => {
    const text = '```js\n{\n```\n\n```json\n"express": "^4"\n```'

    expect(parseNames(text, 'NPM').names).toEqual(['express'])
  })

  it('separa o que não é nome de pacote do registro', () => {
    const result = parseNames('lodash\nuser/repo\nhttps://github.com/x/y.git\n./local-pkg\nisto-é-inválido', 'NPM')

    expect(result.names).toEqual(['lodash'])
    expect(result.ignored).toEqual(['user/repo', 'https://github.com/x/y.git', './local-pkg', 'isto-é-inválido'])
  })

  it('ignora nome que começa com hífen, que a API recusaria', () => {
    expect(parseNames('@scope/-x\n-lodash\nok', 'NPM')).toEqual({ names: ['ok'], ignored: ['@scope/-x'] })
  })

  it('não repete nome, nem com outra caixa', () => {
    expect(parseNames('chalk, Chalk, chalk@5', 'NPM').names).toEqual(['chalk'])
  })

  it('ignora nome maior que o teto do npm', () => {
    const long = 'a'.repeat(215)

    expect(parseNames(long, 'NPM')).toEqual({ names: [], ignored: [long] })
  })

  it('ignora comentários e marcadores de lista', () => {
    expect(parseNames('# dependências\n- axios\n* dayjs\n1. ms\n// fim', 'NPM').names).toEqual(['axios', 'dayjs', 'ms'])
  })
})

describe('parseNames no PyPI', () => {
  it('lê um requirements.txt com versões, extras, marcadores e comentários', () => {
    const text = [
      '# web',
      'Django>=4.2,<5.0',
      'requests[socks,security]==2.31.0  # http',
      'numpy ; python_version >= "3.9"',
      'pydantic~=2.5',
      '-r outros.txt',
      '-e git+https://github.com/x/y.git#egg=y',
      'https://example.com/pkg.whl',
    ].join('\n')

    const result = parseNames(text, 'PYPI')

    expect(result.names).toEqual(['Django', 'requests', 'numpy', 'pydantic'])
    expect(result.ignored).toEqual(['https://example.com/pkg.whl'])
  })

  it('tira as palavras dos comandos do pip, do uv e do poetry', () => {
    const text = 'pip install flask gunicorn\npython -m pip install --upgrade httpx\nuv add ruff\npoetry add pytest'

    expect(parseNames(text, 'PYPI').names).toEqual(['flask', 'gunicorn', 'httpx', 'ruff', 'pytest'])
  })

  it('não tira nome de comando que não instala e lê o pacote com nome de ferramenta', () => {
    const text = [
      'python -m venv .venv',
      'source .venv/bin/activate',
      'pip freeze',
      'python3 -m pip install uv',
      'pip install poetry pip',
      'uv pip install fastapi',
      'uvx ruff check .',
      'pipx run black --check src',
    ].join('\n')

    expect(parseNames(text, 'PYPI')).toEqual({
      names: ['uv', 'poetry', 'pip', 'fastapi', 'ruff', 'black'],
      ignored: [],
    })
  })

  it('pula o valor das opções do pip, do uv e do poetry', () => {
    const text = [
      'pip install -f ./wheels -i https://pypi.example.com/simple httpx',
      'poetry add --group dev pytest',
      'uv add --optional web -p 3.12 starlette',
      'uvx --from httpie http GET example.com',
    ].join('\n')

    expect(parseNames(text, 'PYPI')).toEqual({ names: ['httpx', 'pytest', 'starlette', 'httpie'], ignored: [] })
  })

  it('não tira nome de frase e lê a linha continuada do requirements.txt', () => {
    const text = 'Use o pacote requests para chamadas HTTP\nhttpx (cliente assíncrono)\nflask==3.0.0 \\\n    --hash=sha256:abc'

    expect(parseNames(text, 'PYPI')).toEqual({
      names: ['httpx', 'flask'],
      ignored: ['Use o pacote requests para chamadas HTTP'],
    })
  })

  it('pula as outras opções do pip que levam valor e o redirecionamento de saída', () => {
    const text = [
      'pip install --timeout 60 --progress-bar off flask',
      'pip install --upgrade-strategy eager httpx 2>&1 | tee log.txt',
      'uvx --with rich ruff check',
    ].join('\n')

    expect(parseNames(text, 'PYPI')).toEqual({ names: ['flask', 'httpx', 'rich', 'ruff'], ignored: [] })
  })

  it('lê o comando do Python com versão, opções antes do verbo e prompt de ambiente virtual', () => {
    const text = [
      'py -3 -m pip install flask',
      'sudo -H pip install gunicorn',
      'python3.11 -m pip install rich',
      'pip3.12 install httpx',
      '(venv) $ pip install typer',
      '(venv) user@host:~/app$ pip install click',
      '(.venv) PS C:\\app> python.exe -m pip install pydantic',
      'requests==2.31  # http',
    ].join('\n')

    expect(parseNames(text, 'PYPI')).toEqual({
      names: ['flask', 'gunicorn', 'rich', 'httpx', 'typer', 'click', 'pydantic', 'requests'],
      ignored: [],
    })
  })

  it('lê o comando quebrado em várias linhas no bash, no PowerShell e no cmd', () => {
    const text = [
      'pip install \\',
      '  flask gunicorn \\',
      '  uvicorn',
      'pip install httpx `',
      '  rich',
      'pip install typer ^',
      '  click',
    ].join('\n')

    expect(parseNames(text, 'PYPI')).toEqual({
      names: ['flask', 'gunicorn', 'uvicorn', 'httpx', 'rich', 'typer', 'click'],
      ignored: [],
    })
  })

  it('não junta o comentário terminado em barra com a linha seguinte', () => {
    expect(parseNames('# instale assim \\\npip install flask', 'PYPI').names).toEqual(['flask'])
  })

  it('separa os comandos encadeados sem confundir o ; do marcador de ambiente', () => {
    const text = 'pip install flask; pip install httpx && uv add ruff\nnumpy; python_version >= "3.9"'

    expect(parseNames(text, 'PYPI')).toEqual({ names: ['flask', 'httpx', 'ruff', 'numpy'], ignored: [] })
  })

  it('lê as listas de dependências do pyproject.toml, numa linha ou em várias', () => {
    const text = [
      '```toml',
      '[build-system]',
      'requires = ["setuptools>=61", "wheel"]',
      '[project]',
      'name = "meu-app"',
      'classifiers = [',
      '  "Programming Language :: Python",',
      ']',
      'dependencies = [',
      '  "requests[socks]>=2.31",',
      '  "tomli; python_version < \'3.11\'",',
      ']',
      '[project.optional-dependencies]',
      'dev = ["pytest>=8", \'ruff\']',
      '[dependency-groups]',
      'lint = [',
      '  "mypy"]',
      '```',
    ].join('\n')

    expect(parseNames(text, 'PYPI')).toEqual({
      names: ['setuptools', 'wheel', 'requests', 'tomli', 'pytest', 'ruff', 'mypy'],
      ignored: [],
    })
  })

  it('lê a lista do pyproject.toml numa linha só, sem a seção', () => {
    expect(parseNames('dependencies = ["requests>=2", "httpx"]', 'PYPI')).toEqual({ names: ['requests', 'httpx'], ignored: [] })
  })

  it('lê o requisito com == depois de uma seção de TOML ou de um [rótulo]', () => {
    expect(parseNames('[Nota]\nrequests==2.31\nflask>=3', 'PYPI').names).toEqual(['requests', 'flask'])
    expect(parseNames('[tool.ruff]\nline-length = 100\n\nnumpy==1.0\npandas', 'PYPI').names).toEqual(['numpy', 'pandas'])
  })

  it('pula a dependência do Poetry que não vem do registro', () => {
    const text = '[tool.poetry.dependencies]\nmylib = { path = "../mylib" }\nother = { git = "https://x/y.git" }\nhttpx = "^0.27"'

    expect(parseNames(text, 'PYPI')).toEqual({ names: ['httpx'], ignored: [] })
  })

  it('lê as tabelas de dependências do Poetry', () => {
    const text = [
      '[tool.poetry.dependencies]',
      'python = "^3.11"',
      'fastapi = "^0.110"',
      'uvicorn = { version = "^0.29", extras = ["standard"] }',
      '[tool.poetry.group.dev.dependencies]',
      '"pytest-cov" = "^5"',
      '[tool.poetry.dependencies.sqlalchemy]',
      'version = "^2"',
      '[tool.poetry]',
      'name = "app"',
    ].join('\n')

    expect(parseNames(text, 'PYPI')).toEqual({ names: ['fastapi', 'uvicorn', 'pytest-cov', 'sqlalchemy'], ignored: [] })
  })

  it('trata como repetidos os nomes iguais pela PEP 503', () => {
    expect(parseNames('Typing_Extensions, typing-extensions, typing.extensions', 'PYPI').names)
      .toEqual(['Typing_Extensions'])
  })
})

describe('parseNames com texto enorme', () => {
  it.each([
    ['espaços no meio da linha', 'a' + ' '.repeat(40_000) + 'b'],
    ['colchetes sem fechar', '['.repeat(40_000)],
    ['aspas no meio de uma palavra', 'a' + "'".repeat(40_000) + 'b'],
    ['ponto e vírgula no meio de uma palavra', 'npm i a' + ';'.repeat(40_000) + 'b'],
    ['package.json com aspas sem dois-pontos', '{' + '"a" '.repeat(10_000) + '"b"' + ' '.repeat(40_000)],
    ['operadores separados por espaço', '> '.repeat(20_000) + ',x'],
    ['seção de TOML sem fechar', '[' + ' '.repeat(40_000) + 'x'],
    ['separador de tabela sem fechar', '|' + '-'.repeat(40_000) + 'x'],
    ['arrobas sem prompt', '@'.repeat(40_000) + 'x'],
    ['número longo sem redirecionamento', 'npm i ' + '1'.repeat(40_000) + 'x'],
    ['chave de TOML sem igual', 'a' + ' '.repeat(40_000) + '[x'],
  ])('lê %s em tempo linear', (_, text) => {
    const start = performance.now()
    parseNames(text, 'PYPI')
    parseNames(text, 'NPM')

    expect(performance.now() - start).toBeLessThan(200)
  })
})

describe('normalize', () => {
  it('segue a API: PEP 503 no PyPI e só a caixa no npm', () => {
    expect(normalize('Typing__Extensions', 'PYPI')).toBe('typing-extensions')
    expect(normalize('JSONStream', 'NPM')).toBe('jsonstream')
    expect(normalize('a_b', 'NPM')).toBe('a_b')
  })
})
