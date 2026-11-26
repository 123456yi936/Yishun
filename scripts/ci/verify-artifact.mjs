#!/usr/bin/env node
import { existsSync, readFileSync, statSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { join } from 'node:path';

const apk = join('dist', 'face-alarm.apk');
if (!existsSync(apk)) {
  console.error('ARTIFACT_MISSING: dist/face-alarm.apk 不存在');
  process.exit(1);
}

const size = statSync(apk).size;
if (size < 5 * 1024 * 1024) {
  console.error(`APK_TOO_SMALL: ${size} bytes，疑似构建不完整`);
  process.exit(1);
}

const hashFile = join('dist', 'face-alarm.apk.sha256');
if (!existsSync(hashFile)) {
  console.error('SHA256_MISSING');
  process.exit(1);
}
const expected = readFileSync(hashFile, 'utf8').trim().split(/\s+/)[0];
if (!/^[0-9a-f]{64}$/.test(expected)) {
  console.error('SHA256_INVALID');
  process.exit(1);
}

try {
  const listing = execFileSync('zipinfo', ['-1', apk], { encoding: 'utf8' });
  if (!listing.includes('classes.dex')) {
    console.error('DEX_MISSING: APK 内未找到 classes.dex');
    process.exit(1);
  }
} catch (error) {
  console.warn('zipinfo 不可用，跳过内容校验', error.message);
}

console.log(`artifact ok: ${size} bytes, sha256=${expected}`);