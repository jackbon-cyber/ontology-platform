"""Python SDK 行为测试：验证只转发、不实现业务逻辑。"""

from __future__ import annotations

import unittest

from ontology_sdk.client import OntologyClient, SdkRequest
from ontology_sdk.cli import main


class RecordingTransport:
    def __init__(self) -> None:
        self.requests: list[SdkRequest] = []

    def send(self, request: SdkRequest):
        self.requests.append(request)
        return {"status": 200, "body": {"ok": True}}


class OntologyClientTest(unittest.TestCase):
    def test_build_context_matches_rest_semantics(self) -> None:
        transport = RecordingTransport()
        client = OntologyClient("https://api.example.com/", transport)

        response = client.build_context("查询客户", "ws-a")

        self.assertEqual(response["status"], 200)
        self.assertEqual(transport.requests[0].method, "POST")
        self.assertEqual(transport.requests[0].path, "/context/build")
        self.assertEqual(transport.requests[0].payload["task"], "查询客户")

    def test_execute_action_keeps_idempotency_key(self) -> None:
        transport = RecordingTransport()
        client = OntologyClient("https://api.example.com", transport)

        client.execute_action("create_order", "idem-1")

        self.assertEqual(
            transport.requests[0].payload["idempotency_key"], "idem-1"
        )

    def test_cli_delegates_to_sdk(self) -> None:
        transport = RecordingTransport()
        client = OntologyClient("https://api.example.com", transport)

        result = main(["context", "查询客户", "ws-a"], client)

        self.assertEqual(result["status"], 200)
        self.assertEqual(transport.requests[0].path, "/context/build")


if __name__ == "__main__":
    unittest.main()
