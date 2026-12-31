import type { ComponentProps } from 'react'
import {
  ActionIcon,
  Alert,
  Badge,
  Button,
  Card,
  Checkbox,
  Code,
  Divider,
  Group,
  Modal,
  Paper,
  polymorphic,
  SimpleGrid,
  Skeleton,
  Stack,
  Text,
  Title,
} from '@mantine/core'
import type { ActionIconProps, BadgeProps, ButtonProps, CardProps, PaperProps, TextProps } from '@mantine/core'
import { useElementId } from './useElementId'

/* oxlint-disable react/only-export-components -- Mantine's polymorphic factory creates components. */

export const UiActionIcon = polymorphic<'button', ActionIconProps & { id?: string }>((props: ActionIconProps & { id?: string }) => {
  const id = useElementId(props.id)
  return <ActionIcon {...props} id={id} />
})

export function UiAlert(props: ComponentProps<typeof Alert>) {
  const id = useElementId(props.id)
  return <Alert {...props} id={id} />
}

export const UiBadge = polymorphic<'div', BadgeProps & { id?: string }>((props: BadgeProps & { id?: string }) => {
  const id = useElementId(props.id)
  return <Badge {...props} id={id} />
})

export const UiButton = polymorphic<'button', ButtonProps & { id?: string }>((props: ButtonProps & { id?: string }) => {
  const id = useElementId(props.id)
  return <Button {...props} id={id} />
})

export const UiCard = polymorphic<'div', CardProps & { id?: string }>((props: CardProps & { id?: string }) => {
  const id = useElementId(props.id)
  return <Card {...props} id={id} />
})

export function UiCheckbox(props: ComponentProps<typeof Checkbox>) {
  const id = useElementId(props.id)
  return <Checkbox {...props} id={id} />
}

export function UiCode(props: ComponentProps<typeof Code>) {
  const id = useElementId(props.id)
  return <Code {...props} id={id} />
}

export function UiDivider(props: ComponentProps<typeof Divider>) {
  const id = useElementId(props.id)
  return <Divider {...props} id={id} />
}

export function UiGroup(props: ComponentProps<typeof Group>) {
  const id = useElementId(props.id)
  return <Group {...props} id={id} />
}

export function UiModal(props: ComponentProps<typeof Modal>) {
  const id = useElementId(props.id)
  return <Modal {...props} id={id} />
}

export const UiPaper = polymorphic<'div', PaperProps & { id?: string }>((props: PaperProps & { id?: string }) => {
  const id = useElementId(props.id)
  return <Paper {...props} id={id} />
})

export function UiSimpleGrid(props: ComponentProps<typeof SimpleGrid>) {
  const id = useElementId(props.id)
  return <SimpleGrid {...props} id={id} />
}

export function UiSkeleton(props: ComponentProps<typeof Skeleton>) {
  const id = useElementId(props.id)
  return <Skeleton {...props} id={id} />
}

export function UiStack(props: ComponentProps<typeof Stack>) {
  const id = useElementId(props.id)
  return <Stack {...props} id={id} />
}

export const UiText = polymorphic<'p', TextProps & { id?: string }>((props: TextProps & { id?: string }) => {
  const id = useElementId(props.id)
  return <Text {...props} id={id} />
})

export function UiTitle(props: ComponentProps<typeof Title>) {
  const id = useElementId(props.id)
  return <Title {...props} id={id} />
}
