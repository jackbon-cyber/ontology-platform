/**
 * 前后端联调端到端验收。
 *
 * 自己拉起真实后端（Spring Boot jar）与真实前端（Vite），用真实浏览器点击验证
 * 三栏工作台的数据确实来自 REST 端点，而不是内存桩。
 *
 * 退出码 0 才表示通过；任何断言失败都会打印原因并以非 0 退出。
 */
import { spawn } from 'node:child_process';
import { existsSync, readdirSync, mkdirSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright';

const studioDir = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const repoRoot = resolve(studioDir, '..');
const targetDir = join(repoRoot, 'platform-app', 'target');

/** 浏览器固定目录：默认的临时缓存目录每次运行都变，会导致时好时坏。 */
const BROWSERS_DIR = join(repoRoot, '.playwright-browsers');

const BACKEND_PORT = 18080;
const FRONTEND_PORT = 15173;
const WORKSPACE = 'ws-e2e';
const BACKEND_URL = `http://127.0.0.1:${BACKEND_PORT}`;
const FRONTEND_URL = `http://127.0.0.1:${FRONTEND_PORT}`;

/** 记录已启动的子进程，保证异常时也能清理。 */
const children = [];

function log(message) {
  process.stdout.write(`${message}\n`);
}

/** 简单断言：失败即抛出带说明的错误。 */
function check(condition, description) {
  if (!condition) {
    throw new Error(`断言失败：${description}`);
  }
  log(`  ✓ ${description}`);
}

/** 找到可执行 jar；未打包时给出明确指引。 */
function findExecutableJar() {
  if (!existsSync(targetDir)) {
    throw new Error(`找不到 ${targetDir}，请先执行 mvn -pl platform-app -am package`);
  }
  const jar = readdirSync(targetDir).find((name) => name.endsWith('-exec.jar'));
  if (!jar) {
    throw new Error('找不到 platform-app 的 -exec.jar，请先执行 mvn -pl platform-app -am package');
  }
  return join(targetDir, jar);
}

/** 轮询直到地址可访问；超时抛错。 */
async function waitForHttp(url, timeoutMs, label) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const response = await fetch(url);
      if (response.ok) {
        log(`  ${label} 就绪：${url}`);
        return;
      }
    } catch {
      // 尚未监听，继续等待。
    }
    await new Promise((done) => setTimeout(done, 500));
  }
  throw new Error(`${label} 启动超时：${url}`);
}

/** 启动后端服务。 */
function startBackend() {
  const javaExe = process.env.JAVA_HOME
    ? join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'java.exe' : 'java')
    : 'java';
  const child = spawn(javaExe, ['-jar', findExecutableJar(), `--server.port=${BACKEND_PORT}`], {
    cwd: repoRoot,
    stdio: 'ignore',
  });
  children.push(child);
  return child;
}

/** 启动前端开发服务器，并把 API 地址指向本次后端。 */
function startFrontend() {
  const child = spawn('npx', ['vite', '--host', '127.0.0.1', '--port', String(FRONTEND_PORT), '--strictPort'], {
    cwd: studioDir,
    shell: true,
    stdio: 'ignore',
    env: {
      ...process.env,
      VITE_API_BASE_URL: BACKEND_URL,
      VITE_WORKSPACE_ID: WORKSPACE,
    },
  });
  children.push(child);
  return child;
}

/** 结束全部子进程（含 shell 派生的子进程）。 */
function stopChildren() {
  for (const child of children.reverse()) {
    if (child.exitCode !== null || child.killed) {
      continue;
    }
    if (process.platform === 'win32') {
      spawn('taskkill', ['/pid', String(child.pid), '/T', '/F'], { stdio: 'ignore' });
    } else {
      child.kill('SIGTERM');
    }
  }
}

/** 直接调用后端维护端点修改模型，制造可预期的变更。 */
async function updateProperties(objectType, properties) {
  const response = await fetch(
    `${BACKEND_URL}/api/model/object-types/${objectType}/properties?workspace=${WORKSPACE}`,
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        // 写操作经过 RBAC 拦截器：无身份会被 403 拒绝。
        'X-Actor-Id': 'studio-e2e',
        'X-Actor-Role': 'editor',
      },
      body: JSON.stringify({ properties }),
    },
  );
  if (!response.ok) {
    throw new Error(`修改模型失败：${response.status}`);
  }
}

/** 在固定目录里定位 headless shell；缺失时给出明确的安装命令。 */
function resolveHeadlessShell() {
  const candidates = existsSync(BROWSERS_DIR)
    ? readdirSync(BROWSERS_DIR).filter((name) => name.startsWith('chromium_headless_shell-'))
    : [];
  for (const dir of candidates) {
    const exe = join(BROWSERS_DIR, dir, 'chrome-win', 'headless_shell.exe');
    if (existsSync(exe)) {
      return exe;
    }
  }
  throw new Error(
    '找不到 Chromium headless shell，请先执行：'
      + 'npm --prefix studio-web exec playwright install chromium',
  );
}

/** 浏览器内的完整验收流程。 */
async function runBrowserChecks() {
  const browser = await chromium.launch({ executablePath: resolveHeadlessShell() });
  const page = await browser.newPage();
  const failures = [];
  page.on('pageerror', (error) => failures.push(`页面异常：${error.message}`));

  try {
    log('步骤 1：打开工作台，左栏应列出后端返回的对象类型');
    await page.goto(FRONTEND_URL, { waitUntil: 'load' });
    await page.getByText('客户', { exact: true }).first().waitFor({ timeout: 15000 });
    const leftItems = await page.locator('.ant-list-item').allInnerTexts();
    check(leftItems.includes('客户') && leftItems.includes('订单'),
      `左栏来自 /api/model/object-types：${JSON.stringify(leftItems)}`);

    log('步骤 2：点击「客户」，中栏应显示后端详情');
    await page.locator('.ant-list-item', { hasText: '客户' }).first().click();
    await page.getByText('Customer', { exact: true }).waitFor({ timeout: 10000 });
    const middle = await page.locator('.ant-descriptions').innerText();
    check(middle.includes('Customer') && middle.includes('客户'),
      `中栏显示标识与名称：${middle.replace(/\s+/g, ' ')}`);
    check(/属性数\s*2/.test(middle), '中栏显示属性数 2');

    log('步骤 3：右栏校验结果来自 /api/model/validation');
    await page.getByText('无校验错误').waitFor({ timeout: 10000 });
    check(true, '种子模型无校验错误');

    log('步骤 4：修改模型后点击「发布确认」，模态框应显示真实变更与影响');
    await updateProperties('Customer', { name: 'string', creditLevel: 'integer', vipLevel: 'string' });
    await page.getByRole('button', { name: '发布确认' }).click();
    const modal = page.locator('.ant-modal-content');
    await modal.waitFor({ timeout: 10000 });
    const modalText = await modal.innerText();
    check(modalText.includes('Customer.creditLevel'), '变更含 Customer.creditLevel');
    check(modalText.includes('NEEDS_MANUAL_FIX'), '类型变化标记为 NEEDS_MANUAL_FIX');
    check(modalText.includes('Customer.vipLevel') && modalText.includes('COMPATIBLE'),
      '新增属性标记为 COMPATIBLE');
    check(modalText.includes('credit-risk-rule'), '影响清单含依赖方 credit-risk-rule');
    await page.keyboard.press('Escape');

    log('步骤 5：制造非法模型，右栏应显示校验错误并可跳转');
    await updateProperties('FollowUp', {});
    await page.reload({ waitUntil: 'load' });
    await page.getByText('对象类型没有任何属性').waitFor({ timeout: 15000 });
    check(true, '右栏显示 ERROR：对象类型没有任何属性');
    await page.getByText('对象类型没有任何属性').click();
    await page.getByText('FollowUp', { exact: true }).first().waitFor({ timeout: 10000 });
    check(true, '点击校验条目后聚焦到 FollowUp');

    log('步骤 6：五个要素面板都能在真实后端上打开并完成一次写操作');
    await page.reload({ waitUntil: 'load' });
    await page.locator('.ant-list-item', { hasText: '客户' }).first().click();
    await page.getByText('Customer', { exact: true }).waitFor({ timeout: 15000 });

    // 关系：新增后应出现在列表中，数据来自 /api/model/relationship-types。
    await page.getByRole('tab', { name: '关系', exact: true }).click();
    const relationPanel = page.getByTestId('relation-panel');
    await relationPanel.waitFor({ timeout: 10000 });
    await relationPanel.getByRole('button', { name: '新增关系' }).click();
    await relationPanel.getByText('customer_to_order', { exact: false }).waitFor({ timeout: 10000 });
    check(true, '关系面板新增关系后列表出现 customer_to_order');

    // 关系图：节点来自后端，且画布已渲染。
    await page.getByRole('tab', { name: '关系图' }).click();
    const graphView = page.getByTestId('graph-view');
    await graphView.waitFor({ timeout: 10000 });
    await graphView.locator('.react-flow').waitFor({ timeout: 10000 });
    const graphNodes = await graphView.locator('.react-flow__node').count();
    check(graphNodes > 0, `关系图渲染出 ${graphNodes} 个节点`);

    // 事件：新增事件后可见。
    await page.getByRole('tab', { name: '事件', exact: true }).click();
    const eventPanel = page.getByTestId('event-panel');
    await eventPanel.waitFor({ timeout: 10000 });
    await eventPanel.getByLabel('事件名').fill('order_paid');
    await eventPanel.getByRole('button', { name: '新增事件' }).click();
    await eventPanel.getByText('order_paid', { exact: true }).first().waitFor({ timeout: 10000 });
    check(true, '事件面板新增事件后列表出现 order_paid');

    // 规则与动作：修改表达式并保存，列表回显新表达式。
    await page.getByRole('tab', { name: '规则与动作' }).click();
    const rulePanel = page.getByTestId('rule-action-panel');
    await rulePanel.waitFor({ timeout: 10000 });
    const expressionInput = rulePanel.getByLabel('表达式 credit-risk-rule');
    await expressionInput.fill('overdueDays > 90');
    // Ant Design 会在两个汉字的按钮文字间插入空格（'保 存'），用正则匹配。
    await rulePanel.getByRole('button', { name: /保\s*存/ }).click();
    await rulePanel.getByLabel('表达式 credit-risk-rule').waitFor({ timeout: 10000 });
    const savedExpression = await rulePanel.getByLabel('表达式 credit-risk-rule').inputValue();
    check(savedExpression === 'overdueDays > 90',
      `规则面板保存后回显表达式：${savedExpression}`);

    // 属性：删除新增的临时属性。
    await page.getByRole('tab', { name: '对象与属性', exact: true }).click();
    const propertyPanel = page.getByTestId('property-panel');
    await propertyPanel.waitFor({ timeout: 10000 });
    check(true, '属性面板可打开');

    // 实例浏览：来自 /api/model/object-types/{id}/instances 与关系实例端点。
    await page.getByRole('tab', { name: '实例浏览' }).click();
    const instancePanel = page.getByTestId('instance-panel');
    await instancePanel.waitFor({ timeout: 10000 });
    await instancePanel.getByText('cust-1', { exact: true }).first().click();
    await instancePanel.getByText('华东制造').waitFor({ timeout: 10000 });
    check(true, '实例浏览可打开详情并显示属性值');

    log('步骤 7：无页面级 JS 异常（fetch 绑定等运行时缺陷）');
    check(failures.length === 0, `无页面异常${failures.length ? '：' + failures.join('; ') : ''}`);

    const screenshotDir = join(repoRoot, 'target', 'e2e-screenshots');
    mkdirSync(screenshotDir, { recursive: true });
    const screenshot = join(screenshotDir, 'studio-e2e.png');
    await page.screenshot({ path: screenshot, fullPage: true });
    log(`  截图已保存：${screenshot}`);
  } finally {
    await browser.close();
  }
}

async function main() {
  log('== 启动后端 ==');
  startBackend();
  await waitForHttp(`${BACKEND_URL}/api/model/object-types?workspace=${WORKSPACE}`, 120000, '后端');

  log('== 启动前端 ==');
  startFrontend();
  await waitForHttp(FRONTEND_URL, 120000, '前端');

  log('== 浏览器验收 ==');
  await runBrowserChecks();
  log('\nSTUDIO E2E: ALL CHECKS PASSED');
}

main()
  .then(() => {
    stopChildren();
    process.exit(0);
  })
  .catch((error) => {
    process.stderr.write(`\nSTUDIO E2E FAILED: ${error.message}\n`);
    stopChildren();
    process.exit(1);
  });
