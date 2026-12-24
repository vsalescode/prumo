// Formato da resposta de POST /api/v1/analyses (AnalysisReport na API).

export type Ecosystem = 'MAVEN' | 'NPM'
export type VersionStatus = 'DECLARED' | 'INHERITED' | 'UNRESOLVED'
export type UpdateType = 'NONE' | 'PATCH' | 'MINOR' | 'MAJOR' | 'UNKNOWN'
export type Severity = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW' | 'UNKNOWN'

export interface VulnerabilityReport {
  id: string
  summary: string | null
  severity: Severity
  aliases: string[]
  fixedIn: string | null
  /** O intervalo declarado já aceita a versão corrigida; não entra na nota (ADR 0005). */
  fixedWithinRange: boolean
  url: string | null
}

export interface SupportReport {
  product: string
  cycle: string
  eolDate: string | null
  endOfLife: boolean
  latestInCycle: string | null
}

export interface DependencyReport {
  coordinate: string
  scope: string
  declaredVersion: string | null
  versionStatus: VersionStatus
  resolvedVersion: string | null
  latestVersion: string | null
  update: UpdateType
  /** null quando não deu para consultar o OSV.dev. */
  vulnerabilities: VulnerabilityReport[] | null
  support: SupportReport | null
  /** null quando não há informação nenhuma sobre a dependência. */
  score: number | null
}

export interface Summary {
  total: number
  upToDate: number
  outdated: number
  vulnerable: number
  endOfLife: number
  unknown: number
}

export interface AnalysisReport {
  id: string
  type: Ecosystem
  analyzedAt: string
  score: number | null
  grade: string | null
  complete: boolean
  summary: Summary
  dependencies: DependencyReport[]
  warnings: string[]
}

// Formato das respostas de GET /api/v1/alerts/* (CompromisedReport e VulnerabilitiesReport na API).

export type AlertEcosystem = 'NPM' | 'MAVEN' | 'PYPI'
export type AlertKind = 'compromised' | 'vulnerabilities'
/** HIJACKED: pacote de verdade com versão trocada; MALICIOUS: criado para atacar; UNVERIFIED: histórico não conferido. */
export type CompromisedKind = 'HIJACKED' | 'MALICIOUS' | 'UNVERIFIED'

export interface CompromisedPackage {
  advisoryId: string
  name: string
  /** Faixas no formato do GitHub: "= 3.0.6", ">= 0". */
  affectedRanges: string[]
  kind: CompromisedKind
  summary: string | null
  /** Motivo escrito por quem analisou o pacote, em inglês; null quando o GitHub usou o texto padrão. */
  details: string | null
  publishedAt: string | null
  url: string | null
  packageSince: string | null
  versionCount: number | null
}

export interface CompromisedReport {
  ecosystem: AlertEcosystem
  updatedAt: string
  complete: boolean
  warnings: string[]
  packages: CompromisedPackage[]
}

export interface AffectedPackage {
  name: string
  affectedRange: string | null
  fixedIn: string | null
}

export interface RecentVulnerability {
  id: string
  cveId: string | null
  summary: string | null
  severity: Severity
  cvssScore: number | null
  publishedAt: string | null
  url: string | null
  packages: AffectedPackage[]
}

export interface VulnerabilitiesReport {
  ecosystem: AlertEcosystem
  updatedAt: string
  complete: boolean
  warnings: string[]
  vulnerabilities: RecentVulnerability[]
}

export interface AlertReports {
  compromised: CompromisedReport
  vulnerabilities: VulnerabilitiesReport
}

export type ProductCategory = 'LANGUAGE' | 'FRAMEWORK' | 'DATABASE'

export interface ReleaseCycleInfo {
  cycle: string
  latest: string | null
  latestReleaseDate: string | null
  releaseDate: string | null
  lts: boolean
  /** Fim do suporte; null quando não há data prevista. */
  eolDate: string | null
}

export interface ProductReleases {
  product: string
  name: string
  category: ProductCategory
  usesLts: boolean
  recommended: ReleaseCycleInfo
  /** O ciclo mais novo, quando não é o recomendado. */
  newest: ReleaseCycleInfo | null
  /** O ciclo mais antigo que ainda tem suporte; null quando só o recomendado tem. */
  oldestSupported: string | null
  url: string
}

export interface CurrentReleases {
  updatedAt: string
  complete: boolean
  warnings: string[]
  products: ProductReleases[]
}

// Formato da resposta de POST /api/v1/package-checks (PackageCheckController.PackageCheckReport na API).

export type CheckEcosystem = 'NPM' | 'PYPI'
export type Verdict = 'NOT_FOUND' | 'MALICIOUS' | 'SUSPICIOUS' | 'ESTABLISHED' | 'UNCHECKED'
export type RiskSignalKind =
  | 'MALWARE'
  | 'COMPROMISED_VERSIONS'
  | 'REMOVED_BY_NPM'
  | 'NEW'
  | 'FEW_DOWNLOADS'
  | 'LITTLE_USED'
  | 'LOOKALIKE'
  | 'INSTALL_SCRIPTS'
  | 'NO_REPOSITORY'
  | 'DEPRECATED'

export interface RiskSignal {
  kind: RiskSignalKind
  /** Complemento conforme o tipo: IDs do malware, versões, dias, downloads, nome popular, scripts ou mensagem. */
  detail: string | null
}

export interface PackageCheck {
  name: string
  verdict: Verdict
  signals: RiskSignal[]
  /** O "você quis dizer" de um nome que não existe. */
  suggestion: string | null
  /** Serviços que não responderam, pelo nome de exibição. */
  unavailable: string[]
}

export interface PackageCheckReport {
  ecosystem: CheckEcosystem
  /** Um resultado por nome pedido, na mesma ordem. */
  packages: PackageCheck[]
}
