#!/usr/bin/env node
// 自编模拟卷 1 种子脚本：通过管理端 API 灌入一整套四技能雅思模拟卷。
// 用法：
//   node scripts/dev/seed-paper.mjs
//   node scripts/dev/seed-paper.mjs --base http://127.0.0.1:5173 --email admin@ielts.local --password 'AdminDemo!2026'
// 说明：题库内容全部为原创文本，标注「自编模拟卷」，不含剑桥真题原文。

import { readFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const dataDir = join(here, 'paper-academic-1');

const args = process.argv.slice(2);
function arg(name, fallback) {
  const i = args.indexOf(`--${name}`);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
}

const base = arg('base', 'http://127.0.0.1:5173').replace(/\/$/, '');
const email = arg('email', 'admin@ielts.local');
const password = arg('password', 'AdminDemo!2026');

const paper = {
  title: '自编模拟卷 1 · 完整一套',
  module: 'ACADEMIC',
  licenseStatus: 'INTERNAL',
  description:
    '听说读写四科完整一套（听力 40 题 / 阅读 40 题 / 写作 2 题 / 口语 9 题），结构与剑桥真题一致，内容为原创。',
  sourceLabel: '自编模拟卷 1（结构等同剑桥真题）'
};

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
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = { raw: text };
  }
  if (!res.ok) {
    throw new Error(`${method} ${path} -> ${res.status}\n${JSON.stringify(json, null, 2)}`);
  }
  return json?.data ?? json;
}

function toQuestion(q) {
  return {
    number: q.number,
    type: q.type,
    content: JSON.stringify(q.content ?? {}),
    answer: JSON.stringify(q.answer ?? {}),
    explanation: q.explanation ? JSON.stringify({ text: q.explanation }) : ''
  };
}

async function main() {
  const login = await call('POST', '/api/v1/auth/login', { email, password });
  const token = login.accessToken;
  console.log('登录成功：', login.user?.email, login.user?.role);

  const skills = ['listening', 'reading', 'writing', 'speaking'];
  const files = {};
  for (const s of skills) {
    files[s] = JSON.parse(await readFile(join(dataDir, `${s}.json`), 'utf8'));
  }

  // 幂等：先清掉同标题的旧卷（无学员会话时才能删），再重新建一整卷
  const existing = await call('GET', '/api/v1/admin/papers?page=1&pageSize=100', undefined, token);
  const list = existing.items ?? [];
  const dupPapers = list.filter((p) => p.title === paper.title);
  for (const p of dupPapers) {
    try {
      await call('DELETE', `/api/v1/admin/papers/${p.id}`, undefined, token);
      console.log('清理旧卷：', p.id);
    } catch (err) {
      console.log('旧卷保留（已有学员作答）：', p.id, err.message.split('\n')[0]);
    }
  }

  const created = await call('POST', '/api/v1/admin/papers', paper, token);
  const paperId = created.paper?.id ?? created.id;
  console.log('创建试卷：', paperId);

  const detail = await call('GET', `/api/v1/admin/papers/${paperId}`, undefined, token);
  const paperDetail = detail.paper ?? detail;
  const existingParts = paperDetail.parts ?? [];

  for (const s of skills) {
    const file = files[s];
    for (const part of file.parts) {
      const dup = existingParts.find((p) => p.skill === file.skill && p.partOrder === part.partOrder);
      if (dup) {
        console.log(`跳过已存在：${file.skill} ${part.partLabel}`);
        continue;
      }
      // MATCHING 的选项池必须逐题携带：把同组第一题的 pool 补到后续题上
      let lastPool = null;
      let lastGroupKey = null;
      for (const q of part.questions) {
        const gk = q.content?.groupKey ?? null;
        if (q.content?.pool) {
          lastPool = q.content.pool;
          lastGroupKey = gk;
        } else if (q.type === 'MATCHING' && lastPool && (!gk || gk === lastGroupKey)) {
          q.content.pool = lastPool;
        }
      }
      const body = {
        skill: file.skill,
        partOrder: part.partOrder,
        partLabel: part.partLabel,
        title: part.title,
        level: part.level ?? file.level ?? 'B2',
        instructions: part.instructions,
        passageText: part.passageText,
        audioUrl: part.audioUrl || null,
        durationSeconds: part.durationSeconds ?? file.durationSeconds ?? null,
        questions: part.questions.map(toQuestion)
      };
      try {
        await call('POST', `/api/v1/admin/papers/${paperId}/parts`, body, token);
        console.log(`已添加：${file.skill} ${part.partLabel}（${part.questions.length} 题）`);
      } catch (err) {
        console.error(`添加失败：${file.skill} ${part.partLabel}`);
        throw err;
      }
    }
  }

  const finalDetail = await call('GET', `/api/v1/admin/papers/${paperId}`, undefined, token);
  const finalPaper = finalDetail.paper ?? finalDetail;
  console.log('\n完成。试卷 ID：', paperId);
  console.log('总分片：', (finalPaper.parts ?? []).length, '总题数：', finalPaper.questionCount);
  console.log('学员端预览：', `${base}/app/practice`);
}

main().catch((err) => {
  console.error(err.message);
  process.exit(1);
});
