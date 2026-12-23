/**
 * Data do endoflife.date ("2029-04-30") como mês e ano ("abr. de 2029"). Lida em UTC: no fuso do Brasil,
 * "2027-03-01" viraria fevereiro.
 */
export function formatMonthYear(date: string): string {
  return new Date(`${date}T00:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', year: 'numeric', timeZone: 'UTC' })
}

/** Fim do suporte em texto: o mês, ou "sem data prevista" quando o projeto ainda não marcou. */
export function formatSupportEnd(eolDate: string | null): string {
  return eolDate === null ? 'sem data prevista' : formatMonthYear(eolDate)
}
