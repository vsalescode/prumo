import { ChevronRight, CircleAlert, LoaderCircle, Plus, TriangleAlert, Undo2, X } from 'lucide-react'
import { useEffect, useId, useRef, useState, type FormEvent, type RefObject } from 'react'
import type { CheckEcosystem, PackageCheck } from '../api/types'
import { Header } from '../layout/Header'
import { Skeleton } from '../layout/PageStates'
import { useCountdown } from '../layout/useCountdown'
import { joinNames, REGISTRY_LABEL, registryUrl, signalText, VERDICT_ORDER, verdictNote } from './labels'
import { VerdictBadge } from './VerdictBadge'
import { MAX_NAMES, type CheckResult, type PackageCheckState } from './usePackageCheck'

const ECOSYSTEMS: CheckEcosystem[] = ['NPM', 'PYPI']

/** Aba "Esse pacote existe?": confere os pacotes que uma IA ou um tutorial mandou instalar. */
export function CheckScreen({ state }: { state: PackageCheckState }) {
  const { text, ecosystem, names, ignored, loading, error } = state
  const textareaId = useId()
  const hintId = useId()
  const namesTitleId = useId()
  const waitSeconds = useCountdown(error?.kind === 'rate-limited' ? error : null)
  const alertRef = useRef<HTMLDivElement>(null)
  const over = names.length - MAX_NAMES
  const canSubmit = names.length > 0 && over <= 0 && !loading && waitSeconds === 0

  useEffect(() => {
    if (error) alertRef.current?.scrollIntoView?.({ block: 'nearest', behavior: 'smooth' })
  }, [error])

  // Durante a consulta os campos ficam travados e o foco cai no body; ao cancelar ou dar erro, ele volta ao botão.
  const verifyRef = useRef<HTMLButtonElement>(null)
  const wasLoading = useRef(loading)
  useEffect(() => {
    if (wasLoading.current && !loading && document.activeElement === document.body) verifyRef.current?.focus()
    wasLoading.current = loading
  }, [loading])

  // O resultado novo leva o foco ao título dele, para o leitor de tela anunciar. Voltar à aba não rouba o foco.
  const resultRef = useRef<HTMLHeadingElement>(null)
  const shownResult = useRef(state.result)
  useEffect(() => {
    if (state.result && state.result !== shownResult.current) resultRef.current?.focus()
    shownResult.current = state.result
  }, [state.result])

  return (
    <>
      <Header />
      <main className="alerts check">
        <h1 className="alerts-title">Esse pacote existe?</h1>
        <p className="alerts-lede">
          IA e tutorial às vezes mandam instalar um pacote que não existe, e quem espalha malware registra esses nomes
          para pegar quem instala sem conferir. Cole a lista, o comando de instalação ou o trecho do{' '}
          <code>package.json</code> ou do <code>requirements.txt</code>, confira os nomes que o Prumo leu e veja se cada
          um existe e se dá para confiar.
        </p>

        <div className="check-grid">
          <div className="check-paste">
            <div className="paste-toolbar">
              <label htmlFor={textareaId} className="paste-label">
                Texto com os pacotes
              </label>
              <div className="segmented" role="radiogroup" aria-label="Registro">
                {ECOSYSTEMS.map((eco) => (
                  <button
                    key={eco}
                    type="button"
                    role="radio"
                    aria-checked={ecosystem === eco}
                    className="segmented-option segmented-option-sans"
                    onClick={() => state.changeEcosystem(eco)}
                    disabled={loading}
                  >
                    {REGISTRY_LABEL[eco]}
                  </button>
                ))}
              </div>
            </div>
            <textarea
              id={textareaId}
              className="paste-input check-input"
              value={text}
              onChange={(e) => state.changeText(e.target.value)}
              spellCheck={false}
              autoComplete="off"
              placeholder={ecosystem === 'NPM' ? 'npm install express cors dotenv' : 'pip install requests flask'}
              aria-describedby={hintId}
              disabled={loading}
            />
            <p id={hintId} className="paste-hint">
              O registro troca sozinho quando o texto deixa claro, como em <code>pip install</code> ou num{' '}
              <code>package.json</code>.
            </p>
          </div>

          <section className="check-names" aria-labelledby={namesTitleId}>
            <h2 id={namesTitleId} className="check-heading">
              Nomes lidos <span className="chip-count">{names.length}</span>
            </h2>
            {names.length === 0 ? (
              <p className="check-empty">Os nomes aparecem aqui conforme você cola. Confira antes de verificar.</p>
            ) : (
              <ul className="check-list">
                {names.map((name) => (
                  <li key={name}>
                    <span className="mono">{name}</span>
                    <button
                      type="button"
                      className="icon-button"
                      onClick={() => state.remove(name)}
                      aria-label={`Tirar ${name} da lista`}
                      disabled={loading}
                    >
                      <X size={14} aria-hidden="true" />
                    </button>
                  </li>
                ))}
              </ul>
            )}

            {state.removedNames.length > 0 && (
              <div className="check-removed">
                <p>Tirados da lista:</p>
                <ul>
                  {state.removedNames.map((name) => (
                    <li key={name}>
                      <span className="mono">{name}</span>
                      <button
                        type="button"
                        className="icon-button"
                        onClick={() => state.restore(name)}
                        aria-label={`Devolver ${name} à lista`}
                        disabled={loading}
                      >
                        <Undo2 size={14} aria-hidden="true" />
                      </button>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            <AddName state={state} />

            {ignored.length > 0 && (
              <details className="check-ignored">
                <summary>
                  <ChevronRight size={15} className="group-chevron" aria-hidden="true" />
                  {ignored.length === 1 ? '1 trecho ignorado' : `${ignored.length} trechos ignorados`}
                </summary>
                <p>Não parecem nome de pacote. Se algum era, acrescente o nome acima.</p>
                <ul>
                  {ignored.map((item) => (
                    <li key={item} className="mono">
                      {item}
                    </li>
                  ))}
                </ul>
              </details>
            )}

            {over > 0 && (
              <div className="alert alert-warning check-over" role="status">
                <TriangleAlert size={18} className="alert-icon" aria-hidden="true" />
                <p className="alert-body">
                  São {names.length} nomes, e uma verificação aceita até {MAX_NAMES}. Tire {over} da lista para verificar.
                </p>
              </div>
            )}

            <div className="check-actions">
              {loading && (
                <button type="button" className="button button-secondary" onClick={state.cancel}>
                  Cancelar
                </button>
              )}
              <button
                ref={verifyRef}
                type="button"
                className="button button-primary"
                disabled={!canSubmit}
                onClick={state.submit}
              >
                {loading ? (
                  <>
                    <LoaderCircle className="spin" size={16} aria-hidden="true" /> Verificando
                  </>
                ) : names.length === 1 ? (
                  'Verificar 1 pacote'
                ) : (
                  `Verificar ${names.length > 0 ? `${names.length} pacotes` : 'pacotes'}`
                )}
              </button>
            </div>
          </section>
        </div>

        <div aria-live="polite" className="paste-status">
          {loading && state.slow && (
            <p className="notice">
              Consultando o {REGISTRY_LABEL[ecosystem]} e o OSV.dev para cada nome. Uma lista grande pode levar até 15
              segundos.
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
                  ? `Você pode verificar de novo em ${waitSeconds} s.`
                  : error.kind === 'rate-limited'
                    ? 'Já pode verificar de novo.'
                    : error.message}
              </p>
            </div>
            <button type="button" className="icon-button" onClick={state.dismissError} aria-label="Fechar aviso">
              <X size={16} aria-hidden="true" />
            </button>
          </div>
        )}

        {loading && <Skeleton label="Verificando os pacotes" />}
        {!loading && state.result && <Result result={state.result} stale={state.stale} headingRef={resultRef} />}

        <footer className="alerts-source">
          <p>
            Os dados vêm do próprio registro (versões, data da primeira publicação, downloads da semana no npm e
            repositório) e do{' '}
            <a href="https://osv.dev" target="_blank" rel="noreferrer">
              OSV.dev
              <span className="visually-hidden"> (abre em nova aba)</span>
            </a>
            , que reúne os registros de malware. Desconfie quer dizer pacote com menos de 30 dias, pouco usado, com nome
            parecido com o de um popular ou com versões que já tiveram malware. O veredito é do Prumo e não substitui
            olhar o código do pacote.
          </p>
        </footer>
      </main>
    </>
  )
}

/** Campo para acrescentar um nome que o leitor não pegou. */
function AddName({ state }: { state: PackageCheckState }) {
  const [value, setValue] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const inputId = useId()
  const messageId = useId()

  function submit(event: FormEvent) {
    event.preventDefault()
    const problem = state.add(value)
    setMessage(problem)
    if (problem === null) setValue('')
  }

  return (
    <form className="check-add" onSubmit={submit}>
      <label htmlFor={inputId} className="visually-hidden">
        Acrescentar pacote
      </label>
      <input
        id={inputId}
        className="check-add-input"
        value={value}
        onChange={(e) => {
          setValue(e.target.value)
          setMessage(null)
        }}
        placeholder="Acrescentar pacote"
        spellCheck={false}
        autoComplete="off"
        autoCapitalize="off"
        aria-invalid={message !== null}
        aria-describedby={message ? messageId : undefined}
        disabled={state.loading}
      />
      <button type="submit" className="button button-secondary" disabled={state.loading}>
        <Plus size={15} aria-hidden="true" />
        Acrescentar
      </button>
      {message && (
        <p id={messageId} className="check-add-error" role="alert">
          <CircleAlert size={15} aria-hidden="true" />
          {message}
        </p>
      )}
    </form>
  )
}

function Result({
  result,
  stale,
  headingRef,
}: {
  result: CheckResult
  stale: boolean
  headingRef: RefObject<HTMLHeadingElement | null>
}) {
  const { ecosystem, packages } = result.report
  const titleId = useId()
  const sorted = [...packages].sort((a, b) => VERDICT_ORDER.indexOf(a.verdict) - VERDICT_ORDER.indexOf(b.verdict))
  const counts = VERDICT_ORDER.map((verdict) => [verdict, packages.filter((p) => p.verdict === verdict).length] as const)

  return (
    <section className="check-result" aria-labelledby={titleId}>
      <div className="check-result-head">
        <h2 id={titleId} className="check-heading" ref={headingRef} tabIndex={-1}>
          Resultado no {REGISTRY_LABEL[ecosystem]}
        </h2>
        <p className="check-counts">
          {counts
            .filter(([, count]) => count > 0)
            .map(([verdict, count]) => (
              <span key={verdict} className="check-count">
                <VerdictBadge verdict={verdict} />
                <span className="chip-count">{count}</span>
              </span>
            ))}
        </p>
      </div>

      {stale && (
        <div className="alert alert-warning check-stale" role="status">
          <TriangleAlert size={18} className="alert-icon" aria-hidden="true" />
          <p className="alert-body">
            A lista mudou depois desta verificação. Verifique de novo para o resultado valer para os nomes de agora.
          </p>
        </div>
      )}

      <table className="alerts-table check-table">
        <thead>
          <tr>
            <th scope="col">Pacote</th>
            <th scope="col">Veredito</th>
            <th scope="col">Por quê</th>
          </tr>
        </thead>
        <tbody>
          {sorted.map((check) => (
            <Row key={check.name} check={check} ecosystem={ecosystem} />
          ))}
        </tbody>
      </table>
    </section>
  )
}

function Row({ check, ecosystem }: { check: PackageCheck; ecosystem: CheckEcosystem }) {
  const note = verdictNote(check, ecosystem)
  return (
    <tr>
      <th scope="row" className="check-name">
        {check.verdict === 'NOT_FOUND' ? (
          <span className="mono">{check.name}</span>
        ) : (
          <a className="mono" href={registryUrl(ecosystem, check.name)} target="_blank" rel="noreferrer">
            {check.name}
            <span className="visually-hidden"> (página no {REGISTRY_LABEL[ecosystem]}, abre em nova aba)</span>
          </a>
        )}
      </th>
      <td className="check-verdict">
        <VerdictBadge verdict={check.verdict} />
      </td>
      <td className="check-why">
        {note && <p className={check.verdict === 'ESTABLISHED' ? 'muted' : undefined}>{note}</p>}
        {check.suggestion && (
          <p>
            Você quis dizer <span className="mono check-suggestion">{check.suggestion}</span>?
          </p>
        )}
        {check.signals.length > 0 && (
          <ul className="check-signals">
            {check.signals.map((signal) => (
              <li key={signal.kind}>{signalText(signal, ecosystem, check.verdict)}</li>
            ))}
          </ul>
        )}
        {check.unavailable.length > 0 && (
          <p className="check-unavailable">
            {joinNames(check.unavailable)} não {check.unavailable.length === 1 ? 'respondeu' : 'responderam'}.
            {check.verdict === 'UNCHECKED' && ' Tente de novo em instantes.'}
          </p>
        )}
      </td>
    </tr>
  )
}
