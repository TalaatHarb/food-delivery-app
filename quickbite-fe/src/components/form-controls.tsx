import type { ComponentProps } from 'react'
import { NativeSelect, Select, Textarea, TextInput } from '@mantine/core'
import { useElementId } from './useElementId'

const fieldOrder: NonNullable<ComponentProps<typeof TextInput>['inputWrapperOrder']> = [
  'label', 'input', 'description', 'error',
]

export function UiNativeSelect(props: ComponentProps<typeof NativeSelect>) {
  const id = useElementId(props.id)
  return <NativeSelect inputWrapperOrder={fieldOrder} {...props} id={id} />
}

export function UiSelect(props: ComponentProps<typeof Select>) {
  const id = useElementId(props.id)
  return <Select inputWrapperOrder={fieldOrder} {...props} id={id} />
}

export function UiTextarea(props: ComponentProps<typeof Textarea>) {
  const id = useElementId(props.id)
  return <Textarea inputWrapperOrder={fieldOrder} {...props} id={id} />
}

export function UiTextInput(props: ComponentProps<typeof TextInput>) {
  const id = useElementId(props.id)
  return <TextInput inputWrapperOrder={fieldOrder} {...props} id={id} />
}
