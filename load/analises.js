// Teste de carga de POST /api/v1/analyses. Como rodar: README, seção "Teste de carga".
import http from 'k6/http'
import { check } from 'k6'

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080'

const MANIFESTOS = [
  { type: 'MAVEN', content: open('./manifestos/pom-antigo.xml') },
  { type: 'MAVEN', content: open('./manifestos/pom-da-api.xml') },
  { type: 'NPM', content: open('./manifestos/package-antigo.json') },
]

export const options = {
  scenarios: {
    analises: {
      executor: 'ramping-vus',
      stages: [
        { duration: '30s', target: 25 },
        { duration: '1m', target: 50 },
        { duration: '1m', target: 50 },
        { duration: '20s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
}

function analisar(manifesto) {
  return http.post(`${BASE_URL}/api/v1/analyses`, JSON.stringify(manifesto), {
    headers: { 'Content-Type': 'application/json' },
  })
}

// A primeira análise de cada manifesto consulta os serviços externos e enche o cache.
// O teste mede o que vem depois: a API atendendo com o cache quente e gravando cada análise no banco.
export function setup() {
  for (const manifesto of MANIFESTOS) {
    const res = analisar(manifesto)
    if (res.status !== 200) throw new Error(`aquecimento falhou: HTTP ${res.status}`)
    console.log(`aquecimento ${manifesto.type}: ${Math.round(res.timings.duration)} ms`)
  }
}

export default function () {
  const res = analisar(MANIFESTOS[Math.floor(Math.random() * MANIFESTOS.length)])
  check(res, {
    'status 200': (r) => r.status === 200,
    'relatório completo': (r) => r.status === 200 && r.json('complete') === true,
  })
}
