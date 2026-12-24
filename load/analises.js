// Teste de carga da API: análises de manifesto, abas que respondem da memória (alertas e versões) e verificação de pacotes. Como rodar: README, seção "Teste de carga".
import http from 'k6/http'
import { check, sleep } from 'k6'

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080'

const MANIFESTOS = [
  { type: 'MAVEN', content: open('./manifestos/pom-antigo.xml') },
  { type: 'MAVEN', content: open('./manifestos/pom-da-api.xml') },
  { type: 'NPM', content: open('./manifestos/package-antigo.json') },
]

const ABAS = ['compromised', 'vulnerabilities']
const ECOSSISTEMAS = ['NPM', 'MAVEN', 'PYPI']
// As seis combinações de aba e ecossistema dos alertas, mais as versões da aba Qual versão instalar.
const ROTAS_EM_MEMORIA = [
  ...ABAS.flatMap((aba) => ECOSSISTEMAS.map((e) => `/api/v1/alerts/${aba}?ecosystem=${e}`)),
  '/api/v1/releases',
]

// Listas como as que uma IA sugere, com um nome que não existe em cada uma.
const LISTAS = [
  { ecosystem: 'NPM', names: ['express', 'cors', 'dotenv', 'jsonwebtoken', 'bcrypt', 'mongoose', 'expresss-validator'] },
  { ecosystem: 'NPM', names: ['react', 'react-dom', 'vite', 'axios', 'zod', 'tailwindcss', 'react-router-domm'] },
  { ecosystem: 'PYPI', names: ['requests', 'flask', 'sqlalchemy', 'pydantic', 'numpy', 'pandas', 'reqeusts'] },
]

// Os três cenários têm o mesmo perfil e rodam um depois do outro, para cada um ser medido sozinho.
const PERFIL = [
  { duration: '30s', target: 25 },
  { duration: '1m', target: 50 },
  { duration: '1m', target: 50 },
  { duration: '20s', target: 0 },
]

export const options = {
  scenarios: {
    analises: { executor: 'ramping-vus', stages: PERFIL, exec: 'analise' },
    abas: { executor: 'ramping-vus', stages: PERFIL, exec: 'aba', startTime: '3m20s' },
    verificacoes: { executor: 'ramping-vus', stages: PERFIL, exec: 'verificacao', startTime: '6m40s' },
  },
  thresholds: {
    'http_req_failed{scenario:analises}': ['rate<0.01'],
    'http_req_duration{scenario:analises}': ['p(95)<500'],
    'http_req_failed{scenario:abas}': ['rate<0.01'],
    'http_req_duration{scenario:abas}': ['p(95)<200'],
    'http_req_failed{scenario:verificacoes}': ['rate<0.01'],
    'http_req_duration{scenario:verificacoes}': ['p(95)<500'],
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
}

function analisar(manifesto) {
  return http.post(`${BASE_URL}/api/v1/analyses`, JSON.stringify(manifesto), {
    headers: { 'Content-Type': 'application/json' },
  })
}

function verificar(lista) {
  return http.post(`${BASE_URL}/api/v1/package-checks`, JSON.stringify(lista), {
    headers: { 'Content-Type': 'application/json' },
  })
}

// A primeira análise de cada manifesto consulta os serviços externos e enche o cache.
// O teste mede o que vem depois: a API atendendo com o cache quente e gravando cada análise no banco.
// A verificação também tem a primeira consulta de cada lista fora da medição.
// As abas só respondem depois da primeira atualização agendada; o setup espera por ela.
export function setup() {
  for (const manifesto of MANIFESTOS) {
    const res = analisar(manifesto)
    if (res.status !== 200) throw new Error(`aquecimento falhou: HTTP ${res.status}`)
    console.log(`aquecimento ${manifesto.type}: ${Math.round(res.timings.duration)} ms`)
  }
  for (const lista of LISTAS) {
    const res = verificar(lista)
    if (res.status !== 200) throw new Error(`aquecimento da verificação falhou: HTTP ${res.status}`)
    console.log(`aquecimento ${lista.ecosystem}: ${Math.round(res.timings.duration)} ms`)
  }
  for (const rota of ROTAS_EM_MEMORIA) {
    let res
    for (let tentativa = 0; tentativa < 60; tentativa++) {
      res = http.get(`${BASE_URL}${rota}`, { tags: { name: 'espera' } })
      if (res.status === 200) break
      sleep(2)
    }
    if (res.status !== 200) throw new Error(`${rota} não carregou: HTTP ${res.status}`)
  }
}

export function analise() {
  const res = analisar(MANIFESTOS[Math.floor(Math.random() * MANIFESTOS.length)])
  check(res, {
    'status 200': (r) => r.status === 200,
    'relatório completo': (r) => r.status === 200 && r.json('complete') === true,
  })
}

export function aba() {
  const rota = ROTAS_EM_MEMORIA[Math.floor(Math.random() * ROTAS_EM_MEMORIA.length)]
  const res = http.get(`${BASE_URL}${rota}`, { tags: { name: rota.split('?')[0] } })
  check(res, {
    'status 200': (r) => r.status === 200,
    'aba completa': (r) => r.status === 200 && r.json('complete') === true,
  })
}

export function verificacao() {
  const res = verificar(LISTAS[Math.floor(Math.random() * LISTAS.length)])
  check(res, {
    'status 200': (r) => r.status === 200,
    // Um serviço fora do ar vira "não deu para conferir"; com o cache quente, nenhum nome deveria sair assim.
    'tudo conferido': (r) => r.status === 200 && r.json('packages').every((p) => p.verdict !== 'UNCHECKED'),
  })
}
