#!/usr/bin/env node
// 把 TTS 生成的 44.1kHz 立体声 WAV 压成 22.05kHz 单声道 16bit，体积约降到 1/4。
// 用法：node scripts/dev/slim-wav.mjs apps/web/public/audio/listening-paper1-part1.wav [...]
import { readFileSync, writeFileSync, renameSync } from 'node:fs';

function parseWav(buf) {
  if (buf.toString('ascii', 0, 4) !== 'RIFF' || buf.toString('ascii', 8, 12) !== 'WAVE') {
    throw new Error('not a wav file');
  }
  let off = 12;
  let fmt = null;
  let data = null;
  while (off + 8 <= buf.length) {
    const id = buf.toString('ascii', off, off + 4);
    const size = buf.readUInt32LE(off + 4);
    const body = off + 8;
    if (id === 'fmt ') {
      fmt = {
        audioFormat: buf.readUInt16LE(body),
        channels: buf.readUInt16LE(body + 2),
        sampleRate: buf.readUInt32LE(body + 4),
        bits: buf.readUInt16LE(body + 14)
      };
    } else if (id === 'data') {
      data = buf.subarray(body, Math.min(body + size, buf.length));
      break;
    }
    off = body + size + (size % 2);
  }
  if (!fmt || !data) throw new Error('missing fmt or data chunk');
  if (fmt.audioFormat !== 1 || fmt.bits !== 16) throw new Error('only 16-bit PCM supported');
  return { fmt, data };
}

function toMono(samplesView, channels) {
  const frames = Math.floor(samplesView.length / channels);
  const mono = new Float32Array(frames);
  for (let i = 0; i < frames; i += 1) {
    let sum = 0;
    for (let c = 0; c < channels; c += 1) sum += samplesView[i * channels + c];
    mono[i] = sum / channels / 32768;
  }
  return mono;
}

function resample(mono, srcRate, dstRate) {
  if (srcRate === dstRate) return mono;
  const ratio = srcRate / dstRate;
  const outLen = Math.floor(mono.length / ratio);
  const out = new Float32Array(outLen);
  for (let i = 0; i < outLen; i += 1) {
    const pos = i * ratio;
    const idx = Math.floor(pos);
    const frac = pos - idx;
    const a = mono[idx] ?? 0;
    const b = mono[idx + 1] ?? a;
    out[i] = a + (b - a) * frac;
  }
  return out;
}

function writeWav(mono, sampleRate) {
  const dataSize = mono.length * 2;
  const buf = Buffer.alloc(44 + dataSize);
  buf.write('RIFF', 0, 'ascii');
  buf.writeUInt32LE(36 + dataSize, 4);
  buf.write('WAVE', 8, 'ascii');
  buf.write('fmt ', 12, 'ascii');
  buf.writeUInt32LE(16, 16);
  buf.writeUInt16LE(1, 20);
  buf.writeUInt16LE(1, 22);
  buf.writeUInt32LE(sampleRate, 24);
  buf.writeUInt32LE(sampleRate * 2, 28);
  buf.writeUInt16LE(2, 32);
  buf.writeUInt16LE(16, 34);
  buf.write('data', 36, 'ascii');
  buf.writeUInt32LE(dataSize, 40);
  for (let i = 0; i < mono.length; i += 1) {
    const v = Math.max(-1, Math.min(1, mono[i]));
    buf.writeInt16LE(Math.round(v * 32767), 44 + i * 2);
  }
  return buf;
}

const TARGET_RATE = 22050;
for (const file of process.argv.slice(2)) {
  const buf = readFileSync(file);
  const { fmt, data } = parseWav(buf);
  const samples = new Int16Array(data.buffer, data.byteOffset, Math.floor(data.length / 2));
  const mono = resample(toMono(samples, fmt.channels), fmt.sampleRate, TARGET_RATE);
  const out = writeWav(mono, TARGET_RATE);
  writeFileSync(`${file}.tmp`, out);
  renameSync(`${file}.tmp`, file);
  const seconds = (mono.length / TARGET_RATE).toFixed(1);
  console.log(
    `${file}: ${(buf.length / 1048576).toFixed(1)}MB -> ${(out.length / 1048576).toFixed(1)}MB, ${seconds}s`
  );
}
