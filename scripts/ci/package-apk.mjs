#!/usr/bin/env node
import { createHash } from 'node:crypto';
import { copyFileSync, existsSync, mkdirSync, readFileSync, statSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const version = process.env.VERSION_NAME || '1.0.0';
const candidates = [
  'app/build/outputs/apk/release/app-release.apk',
  'app/build/outputs/apk/release/app-release-unsigned.apk',
  'app/build/outputs/apk/debug/app-debug.apk',
];

const found = candidates.find((path) => existsSync(path));
if (!found) {
  console.error('APK_NOT_FOUND');
  process.exit(1);
}

mkdirSync('dist', { recursive: true });
const versioned = join('dist', `face-alarm-v${version}.apk`);
const latest = join('dist', 'face-alarm.apk');

copyFileSync(found, versioned);
copyFileSync(found, latest);

const bytes = readFileSync(latest);
const sha256 = createHash('sha256').update(bytes).digest('hex');
writeFileSync(join('dist', 'face-alarm.apk.sha256'), `${sha256}  face-alarm.apk\n`);
writeFileSync(
  join('dist', 'apk-meta.json'),
  JSON.stringify(
    {
      version,
      apkUrl: `https://github.com/${process.env.GITHUB_REPOSITORY || 'owner/repo'}/releases/latest/download/face-alarm.apk`,
      sha256,
      publishedAt: new Date().toISOString(),
      minSdk: 29,
      sizeBytes: statSync(latest).size,
    },
    null,
    2,
  ) + '\n',
);

console.log(`packaged ${found} -> ${latest} (${sha256})`);