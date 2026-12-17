import { describe, expect, it } from 'vitest'
import { dependency, report, vulnerability } from '../test/fixtures'
import { capOf, displayId, group, riskOf, versionSources } from './assess'
import { reason, unknownReason } from './labels'

describe('riskOf', () => {
  it('usa o pior problema da dependência', () => {
    const d = dependency({ update: 'MAJOR', support: { product: 'x', cycle: '1', eolDate: null, endOfLife: true, latestInCycle: null }, vulnerabilities: [vulnerability({ severity: 'MEDIUM' })] })
    expect(riskOf(d)).toBe('medium')
  })

  it('ignora vulnerabilidade que o intervalo já corrige', () => {
    const d = dependency({ update: 'MINOR', score: 90, vulnerabilities: [vulnerability({ severity: 'CRITICAL', fixedWithinRange: true })] })
    expect(riskOf(d)).toBe('minor')
  })

  it('marca como sem informação quando não há nota', () => {
    expect(riskOf(dependency({ score: null, update: 'UNKNOWN' }))).toBe('unknown')
  })

  it('fica em dia quando não há problema nenhum', () => {
    expect(riskOf(dependency())).toBe('up-to-date')
  })
})

describe('group', () => {
  it('ordena os problemas pelos pontos perdidos e separa em dia e sem informação', () => {
    const minor = dependency({ coordinate: 'a-minor', update: 'MINOR', score: 90 })
    const critical = dependency({ coordinate: 'b-critical', score: 40, vulnerabilities: [vulnerability({ severity: 'CRITICAL' })] })
    const major = dependency({ coordinate: 'c-major', update: 'MAJOR', score: 75 })
    const ok = dependency({ coordinate: 'd-ok' })
    const unknown = dependency({ coordinate: 'e-unknown', score: null, update: 'UNKNOWN', versionStatus: 'INHERITED' })

    const grouped = group([minor, ok, unknown, major, critical])

    expect(grouped.attention.map((d) => d.coordinate)).toEqual(['b-critical', 'c-major', 'a-minor'])
    expect(grouped.upToDate.map((d) => d.coordinate)).toEqual(['d-ok'])
    expect(grouped.inherited.map((d) => d.coordinate)).toEqual(['e-unknown'])
    expect(grouped.unknown).toEqual([])
  })

  it('separa as herdadas das que ficaram sem nota por outro motivo', () => {
    const inherited = dependency({ coordinate: 'g:herdada', score: null, update: 'UNKNOWN', versionStatus: 'INHERITED', declaredVersion: null })
    const unresolved = dependency({ coordinate: 'g:propriedade', score: null, update: 'UNKNOWN', versionStatus: 'UNRESOLVED' })

    const grouped = group([unresolved, inherited])

    expect(grouped.inherited).toEqual([inherited])
    expect(grouped.unknown).toEqual([unresolved])
  })

  it('acha o parent e os BOMs importados que definem as versões herdadas', () => {
    const parent = dependency({ coordinate: 'org.springframework.boot:spring-boot-starter-parent', scope: 'parent' })
    const bom = dependency({ coordinate: 'org.testcontainers:testcontainers-bom', scope: 'import' })
    const comum = dependency({ coordinate: 'g:comum' })

    expect(versionSources([comum, parent, bom])).toEqual([parent, bom])
  })

  it('põe uma crítica acima de uma alta mesmo quando ela tira menos pontos', () => {
    const high = dependency({ coordinate: 'a-high', update: 'MAJOR', score: 5, vulnerabilities: [vulnerability({ severity: 'HIGH' })] })
    const critical = dependency({ coordinate: 'b-critical', score: 30, vulnerabilities: [vulnerability({ severity: 'CRITICAL' })] })
    expect(group([high, critical]).attention.map((d) => d.coordinate)).toEqual(['b-critical', 'a-high'])
  })

  it('não põe em dia uma dependência com vulnerabilidade que não conta na nota', () => {
    const d = dependency({ vulnerabilities: [vulnerability({ fixedWithinRange: true })] })
    expect(group([d]).attention).toEqual([d])
  })
})

describe('capOf', () => {
  it('explica o teto quando a média ficou acima da nota', () => {
    const deps = [dependency({ score: 100 }), dependency({ coordinate: 'x', score: 40, vulnerabilities: [vulnerability({ severity: 'CRITICAL' })] })]
    expect(capOf(report(deps, { score: 59 }))).toEqual({ severity: 'CRITICAL', average: 70 })
  })

  it('não inventa teto quando a nota é a própria média', () => {
    expect(capOf(report([dependency({ score: 90 })], { score: 90 }))).toBeNull()
  })

  it('não tem teto quando não há nota', () => {
    expect(capOf(report([dependency({ score: null })], { score: null, grade: null }))).toBeNull()
  })
})

describe('textos', () => {
  it('prefere o CVE ao id do OSV', () => {
    expect(displayId(vulnerability())).toBe('CVE-2021-0001')
    expect(displayId(vulnerability({ aliases: [] }))).toBe('GHSA-xxxx-yyyy-zzzz')
  })

  it('monta o motivo com o que mais pesa primeiro', () => {
    const d = dependency({
      update: 'MAJOR',
      score: 35,
      vulnerabilities: [vulnerability({ fixedIn: '0.21.2' }), vulnerability({ id: 'GHSA-2', aliases: [] })],
    })
    expect(reason(d)).toBe('CVE-2021-0001, corrige em 0.21.2 · mais 1 · major atrasada')
  })

  it('explica por que uma versão herdada não foi avaliada', () => {
    expect(unknownReason(dependency({ versionStatus: 'INHERITED', score: null }))).toMatch(/parent ou por um BOM/)
  })
})
