import { useState } from 'react'
import { useElementId } from './useElementId'

export function UiImage({ id: providedId, src, kind }: {
  id?: string
  src: string | null
  kind: 'restaurant' | 'food'
}) {
  const id = useElementId(providedId)
  const [failedSrc, setFailedSrc] = useState<string | null>(null)
  return src && src !== failedSrc ? (
    <img id={id} className={`catalog-image catalog-image--${kind}`} src={src} alt=""
      onError={() => setFailedSrc(src)} />
  ) : (
    <div id={id} className={`catalog-image catalog-image--${kind} catalog-image--placeholder`}
      role="img" aria-label="Image unavailable">
      <svg aria-hidden="true" viewBox="0 0 48 48" width="32" height="32" fill="none" stroke="currentColor" strokeWidth="2">
        <rect x="5" y="7" width="38" height="34" rx="4" />
        <circle cx="17" cy="18" r="3" />
        <path d="M7 36l10-10 7 6 6-7 11 11" />
      </svg>
      <span>Image unavailable</span>
    </div>
  )
}
