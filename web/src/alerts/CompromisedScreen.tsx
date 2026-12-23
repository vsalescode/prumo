import { ChevronRight, OctagonAlert } from 'lucide-react'
import { useId, useState } from 'react'
import type { AlertEcosystem, CompromisedPackage } from '../api/types'
import { AlertsLayout } from './AlertsLayout'
import { ALERT_ECOSYSTEM_LABEL, formatPublished, formatRanges, historyNote, oldestPublished } from './format'
import { SourceLink } from './SourceLink'
import { useAlerts } from './useAlerts'

/** O GitHub publica o mesmo texto em todo alerta de malware sem análise própria; aqui vai a tradução dele. */
/** A partir desse tamanho o motivo aparece em 4 linhas, com um botão para ler tudo. */
const LONG_REASON = 320

const GENERIC_REASON =
  'O alerta não traz análise própria. Trate como malware: quem instalou deve considerar a máquina comprometida e trocar senhas e chaves a partir de outro computador.'

export function CompromisedScreen({ ecosystem }: { ecosystem: AlertEcosystem }) {
  const alerts = useAlerts('compromised', ecosystem)
  const label = ALERT_ECOSYSTEM_LABEL[ecosystem]
  return (
    <AlertsLayout
      page="compromised"
      title="Pacotes maliciosos"
      lede={
        <>
          Os alertas de código malicioso mais recentes do {label}. Em destaque, pacotes de verdade que tiveram uma versão
          trocada por malware: se o seu projeto usa um deles, confira a versão instalada.
        </>
      }
      ecosystem={ecosystem}
      state={
        alerts.status === 'ready'
          ? {
              status: 'ready',
              updatedAt: alerts.report.updatedAt,
              warnings: alerts.report.warnings,
              coverage: { count: countAdvisories(alerts.report.packages), since: oldestPublished(alerts.report.packages) },
            }
          : alerts
      }
      onRetry={alerts.retry}
      sourceNote="A separação entre versão sequestrada e pacote criado para atacar é do Prumo, feita a partir do histórico do pacote no registro, e pode errar."
    >
      {alerts.status === 'ready' && <CompromisedList packages={alerts.report.packages} ecosystemLabel={label} />}
    </AlertsLayout>
  )
}

/** Um alerta pode listar vários pacotes, e cada pacote vira um item da lista: aqui contam os alertas. */
function countAdvisories(packages: CompromisedPackage[]): number {
  return new Set(packages.map((p) => p.advisoryId)).size
}

function CompromisedList({ packages, ecosystemLabel }: { packages: CompromisedPackage[]; ecosystemLabel: string }) {
  const hijacked = packages.filter((p) => p.kind === 'HIJACKED')
  const unverified = packages.filter((p) => p.kind === 'UNVERIFIED')
  const malicious = packages.filter((p) => p.kind === 'MALICIOUS')

  return (
    <>
      <h2 className="list-title">
        Versões sequestradas <span className="chip-count">{hijacked.length}</span>
      </h2>
      {hijacked.length > 0 ? (
        <ul className="incidents">
          {hijacked.map((pkg) => (
            <Incident key={pkg.advisoryId + pkg.name} pkg={pkg} />
          ))}
        </ul>
      ) : (
        <p className="empty">
          Nenhuma versão sequestrada nos alertas do {ecosystemLabel}. É o caso comum: quase todo
          alerta de malware é de um pacote criado para atacar, listado abaixo.
        </p>
      )}

      {unverified.length > 0 && (
        <details className="group">
          <summary>
            <ChevronRight size={16} aria-hidden="true" className="group-chevron" />
            Histórico não conferido <span className="chip-count">{unverified.length}</span>
          </summary>
          <p className="group-note">
            O registro não respondeu, então não deu para saber se estes pacotes já existiam antes do alerta. Podem ser versões
            sequestradas.
          </p>
          <PackageTable packages={unverified} caption="Pacotes com alerta de malware cujo histórico não foi conferido" />
        </details>
      )}

      {malicious.length > 0 && (
        <details className="group">
          <summary>
            <ChevronRight size={16} aria-hidden="true" className="group-chevron" />
            Criados para atacar <span className="chip-count">{malicious.length}</span>
          </summary>
          <p className="group-note">
            Pacotes novos, com nome parecido com o de um pacote conhecido ou com um nome inventado, publicados para quem instala
            sem conferir. Quase ninguém tem um deles no projeto, mas vale olhar a lista antes de adicionar uma dependência nova.
          </p>
          <PackageTable packages={malicious} caption="Pacotes criados para atacar" />
        </details>
      )}
    </>
  )
}

function Incident({ pkg }: { pkg: CompromisedPackage }) {
  const history = historyNote(pkg)
  const [expanded, setExpanded] = useState(false)
  const reasonId = useId()
  const long = (pkg.details?.length ?? 0) > LONG_REASON
  return (
    <li className="incident">
      <div className="incident-head">
        <OctagonAlert size={16} strokeWidth={2.25} aria-hidden="true" className="incident-icon" />
        <h3 className="incident-name mono">{pkg.name}</h3>
        <span className="incident-versions">
          {pkg.affectedRanges.length === 1 ? 'versão' : 'versões'} <span className="mono">{formatRanges(pkg.affectedRanges)}</span>
        </span>
        <span className="incident-date">
          {pkg.publishedAt && <time dateTime={pkg.publishedAt}>{formatPublished(pkg.publishedAt)}</time>}
        </span>
        {pkg.url && <SourceLink url={pkg.url} />}
      </div>
      {history && <p className="incident-history">{history}.</p>}
      <Reason pkg={pkg} id={reasonId} className={long && !expanded ? 'incident-reason is-clamped' : 'incident-reason'} />
      {long && (
        <button type="button" className="link-button incident-more" aria-expanded={expanded} aria-controls={reasonId} onClick={() => setExpanded(!expanded)}>
          {expanded ? 'Mostrar menos' : 'Ler o motivo inteiro'}
        </button>
      )}
    </li>
  )
}

function PackageTable({ packages, caption }: { packages: CompromisedPackage[]; caption: string }) {
  return (
    <table className="alerts-table">
      <caption className="visually-hidden">{caption}</caption>
      <thead>
        <tr>
          <th scope="col">Pacote</th>
          <th scope="col">Versões</th>
          <th scope="col">Publicado</th>
          <th scope="col">
            <span className="visually-hidden">Fonte</span>
          </th>
        </tr>
      </thead>
      <tbody>
        {packages.map((pkg) => (
          <tr key={pkg.advisoryId + pkg.name}>
            <th scope="row" className="alerts-table-main">
              <span className="mono alerts-table-name">{pkg.name}</span>
              <Reason pkg={pkg} className="alerts-table-reason" />
            </th>
            <td data-label="Versões" className="mono">
              {formatRanges(pkg.affectedRanges)}
            </td>
            <td data-label="Publicado" className="alerts-table-date">
              {pkg.publishedAt && <time dateTime={pkg.publishedAt}>{formatPublished(pkg.publishedAt)}</time>}
            </td>
            <td className="alerts-table-link">{pkg.url && <SourceLink url={pkg.url} />}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

/** O motivo vem em inglês, como quem analisou o pacote escreveu; o texto padrão do GitHub vem traduzido. */
function Reason({ pkg, className, id }: { pkg: CompromisedPackage; className: string; id?: string }) {
  return pkg.details ? (
    <p id={id} className={className} lang="en">
      {pkg.details}
    </p>
  ) : (
    <p id={id} className={className}>
      {GENERIC_REASON}
    </p>
  )
}
