export type Option = { value: string; label: string }

export type Field =
  | { kind: 'text' | 'password' | 'textarea'; key: string; label: string; description?: string }
  | { kind: 'number'; key: string; label: string; description?: string; min?: number; max?: number; nullable?: boolean }
  | { kind: 'boolean'; key: string; label: string; description?: string }
  | { kind: 'select'; key: string; label: string; description?: string; options: Option[] }
  | { kind: 'list'; key: string; label: string; description?: string }
  | { kind: 'mcp'; key: string; label: string }
  | { kind: 'skills'; key: string; label: string }

export type Section = { key: string; title: string; summary: string; fields: Field[] }

export const sections: Section[] = [
  { key: 'model', title: 'Model', summary: 'Provider, endpoint and sampling', fields: [
    { kind: 'select', key: 'provider', label: 'Provider', options: [
      { value: 'ollama', label: 'Ollama' }, { value: 'openai', label: 'OpenAI-compatible' },
      { value: 'anthropic', label: 'Anthropic' }] },
    { kind: 'text', key: 'baseUrl', label: 'Base URL', description: 'Blank uses the provider default.' },
    { kind: 'password', key: 'apiKey', label: 'API key',
      description: 'Stored in the database. Leave blank to use the server environment variable for the provider.' },
    { kind: 'text', key: 'model', label: 'Model name' },
    { kind: 'number', key: 'requestTimeoutSeconds', label: 'Request timeout (seconds)', min: 1, max: 3600 },
    { kind: 'boolean', key: 'streaming', label: 'Streaming replies' },
    { kind: 'number', key: 'maxOutputTokens', label: 'Maximum output tokens', min: 1 },
    { kind: 'number', key: 'contextWindowTokens', label: 'Context window tokens', min: 0,
      description: '0 disables prompt-wide budgeting.' },
    { kind: 'number', key: 'temperature', label: 'Temperature', min: 0, nullable: true,
      description: 'Blank keeps the provider default. Anthropic accepts 0-1, OpenAI 0-2.' },
    { kind: 'number', key: 'seed', label: 'Seed', nullable: true, description: 'Blank for none. Anthropic ignores seeds.' },
  ] },
  { key: 'systemPrompt', title: 'System prompt', summary: 'Instructions sent with every conversation', fields: [
    { kind: 'textarea', key: 'template', label: 'Template',
      description: 'Placeholders: {{date}}, {{time}} and {{model}}.' },
  ] },
  { key: 'context', title: 'Context', summary: 'History and pinned context', fields: [
    { kind: 'number', key: 'maxHistoryMessages', label: 'Maximum history messages', min: 1, max: 200 },
    { kind: 'textarea', key: 'pinnedContext', label: 'Pinned context', description: 'Appended to every system prompt.' },
    { kind: 'list', key: 'disabledContributors', label: 'Disabled context contributors' },
    { kind: 'number', key: 'maxAttachments', label: 'Maximum attachments', min: 0 },
    { kind: 'number', key: 'maxAttachmentMb', label: 'Maximum attachment size (MB)', min: 0 },
    { kind: 'number', key: 'maxAttachmentTextChars', label: 'Maximum attachment text characters', min: 0 },
  ] },
  { key: 'tools', title: 'Tools and MCP', summary: 'Tool usage and MCP servers', fields: [
    { kind: 'boolean', key: 'toolsEnabled', label: 'Tools enabled',
      description: 'Lets the assistant calculate and look up the time, restaurants, delivery and the signed-in customer\'s orders, and offer to add dishes to the cart.' },
    { kind: 'list', key: 'disabledTools', label: 'Disabled tools',
      description: 'Tools: calculate, current_time, my_orders, restaurant_info, delivery_options, add_to_cart.' },
    { kind: 'mcp', key: 'mcpServers', label: 'MCP servers' },
    { kind: 'number', key: 'maxToolOutputChars', label: 'Maximum tool output characters', min: 100, max: 100000 },
    { kind: 'number', key: 'mcpConnectTimeoutSeconds', label: 'MCP connect timeout (seconds)', min: 1 },
    { kind: 'number', key: 'mcpToolTimeoutSeconds', label: 'MCP tool timeout (seconds)', min: 1 },
  ] },
  { key: 'agentLoop', title: 'Agent loop', summary: 'Limits for each assistant run', fields: [
    { kind: 'number', key: 'maxIterations', label: 'Maximum iterations', min: 1, max: 25,
      description: 'Requests to the model for one reply. The last one must answer, so 1 means tools are never used.' },
    { kind: 'number', key: 'maxToolCalls', label: 'Maximum tool calls', min: 0, max: 50 },
    { kind: 'number', key: 'maxDurationSeconds', label: 'Maximum duration (seconds)', min: 1, max: 900,
      description: 'After this, the assistant must answer without using more tools.' },
    { kind: 'number', key: 'maxIdenticalToolCalls', label: 'Maximum identical tool calls', min: 1, max: 5 },
    { kind: 'number', key: 'maxConsecutiveErrors', label: 'Maximum consecutive errors', min: 1, max: 5 },
  ] },
  { key: 'guardrails', title: 'Guardrails', summary: 'Input limits and blocked terms', fields: [
    { kind: 'boolean', key: 'enabled', label: 'Guardrails enabled' },
    { kind: 'list', key: 'disabledGuardrails', label: 'Disabled guardrails' },
    { kind: 'number', key: 'maxInputChars', label: 'Maximum input characters', min: 1 },
    { kind: 'list', key: 'blockedTerms', label: 'Blocked terms', description: 'Messages containing these are rejected.' },
  ] },
  { key: 'approval', title: 'Human approval', summary: 'When tools need approval', fields: [
    { kind: 'select', key: 'policy', label: 'Approval policy',
      description: 'Approval prompts are not available yet, so tools that need approval are withheld. All current tools only read data and are not sensitive.', options: [
      { value: 'NEVER', label: 'Never ask (fully autonomous)' },
      { value: 'RISKY_TOOLS', label: 'Ask for sensitive or dangerous tools' },
      { value: 'ALL_TOOLS', label: 'Ask before every tool call' }] },
    { kind: 'list', key: 'alwaysAllowedTools', label: 'Always allowed tools',
      description: 'Never need approval. With "Ask before every tool call", only these tools can be used.' },
    { kind: 'number', key: 'timeoutSeconds', label: 'Approval timeout (seconds)', min: 1 },
  ] },
  { key: 'reply', title: 'Replies', summary: 'How answers are presented', fields: [
    { kind: 'select', key: 'mode', label: 'Reply mode', options: [
      { value: 'TEXT', label: 'Plain text' }, { value: 'AGENTIC_UI', label: 'Agentic UI' }] },
    { kind: 'boolean', key: 'showToolTrace', label: 'Show tool trace',
      description: 'Shows customers what the assistant is looking up.' },
    { kind: 'boolean', key: 'showThinking', label: 'Show thinking' },
    { kind: 'boolean', key: 'renderMarkdown', label: 'Render Markdown' },
    { kind: 'number', key: 'maxBulletPoints', label: 'Maximum bullet points', min: 0, description: '0 disables the limit.' },
    { kind: 'text', key: 'allowedReplies', label: 'Allowed replies' },
    { kind: 'number', key: 'maxRepairAttempts', label: 'Maximum repair attempts', min: 0 },
  ] },
  { key: 'speech', title: 'Speech', summary: 'Dictation and audio', fields: [
    { kind: 'boolean', key: 'dictationEnabled', label: 'Dictation enabled' },
    { kind: 'boolean', key: 'sendAfterDictation', label: 'Send after dictation' },
    { kind: 'boolean', key: 'transcribeAudioAttachments', label: 'Transcribe audio attachments' },
    { kind: 'text', key: 'language', label: 'Language', description: 'Use auto to detect the language.' },
    { kind: 'number', key: 'maxRecordingSeconds', label: 'Maximum recording (seconds)', min: 1 },
  ] },
  { key: 'memory', title: 'Memory', summary: 'Remembered facts', fields: [
    { kind: 'select', key: 'backend', label: 'Backend', options: [
      { value: 'MARKDOWN', label: 'Markdown files' }, { value: 'MAPDB', label: 'MapDB' }] },
    { kind: 'boolean', key: 'directRememberRequests', label: 'Handle "Remember that..." directly' },
    { kind: 'number', key: 'maxContextMemories', label: 'Maximum memories in context', min: 0 },
    { kind: 'number', key: 'maxRecallResults', label: 'Maximum recall results', min: 1 },
    { kind: 'number', key: 'duplicateThresholdPercent', label: 'Duplicate threshold (%)', min: 0, max: 100 },
  ] },
  { key: 'rag', title: 'Retrieval (RAG)', summary: 'Document search and embeddings', fields: [
    { kind: 'boolean', key: 'autoContext', label: 'Add relevant passages automatically' },
    { kind: 'select', key: 'embedder', label: 'Embedder', options: [
      { value: 'OLLAMA', label: 'Ollama' }, { value: 'OPENAI', label: 'OpenAI-compatible' },
      { value: 'BUILT_IN', label: 'Built-in keyword vectors' }] },
    { kind: 'text', key: 'embeddingModel', label: 'Embedding model' },
    { kind: 'text', key: 'embeddingBaseUrl', label: 'Embedding base URL' },
    { kind: 'password', key: 'embeddingApiKey', label: 'Embedding API key' },
    { kind: 'number', key: 'chunkSize', label: 'Chunk size (characters)', min: 1 },
    { kind: 'number', key: 'chunkOverlap', label: 'Chunk overlap (characters)', min: 0 },
    { kind: 'number', key: 'contextResults', label: 'Passages per message', min: 0 },
    { kind: 'number', key: 'maxSearchResults', label: 'Maximum search results', min: 1 },
    { kind: 'number', key: 'minScorePercent', label: 'Minimum score (%)', min: 0, max: 100 },
    { kind: 'number', key: 'maxContextChars', label: 'Maximum context characters', min: 0 },
    { kind: 'number', key: 'maxFileMb', label: 'Maximum file size (MB)', min: 1 },
  ] },
  { key: 'skills', title: 'Skills', summary: 'Instructions added when a trigger word appears', fields: [
    { kind: 'skills', key: '', label: 'Skills' },
  ] },
]
