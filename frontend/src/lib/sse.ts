import type { ResearchEvent, SSEEvent } from '../types';
import { getBase, authHeaders, getNvidiaApiKey } from './api';
import { isAndroidNative } from './android-native';
import { timeZoneHeaders } from './timezone';

export interface ChatRequest {
  model: string;
  conversation_id?: string;
  messages: Array<{ role: string; content: string; images?: string[] }>;
  stream: true;
  temperature?: number;
  max_tokens?: number;
  memory_context?: boolean;
}

export async function* streamChat(
  request: ChatRequest,
  signal?: AbortSignal,
): AsyncGenerator<SSEEvent> {
  const useNvidia = isAndroidNative() && request.model === 'nvidia/nemotron-3.5-lightning-30b-a3b';
  let response: Response;
  if (useNvidia) {
    const apiKey = await getNvidiaApiKey();
    if (!apiKey) throw new Error('Add your NVIDIA API key in JARVIS Settings → API Keys → NVIDIA Nemotron.');
    if (request.messages.some((message) => message.images?.length)) {
      throw new Error('NVIDIA Nemotron text chat does not accept image attachments in this JARVIS integration yet.');
    }
    response = await fetch('https://integrate.api.nvidia.com/v1/chat/completions', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${apiKey}`,
        Accept: 'text/event-stream',
      },
      body: JSON.stringify({
        model: request.model,
        messages: request.messages,
        stream: true,
        temperature: request.temperature ?? 1,
        top_p: 0.95,
        max_tokens: Math.min(request.max_tokens ?? 4096, 16384),
        chat_template_kwargs: { enable_thinking: true },
        reasoning_budget: Math.min(request.max_tokens ?? 4096, 16384),
      }),
      signal,
    });
  } else {
    const base = getBase();
    response = await fetch(`${base}/v1/chat/completions`, {
      method: 'POST',
      headers: authHeaders({ 'Content-Type': 'application/json', ...timeZoneHeaders() }),
      body: JSON.stringify(request),
      signal,
    });
  }

  if (!response.ok) {
    const detail = await response.text().catch(() => '');
    throw new Error(`Chat request failed: ${response.status}${detail ? ` · ${detail.slice(0, 400)}` : ''}`);
  }
  if (!response.body) throw new Error('The AI provider returned an empty response stream.');

  const reader = response.body!.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;

      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split('\n');
      buffer = lines.pop() || '';

      let currentEvent: string | undefined;

      for (const line of lines) {
        if (line.startsWith('event: ')) {
          currentEvent = line.slice(7).trim();
        } else if (line.startsWith('data: ')) {
          const data = line.slice(6);
          if (data === '[DONE]') return;
          yield { event: currentEvent, data };
          currentEvent = undefined;
        } else if (line.trim() === '') {
          currentEvent = undefined;
        }
      }
    }
  } finally {
    reader.releaseLock();
  }
}

export async function* streamResearch(
  query: string,
  model?: string,
  signal?: AbortSignal,
): AsyncGenerator<ResearchEvent> {
  // /api/research is mounted at the server root — strip any trailing /v1
  // from the base so configurations like "http://host:8000/v1" still resolve.
  const base = getBase().replace(/\/v1\/?$/, '');
  const response = await fetch(`${base}/api/research`, {
    method: 'POST',
    headers: authHeaders({ 'Content-Type': 'application/json' }),
    body: JSON.stringify({ query, ...(model ? { model } : {}) }),
    signal,
  });

  if (!response.ok) {
    throw new Error(`Research request failed: ${response.status}`);
  }

  const reader = response.body!.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;

      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split('\n');
      buffer = lines.pop() || '';

      for (const line of lines) {
        if (!line.startsWith('data: ')) continue;
        const data = line.slice(6);
        if (data === '[DONE]') return;
        try {
          const parsed = JSON.parse(data) as ResearchEvent;
          yield parsed;
          if (parsed.type === 'done') return;
        } catch {
          // skip malformed chunks
        }
      }
    }
  } finally {
    reader.releaseLock();
  }
}
