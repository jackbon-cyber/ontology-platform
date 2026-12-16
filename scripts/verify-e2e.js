/**
 * E2E 验收脚本：串起提交前的全部检查。
 *
 * 退出码 0 才允许归档交接；任何一步失败都直接退出并打印命令。
 */
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');

/** 顺序执行，失败即停。 */
function run(label, command, args, cwd) {
  process.stdout.write(`\n== ${label} ==\n`);
  const result = spawnSync(command, args, { cwd, stdio: 'inherit', shell: true });
  if (result.status !== 0) {
    process.stderr.write(`FAILED: ${label} (${command} ${args.join(' ')})\n`);
    process.exit(result.status ?? 1);
  }
}

run('后端全量单测 + 13 步 IT', 'mvn', ['-o', 'verify'], root);
run('Studio 类型检查', 'npm', ['run', 'typecheck'], resolve(root, 'studio-web'));
run('Studio 单测', 'npm', ['test'], resolve(root, 'studio-web'));
run('Studio 前后端浏览器联调', 'npm', ['run', 'e2e'], resolve(root, 'studio-web'));
run('Python SDK 单测', 'python', ['-m', 'unittest', 'discover', '-s', 'tests'],
  resolve(root, 'platform-agent/sdk/python'));

process.stdout.write('\nALL E2E CHECKS PASSED\n');
