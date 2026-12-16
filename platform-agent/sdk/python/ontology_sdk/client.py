"""Ontology Platform Python SDK。

设计约束：SDK 只转发 HTTP 请求，不实现任何业务语义。
与 REST / MCP 共用同一后端实现，避免多语言客户端之间行为分叉。
"""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any


@dataclass
class SdkRequest:
    """SDK 请求：方法与参数与 REST 完全一致。"""

    method: str
    path: str
    payload: dict[str, Any] = field(default_factory=dict)


@dataclass
class SdkResponse:
    """SDK 响应。"""

    status: int
    body: Any


class OntologyClient:
    """轻量客户端，HTTP 传输层可注入。"""

    def __init__(self, base_url: str, transport: Any) -> None:
        if not base_url:
            raise ValueError("base_url 不能为空")
        self.base_url = base_url.rstrip("/")
        self.transport = transport

    def build_context(self, task: str, workspace_id: str) -> SdkResponse:
        """构建上下文，语义与 REST POST /context/build 一致。"""
        return self.transport.send(
            SdkRequest(
                "POST",
                "/context/build",
                {"task": task, "workspace_id": workspace_id},
            )
        )

    def execute_action(self, action_id: str, idempotency_key: str) -> SdkResponse:
        """执行动作，语义与 REST POST /actions/execute 一致。"""
        return self.transport.send(
            SdkRequest(
                "POST",
                "/actions/execute",
                {"action_id": action_id, "idempotency_key": idempotency_key},
            )
        )
