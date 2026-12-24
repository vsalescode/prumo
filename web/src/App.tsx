import { useEffect, useRef, useState } from 'react'
import { AboutScreen } from './about/AboutScreen'
import { CompromisedScreen } from './alerts/CompromisedScreen'
import { VulnerabilitiesScreen } from './alerts/VulnerabilitiesScreen'
import { BeforeInstallScreen } from './releases/BeforeInstallScreen'
import { CheckScreen } from './check/CheckScreen'
import { usePackageCheck } from './check/usePackageCheck'
import { HomeScreen } from './home/HomeScreen'
import { analyze, ApiError } from './api/client'
import type { AnalysisReport, Ecosystem } from './api/types'
import { useRoute } from './layout/route'
import { PasteScreen } from './paste/PasteScreen'
import { ReportScreen } from './report/ReportScreen'
import { SkillScreen } from './skill/SkillScreen'

/** Depois desse tempo a tela avisa que a análise pode demorar mais. */
const SLOW_AFTER_MS = 5000

export default function App() {
  const route = useRoute()
  const [content, setContent] = useState('')
  const [type, setType] = useState<Ecosystem>('MAVEN')
  const [report, setReport] = useState<AnalysisReport | null>(null)
  const [loading, setLoading] = useState(false)
  const [slow, setSlow] = useState(false)
  const [error, setError] = useState<ApiError | null>(null)
  const controller = useRef<AbortController | null>(null)
  const check = usePackageCheck()

  useEffect(() => () => controller.current?.abort(), [])

  // Trocar de aba pelo hash não rola a página sozinho.
  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [route.page])

  async function submit() {
    controller.current?.abort()
    const current = new AbortController()
    controller.current = current
    setLoading(true)
    setSlow(false)
    setError(null)
    const slowTimer = window.setTimeout(() => setSlow(true), SLOW_AFTER_MS)
    try {
      const result = await analyze(type, content, current.signal)
      setReport(result)
      window.scrollTo({ top: 0 })
    } catch (e) {
      if (current.signal.aborted) return
      setError(e instanceof ApiError ? e : new ApiError('server', 'A análise falhou', 'Algo deu errado. Tente de novo.'))
    } finally {
      window.clearTimeout(slowTimer)
      if (controller.current === current) {
        setLoading(false)
        setSlow(false)
      }
    }
  }

  function cancel() {
    controller.current?.abort()
    setLoading(false)
    setSlow(false)
  }

  // O estado da análise e o da verificação ficam aqui em cima, então ir a outra aba e voltar não perde o que foi colado.
  if (route.page === 'home') return <HomeScreen />
  if (route.page === 'about') return <AboutScreen />
  if (route.page === 'skill') return <SkillScreen />
  if (route.page === 'before-install') return <BeforeInstallScreen />
  if (route.page === 'package-check') return <CheckScreen state={check} />
  if (route.page === 'compromised') return <CompromisedScreen ecosystem={route.ecosystem} />
  if (route.page === 'vulnerabilities') return <VulnerabilitiesScreen ecosystem={route.ecosystem} />

  if (report) {
    return <ReportScreen report={report} onNewAnalysis={() => setReport(null)} />
  }

  return (
    <PasteScreen
      content={content}
      type={type}
      loading={loading}
      slow={slow}
      error={error}
      onContentChange={setContent}
      onTypeChange={setType}
      onSubmit={submit}
      onCancel={cancel}
      onDismissError={() => setError(null)}
    />
  )
}
