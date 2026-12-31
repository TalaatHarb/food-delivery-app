import {
  UiActionIcon,
  UiAlert,
  UiBadge,
  UiButton,
  UiCard,
  UiCheckbox,
  UiCode,
  UiDivider,
  UiGroup,
  UiModal,
  UiPaper,
  UiSimpleGrid,
  UiSkeleton,
  UiStack,
  UiText,
  UiTitle,
} from '../components/ui'
import { UiSelect, UiSwitch, UiTextarea, UiTextInput } from '../components/form-controls'
import { UiAccordion, UiAccordionItem } from '../components/UiAccordion'
import { UiImage } from '../components/UiImage'
import { useDisclosure } from '@mantine/hooks'
import { DeliveryProgress } from '../components/DeliveryProgress'
import { DeliveryStatusWizard } from '../components/DeliveryStatusWizard'
import { AssistantMessage } from '../components/AssistantMessage'

const layoutExample = `<UiSimpleGrid cols={{ base: 1, sm: 2, md: 3 }} spacing="md">
  <UiCard withBorder>...</UiCard>
  <UiCard withBorder>...</UiCard>
  <UiCard withBorder>...</UiCard>
</UiSimpleGrid>`

export default function ComponentsReferencePage() {
  const [opened, { open, close }] = useDisclosure(false)

  return (
    <UiStack gap="xl">
      <div>
        <UiText c="var(--qb-accent)" fw={700} size="sm" tt="uppercase">Development only</UiText>
        <UiTitle order={1}>Component reference</UiTitle>
        <UiText c="dimmed" mt="sm">
          Mantine examples for building QuickBite. The sample content is illustrative and does not create orders.
        </UiText>
        <UiText c="dimmed" mt="xs">
          The shared header, navigation, and footer around this page demonstrate the application layout.
        </UiText>
      </div>

      <UiDivider />

      <section aria-labelledby="layout-heading">
        <UiStack gap="md">
          <div>
            <UiTitle id="layout-heading" order={2}>Responsive layout</UiTitle>
            <UiText c="dimmed">
              Resize the window: the grid uses one column on phones, two from the sm breakpoint,
              and three from md. Use spacing and breakpoint values from the theme.
            </UiText>
          </div>
          <UiCode block style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
            {layoutExample}
          </UiCode>
          <UiSimpleGrid cols={{ base: 1, sm: 2, md: 3 }} spacing="md">
            {['Restaurant card', 'Menu card', 'Order card'].map((name) => (
              <UiCard key={name} withBorder radius="md" padding="lg">
                <UiStack gap="xs">
                  <UiBadge variant="light">Example</UiBadge>
                  <UiText fw={700}>{name}</UiText>
                  <UiText size="sm" c="dimmed">A flexible card that fits the available width.</UiText>
                  <UiButton variant="light" type="button" onClick={open}>Example action</UiButton>
                </UiStack>
              </UiCard>
            ))}
          </UiSimpleGrid>
          <UiImage id="reference-image-placeholder" src={null} kind="restaurant" />
        </UiStack>
      </section>

      <UiDivider />

      <section aria-labelledby="actions-heading">
        <UiStack gap="md">
          <UiTitle id="actions-heading" order={2}>Actions and status</UiTitle>
          <UiGroup>
            <UiButton type="button" size="md" className="cta-button" onClick={open}>Primary call to action</UiButton>
            <UiButton type="button" onClick={open}>Open example dialog</UiButton>
            <UiButton type="button" variant="light" onClick={open}>Secondary action</UiButton>
            <UiButton type="button" disabled>Disabled action</UiButton>
          </UiGroup>
          <UiGroup>
            <UiBadge color="green">Available</UiBadge>
            <UiBadge color="orange">Preparing</UiBadge>
            <UiBadge color="gray">Unavailable</UiBadge>
          </UiGroup>
          <UiAlert title="Informational message" color="blue">
            Use clear messages to explain important changes or next steps.
          </UiAlert>
          <UiAlert title="Example error" color="red">
            Describe what went wrong and how to recover.
          </UiAlert>
          <UiPaper withBorder p="md" radius="md">
            <UiText fw={600}>Empty state</UiText>
            <UiText c="dimmed" size="sm">There is nothing to show yet.</UiText>
          </UiPaper>
          <div role="status" aria-label="Example loading state">
            <UiSkeleton height={12} width="45%" mb="sm" />
            <UiSkeleton height={12} width="75%" />
          </div>
        </UiStack>
      </section>

      <UiDivider />

      <DeliveryProgress id="reference-delivery" tracking={{
        orderId: 'illustrative-order', sampleData: true, status: 'PREPARING', nextStatus: 'READY_FOR_PICKUP',
        driverName: 'Example driver', location: null, updatedAt: '2026-12-15T08:00:00Z', version: 0,
      }} />

      <DeliveryStatusWizard id="reference-status-wizard" busy={false} disabled onAdvance={() => undefined} tracking={{
        orderId: 'illustrative-order', sampleData: true, status: 'READY_FOR_PICKUP', nextStatus: 'OUT_FOR_DELIVERY',
        driverName: null, location: null, updatedAt: '2026-12-15T08:00:00Z', version: 0,
      }} />

      <UiDivider />

      <section aria-labelledby="forms-heading">
        <UiStack gap="md">
          <div>
            <UiTitle id="forms-heading" order={2}>Form controls</UiTitle>
            <UiText c="dimmed">Use visible labels, helpful descriptions, and actionable validation messages.</UiText>
          </div>
          <UiSimpleGrid cols={{ base: 1, sm: 2 }} spacing="md">
            <UiTextInput id="reference-name" label="Name" placeholder="Enter a name" description="Example text input" />
            <UiSelect id="reference-option" label="Option" placeholder="Choose an option" data={['First option', 'Second option']} />
            <UiTextInput id="reference-email" label="Email" type="email" placeholder="you@example.com" error="Enter a valid email address." />
            <UiTextarea id="reference-notes" label="Notes" placeholder="Add a note" autosize minRows={2} />
          </UiSimpleGrid>
          <UiCheckbox label="Example checkbox" />
        </UiStack>
      </section>

      <UiDivider />

      <section aria-labelledby="accordion-heading">
        <UiStack gap="md">
          <UiTitle id="accordion-heading" order={2}>Accordion sections</UiTitle>
          <UiText c="dimmed">Group related settings into sections that can be opened independently.</UiText>
          <UiAccordion id="reference-accordion" defaultValue={['first']}>
            <UiAccordionItem value="first" title="First section">
              <UiSwitch id="reference-switch" label="Example switch" />
            </UiAccordionItem>
            <UiAccordionItem value="second" title="Second section">
              <UiText>Example content that is independent of real data.</UiText>
            </UiAccordionItem>
          </UiAccordion>
        </UiStack>
      </section>

      <UiDivider />

      <section aria-labelledby="chat-heading">
        <UiStack gap="md">
          <UiTitle id="chat-heading" order={2}>Chat messages</UiTitle>
          <UiText c="dimmed">Illustrative messages. Icon-only buttons need an accessible name.</UiText>
          <AssistantMessage id="reference-chat-user" entry={{
            key: 'user', role: 'user', content: 'Example question', state: 'complete', flagged: false,
            createdAt: '2026-12-15T08:00:00Z',
          }} />
          <AssistantMessage id="reference-chat-reply" entry={{
            key: 'reply', role: 'assistant', content: 'Example **formatted** reply\n\n- First\n- Second',
            state: 'incomplete', flagged: false, createdAt: '2026-12-15T08:00:00Z',
          }} />
          <AssistantMessage id="reference-chat-activity" entry={{
            key: 'activity', role: 'assistant', content: '', state: 'streaming', flagged: false,
            createdAt: '2026-12-15T08:00:00Z', activeTool: 'restaurant_info',
          }} />
          <fieldset disabled aria-label="Cart proposal preview">
            <AssistantMessage id="reference-chat-cart" entry={{
              key: 'cart', role: 'assistant', content: 'Press the button to add it.', state: 'complete', flagged: false,
              createdAt: '2026-12-15T08:00:00Z', cartProposals: [{
                restaurant: { restaurantId: 'example', restaurantName: 'Example restaurant', sampleData: true },
                item: { id: 'example', name: 'Example dish', category: 'Mains', description: null,
                  priceMinor: 12000, currency: 'EGP', imageUrl: null },
                quantity: 2,
              }],
            }} />
          </fieldset>
          <AssistantMessage id="reference-chat-flagged" entry={{
            key: 'flagged', role: 'user', content: 'Example blocked message', state: 'complete', flagged: true,
            createdAt: '2026-12-15T08:00:00Z',
          }} />
          <UiActionIcon id="reference-action-icon" type="button" variant="light" size="xl" aria-label="Example icon button">
            <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <path d="M12 5v14M5 12h14" />
            </svg>
          </UiActionIcon>
        </UiStack>
      </section>

      <UiModal opened={opened} onClose={close} title="Example dialog" centered>
        <UiStack>
          <UiText>This dialog is an interactive example. No data is submitted.</UiText>
          <UiGroup justify="flex-end">
            <UiButton type="button" onClick={close}>Close</UiButton>
          </UiGroup>
        </UiStack>
      </UiModal>
    </UiStack>
  )
}
