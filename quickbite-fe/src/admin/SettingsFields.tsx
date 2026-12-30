import { UiNumberInput, UiPasswordInput, UiNativeSelect, UiSwitch, UiTagsInput, UiTextarea, UiTextInput } from '../components/form-controls'
import { UiButton, UiCard, UiGroup, UiStack, UiText, UiTitle } from '../components/ui'
import { isRecord } from './adminApi'
import type { Field } from './assistantSections'

export type Json = Record<string, unknown>

const asText = (value: unknown) => typeof value === 'string' ? value : ''
const asList = (value: unknown): string[] => Array.isArray(value) ? value.filter(item => typeof item === 'string') : []
const asRecords = (value: unknown): Json[] => Array.isArray(value) ? value.filter(isRecord) : []

export function SettingsField({ id, field, value, onChange }: {
  id: string; field: Field; value: unknown; onChange: (value: unknown) => void
}) {
  switch (field.kind) {
    case 'text':
      return <UiTextInput id={id} label={field.label} description={field.description} value={asText(value)}
        onChange={event => onChange(event.currentTarget.value)} />
    case 'password':
      return <UiPasswordInput id={id} label={field.label} description={field.description} value={asText(value)}
        autoComplete="off" onChange={event => onChange(event.currentTarget.value)} />
    case 'textarea':
      return <UiTextarea id={id} label={field.label} description={field.description} value={asText(value)}
        autosize minRows={3} onChange={event => onChange(event.currentTarget.value)} />
    case 'number':
      return <UiNumberInput id={id} label={field.label} description={field.description} min={field.min} max={field.max}
        allowDecimal={field.key === 'temperature'} value={typeof value === 'number' ? value : ''}
        onChange={next => onChange(typeof next === 'number' ? next : field.nullable ? null : 0)} />
    case 'boolean':
      return <UiSwitch id={id} label={field.label} description={field.description} checked={value === true}
        onChange={event => onChange(event.currentTarget.checked)} />
    case 'select':
      return <UiNativeSelect id={id} label={field.label} description={field.description} data={field.options}
        value={asText(value)} onChange={event => onChange(event.currentTarget.value)} />
    case 'list':
      return <UiTagsInput id={id} label={field.label} description={field.description ?? 'Press Enter to add an entry.'}
        value={asList(value)} onChange={onChange} />
    case 'mcp':
      return <ListEditor id={id} label={field.label} noun="MCP server" items={asRecords(value)} onChange={onChange}
        blank={{ name: '', transport: 'STDIO', command: '', url: '', enabled: true, env: {} }}
        render={(itemId, item, update) => <McpServer id={itemId} item={item} update={update} />} />
    case 'skills':
      return <ListEditor id={id} label={field.label} noun="skill" items={asRecords(value)} onChange={onChange}
        blank={{ name: '', description: '', instructions: '', triggers: [], enabled: true }}
        render={(itemId, item, update) => <Skill id={itemId} item={item} update={update} />} />
  }
}

function ListEditor({ id, label, noun, items, blank, onChange, render }: {
  id: string; label: string; noun: string; items: Json[]; blank: Json; onChange: (items: Json[]) => void
  render: (id: string, item: Json, update: (patch: Json) => void) => React.ReactNode
}) {
  return <UiStack id={id} gap="sm" role="group" aria-label={label}>
    <UiTitle order={4}>{label}</UiTitle>
    {items.length === 0 && <UiText size="sm">No {noun}s configured.</UiText>}
    {items.map((item, index) => <UiCard key={index} withBorder padding="sm">
      <UiStack gap="sm">
        {render(`${id}-${index}`, item, patch => onChange(items.map((entry, at) => at === index ? { ...entry, ...patch } : entry)))}
        <UiGroup>
          <UiButton id={`${id}-${index}-remove`} type="button" variant="light" color="red"
            onClick={() => onChange(items.filter((_, at) => at !== index))}>Remove {noun} {index + 1}</UiButton>
        </UiGroup>
      </UiStack>
    </UiCard>)}
    <UiGroup>
      <UiButton id={`${id}-add`} type="button" variant="light" onClick={() => onChange([...items, structuredClone(blank)])}>
        Add {noun}
      </UiButton>
    </UiGroup>
  </UiStack>
}

function McpServer({ id, item, update }: { id: string; item: Json; update: (patch: Json) => void }) {
  const env = isRecord(item.env) ? Object.entries(item.env).map(([key, value]) => `${key}=${String(value)}`).join('\n') : ''
  const http = item.transport === 'HTTP'
  return <UiStack gap="sm">
    <UiTextInput id={`${id}-name`} label="Name" value={asText(item.name)} onChange={event => update({ name: event.currentTarget.value })} />
    <UiNativeSelect id={`${id}-transport`} label="Transport" data={[{ value: 'STDIO', label: 'Standard I/O' }, { value: 'HTTP', label: 'Streamable HTTP' }]}
      value={asText(item.transport)} onChange={event => update({ transport: event.currentTarget.value })} />
    {http ? <UiTextInput id={`${id}-url`} label="URL" value={asText(item.url)} onChange={event => update({ url: event.currentTarget.value })} />
      : <UiTextInput id={`${id}-command`} label="Command" value={asText(item.command)} onChange={event => update({ command: event.currentTarget.value })} />}
    <UiTextarea id={`${id}-env`} label={http ? 'Headers' : 'Environment variables'} value={env} autosize minRows={2}
      description="One NAME=value per line. Use ${VAR} to read a server environment variable instead of storing a secret."
      onChange={event => update({ env: Object.fromEntries(event.currentTarget.value.split('\n').map(line => line.trim()).filter(Boolean)
        .map(line => { const at = line.indexOf('='); return at < 0 ? [line, ''] : [line.slice(0, at), line.slice(at + 1)] })) })} />
    <UiSwitch id={`${id}-enabled`} label="Enabled" checked={item.enabled !== false} onChange={event => update({ enabled: event.currentTarget.checked })} />
  </UiStack>
}

function Skill({ id, item, update }: { id: string; item: Json; update: (patch: Json) => void }) {
  return <UiStack gap="sm">
    <UiTextInput id={`${id}-name`} label="Name" value={asText(item.name)} required onChange={event => update({ name: event.currentTarget.value })} />
    <UiTextInput id={`${id}-description`} label="Description" value={asText(item.description)} onChange={event => update({ description: event.currentTarget.value })} />
    <UiTextarea id={`${id}-instructions`} label="Instructions" value={asText(item.instructions)} autosize minRows={2}
      onChange={event => update({ instructions: event.currentTarget.value })} />
    <UiTagsInput id={`${id}-triggers`} label="Trigger words" description="Press Enter to add a word." value={asList(item.triggers)}
      onChange={triggers => update({ triggers })} />
    <UiSwitch id={`${id}-enabled`} label="Enabled" checked={item.enabled !== false} onChange={event => update({ enabled: event.currentTarget.checked })} />
  </UiStack>
}
