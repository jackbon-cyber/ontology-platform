/// <reference types="vite/client" />

/** Vite 环境变量约定：后端地址与 Workspace，均可通过 .env 覆盖。 */
interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string;
  readonly VITE_WORKSPACE_ID?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
