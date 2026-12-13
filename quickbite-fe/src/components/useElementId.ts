import { useId } from 'react'

export function useElementId(id?: string) {
  const generatedId = useId()
  return id ?? `quickbite-${generatedId}`
}
