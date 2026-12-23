import { useState } from 'react'
import type { AlertEcosystem, RecentVulnerability, Severity } from '../api/types'
import type { Risk } from '../report/assess'
import { RiskBadge } from '../report/RiskBadge'
import { AlertsLayout } from './AlertsLayout'
import { ALERT_ECOSYSTEM_LABEL, formatPublished, formatRange, oldestPublished } from './format'
import { SourceLink } from './SourceLink'
import { useAlerts } from './useAlerts'

const SEVERITY_RISK: Record<Severity, Risk> = { CRITICAL: 'critical', HIGH: 'high', MEDIUM: 'medium', LOW: 'low', UNKNOWN: 'unrated' }
const SEVERITIES: { severity: Severity; label: string }[] = [
  { severity: 'CRITICAL', label: 'Críticas' },
  { severity: 'HIGH', label: 'Altas' },
  { severity: 'MEDIUM', label: 'Médias' },
  { severity: 'LOW', label: 'Baixas' },
  { severity: 'UNKNOWN', label: 'Sem gravidade' },
]

export function VulnerabilitiesScreen({ ecosystem }: { ecosystem: AlertEcosystem }) {
  const alerts = useAlerts('vulnerabilities', ecosystem)
  const label = ALERT_ECOSYSTEM_LABEL[ecosystem]
  return (
    <AlertsLayout
      page="vulnerabilities"
      title="Vulnerabilidades recentes"
      lede={
        <>
          As vulnerabilidades do {label} publicadas mais recentemente, com as versões afetadas e a versão que corrige. Para saber
          quais atingem o seu projeto, analise o manifesto na aba Saúde do projeto.
        </>
      }
      ecosystem={ecosystem}
      state={
        alerts.status === 'ready'
          ? {
              status: 'ready',
              updatedAt: alerts.report.updatedAt,
              warnings: alerts.report.warnings,
              coverage: { count: alerts.report.vulnerabilities.length, since: oldestPublished(alerts.report.vulnerabilities) },
            }
          : alerts
      }
      onRetry={alerts.retry}
    >
      {alerts.status === 'ready' && (
        // A key zera o filtro quando o ecossistema muda.
        <VulnerabilityList key={ecosystem} vulnerabilities={alerts.report.vulnerabilities} ecosystemLabel={label} />
      )}
    </AlertsLayout>
  )
}

function VulnerabilityList({ vulnerabilities, ecosystemLabel }: { vulnerabilities: RecentVulnerability[]; ecosystemLabel: string }) {
  const [filter, setFilter] = useState<Severity | null>(null)
  const visible = filter === null ? vulnerabilities : vulnerabilities.filter((v) => v.severity === filter)

  if (vulnerabilities.length === 0) {
    return <p className="empty">Nenhuma vulnerabilidade revisada publicada recentemente para o {ecosystemLabel}.</p>
  }

  return (
    <>
      <div className="filters" role="group" aria-label="Filtrar por gravidade">
        <button type="button" className="chip" aria-pressed={filter === null} onClick={() => setFilter(null)}>
          Todas <span className="chip-count">{vulnerabilities.length}</span>
        </button>
        {SEVERITIES.map(({ severity, label }) => {
          const count = vulnerabilities.filter((v) => v.severity === severity).length
          return count === 0 ? null : (
            <button key={severity} type="button" className="chip" aria-pressed={filter === severity} onClick={() => setFilter(severity)}>
              {label} <span className="chip-count">{count}</span>
            </button>
          )
        })}
      </div>

      <table className="alerts-table vulns">
        <caption className="visually-hidden">Vulnerabilidades mais recentes, da mais nova para a mais antiga</caption>
        <thead>
          <tr>
            <th scope="col">Gravidade</th>
            <th scope="col">Vulnerabilidade</th>
            <th scope="col">Pacote e versões</th>
            <th scope="col">Publicada</th>
          </tr>
        </thead>
        <tbody>
          {visible.map((v) => (
            <tr key={v.id}>
              <td data-label="Gravidade" className="vulns-severity">
                <RiskBadge risk={SEVERITY_RISK[v.severity]} />
                {v.cvssScore !== null && <span className="vulns-cvss">CVSS {v.cvssScore.toFixed(1)}</span>}
              </td>
              <th scope="row" className="alerts-table-main">
                {v.summary && <span className="vulns-summary">{v.summary}</span>}
                <span className="vulns-id">
                  <span className="mono">{v.cveId ?? v.id}</span>
                  {v.url && <SourceLink url={v.url} />}
                </span>
              </th>
              <td data-label="Pacote" className="vulns-packages">
                <ul>
                  {v.packages.map((p) => (
                    <li key={p.name + p.affectedRange}>
                      <span className="mono vulns-package">{p.name}</span>
                      <span className="vulns-range">
                        afetadas <span className="mono">{formatRange(p.affectedRange)}</span>
                        {' · '}
                        {p.fixedIn ? (
                          <>
                            corrige em <span className="mono">{p.fixedIn}</span>
                          </>
                        ) : (
                          'sem correção publicada'
                        )}
                      </span>
                    </li>
                  ))}
                </ul>
              </td>
              <td data-label="Publicada" className="alerts-table-date">
                {v.publishedAt && <time dateTime={v.publishedAt}>{formatPublished(v.publishedAt)}</time>}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
