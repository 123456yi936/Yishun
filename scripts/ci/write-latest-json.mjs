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

function collectUnder(root) {
  const results = [];
  const stack = [[root, 0]];
  while (stack.length > 0) {
    const [dir, level] = stack.pop();
    if (level > 4 || !existsSync(dir)) continue;
    let entries;
    try {
      entries = readdirSync(dir, { withFileTypes: true });
    } catch {
      continue;
    }
    for (const entry of entries) {
      if (entry.name === '.git' || entry.name === 'node_modules') continue;
      const full = join(dir, entry.name);
      if (entry.isDirectory()) {
        stack.push([full, level + 1]);
      } else {
        results.push(full);
      }
    }
  }
  return results;
}

const candidates = [];
if (existsSync('dist')) candidates.push(...collectUnder('dist'));
if (existsSync('.')) {
  for (const name of readdirSync('.')) {
    if (name.endsWith('.apk') || name.endsWith('apk-meta.json')) candidates.push(join('.', name));
  }
}

const apkFiles = candidates.filter((file) => file.endsWith('.apk'));
const metaFiles = candidates.filter((file) => file.endsWith('apk-meta.json'));

let meta = { ...fallback };
if (metaFiles.length > 0) {
  try {
    meta = { ...meta, ...JSON.parse(readFileSync(metaFiles[0], 'utf8')) };
  } catch (error) {
    console.warn('apk-meta.json 解析失败，改用 APK 文件推导', error);
  }
}

if (!meta.sha256 || !meta.sizeBytes) {
  const apk = apkFiles.find((file) => /face-alarm-v.+\.apk$/.test(file)) ||
    apkFiles.find((file) => file.endsWith('face-alarm.apk'));
  if (apk) {
    const bytes = readFileSync(apk);
    meta.sha256 = createHash('sha256').update(bytes).digest('hex');
    meta.sizeBytes = statSync(apk).size;
    const matched = apk.match(/face-alarm-v(.+)\.apk$/);
    if (matched) meta.version = matched[1];
    console.log('derived from apk:', apk);
  } else {
    console.warn('未找到 APK，保留兜底数据');
  }
}

if (process.env.VERSION_NAME) {
  meta.version = process.env.VERSION_NAME;
}

writeFileSync(join('src', 'latest.json'), JSON.stringify(meta, null, 2) + '\n');
console.log('latest.json written', meta);