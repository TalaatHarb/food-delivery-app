import type { ReactNode } from 'react'
import { Accordion } from '@mantine/core'
import type { AccordionProps } from '@mantine/core'
import { useElementId } from './useElementId'

type UiAccordionProps = Omit<AccordionProps<true>, 'multiple'> & { id?: string }

/** Accordion that allows several sections to be open at once. */
export function UiAccordion(props: UiAccordionProps) {
  const id = useElementId(props.id)
  return <Accordion {...props} multiple id={id} />
}

export function UiAccordionItem({ value, title, children }: { value: string; title: ReactNode; children: ReactNode }) {
  return <Accordion.Item value={value}>
    <Accordion.Control>{title}</Accordion.Control>
    <Accordion.Panel>{children}</Accordion.Panel>
  </Accordion.Item>
}
