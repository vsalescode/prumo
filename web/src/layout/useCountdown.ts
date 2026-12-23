import { useEffect, useState } from 'react'
import type { ApiError } from '../api/client'

/** Segundos restantes até poder pedir de novo depois de um 429; 0 quando não há espera. */
export function useCountdown(error: ApiError | null): number {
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
