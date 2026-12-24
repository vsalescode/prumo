import { ArrowUpRight } from 'lucide-react'
import type { ReactNode } from 'react'
import { Header } from '../layout/Header'

const REPO = 'https://github.com/vsalescode/prumo'

/** Como o Prumo foi feito, parte por parte. Os números vêm do README e dos testes do repositório. */
const BUILD: { term: string; description: ReactNode }[] = [
  {
    term: 'API',
    description: (
      <>
        Java 21 com Spring Boot 4. A análise consulta os serviços externos em paralelo, com threads virtuais, e fica
        registrada num PostgreSQL com o esquema versionado pelo Flyway.
      </>
    ),
  },
  {
    term: 'Site',
    description: <>React 19 com Vite e TypeScript, servido como arquivos estáticos. Não pede conta nem login.</>,
  },
  {
    term: 'Dados',
    description: (
      <>
        Maven Central, npm registry, PyPI, OSV.dev, GitHub Advisory Database e endoflife.date, todas fontes públicas.
        Algumas são consultadas na hora, e as abas de alertas e de versões se atualizam sozinhas de tempos em tempos.
      </>
    ),
  },
  {
    term: 'Falhas',
    description: (
      <>
        As respostas ficam num cache em memória (Caffeine). Se um serviço cai, um circuit breaker (Resilience4j) para de
        chamá-lo por um tempo e o relatório sai com o que chegou, avisando o que ficou de fora. Cada IP tem um limite
        de pedidos por minuto (Bucket4j).
      </>
    ),
  },
  {
    term: 'Decisões',
    description: (
      <>
        As escolhas que o código sozinho não explica viraram registros de decisão, com as alternativas descartadas e
        as consequências. São 12, na <ExternalLink href={`${REPO}/tree/main/docs/adr`}>pasta docs/adr</ExternalLink>.
      </>
    ),
  },
  {
    term: 'Testes',
    description: (
      <>
        Mais de 300 na API, entre unitários, de controller e alguns de integração com um PostgreSQL de verdade
        (Testcontainers), e mais de 150 no site com Vitest. O Playwright confere os fluxos principais no computador e
        no celular. O GitHub Actions roda os testes da API ou do site em todo pull request que mexe neles.
      </>
    ),
  },
  {
    term: 'Carga',
    description: (
      <>
        Num teste com k6 na minha máquina, com a API num container de 1 CPU e 1 GB, saíram 217 análises por segundo
        com p95 de 377 ms e nenhum erro. As rotas que respondem da memória passaram de mil pedidos por segundo. O site
        publicado roda com menos CPU, então esses números valem para o teste local. O resto está no{' '}
        <ExternalLink href={`${REPO}#teste-de-carga`}>README</ExternalLink>.
      </>
    ),
  },
]

const PROJECTS: { name: string; href: string; description: string }[] = [
  {
    name: 'Mini ERP',
    href: 'https://github.com/vsalescode/mini-erp',
    description:
      'API de estoque e vendas em Spring Boot. O saldo nunca fica negativo, nem com vendas simultâneas, e os testes provam isso contra um PostgreSQL real.',
  },
  {
    name: 'Integra ERP',
    href: 'https://github.com/vsalescode/integra-erp',
    description:
      'Recebe pedidos de uma loja por webhook e manda para o Mini ERP pelo RabbitMQ, sem perder nem duplicar pedido quando o ERP cai.',
  },
  {
    name: 'netblame',
    href: 'https://github.com/vsalescode/netblame',
    description: 'Diagnóstico de rede para Windows que descobre se a conexão cai no PC, no roteador, no provedor ou na rota.',
  },
]

const CONTACT: { label: string; href: string; shown: string }[] = [
  { label: 'GitHub', href: 'https://github.com/vsalescode', shown: 'github.com/vsalescode' },
  { label: 'LinkedIn', href: 'https://www.linkedin.com/in/vsalescode', shown: 'linkedin.com/in/vsalescode' },
  { label: 'Portfólio', href: 'https://vsalescode.pages.dev', shown: 'vsalescode.pages.dev' },
]

/** Página sobre o projeto e sobre quem o fez. Fica fora das abas, no botão ao lado do tema. */
export function AboutScreen() {
  return (
    <>
      <Header />
      <main className="about">
        <h1 className="about-title">Sobre o Prumo</h1>
        <p className="about-lede">
          O nome vem do prumo de pedreiro, o fio com um peso na ponta que mostra se a parede está reta. O Prumo faz o
          mesmo com as dependências de um projeto: confere em dados públicos de hoje se o que você usa, ou está para
          instalar, está em dia e é seguro.
        </p>
        <p className="about-links">
          <ExternalLink href={REPO}>Código no GitHub</ExternalLink>
          <ExternalLink href="https://prumo-api-55jk.onrender.com/swagger-ui.html">Documentação da API</ExternalLink>
        </p>

        <section className="about-section about-prose" aria-labelledby="about-why">
          <h2 id="about-why" className="about-heading">
            Por que eu fiz
          </h2>
          <p>
            Muita coisa muda nas dependências de um dia para o outro. Só no PyPI chega a sair uma dúzia de
            vulnerabilidades novas num dia, e no Maven o número fica perto disso. Cada uma aparece num lugar diferente:
            no OSV.dev, no GitHub Advisory, no registro de cada linguagem. Eu queria ver tudo isso junto, numa página
            que abre e já mostra o que saiu.
          </p>
          <p>
            Defini um critério para o que entra no Prumo: só o que uma IA não responde bem. Ela tem data de corte
            e não consulta o registro de pacotes, então erra justamente no que foi publicado ontem. A aba "Esse pacote
            existe?" nasceu disso: uma IA às vezes inventa o nome de um pacote, alguém pode registrar esse nome
            com malware, e só consultando o registro na hora dá para perceber.
          </p>
          <p>
            Também queria um projeto para cuidar do que só aparece em produção: o que acontece quando um serviço externo
            sai do ar ou quando chegam muitos pedidos de uma vez.
          </p>
        </section>

        <section className="about-section" aria-labelledby="about-build">
          <h2 id="about-build" className="about-heading">
            Como foi feito
          </h2>
          <dl className="about-build">
            {BUILD.map(({ term, description }) => (
              <div key={term} className="about-build-row">
                <dt>{term}</dt>
                <dd>{description}</dd>
              </div>
            ))}
          </dl>
        </section>

        <section className="about-section about-prose" aria-labelledby="about-author">
          <h2 id="about-author" className="about-heading">
            Quem fez
          </h2>
          <p className="about-name">João Victor Sales da Silva</p>
          <p className="about-role">Desenvolvedor backend · Java, Spring Boot, Node.js, TypeScript, PostgreSQL</p>
          <p>
            Comecei a programar em 2020, como freelancer. Por cinco anos mantive o back-end em Lua de uma plataforma
            multiplayer em tempo real, com mais de 120 pessoas conectadas ao mesmo tempo, e entregava uma atualização
            por mês. Testava cada versão numa cópia do servidor antes de publicar e fazia backup antes de corrigir
            dado de usuário no banco.
          </p>
          <p>
            De março a agosto de 2026 fui estagiário de desenvolvimento de software e IA na Hiwis, uma consultoria. Fui o
            único responsável pelos projetos de três clientes. A peça maior foi uma integração em Java que carrega cerca de
            2 milhões de registros por dia num PostgreSQL. Também escrevi APIs em Node.js e otimizei consultas de painéis
            que levavam de 30 a 40 segundos para abrir até ficarem em poucos segundos.
          </p>
          <p>
            Hoje estudo Engenharia de Software na UNINTER e sigo com projetos próprios, como os de baixo. Moro em
            Pacatuba, no Ceará, e procuro estágio ou vaga júnior de backend, remota ou híbrida em Fortaleza.
          </p>

          <h3 className="about-subheading">Outros projetos</h3>
          <ul className="about-projects">
            {PROJECTS.map(({ name, href, description }) => (
              <li key={name}>
                <ExternalLink href={href}>{name}</ExternalLink>
                <span>{description}</span>
              </li>
            ))}
          </ul>

          <h3 className="about-subheading">Contato</h3>
          <ul className="about-contact">
            {CONTACT.map(({ label, href, shown }) => (
              <li key={label}>
                <span className="about-contact-label">{label}</span>
                <ExternalLink href={href}>{shown}</ExternalLink>
              </li>
            ))}
          </ul>
        </section>
      </main>
    </>
  )
}

function ExternalLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <a className="about-link" href={href} target="_blank" rel="noreferrer">
      {children}
      <ArrowUpRight size={14} aria-hidden="true" />
    </a>
  )
}
