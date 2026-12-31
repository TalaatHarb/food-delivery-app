import type { ComponentProps } from 'react'
import { NativeSelect, NumberInput, PasswordInput, Select, Switch, TagsInput, Textarea, TextInput } from '@mantine/core'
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

export function UiNumberInput(props: ComponentProps<typeof NumberInput>) {
  const id = useElementId(props.id)
  return <NumberInput inputWrapperOrder={fieldOrder} {...props} id={id} />
}

export function UiPasswordInput(props: ComponentProps<typeof PasswordInput>) {
  const id = useElementId(props.id)
  return <PasswordInput inputWrapperOrder={fieldOrder} {...props} id={id} />
}

export function UiSwitch(props: ComponentProps<typeof Switch>) {
  const id = useElementId(props.id)
  return <Switch {...props} id={id} />
}

export function UiTagsInput(props: ComponentProps<typeof TagsInput>) {
  const id = useElementId(props.id)
  return <TagsInput inputWrapperOrder={fieldOrder} {...props} id={id} />
}
