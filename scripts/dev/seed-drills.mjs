// Seed standalone drill question-sets (题型精练) through the admin API.
// Usage: node scripts/dev/seed-drills.mjs
// Requires the stack on http://127.0.0.1:5173 and admin credentials below.
import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const base = process.env.APP_BASE_URL ?? 'http://127.0.0.1:5173';
const adminEmail = process.env.ADMIN_EMAIL ?? 'admin@ielts.local';
const adminPassword = process.env.ADMIN_PASSWORD ?? 'AdminDemo!2026';

const here = dirname(fileURLToPath(import.meta.url));

async function login() {
  const res = await fetch(`${base}/api/v1/auth/login`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ email: adminEmail, password: adminPassword }),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`login failed: ${res.status} ${JSON.stringify(body)}`);
  const token = body?.data?.accessToken ?? body?.accessToken;
  if (!token) throw new Error('login response has no access token');
  return token;
}

async function api(token, path, method, payload) {
  const res = await fetch(`${base}${path}`, {
    method,
    headers: {
      authorization: `Bearer ${token}`,
      ...(payload ? { 'content-type': 'application/json' } : {}),
    },
    body: payload ? JSON.stringify(payload) : undefined,
  });
  const text = await res.text();
  const body = text ? JSON.parse(text) : null;
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${text.slice(0, 400)}`);
  return body?.data ?? body;
}

function wrap(questions) {
  return questions.map((q, index) => ({
    type: q.type,
    content: JSON.stringify(q.content),
    answer: JSON.stringify(q.answer),
    explanation: JSON.stringify({ text: q.explanation }),
    // keep numbering stable inside the set; the API assigns order itself
    _index: index,
  }));
}

async function seedSet(token, spec) {
  const created = await api(token, '/api/v1/admin/practice/question-sets', 'POST', {
    title: spec.title,
    skill: spec.skill,
    level: spec.level ?? 'B2',
    licenseStatus: 'INTERNAL',
    ...(spec.audioUrl ? { audioUrl: spec.audioUrl } : {}),
  });
  const setId = created.questionSet?.id ?? created.id;
  if (!setId) throw new Error(`create response has no question set id: ${JSON.stringify(created)}`);
  for (const q of wrap(spec.questions)) {
    await api(token, `/api/v1/admin/practice/question-sets/${setId}/questions`, 'POST', {
      type: q.type,
      content: q.content,
      answer: q.answer,
      explanation: q.explanation,
    });
  }
  await api(token, `/api/v1/admin/question-sets/${setId}`, 'PATCH', {
    scene: spec.scene ?? null,
    difficulty: spec.difficulty ?? 'MEDIUM',
    published: true,
    sortOrder: spec.sortOrder ?? 0,
  });
  return setId;
}

async function main() {
  const token = await login();
  const specs = JSON.parse(readFileSync(join(here, 'drills', 'drills.json'), 'utf8'));
  const ids = [];
  for (const spec of specs) {
    const id = await seedSet(token, spec);
    ids.push({ title: spec.title, id });
    console.log('seeded', spec.skill, spec.title, id);
  }
  console.log('done', ids.length, 'sets');
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
