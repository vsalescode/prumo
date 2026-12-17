import { ChevronRight, ExternalLink } from 'lucide-react'
import { Fragment, useId, useState } from 'react'
import type { DependencyReport, Ecosystem } from '../api/types'
import { displayId, pointsLost, riskOf } from './assess'
import { formatDate, reason, SEVERITY_LABEL, unknownReason } from './labels'
import { RiskBadge } from './RiskBadge'

interface Props {
  dependencies: DependencyReport[]
  ecosystem: Ecosystem
  caption: string
}

export function DependencyTable({ dependencies, ecosystem, caption }: Props) {
  const [open, setOpen] = useState<Set<string>>(() => new Set())
  const idPrefix = useId()

  function toggle(key: string) {
    setOpen((current) => {
      const next = new Set(current)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })
  }

  return (
    <table className="deps">
      <caption className="visually-hidden">{caption}</caption>
      <thead>
        <tr>
          <th scope="col">Estado</th>
          <th scope="col">Dependência</th>
          <th scope="col">Declarada</th>
          <th scope="col">Mais recente</th>
          <th scope="col">Motivo</th>
          <th scope="col" className="deps-points">
            Pontos
          </th>
        </tr>
      </thead>
      <tbody>
        {dependencies.map((dependency) => {
          const key = `${dependency.coordinate}|${dependency.scope}`
          const detailId = `${idPrefix}-${key}`
          const expandable = hasDetail(dependency)
          const isOpen = open.has(key)
          const lost = pointsLost(dependency)
          return (
            <Fragment key={key}>
              <tr className={isOpen ? 'deps-row is-open' : 'deps-row'}>
                <td data-label="Estado">
                  <RiskBadge risk={riskOf(dependency)} />
                </td>
                <th scope="row" className="deps-name">
                  {expandable ? (
                    <button type="button" className="deps-toggle" aria-expanded={isOpen} aria-controls={detailId} onClick={() => toggle(key)}>
                      <ChevronRight size={16} aria-hidden="true" className="deps-chevron" />
                      <Coordinate coordinate={dependency.coordinate} ecosystem={ecosystem} scope={dependency.scope} />
                    </button>
                  ) : (
                    <span className="deps-static">
                      <Coordinate coordinate={dependency.coordinate} ecosystem={ecosystem} scope={dependency.scope} />
                    </span>
                  )}
                </th>
                <td data-label="Declarada" className="mono">
                  {dependency.versionStatus === 'INHERITED' ? <span className="muted">herdada</span> : dependency.declaredVersion}
                </td>
                <td data-label="Mais recente" className="mono">
                  {dependency.latestVersion ?? <span className="muted">?</span>}
                </td>
                <td data-label="Motivo" className="deps-reason">
                  {lost === null ? unknownReason(dependency) : lost === 0 ? 'Na versão mais recente' : reason(dependency)}
                </td>
                <td data-label="Pontos" className="deps-points">
                  {lost === null ? <span className="muted">sem nota</span> : lost === 0 ? '0' : `−${lost}`}
                </td>
              </tr>
              {expandable && (
                <tr id={detailId} className="deps-detail" hidden={!isOpen}>
                  <td colSpan={6}>
                    <Detail dependency={dependency} />
                  </td>
                </tr>
              )}
            </Fragment>
          )
        })}
      </tbody>
    </table>
  )
}

function hasDetail(dependency: DependencyReport): boolean {
  return (dependency.vulnerabilities?.length ?? 0) > 0 || dependency.support !== null
}

/** No Maven o artifactId vem em destaque e o groupId embaixo; no npm o nome já é o pacote. */
function Coordinate({ coordinate, ecosystem, scope }: { coordinate: string; ecosystem: Ecosystem; scope: string }) {
  const separator = coordinate.lastIndexOf(':')
  // compile e runtime são o normal; os outros escopos (test, dev, parent...) ganham uma etiqueta. O espaço
  // antes dela separa o escopo do nome quando o texto é copiado.
  const scopeTag =
    scope !== 'compile' && scope !== 'runtime' ? (
      <>
        {' '}
        <span className="deps-scope">{scope}</span>
      </>
    ) : null
  if (ecosystem !== 'MAVEN' || separator < 0) {
    return (
      <span className="deps-coordinate">
        <span className="deps-artifact">
          {coordinate}
          {scopeTag}
        </span>
      </span>
    )
  }
  return (
    <span className="deps-coordinate">
      <span className="deps-artifact">
        {coordinate.slice(separator + 1)}
        {scopeTag}
      </span>
      <span className="deps-group">{coordinate.slice(0, separator)}</span>
    </span>
  )
}

/** Quantas vulnerabilidades aparecem antes do botão "ver todas". */
const VISIBLE_VULNERABILITIES = 3

const SEVERITY_ORDER = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'UNKNOWN']

function Detail({ dependency }: { dependency: DependencyReport }) {
  const [showAll, setShowAll] = useState(false)
  // As que contam na nota vêm antes, e entre elas a mais grave primeiro.
  const vulnerabilities = [...(dependency.vulnerabilities ?? [])].sort(
    (a, b) => Number(a.fixedWithinRange) - Number(b.fixedWithinRange) || SEVERITY_ORDER.indexOf(a.severity) - SEVERITY_ORDER.indexOf(b.severity),
  )
  const visible = showAll ? vulnerabilities : vulnerabilities.slice(0, VISIBLE_VULNERABILITIES)
  const hidden = vulnerabilities.length - visible.length
  const { support } = dependency
  return (
    <div className="detail">
      {vulnerabilities.length > 0 && (
        <ul className="detail-list">
          {visible.map((v) => (
            <li key={v.id} className="detail-item">
              <p className="detail-head">
                <span className="mono">{displayId(v)}</span>
                <span className="detail-severity">gravidade {SEVERITY_LABEL[v.severity]}</span>
                {v.url && (
                  <a href={v.url} target="_blank" rel="noreferrer" className="detail-link">
                    Ver no OSV <ExternalLink size={13} aria-hidden="true" />
                    <span className="visually-hidden">(abre em nova aba)</span>
                  </a>
                )}
              </p>
              {v.summary && <p className="detail-summary">{v.summary}</p>}
              <p className="detail-fix">
                {v.fixedIn ? (
                  <>
                    Corrigida em <span className="mono">{v.fixedIn}</span>.
                  </>
                ) : (
                  'Nenhuma versão corrigida publicada.'
                )}
                {v.fixedWithinRange && ' O intervalo declarado já aceita essa versão: um npm update resolve, e por isso ela não conta na nota.'}
              </p>
            </li>
          ))}
        </ul>
      )}
      {hidden > 0 && (
        <button type="button" className="link-button detail-more" onClick={() => setShowAll(true)}>
          Ver mais {hidden} {hidden === 1 ? 'vulnerabilidade' : 'vulnerabilidades'}
        </button>
      )}
      {support && (
        <p className="detail-support">
          {support.product} {support.cycle}:{' '}
          {support.endOfLife
            ? `sem suporte${support.eolDate ? ` desde ${formatDate(support.eolDate)}` : ''}.`
            : support.eolDate
              ? `com suporte até ${formatDate(support.eolDate)}.`
              : 'com suporte, sem data de fim publicada.'}
          {support.latestInCycle && (
            <>
              {' '}
              Última versão do ciclo: <span className="mono">{support.latestInCycle}</span>.
            </>
          )}
        </p>
      )}
    </div>
  )
}
