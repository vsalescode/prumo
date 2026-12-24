import type { ReactNode } from 'react'
import { ExternalLink } from '../layout/ExternalLink'
import { Header } from '../layout/Header'
import { CommandBlock } from './CommandBlock'

const SKILL_FOLDER = 'https://github.com/vsalescode/prumo/tree/main/skill/prumo'
const RAW = 'https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo'
const ISSUES = 'https://github.com/vsalescode/prumo/issues'

/** Os mesmos comandos do README: baixam o SKILL.md e os dois scripts para a pasta de skills do Claude Code. */
const INSTALL_BASH = [
  'mkdir -p ~/.claude/skills/prumo/scripts',
  `curl -fsSL ${RAW}/SKILL.md -o ~/.claude/skills/prumo/SKILL.md`,
  `curl -fsSL ${RAW}/scripts/node-minimo.js -o ~/.claude/skills/prumo/scripts/node-minimo.js`,
  `curl -fsSL ${RAW}/scripts/na-faixa.js -o ~/.claude/skills/prumo/scripts/na-faixa.js`,
].join('\n')

const INSTALL_POWERSHELL = [
  'New-Item -ItemType Directory -Force "$HOME\\.claude\\skills\\prumo\\scripts" | Out-Null',
  `curl.exe -fsSL ${RAW}/SKILL.md -o "$HOME\\.claude\\skills\\prumo\\SKILL.md"`,
  `curl.exe -fsSL ${RAW}/scripts/node-minimo.js -o "$HOME\\.claude\\skills\\prumo\\scripts\\node-minimo.js"`,
  `curl.exe -fsSL ${RAW}/scripts/na-faixa.js -o "$HOME\\.claude\\skills\\prumo\\scripts\\na-faixa.js"`,
].join('\n')

/** O que a skill faz, na ordem das seções do SKILL.md. */
const DOES: { term: string; description: ReactNode }[] = [
  {
    term: 'Antes de instalar',
    description: (
      <>
        Quando o Claude vai rodar um <code>npm install</code> ou um <code>pip install</code>, a skill manda os nomes
        para o Prumo e confere se cada pacote existe e se tem registro de malware. Se o nome não existe ou o pacote é
        malicioso, ele não instala e explica por quê. Quando o Prumo acha um nome parecido que existe, a sugestão vem junto.
      </>
    ),
  },
  {
    term: 'Saúde do projeto',
    description: (
      <>
        Analisa o <code>pom.xml</code> ou o <code>package.json</code> e mostra o atraso, as vulnerabilidades conhecidas
        e o fim de suporte de cada dependência declarada, com uma ordem do que atualizar. A análise
        manda o arquivo inteiro para a API, então ele pede permissão antes. Num projeto Gradle, manda só os nomes e as
        versões das dependências.
      </>
    ),
  },
  {
    term: 'Alertas recentes',
    description: (
      <>
        Compara tudo o que o projeto instala, inclusive as dependências indiretas listadas no lockfile, com os pacotes
        maliciosos e as vulnerabilidades publicados nos últimos dias, e diz só o que bateu. Isso não envia nada do
        projeto.
      </>
    ),
  },
  {
    term: 'Versões',
    description: (
      <>
        Diz qual versão de Node, Java, Python, Spring Boot, PostgreSQL e afins tem suporte hoje. Antes, procura a versão
        que o projeto já usa no manifesto, no Dockerfile e no CI e parte dela. Se não acha nenhuma, pergunta se existe
        uma obrigatória.
      </>
    ),
  },
  {
    term: 'Versão mínima',
    description: (
      <>
        Mostra a menor versão de Node, Java ou Python que o projeto aceita, com prova. No Node, cruza o{' '}
        <code>engines</code> de todos os pacotes do <code>package-lock.json</code> ou do <code>pnpm-lock.yaml</code>. No
        Java, compila com uma versão mais baixa e mostra o arquivo e a linha que quebram. No Python, baixa uma imagem
        Docker do Python na versão pedida e instala o projeto nela. Isso roda na sua máquina, sem chamar o Prumo.
      </>
    ),
  },
  {
    term: 'O que sobra',
    description: (
      <>
        Aponta dependências declaradas que o código não usa, com knip, <code>dependency:analyze</code> ou deptry. Antes
        de propor tirar uma, procura o nome nos imports e na configuração.
      </>
    ),
  },
]

/** Página da skill do Prumo para o Claude Code. */
export function SkillScreen() {
  return (
    <>
      <Header />
      <main className="about skill">
        <h1 className="about-title">Skill para o Claude Code</h1>
        <p className="about-lede">
          Com esta skill, o Claude Code consulta o Prumo enquanto trabalha no seu projeto. Ele mostra o que encontrou, com
          a fonte e a data, e pergunta antes de instalar um pacote, trocar uma versão ou editar qualquer arquivo.
        </p>
        <p className="about-links">
          <ExternalLink href="https://github.com/vsalescode/prumo/blob/main/skill/prumo/SKILL.md">Ler o SKILL.md</ExternalLink>
          <ExternalLink href={SKILL_FOLDER}>Pasta da skill no GitHub</ExternalLink>
        </p>

        <section className="about-section" aria-labelledby="skill-does">
          <h2 id="skill-does" className="about-heading">
            O que ela faz
          </h2>
          <dl className="skill-features">
            {DOES.map(({ term, description }) => (
              <div key={term}>
                <dt>{term}</dt>
                <dd>{description}</dd>
              </div>
            ))}
          </dl>
        </section>

        <section className="about-section" aria-labelledby="skill-public">
          <h2 id="skill-public" className="about-heading">
            Código aberto
          </h2>
          <div className="skill-public">
            <p>
              O código do Prumo é aberto, sob a licença MIT, e o da skill também. Antes de instalar, dá para ler o{' '}
              <code>SKILL.md</code> e os dois scripts e conferir o que a skill pede ao Claude: os comandos que ele roda, o
              que manda para a API e em que momento pergunta antes. Os scripts rodam na sua máquina, não acessam a rede e
              não instalam nada. A API que a skill consulta está no mesmo repositório.
            </p>
            <p>Se achar algo errado, ou algo que não devia estar ali, abra uma issue ou mande um pull request.</p>
            <p className="about-links">
              <ExternalLink href={SKILL_FOLDER}>Ver o código da skill</ExternalLink>
              <ExternalLink href={ISSUES}>Abrir uma issue</ExternalLink>
            </p>
          </div>
        </section>

        <section className="about-section skill-install" aria-labelledby="skill-install">
          <h2 id="skill-install" className="about-heading">
            Como instalar
          </h2>
          <p>
            Baixe os três arquivos para a pasta de skills do Claude Code. No Linux, no macOS ou no Git Bash:
          </p>
          <CommandBlock label="Comandos para o bash" command={INSTALL_BASH} />
          <p>No PowerShell:</p>
          <CommandBlock label="Comandos para o PowerShell" command={INSTALL_POWERSHELL} />
          <p>
            A skill chama a API com o <code>curl</code>, e os scripts precisam do <code>node</code>.
            Para usar outra instância da API, defina a variável <code>PRUMO_API_URL</code>.
          </p>
        </section>
      </main>
    </>
  )
}
