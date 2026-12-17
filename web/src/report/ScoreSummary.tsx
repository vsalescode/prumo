import type { AnalysisReport } from '../api/types'
import { capOf } from './assess'

export function ScoreSummary({ report }: { report: AnalysisReport }) {
  const cap = capOf(report)
  const evaluated = report.dependencies.filter((d) => d.score !== null).length

  return (
    <section className="score" aria-labelledby="score-title">
      <h2 id="score-title" className="score-title">
        Nota de saúde
      </h2>

      {report.score === null ? (
        <>
          <p className="score-line">
            <span className="score-value score-value-empty">Sem nota</span>
          </p>
          <p className="score-note">Nenhuma dependência pôde ser avaliada. As que aparecem abaixo dizem o motivo.</p>
        </>
      ) : (
        <>
          <p className="score-line">
            <span className="score-value">{report.score}</span>
            <span className="score-max">/100</span>
            <span className={`grade grade-${report.grade}`} aria-label={`Conceito ${report.grade}`}>
              {report.grade}
            </span>
          </p>
          <p className="score-note">
            {cap
              ? `Limitada a ${cap.severity === 'CRITICAL' ? 59 : 69} por uma vulnerabilidade ${cap.severity === 'CRITICAL' ? 'crítica' : 'alta'}. Sem esse teto, a média seria ${cap.average}.`
              : `Média ${evaluated === 1 ? 'da única dependência avaliada' : `das ${evaluated} dependências avaliadas`}.`}
          </p>
        </>
      )}

      <details className="score-rules">
        <summary>Como a nota é calculada</summary>
        <p>
          Cada dependência começa com 100 e perde pontos por atraso (3 no patch, 10 no minor, 25 no major), por vulnerabilidade (10 na
          baixa, 15 sem gravidade informada, 20 na média, 40 na alta, 60 na crítica) e por estar num ciclo sem suporte (40).
        </p>
        <p>
          A nota do projeto é a média das dependências avaliadas. Uma vulnerabilidade alta limita a nota a 69, e uma crítica, a 59.
          Vulnerabilidades que o intervalo do package.json já corrige não contam.
        </p>
      </details>
    </section>
  )
}
