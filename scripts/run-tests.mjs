import { readdir } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
const dir = new URL('../tests/', import.meta.url);
for (const file of (await readdir(dir)).filter(name => name.endsWith('.test.mjs')).sort()) {
  const result = spawnSync(process.execPath, [fileURLToPath(new URL(file, dir))], { stdio: 'inherit' });
  if (result.error) throw result.error;
  if (result.status !== 0) process.exit(result.status || 1);
}
