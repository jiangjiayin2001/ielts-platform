// 从 ECDICT (MIT) 的 ecdict.csv 中抽取词书数据，生成 MySQL LOAD DATA 用的 TSV。
// 用法: node extract.mjs <ecdict.csv> <outDir>
import fs from 'node:fs';
import path from 'node:path';

const [csvPath, outDir] = process.argv.slice(2);
if (!csvPath || !outDir) {
  console.error('usage: node extract.mjs <ecdict.csv> <outDir>');
  process.exit(1);
}
fs.mkdirSync(outDir, { recursive: true });

const BOOKS = [
  { slug: 'ielts-ecdict', tag: 'ielts', seq: 210 },
  { slug: 'toefl-ecdict', tag: 'toefl', seq: 220 },
  { slug: 'cet4-ecdict', tag: 'cet4', seq: 230 },
  { slug: 'cet6-ecdict', tag: 'cet6', seq: 240 },
  { slug: 'ky-ecdict', tag: 'ky', seq: 250 },
  { slug: 'gre-ecdict', tag: 'gre', seq: 260 },
];
const TAG_TO_SLUG = new Map(BOOKS.map((b) => [b.tag, b.slug]));
const seqCounter = new Map(BOOKS.map((b) => [b.slug, 0]));

const clean = (s) =>
  (s ?? '')
    .replace(/\\n/g, '；')
    .replace(/[\t\r\n]+/g, ' ')
    .replace(/\s{2,}/g, ' ')
    .trim();
const cut = (s, n) => (s.length > n ? s.slice(0, n) : s);

function cefrOf(bnc, frq) {
  const a = bnc > 0 ? bnc : 1e9;
  const b = frq > 0 ? frq : 1e9;
  const r = Math.min(a, b);
  if (r <= 2000) return 'A1';
  if (r <= 4000) return 'A2';
  if (r <= 8000) return 'B1';
  if (r <= 15000) return 'B2';
  if (r <= 25000) return 'C1';
  return 'C2';
}

function posOf(raw) {
  const parts = clean(raw)
    .split('/')
    .map((p) => p.split(':')[0].trim())
    .filter(Boolean)
    .slice(0, 3);
  if (parts.length === 0) return '';
  return parts.map((p) => `${p}.`).join('/');
}

// 极简流式 CSV 解析（支持引号内逗号/换行、"" 转义）
function* records(text) {
  let field = '';
  let row = [];
  let inQuotes = false;
  for (let i = 0; i < text.length; i += 1) {
    const ch = text[i];
    if (inQuotes) {
      if (ch === '"') {
        if (text[i + 1] === '"') {
          field += '"';
          i += 1;
        } else inQuotes = false;
      } else field += ch;
    } else if (ch === '"') inQuotes = true;
    else if (ch === ',') {
      row.push(field);
      field = '';
    } else if (ch === '\n') {
      row.push(field);
      yield row;
      row = [];
      field = '';
    } else if (ch !== '\r') field += ch;
  }
  if (field.length > 0 || row.length > 0) {
    row.push(field);
    yield row;
  }
}

const text = fs.readFileSync(csvPath, 'utf8');
const it = records(text);
const header = it.next().value.map((h) => h.trim());
const idx = (name) => header.indexOf(name);
const I = {
  word: idx('word'),
  phonetic: idx('phonetic'),
  definition: idx('definition'),
  translation: idx('translation'),
  pos: idx('pos'),
  tag: idx('tag'),
  bnc: idx('bnc'),
  frq: idx('frq'),
};

const words = [];
const books = [];
const seen = new Set();
let scanned = 0;

for (const row of it) {
  scanned += 1;
  const tags = (row[I.tag] ?? '').split(/\s+/).filter(Boolean);
  if (tags.length === 0) continue;
  const rawWord = clean(row[I.word]);
  const word = rawWord.toLowerCase();
  if (!/^[a-z][a-z'’\-\s]{1,38}$/.test(word)) continue;
  if (word.split(/\s+/).length > 2) continue;
  const meaningCn = cut(clean(row[I.translation]), 240);
  if (!meaningCn) continue;
  const cefr = cefrOf(Number(row[I.bnc]) || 0, Number(row[I.frq]) || 0);
  const entry = {
    word,
    phonetic: cut(clean(row[I.phonetic]).replace(/^\/|\/$/g, ''), 100),
    pos: cut(posOf(row[I.pos]), 30),
    meaningCn,
    meaningEn: cut(clean(row[I.definition]), 240),
    cefr,
  };
  const key = word;
  if (!seen.has(key)) {
    seen.add(key);
    words.push(entry);
  }
  for (const t of tags) {
    const slug = TAG_TO_SLUG.get(t);
    if (!slug) continue;
    const seq = (seqCounter.get(slug) ?? 0) + 1;
    seqCounter.set(slug, seq);
    books.push({ slug, word, seq });
  }
}

const tsv = (rows) => rows.map((r) => r.join('\t')).join('\n') + '\n';
const wordsTsv = tsv(
  words.map((w) => [
    w.word,
    w.phonetic ? `/${w.phonetic}/` : '',
    w.pos,
    w.meaningCn,
    w.meaningEn,
    w.cefr,
    w.cefr,
  ]),
);
const booksTsv = tsv(books.map((b) => [b.slug, b.word, String(b.seq)]));

fs.writeFileSync(path.join(outDir, 'words.tsv'), wordsTsv, 'utf8');
fs.writeFileSync(path.join(outDir, 'book_words.tsv'), booksTsv, 'utf8');
console.log(
  JSON.stringify(
    {
      scanned,
      words: words.length,
      bookWords: books.length,
      perBook: Object.fromEntries(seqCounter),
    },
    null,
    2,
  ),
);
