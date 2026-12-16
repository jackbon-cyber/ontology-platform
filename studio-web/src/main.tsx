import React from 'react';
import { createRoot } from 'react-dom/client';
import { Studio } from './components/Studio';
import { HttpModelApi } from './api/http';

/**
 * 入口：默认连真实后端。
 *
 * <p>地址通过 Vite 环境变量注入，便于本地与部署环境切换；
 * 未配置时回退到本机 8080 端口的 platform-app。
 */
const baseUrl = import.meta.env.VITE_API_BASE_URL ?? 'http://127.0.0.1:8080';
const workspace = import.meta.env.VITE_WORKSPACE_ID ?? 'ws-a';

const api = new HttpModelApi(baseUrl, workspace);

const container = document.getElementById('root');
if (container) {
  createRoot(container).render(
    <React.StrictMode>
      <Studio api={api} />
    </React.StrictMode>,
  );
}
