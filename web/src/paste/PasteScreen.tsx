import { CircleAlert, LoaderCircle, X } from 'lucide-react'
import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import type { ApiError } from '../api/client'
import type { Ecosystem } from '../api/types'
import { Header } from '../layout/Header'
import { FILE_NAME } from '../report/labels'
import { detectEcosystem, EXAMPLES } from './examples'

interface Props {
  content: string
  type: Ecosystem
  loading: boolean
  slow: boolean
  error: ApiError | null
  onContentChange: (content: string) => void
  onTypeChange: (type: Ecosystem) => void
  onSubmit: () => void
  onCancel: () => void
  onDismissError: () => void
}

const ECOSYSTEMS: Ecosystem[] = ['MAVEN', 'NPM']

export function PasteScreen(props: Props) {
  const { content, type, loading, slow, error } = props
  const textareaId = useId()
  const hintId = useId()
  const waitSeconds = useCountdown(error?.kind === 'rate-limited' ? error : null)
  const empty = content.trim() === ''
  const alertRef = useRef<HTMLDivElement>(null)

  // No celular o aviso fica abaixo da área de texto, fora da tela; traz ele para a vista.
  useEffect(() => {
    if (error) alertRef.current?.scrollIntoView?.({ block: 'nearest', behavior: 'smooth' })
  }, [error])

  function changeContent(value: string) {
    props.onContentChange(value)
    const detected = detectEcosystem(value)
    if (detected) props.onTypeChange(detected)
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (!empty && !loading && waitSeconds === 0) props.onSubmit()
  }

  return (
    <>
      <Header />
      <main className="paste">
        <h1 className="paste-title">Como estão as dependências do seu projeto?</h1>
        <p className="paste-lede">
          Cole o <code>pom.xml</code> ou o <code>package.json</code>. O Prumo procura versões novas, vulnerabilidades conhecidas e fim
          de suporte, e dá uma nota de 0 a 100.
        </p>

        <form className="paste-form" onSubmit={submit}>
          <div className="paste-toolbar">
            <label htmlFor={textareaId} className="paste-label">
              Manifesto
            </label>
            <div className="segmented" role="radiogroup" aria-label="Tipo de manifesto">
              {ECOSYSTEMS.map((eco) => (
                <button
                  key={eco}
                  type="button"
                  role="radio"
                  aria-checked={type === eco}
                  className="segmented-option"
                  onClick={() => props.onTypeChange(eco)}
                >
                  {FILE_NAME[eco]}
                </button>
              ))}
            </div>
          </div>

          <textarea
            id={textareaId}
            className="paste-input"
            value={content}
            onChange={(e) => changeContent(e.target.value)}
            spellCheck={false}
            autoComplete="off"
            placeholder={type === 'MAVEN' ? '<project>\n  <dependencies>…' : '{\n  "dependencies": { … }'}
            aria-describedby={hintId}
            disabled={loading}
          />

          <div className="paste-footer">
            <p id={hintId} className="paste-hint">
              Até 300 dependências por análise. Testar com um exemplo:{' '}
              {EXAMPLES.map((example, i) => (
                <span key={example.label}>
                  {i > 0 && ' ou '}
                  <button
                    type="button"
                    className="link-button"
                    disabled={loading}
                    onClick={() => {
                      props.onContentChange(example.content)
                      props.onTypeChange(example.type)
                    }}
                  >
                    {example.label}
                  </button>
                </span>
              ))}
            </p>
            <div className="paste-actions">
              {loading && (
                <button type="button" className="button button-secondary" onClick={props.onCancel}>
                  Cancelar
                </button>
              )}
              <button type="submit" className="button button-primary" disabled={empty || loading || waitSeconds > 0}>
                {loading ? (
                  <>
                    <LoaderCircle className="spin" size={16} aria-hidden="true" /> Analisando
                  </>
                ) : (
                  `Analisar ${FILE_NAME[type]}`
                )}
              </button>
            </div>
          </div>

          <div aria-live="polite" className="paste-status">
            {loading && slow && (
              <p className="notice">
                Consultando os registros, o OSV.dev e o endoflife.date. Projetos grandes, ou a primeira análise depois de um tempo,
                podem levar até meio minuto.
              </p>
            )}
          </div>

          {error && (
            <div className="alert" role="alert" ref={alertRef}>
              <CircleAlert size={18} className="alert-icon" aria-hidden="true" />
              <div>
                <p className="alert-title">{error.title}</p>
                <p className="alert-body">
                  {error.kind === 'rate-limited' && waitSeconds > 0
                    ? `Você pode analisar de novo em ${waitSeconds} s.`
                    : error.kind === 'rate-limited'
                      ? 'Já pode analisar de novo.'
                      : error.message}
                </p>
              </div>
              <button type="button" className="icon-button" onClick={props.onDismissError} aria-label="Fechar aviso">
                <X size={16} aria-hidden="true" />
              </button>
            </div>
          )}
        </form>
      </main>
    </>
  )
}

/** Segundos restantes até poder analisar de novo depois de um 429; 0 quando não há espera. */
function useCountdown(error: ApiError | null): number {
  const [now, setNow] = useState(() => Date.now())
  const seconds = error?.retryAfterSeconds ?? null

  useEffect(() => {
    if (seconds === null) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [error, seconds])

  if (error === null || seconds === null) return 0
  const remaining = Math.ceil((error.receivedAt + seconds * 1000 - now) / 1000)
  return Math.min(seconds, Math.max(0, remaining))
}
