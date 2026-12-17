import { useEffect, useRef, useState } from 'react'
import { analyze, ApiError } from './api/client'
import type { AnalysisReport, Ecosystem } from './api/types'
import { PasteScreen } from './paste/PasteScreen'
import { ReportScreen } from './report/ReportScreen'

/** Depois desse tempo a tela avisa que a análise pode demorar mais. */
const SLOW_AFTER_MS = 5000

export default function App() {
  const [content, setContent] = useState('')
  const [type, setType] = useState<Ecosystem>('MAVEN')
  const [report, setReport] = useState<AnalysisReport | null>(null)
  const [loading, setLoading] = useState(false)
  const [slow, setSlow] = useState(false)
  const [error, setError] = useState<ApiError | null>(null)
  const controller = useRef<AbortController | null>(null)

  useEffect(() => () => controller.current?.abort(), [])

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
