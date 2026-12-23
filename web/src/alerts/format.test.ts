import { describe, expect, it } from 'vitest'
import { formatPublished, formatRange, historyNote, formatDay, oldestPublished } from './format'

describe('formatRange', () => {
  it('mostra a versão exata sem o sinal de igual', () => {
    expect(formatRange('= 3.0.6')).toBe('3.0.6')
  })

  it('trata a faixa a partir de zero como todas as versões', () => {
    expect(formatRange('>= 0')).toBe('todas')
    expect(formatRange('> 0')).toBe('todas')
    expect(formatRange(null)).toBe('todas')
  })

  it('troca os operadores pelos sinais', () => {
    expect(formatRange('>= 2.1.1, < 3.3.0')).toBe('≥ 2.1.1, < 3.3.0')
    expect(formatRange('<= 1.19.1')).toBe('≤ 1.19.1')
  })
})

describe('formatPublished', () => {
  const now = Date.parse('2026-12-23T12:00:00Z')

  it('usa tempo relativo na última semana', () => {
    expect(formatPublished('2026-12-23T09:00:00Z', now)).toBe('há 3 horas')
    expect(formatPublished('2026-12-21T12:00:00Z', now)).toBe('anteontem')
    expect(formatPublished('2026-12-23T11:59:50Z', now)).toBe('há 1 minuto')
  })

  it('usa a data depois de uma semana', () => {
    expect(formatPublished('2026-11-02T12:00:00Z', now)).toMatch(/2 de nov\.? de 2026/)
  })
})

describe('historyNote', () => {
  const base = {
    advisoryId: 'GHSA-x',
    name: 'pymilvus',
    affectedRanges: ['= 3.0.6'],
    kind: 'HIJACKED' as const,
    summary: null,
    details: null,
    publishedAt: null,
    url: null,
  }

  it('diz desde quando o pacote existe e quantas versões tem', () => {
    expect(historyNote({ ...base, packageSince: '2019-06-16T07:50:40Z', versionCount: 154 })).toMatch(/^No registro desde jun\.? de 2019, 154 versões publicadas$/)
  })

  it('no Maven, sem data, fica só a contagem', () => {
    expect(historyNote({ ...base, packageSince: null, versionCount: 40 })).toBe('40 versões publicadas no registro')
  })

  it('sem histórico consultado não diz nada', () => {
    expect(historyNote({ ...base, packageSince: null, versionCount: null })).toBeNull()
  })
})

describe('cobertura da lista', () => {
  it('acha a publicação mais antiga e ignora alerta sem data', () => {
    expect(
      oldestPublished([{ publishedAt: '2026-12-22T10:00:00Z' }, { publishedAt: null }, { publishedAt: '2026-12-20T10:00:00Z' }]),
    ).toBe('2026-12-20T10:00:00Z')
    expect(oldestPublished([{ publishedAt: null }])).toBeNull()
  })

  it('mostra o ano só quando não é o corrente', () => {
    const now = new Date('2026-12-23T12:00:00Z')
    expect(formatDay('2026-12-20T12:00:00Z', now)).toBe('20 de dezembro')
    expect(formatDay('2025-12-20T12:00:00Z', now)).toBe('20 de dezembro de 2025')
  })
})
