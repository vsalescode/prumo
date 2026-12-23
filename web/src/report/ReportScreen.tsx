import { ChevronRight, RotateCcw, TriangleAlert } from 'lucide-react'
import { Fragment, useState } from 'react'
import type { AnalysisReport, DependencyReport } from '../api/types'
import { Header } from '../layout/Header'
import { group, isEndOfLife, isOutdated, isUnknown, isUpToDate, isVulnerable, versionSources } from './assess'
import { DependencyTable } from './DependencyTable'
import { ECOSYSTEM_LABEL, FILE_NAME } from './labels'
import { ScoreSummary } from './ScoreSummary'

type Filter = 'all' | 'vulnerable' | 'end-of-life' | 'outdated' | 'up-to-date' | 'unknown'

const FILTERS: { id: Exclude<Filter, 'all'>; label: string; test: (d: DependencyReport) => boolean }[] = [
  { id: 'vulnerable', label: 'Vulneráveis', test: isVulnerable },
  { id: 'end-of-life', label: 'Sem suporte', test: isEndOfLife },
  { id: 'outdated', label: 'Atrasadas', test: isOutdated },
  { id: 'up-to-date', label: 'Em dia', test: isUpToDate },
  { id: 'unknown', label: 'Sem informação', test: isUnknown },
]

interface Props {
  report: AnalysisReport
  onNewAnalysis: () => void
}

export function ReportScreen({ report, onNewAnalysis }: Props) {
  const [filter, setFilter] = useState<Filter>('all')
  const fileName = FILE_NAME[report.type]
  const time = new Date(report.analyzedAt).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
  const total = report.dependencies.length

  return (
    <>
      <Header>
        <p className="report-meta">
          <span className="report-file">{fileName}</span>
          <span>{ECOSYSTEM_LABEL[report.type]}</span>
          <span>
            {total} {total === 1 ? 'dependência' : 'dependências'}
          </span>
        </p>
        <button type="button" className="button button-secondary" onClick={onNewAnalysis}>
          <RotateCcw size={15} aria-hidden="true" />
          <span className="button-label">Nova análise</span>
        </button>
      </Header>

      <main className="report">
        <h1 className="visually-hidden">Relatório do {fileName}</h1>
        <aside className="report-aside">
          <ScoreSummary report={report} />
          {/* Fica aqui e não no cabeçalho, onde não sobra espaço ao lado das abas. */}
          <p className="report-analyzed">
            Analisado às <time dateTime={report.analyzedAt}>{time}</time>
          </p>
        </aside>

        <div className="report-main">
          {(!report.complete || report.warnings.length > 0) && (
            <div className="alert alert-warning" role="status">
              <TriangleAlert size={18} className="alert-icon" aria-hidden="true" />
              <div>
                <p className="alert-title">{report.complete ? 'Avisos' : 'Relatório parcial'}</p>
                <ul className="alert-list">
                  {report.warnings.map((w) => (
                    <li key={w}>{w}</li>
                  ))}
                </ul>
              </div>
            </div>
          )}

          {total === 0 ? (
            <p className="empty">Nenhuma dependência encontrada no manifesto.</p>
          ) : (
            <>
              <div className="filters" role="group" aria-label="Filtrar dependências">
                <FilterChip active={filter === 'all'} onClick={() => setFilter('all')} label="Todas" count={total} />
                {FILTERS.map((f) => {
                  const count = report.dependencies.filter(f.test).length
                  return count === 0 ? null : (
                    <FilterChip key={f.id} active={filter === f.id} onClick={() => setFilter(f.id)} label={f.label} count={count} />
                  )
                })}
              </div>
              {filter === 'all' ? (
                <GroupedList report={report} />
              ) : (
                <FilteredList report={report} filter={FILTERS.find((f) => f.id === filter)!} />
              )}
            </>
          )}
        </div>
      </main>
    </>
  )
}

function FilterChip({ active, onClick, label, count }: { active: boolean; onClick: () => void; label: string; count: number }) {
  return (
    <button type="button" className="chip" aria-pressed={active} onClick={onClick}>
      {label} <span className="chip-count">{count}</span>
    </button>
  )
}

/** Problemas primeiro, pelo que mais pesa; sem informação e em dia ficam recolhidas no fim. */
function GroupedList({ report }: { report: AnalysisReport }) {
  const { attention, inherited, unknown, upToDate } = group(report.dependencies)
  return (
    <>
      <h2 className="list-title">Atualize primeiro</h2>
      {attention.length > 0 ? (
        <DependencyTable dependencies={attention} ecosystem={report.type} caption="Dependências com problema, da mais grave para a menos grave" />
      ) : (
        <p className="empty">Nenhuma dependência com problema. Tudo o que deu para avaliar está em dia.</p>
      )}
      {inherited.length > 0 && (
        <details className="group">
          <summary>
            <ChevronRight size={16} aria-hidden="true" className="group-chevron" />
            Versão herdada <span className="chip-count">{inherited.length}</span>
          </summary>
          <InheritedNote sources={versionSources(report.dependencies)} />
          <DependencyTable dependencies={inherited} ecosystem={report.type} caption="Dependências com versão herdada do parent ou de um BOM" />
        </details>
      )}
      {unknown.length > 0 && (
        <details className="group">
          <summary>
            <ChevronRight size={16} aria-hidden="true" className="group-chevron" />
            Sem informação <span className="chip-count">{unknown.length}</span>
          </summary>
          <DependencyTable dependencies={unknown} ecosystem={report.type} caption="Dependências que não deu para avaliar" />
        </details>
      )}
      {upToDate.length > 0 && (
        <details className="group">
          <summary>
            <ChevronRight size={16} aria-hidden="true" className="group-chevron" />
            Em dia <span className="chip-count">{upToDate.length}</span>
          </summary>
          <DependencyTable dependencies={upToDate} ecosystem={report.type} caption="Dependências em dia" />
        </details>
      )}
    </>
  )
}

/** Explica por que as herdadas não têm nota e aponta o que atualizar no lugar delas. */
function InheritedNote({ sources }: { sources: DependencyReport[] }) {
  return (
    <p className="group-note">
      A versão destas dependências vem do parent ou de um BOM importado, e o Prumo não baixa esses arquivos. Para
      atualizá-las,{' '}
      {sources.length === 0
        ? 'atualize o parent ou o BOM que define as versões.'
        : sources.map((source, index) => (
            <Fragment key={source.coordinate + source.scope}>
              {index === 0 ? 'atualize o ' : ' e o '}
              {source.scope === 'parent' ? 'parent' : 'BOM'}{' '}
              <span className="mono">
                {source.coordinate.slice(source.coordinate.lastIndexOf(':') + 1)}
                {source.declaredVersion && ` ${source.declaredVersion}`}
              </span>
              {index === sources.length - 1 && '.'}
            </Fragment>
          ))}
    </p>
  )
}

function FilteredList({ report, filter }: { report: AnalysisReport; filter: (typeof FILTERS)[number] }) {
  const { attention, inherited, unknown, upToDate } = group(report.dependencies)
  const matching = [...attention, ...inherited, ...unknown, ...upToDate].filter(filter.test)
  return (
    <>
      <h2 className="list-title">{filter.label}</h2>
      <DependencyTable dependencies={matching} ecosystem={report.type} caption={`Dependências: ${filter.label.toLowerCase()}`} />
    </>
  )
}
