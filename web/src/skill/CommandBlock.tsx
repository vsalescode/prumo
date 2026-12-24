import { Check, Copy } from 'lucide-react'
import { useEffect, useId, useState } from 'react'

/** Depois desse tempo o botão volta a dizer "Copiar". */
const RESET_AFTER_MS = 2000

type CopyState = 'idle' | 'copied' | 'failed'

/** Bloco de comandos com um botão que copia o texto inteiro. */
export function CommandBlock({ label, command }: { label: string; command: string }) {
  const [state, setState] = useState<CopyState>('idle')
  const labelId = useId()

  useEffect(() => {
    if (state !== 'copied') return
    const timer = window.setTimeout(() => setState('idle'), RESET_AFTER_MS)
    return () => window.clearTimeout(timer)
  }, [state])

  async function copy() {
    try {
      // Sem HTTPS, ou com a permissão negada, o navegador não tem clipboard ou recusa a escrita.
      await navigator.clipboard.writeText(command)
      setState('copied')
    } catch {
      setState('failed')
    }
  }

  return (
    <figure className="command" aria-labelledby={labelId}>
      <div className="command-bar">
        <figcaption id={labelId} className="command-label">{label}</figcaption>
        <button type="button" className="button button-secondary command-copy" onClick={copy}>
          {state === 'copied' ? <Check size={14} aria-hidden="true" /> : <Copy size={14} aria-hidden="true" />}
          {state === 'copied' ? 'Copiado' : 'Copiar'}
        </button>
      </div>
      <pre className="command-text">
        <code>{command}</code>
      </pre>
      {/* O aviso de copiado é só para o leitor de tela, porque o botão já mostra; o de falha aparece para todos. */}
      <p className={state === 'failed' ? 'command-status' : 'visually-hidden'} role="status">
        {state === 'copied' && 'Comandos copiados.'}
        {state === 'failed' && 'Não deu para copiar. Selecione o texto e copie à mão.'}
      </p>
    </figure>
  )
}
