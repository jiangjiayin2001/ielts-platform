#!/usr/bin/env node
// 整卷模考接口冒烟：学员登录 → 取卷 → 开阅读会话 → 保存答案 → 交卷 → 取成绩。
// 用法：node scripts/dev/smoke-paper.mjs [--base http://127.0.0.1:5173]

const args = process.argv.slice(2);
function arg(name, fallback) {
  const i = args.indexOf(`--${name}`);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
}

const base = arg('base', 'http://127.0.0.1:5173').replace(/\/$/, '');
const email = arg('email', 'ui.check.1225@example.com');
const password = arg('password', 'UiCheck!2026Pass');

async function call(method, path, body, token) {
  const res = await fetch(`${base}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: body === undefined ? undefined : JSON.stringify(body)
  });
  const text = await res.text();
  const json = text ? JSON.parse(text) : null;
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${text}`);
  return json?.data ?? json;
}

async function main() {
  const login = await call('POST', '/api/v1/auth/login', { email, password });
  const token = login.accessToken;
  console.log('学员登录：', login.user?.email);

  const papers = await call('GET', '/api/v1/papers', undefined, token);
  const items = papers.items ?? [];
  console.log('可做试卷数：', items.length);
  const paper = items[0];
  console.log('试卷：', paper.title, '| 题源：', paper.sourceLabel, '| 技能：',
    (paper.skills ?? []).map((s) => `${s.skill}(${s.questionCount}题/${s.partCount}部分/${Math.round((s.durationSeconds ?? 0) / 60)}min)`).join(', '));

  const session = await call('POST', `/api/v1/papers/${paper.id}/sessions`, { skill: 'READING' }, token);
  const sessionId = session.sessionId;
  console.log('会话：', sessionId, '限时秒：', session.timeLimitSeconds);

  const data = await call('GET', `/api/v1/paper-sessions/${sessionId}`, undefined, token);
  const questions = (data.parts ?? []).flatMap((p) => p.questions ?? []);
  console.log('发下来的题数：', questions.length, '分片：', (data.parts ?? []).map((p) => `${p.partLabel}:${p.questions.length}`).join(' '));

  // 前 6 题按标准答案作答（TFNG 部分），用来验证判分链路
  const keys = ['TRUE', 'NOT GIVEN', 'TRUE', 'FALSE', 'FALSE', 'TRUE'];
  const answers = questions.slice(0, 6).map((q, i) => ({ questionNumber: q.number, value: keys[i] }));
  const saved = await call('PUT', `/api/v1/paper-sessions/${sessionId}/answers`, { answers }, token);
  console.log('保存草稿：', JSON.stringify(saved));

  const submitted = await call('POST', `/api/v1/paper-sessions/${sessionId}/submit`, {}, token);
  console.log('交卷返回：', JSON.stringify(submitted).slice(0, 200));

  const result = await call('GET', `/api/v1/paper-sessions/${sessionId}/result`, undefined, token);
  console.log('成绩：总分题数', result.totalQuestions, '可判分', result.gradableCount,
    '正确', result.correctCount, '百分比', result.scorePercent, '预估 Band', result.estimatedBand);
  const first = (result.parts ?? [])[0]?.questions?.[0];
  console.log('首题解析：', JSON.stringify(first));
}

main().catch((err) => {
  console.error(err.message);
  process.exit(1);
});
