import { CircleCheck, CircleHelp, OctagonAlert, SearchX, TriangleAlert, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import type { CheckEcosystem, PackageCheck, RiskSignal, Verdict } from '../api/types'

export const REGISTRY_LABEL: Record<CheckEcosystem, string> = { NPM: 'npm', PYPI: 'PyPI' }

/** Do que mais pede ação para o que menos pede: é a ordem do resultado. */
export const VERDICT_ORDER: Verdict[] = ['MALICIOUS', 'NOT_FOUND', 'SUSPICIOUS', 'UNCHECKED', 'ESTABLISHED']

export const VERDICT: Record<Verdict, { label: string; Icon: LucideIcon }> = {
  MALICIOUS: { label: 'Malicioso', Icon: OctagonAlert },
  NOT_FOUND: { label: 'Não existe', Icon: SearchX },
  SUSPICIOUS: { label: 'Desconfie', Icon: TriangleAlert },
  UNCHECKED: { label: 'Não deu para conferir', Icon: CircleHelp },
  ESTABLISHED: { label: 'Estabelecido', Icon: CircleCheck },
}

/** Página do pacote no registro. */
export function registryUrl(ecosystem: CheckEcosystem, name: string): string {
  return ecosystem === 'NPM' ? `https://www.npmjs.com/package/${name}` : `https://pypi.org/project/${name}/`
}

const NUMBER = new Intl.NumberFormat('pt-BR')

/** O que dizer de um pacote além dos sinais: por que ele não existe, ou que não pesou nada contra ele. */
export function verdictNote(check: PackageCheck, ecosystem: CheckEcosystem): string | null {
  if (check.verdict === 'NOT_FOUND') {
    return `Não está no ${REGISTRY_LABEL[ecosystem]}. Não instale: qualquer pessoa pode publicar esse nome, inclusive com malware.`
  }
  if (check.verdict === 'ESTABLISHED') {
    return 'Publicado há mais de 30 dias, bastante usado e sem registro de malware.'
  }
  return null
}

/** O sinal de risco em português, com o complemento que a API mandou. */
export function signalText(signal: RiskSignal, ecosystem: CheckEcosystem, verdict: Verdict): ReactNode {
  const { detail } = signal
  switch (signal.kind) {
    case 'MALWARE':
      return <>Registro de malware no OSV.dev: {ids(detail)}</>
    case 'COMPROMISED_VERSIONS': {
      const where = detail ? <span className="mono">{detail}</span> : 'sem a lista'
      // Sem o registro, a API não sabe qual é a versão de hoje: o sinal vem com o veredito em aberto.
      return verdict === 'UNCHECKED' ? (
        <>
          Malware registrado em versões específicas ({where}). Sem o registro, não deu para saber se a versão de hoje
          está entre elas.
        </>
      ) : (
        <>
          Malware registrado em versões específicas ({where}). A versão de hoje está limpa, mas confira a que você vai
          instalar.
        </>
      )
    }
    case 'REMOVED_BY_NPM':
      return (
        <>
          O npm tirou o pacote do ar e pôs o marcador <span className="mono">0.0.1-security</span> no lugar.
        </>
      )
    case 'NEW': {
      if (detail === null) return 'O registro não diz quando ele foi publicado.'
      const days = Number(detail)
      if (days === 0) return 'Publicado pela primeira vez hoje.'
      return `Publicado pela primeira vez há ${days} ${days === 1 ? 'dia' : 'dias'}.`
    }
    case 'FEW_DOWNLOADS':
      return detail === null
        ? 'O npm não tem contagem de downloads dele.'
        : `Só ${NUMBER.format(Number(detail))} downloads na última semana.`
    case 'LITTLE_USED':
      return 'Fora dos 15 mil pacotes mais baixados do PyPI.'
    case 'LOOKALIKE':
      return (
        <>
          Nome parecido com <span className="mono">{detail}</span>, um pacote popular.
        </>
      )
    case 'INSTALL_SCRIPTS':
      return (
        <>
          Roda scripts sozinho na instalação: <span className="mono">{detail}</span>.
        </>
      )
    case 'NO_REPOSITORY':
      return 'Não diz onde está o código-fonte.'
    case 'DEPRECATED':
      return detail ? `Descontinuado: ${detail}` : `Descontinuado no ${REGISTRY_LABEL[ecosystem]}.`
  }
}

/** Os IDs do OSV, cada um com o link para o registro. */
function ids(detail: string | null): ReactNode {
  if (!detail) return 'sem ID'
  return detail.split(', ').map((id, i) => (
    <span key={id}>
      {i > 0 && ', '}
      <a className="mono" href={`https://osv.dev/vulnerability/${encodeURIComponent(id)}`} target="_blank" rel="noreferrer">
        {id}
        <span className="visually-hidden"> (abre em nova aba)</span>
      </a>
    </span>
  ))
}

/** "OSV.dev", "OSV.dev e npm", "a, b e c". */
export function joinNames(names: string[]): string {
  if (names.length <= 1) return names.join('')
  return `${names.slice(0, -1).join(', ')} e ${names[names.length - 1]}`
}
