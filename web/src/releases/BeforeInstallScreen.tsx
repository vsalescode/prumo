import { TriangleAlert } from 'lucide-react'
import type { ProductCategory, ProductReleases, ReleaseCycleInfo } from '../api/types'
import { formatTime } from '../alerts/format'
import { Header } from '../layout/Header'
import { LoadError, Skeleton } from '../layout/PageStates'
import { formatSupportEnd } from './format'
import { useReleases } from './useReleases'

const GROUPS: { category: ProductCategory; title: string }[] = [
  { category: 'LANGUAGE', title: 'Linguagens' },
  { category: 'FRAMEWORK', title: 'Frameworks' },
  { category: 'DATABASE', title: 'Bancos de dados' },
]

/** Aba "Qual versão instalar": a versão que vale instalar hoje de cada linguagem, framework e banco. */
export function BeforeInstallScreen() {
  const state = useReleases()

  return (
    <>
      <Header />
      <main className="alerts">
        <h1 className="alerts-title">Qual versão instalar</h1>
        <p className="alerts-lede">
          Tutorial antigo e resposta de IA costumam indicar versões que já perderam o suporte. Esta é a versão que vale
          instalar hoje de cada linguagem, framework e banco. Quando o projeto tem versão LTS, de suporte longo, ela é a
          indicada: é a escolha segura para quem está começando.
        </p>
        <p className="alerts-lede">
          Trocar de versão principal, como do Java 21 para o 25, não é só ganhar melhorias: cada uma é uma evolução da
          plataforma, que traz recursos novos, mas também pode mudar comportamentos, marcar recursos como obsoletos e
          remover alguns. Leia as notas de lançamento e o guia de migração antes de trocar. Se o seu projeto está numa
          versão anterior, ela serve enquanto não for mais velha que a da coluna Mais antiga com suporte. Já as atualizações da mesma versão,
          como de 25.0.1 para 25.0.2, trazem correções e vale instalá-las.
        </p>

        {state.status === 'ready' && (
          <div className="alerts-toolbar">
            <p className="alerts-updated">
              Atualizado às <time dateTime={state.releases.updatedAt}>{formatTime(state.releases.updatedAt)}</time>, a
              partir do{' '}
              <a href="https://endoflife.date" target="_blank" rel="noreferrer">
                endoflife.date
                <span className="visually-hidden"> (abre em nova aba)</span>
              </a>
            </p>
          </div>
        )}

        {state.status === 'ready' && state.releases.warnings.length > 0 && (
          <div className="alert alert-warning" role="status">
            <TriangleAlert size={18} className="alert-icon" aria-hidden="true" />
            <div>
              <p className="alert-title">Painel incompleto</p>
              <ul className="alert-list">
                {state.releases.warnings.map((w) => (
                  <li key={w}>{w}</li>
                ))}
              </ul>
            </div>
          </div>
        )}

        {state.status === 'loading' && <Skeleton label="Carregando as versões" />}
        {state.status === 'error' && <LoadError error={state.error} onRetry={state.retry} />}

        {state.status === 'ready' &&
          GROUPS.map(({ category, title }) => {
            const products = state.releases.products.filter((p) => p.category === category)
            return products.length === 0 ? null : <ReleaseGroup key={category} title={title} products={products} />
          })}

        <footer className="alerts-source">
          <p>
            Todos os dados desta página são públicos e vêm do{' '}
            <a href="https://endoflife.date" target="_blank" rel="noreferrer">
              endoflife.date
              <span className="visually-hidden"> (abre em nova aba)</span>
            </a>
            , que acompanha o ciclo de suporte de cada projeto. A escolha da versão indicada é do Prumo: a LTS mais nova
            que ainda tem suporte ou, quando o projeto não tem LTS, a versão mais nova com suporte.
          </p>
        </footer>
      </main>
    </>
  )
}

function ReleaseGroup({ title, products }: { title: string; products: ProductReleases[] }) {
  const id = `versoes-${title.toLowerCase().replace(/\s+/g, '-')}`
  return (
    <section className="releases-group" aria-labelledby={id}>
      <h2 id={id} className="releases-group-title">
        {title}
      </h2>
      <table className="alerts-table releases">
        <thead>
          <tr>
            <th scope="col">Produto</th>
            <th scope="col">Instale</th>
            <th scope="col">Suporte até</th>
            <th scope="col">Mais nova</th>
            <th scope="col">Mais antiga com suporte</th>
          </tr>
        </thead>
        <tbody>
          {products.map((p) => (
            <tr key={p.product}>
              <th scope="row" className="releases-name">
                <a href={p.url} target="_blank" rel="noreferrer">
                  {p.name}
                  <span className="visually-hidden"> (ciclos no endoflife.date, abre em nova aba)</span>
                </a>
              </th>
              <td data-label="Instale" className="releases-install">
                <Version cycle={p.recommended} />
                {p.usesLts && !p.recommended.lts && <span className="releases-note">Sem LTS com suporte agora</span>}
              </td>
              <td data-label="Suporte até" className="releases-muted">
                {formatSupportEnd(p.recommended.eolDate)}
              </td>
              <td data-label="Mais nova" className={p.newest ? 'releases-muted' : 'releases-muted releases-default'}>
                {p.newest ? <Version cycle={p.newest} /> : <span>a mesma</span>}
              </td>
              <td data-label="Mais antiga com suporte" className={p.oldestSupported ? 'releases-muted' : 'releases-muted releases-default'}>
                {p.oldestSupported ? <span className="mono">{p.oldestSupported}</span> : <span>só a indicada</span>}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  )
}

function Version({ cycle }: { cycle: ReleaseCycleInfo }) {
  return (
    <>
      <span className="mono">{cycle.latest ?? cycle.cycle}</span>
      {cycle.lts && <span className="deps-scope">LTS</span>}
    </>
  )
}
