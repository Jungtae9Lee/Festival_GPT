// OpenAI 호출을 감싸는 서버 함수. 브라우저에는 키가 가지 않는다.
// Vercel 함수(api/*.ts)와 Vite 개발 서버 미들웨어(vite.config.ts)가 같은 코드를 쓴다.

const OPENAI = 'https://api.openai.com/v1';

function env(name: string): string | undefined {
  const v = process.env[name];
  return v && v.trim() ? v.trim() : undefined;
}

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  });
}

function needKey(): Response | null {
  return env('OPENAI_API_KEY') ? null : json({ error: 'no_key' }, 503);
}

export function handleHealth(): Response {
  return json({ ai: Boolean(env('OPENAI_API_KEY')) });
}

export async function handleTranscribe(req: Request): Promise<Response> {
  const missing = needKey();
  if (missing) return missing;
  const form = await req.formData();
  const file = form.get('audio');
  if (!(file instanceof Blob)) return json({ error: 'no_audio' }, 400);

  const out = new FormData();
  const name = (file as File).name || 'voice.webm';
  out.append('file', file, name);
  out.append('model', env('OPENAI_TRANSCRIBE_MODEL') ?? 'gpt-4o-transcribe');
  out.append('language', 'ko');
  out.append('response_format', 'json');

  const res = await fetch(`${OPENAI}/audio/transcriptions`, {
    method: 'POST',
    headers: { authorization: `Bearer ${env('OPENAI_API_KEY')}` },
    body: out,
  });
  if (!res.ok) return json({ error: 'openai', status: res.status, detail: await res.text() }, 502);
  const data = (await res.json()) as { text?: string };
  return json({ text: data.text ?? '' });
}

const DIARY_SYSTEM = `너는 사용자가 말로 남긴 하루 이야기를 짧은 한국어 일기로 다듬는다.
규칙:
- 원문에 있는 사실과 감정만 쓴다. 없는 사건·감정·인물을 지어내지 않는다.
- 문체는 {tone}. 1인칭 "나"는 거의 쓰지 않는다.
- 다음 표현 금지: "소중한 하루", "행복한 시간이었다", "~하는 하루였다"로 끝맺기, "뜻깊은", "잊지 못할".
- 상투적인 마무리 문장을 붙이지 않는다. 구체적인 장면 하나로 끝낸다.
- 분량: {length}.
- overlay는 사진 위에 올릴 한두 문장. 공백 포함 32자 안팎, 최대 40자. 본문에서 가장 구체적인 장면을 고른다. 줄바꿈이 필요하면 \\n 하나.
- title은 10자 이내 명사구.
- people은 원문에 나온 사람 호칭(예: "아들", "팀장님"), mood는 원문에서 드러난 기분 한 단어(없으면 빈 문자열).
JSON으로만 답한다: {"title":"","body":"","overlay":"","people":[],"mood":""}`;

const LENGTH_TEXT: Record<string, string> = {
  short: '2~3문장',
  normal: '3~5문장',
  long: '5~8문장. 원문에 있는 내용 안에서만 조금 더 자세히',
};

export async function handleDiary(req: Request): Promise<Response> {
  const missing = needKey();
  if (missing) return missing;
  const { transcript, tone = 'haeta', length = 'normal' } = (await req.json()) as {
    transcript: string;
    tone?: 'haeta' | 'haeyo';
    length?: 'short' | 'normal' | 'long';
  };
  if (!transcript?.trim()) return json({ error: 'empty' }, 400);

  const system = DIARY_SYSTEM.replace('{tone}', tone === 'haeyo' ? '"~했어요" 해요체' : '"~했다" 평서체')
    .replace('{length}', LENGTH_TEXT[length] ?? LENGTH_TEXT.normal);

  const res = await fetch(`${OPENAI}/chat/completions`, {
    method: 'POST',
    headers: { authorization: `Bearer ${env('OPENAI_API_KEY')}`, 'content-type': 'application/json' },
    body: JSON.stringify({
      model: env('OPENAI_TEXT_MODEL') ?? 'gpt-4o-mini',
      temperature: 0.5,
      response_format: { type: 'json_object' },
      messages: [
        { role: 'system', content: system },
        { role: 'user', content: `말한 내용:\n${transcript.slice(0, 4000)}` },
      ],
    }),
  });
  if (!res.ok) return json({ error: 'openai', status: res.status, detail: await res.text() }, 502);
  const data = (await res.json()) as { choices: { message: { content: string } }[] };
  try {
    return json(JSON.parse(data.choices[0].message.content));
  } catch {
    return json({ error: 'bad_json' }, 502);
  }
}

const PICK_SYSTEM = `사용자가 오늘 찍은 사진 몇 장과 오늘 일기를 준다. 일기 내용에 가장 잘 맞는 사진 한 장을 고른다.
기준: 일기에 나온 사람·장소·사물이 보이는 사진 > 오늘 분위기와 맞는 사진 > 초점이 맞고 밝은 사진.
JSON으로만 답한다:
{"index":0,"reason":"사진 N장 중 ~한 사진을 골랐어요 (30자 이내, 해요체, 구체적으로)","focus":{"x":0.5,"y":0.4},"captions":["사진별 한 줄 설명"]}
focus는 고른 사진에서 주된 피사체 중심 위치(0~1, 왼쪽 위가 0,0).`;

export async function handlePickPhoto(req: Request): Promise<Response> {
  const missing = needKey();
  if (missing) return missing;
  const { diary, photos } = (await req.json()) as { diary: string; photos: string[] };
  if (!Array.isArray(photos) || photos.length === 0) return json({ error: 'no_photos' }, 400);

  const content: unknown[] = [{ type: 'text', text: `오늘 일기:\n${(diary ?? '').slice(0, 1500)}\n\n사진 ${photos.length}장 (순서대로 index 0부터):` }];
  for (const url of photos.slice(0, 8)) {
    content.push({ type: 'image_url', image_url: { url, detail: 'low' } });
  }

  const res = await fetch(`${OPENAI}/chat/completions`, {
    method: 'POST',
    headers: { authorization: `Bearer ${env('OPENAI_API_KEY')}`, 'content-type': 'application/json' },
    body: JSON.stringify({
      model: env('OPENAI_VISION_MODEL') ?? 'gpt-4o-mini',
      temperature: 0.2,
      response_format: { type: 'json_object' },
      messages: [
        { role: 'system', content: PICK_SYSTEM },
        { role: 'user', content },
      ],
    }),
  });
  if (!res.ok) return json({ error: 'openai', status: res.status, detail: await res.text() }, 502);
  const data = (await res.json()) as { choices: { message: { content: string } }[] };
  try {
    return json(JSON.parse(data.choices[0].message.content));
  } catch {
    return json({ error: 'bad_json' }, 502);
  }
}

export const routes: Record<string, (req: Request) => Response | Promise<Response>> = {
  '/api/health': () => handleHealth(),
  '/api/transcribe': handleTranscribe,
  '/api/diary': handleDiary,
  '/api/pick-photo': handlePickPhoto,
};
