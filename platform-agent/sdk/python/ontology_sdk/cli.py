"""CLI：只调用 SDK，不包含业务逻辑。"""

from __future__ import annotations

import json
from typing import Any

from ontology_sdk.client import OntologyClient, SdkRequest


def main(argv: list[str], client: OntologyClient | None = None) -> dict[str, Any]:
    """解析命令并委托给 SDK。"""
    if len(argv) < 2:
        raise ValueError("用法: ontology <command> [args]")
    command, args = argv[0], argv[1:]
    if client is None:
        raise ValueError("必须提供已配置的 OntologyClient")
    if command == "context":
        return _as_dict(client.build_context(args[0], args[1]))
    if command == "action":
        return _as_dict(client.execute_action(args[0], args[1]))
    raise ValueError(f"未知命令: {command}")


def _as_dict(response: Any) -> dict[str, Any]:
    """把响应转成 CLI 输出结构。"""
    if isinstance(response, dict):
        return response
    return {
        "status": getattr(response, "status", None),
        "body": getattr(response, "body", None),
    }


if __name__ == "__main__":
    print(json.dumps({"error": "请通过已配置的客户端调用 main()"}))
