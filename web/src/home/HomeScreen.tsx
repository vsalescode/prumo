import { Bug, ChevronRight, HeartPulse, PackageCheck, PackageSearch, ShieldAlert, SquareTerminal, type LucideIcon } from 'lucide-react'
import { Header } from '../layout/Header'
import { routeHref, type Page } from '../layout/route'

const PATHS: { page: Page; title: string; description: string; Icon: LucideIcon }[] = [
  {
    page: 'analysis',
    title: 'Saúde do projeto',
    description:
      'Cole o pom.xml ou o package.json e veja o que atualizar primeiro: atraso, vulnerabilidades e fim de suporte de cada dependência, com uma nota de 0 a 100.',
    Icon: HeartPulse,
  },
  {
    page: 'before-install',
    title: 'Qual versão instalar',
    description:
      'A versão que vale instalar hoje de cada linguagem, framework e banco, e até quando cada uma tem suporte.',
    Icon: PackageCheck,
  },
  {
    page: 'package-check',
    title: 'Esse pacote existe?',
    description:
      'Cole os pacotes que uma IA ou um tutorial mandou instalar e veja se cada um existe no npm ou no PyPI, se tem registro de malware e se dá para confiar.',
    Icon: PackageSearch,
  },
  {
    page: 'compromised',
    title: 'Pacotes maliciosos',
    description:
      'Os alertas de malware mais recentes do npm, do Maven e do PyPI, com destaque para pacotes de verdade que tiveram uma versão sequestrada.',
    Icon: ShieldAlert,
  },
  {
    page: 'vulnerabilities',
    title: 'Vulnerabilidades recentes',
    description:
      'As vulnerabilidades publicadas mais recentemente no npm, no Maven e no PyPI, com as versões afetadas e a versão que corrige.',
    Icon: Bug,
  },
  {
    page: 'skill',
    title: 'Skill para o Claude',
    description:
      'Faça o Claude Code consultar o Prumo antes de instalar um pacote e quando você pergunta pelas dependências do projeto.',
    Icon: SquareTerminal,
  },
]

/** Tela inicial: diz o que o Prumo faz e leva a cada aba. */
export function HomeScreen() {
  return (
    <>
      <Header />
      <main className="home">
        <h1 className="home-title">Seu projeto está no prumo?</h1>
        <p className="home-lede">
          O Prumo confere as dependências do seu projeto com dados públicos: o que está atrasado, o que tem
          vulnerabilidade e o que está saindo de suporte. Funciona colando texto, sem conta, sem token e sem acesso ao
          repositório.
        </p>

        <h2 className="home-heading">O que você quer ver?</h2>
        <ul className="home-paths">
          {PATHS.map(({ page, title, description, Icon }) => (
            <li key={page}>
              {/* O nome do link é só o título; a descrição vira a explicação, para o leitor de tela não ler tudo como nome. */}
              <a
                className="home-path"
                href={routeHref(page)}
                aria-labelledby={`home-${page}-title`}
                aria-describedby={`home-${page}-description`}
              >
                <Icon className="home-path-icon" size={20} aria-hidden="true" />
                <span className="home-path-text">
                  <span id={`home-${page}-title`} className="home-path-title">
                    {title}
                  </span>
                  <span id={`home-${page}-description`} className="home-path-description">
                    {description}
                  </span>
                </span>
                <ChevronRight className="home-path-arrow" size={18} aria-hidden="true" />
              </a>
            </li>
          ))}
        </ul>
      </main>
    </>
  )
}
