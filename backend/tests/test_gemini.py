from __future__ import annotations

import unittest
from unittest.mock import Mock, patch

from marketmind.gemini import GeminiFlashClient, GeminiFlashError


class GeminiFlashClientTests(unittest.TestCase):
    def test_missing_key_fails_without_request(self):
        client = GeminiFlashClient(api_key="")
        with patch("marketmind.gemini.requests.post") as post:
            with self.assertRaisesRegex(GeminiFlashError, "GEMINI_API_KEY"):
                client.explain_market_signal({"risk_tier": "Normal"})
        post.assert_not_called()

    def test_explanation_uses_api_key_header_and_is_cached(self):
        client = GeminiFlashClient(api_key="local-test-key", cache_seconds=900)
        response = Mock(
            ok=True,
            json=lambda: {
                "candidates": [
                    {
                        "content": {
                            "parts": [{"text": "The risk tier is Normal."}]
                        }
                    }
                ]
            },
        )
        with patch("marketmind.gemini.requests.post", return_value=response) as post:
            signal = {"risk_tier": "Normal"}
            self.assertEqual(
                client.explain_market_signal(signal),
                "The risk tier is Normal.",
            )
            self.assertEqual(
                client.explain_market_signal(signal),
                "The risk tier is Normal.",
            )

        self.assertEqual(post.call_count, 1)
        self.assertNotIn("local-test-key", post.call_args.args[0])
        self.assertEqual(
            post.call_args.kwargs["headers"]["x-goog-api-key"],
            "local-test-key",
        )

    def test_provider_failure_is_reported(self):
        client = GeminiFlashClient(api_key="local-test-key")
        response = Mock(ok=False, status_code=429, text="rate limit")
        with patch("marketmind.gemini.requests.post", return_value=response):
            with self.assertRaisesRegex(GeminiFlashError, "HTTP 429"):
                client.explain_market_signal({"risk_tier": "Normal"})


if __name__ == "__main__":
    unittest.main()
