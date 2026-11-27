#!/usr/bin/env node
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const fallback = {
  version: '1.0.0',
  apkUrl: `https://github.com/${process.env.GITHUB_REPOSITORY || 'owner/repo'}/releases/latest/download/face-alarm.apk`,
  sha256: '',
  publishedAt: new Date().toISOString(),
  minSdk: 29,
  sizeBytes: 0,
};

function deriveFromDist() {
  if (!existsSync('dist')) return null;
  const files = readdirSync('dist').filter((name) => name.endsWith('.apk'));
  if (files.length === 0) return null;
  const versioned = files.find((name) => name.startsWith('face-alarm-v')) || 'face-alarm.apk';
  if (!files.includes(versioned)) return null;
  const path = join('dist', versioned);
  const bytes = readFileSync(path);
  const matched = versioned.match(/face-alarm-v(.+)\.apk/);
  return {
    version: matched ? matched[1] : process.env.VERSION_NAME || fallback.version,
    sha256: createHash('sha256').update(bytes).digest('hex'),
    sizeBytes: statSync(path).size,
  };
}

let meta = { ...fallback };
const metaPath = join('dist', 'apk-meta.json');
if (existsSync(metaPath)) {
  try {
    meta = { ...meta, ...JSON.parse(readFileSync(metaPath, 'utf8')) };
  } catch (error) {
    console.warn('apk-meta.json 解析失败，改用 APK 文件推导', error);
  }
}

if (!meta.sha256 || !meta.sizeBytes) {
  const derived = deriveFromDist();
  if (derived) {
    meta = { ...meta, ...derived };
  } else {
    console.warn('dist 中未找到 APK，保留兜底数据');
  }
}

if (process.env.VERSION_NAME) {
  meta.version = process.env.VERSION_NAME;
}

writeFileSync(join('src', 'latest.json'), JSON.stringify(meta, null, 2) + '\n');
console.log('latest.json written', meta);