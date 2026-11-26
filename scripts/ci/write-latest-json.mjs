#!/usr/bin/env node
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const metaPath = join('dist', 'apk-meta.json');
const fallback = {
  version: '1.0.0',
  apkUrl: `https://github.com/${process.env.GITHUB_REPOSITORY || 'owner/repo'}/releases/latest/download/face-alarm.apk`,
  sha256: '',
  publishedAt: new Date().toISOString(),
  minSdk: 29,
  sizeBytes: 0,
};

let meta = fallback;
if (existsSync(metaPath)) {
  try {
    meta = { ...fallback, ...JSON.parse(readFileSync(metaPath, 'utf8')) };
  } catch (error) {
    console.warn('apk-meta.json 解析失败，使用兜底数据', error);
  }
} else {
  console.warn('apk-meta.json 不存在，使用兜底数据');
}

writeFileSync(join('src', 'latest.json'), JSON.stringify(meta, null, 2) + '\n');
console.log('latest.json written', meta);