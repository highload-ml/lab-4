"""Offline regression checks: python3 -m unittest discover -s scripts -p 'test_*.py'."""
import io
import unittest
from unittest.mock import patch
from urllib.error import HTTPError, URLError

import smoke


class ReadinessTest(unittest.TestCase):
    def test_transient_failures_are_retried(self):
        for error in (
            smoke.UnexpectedStatus("GET", "/ready", 502, 200),
            smoke.UnexpectedStatus("GET", "/ready", 503, 200),
            smoke.UnexpectedStatus("GET", "/ready", 504, 200),
            URLError("connection refused"),
            TimeoutError("timed out"),
            ConnectionResetError("connection reset"),
        ):
            with self.subTest(error=error), patch.object(smoke, "request", side_effect=[error, ({}, {})]) as request, patch.object(smoke.time, "sleep"):
                self.assertEqual(smoke.wait_for_ready("/ready"), ({}, {}))
                self.assertEqual(request.call_count, 2)

    def test_permanent_http_failures_are_not_retried(self):
        for status in (400, 401, 403, 404, 500):
            error = smoke.UnexpectedStatus("POST", "/login", status, 200)
            with self.subTest(status=status), patch.object(smoke, "request", side_effect=error) as request, patch.object(smoke.time, "sleep") as sleep:
                with self.assertRaises(smoke.UnexpectedStatus):
                    smoke.wait_for_ready("/login", "POST")
                request.assert_called_once()
                sleep.assert_not_called()

    def test_deadline_limits_attempts_and_request_timeout(self):
        now = [0.0]

        def fail(*args, timeout, **kwargs):
            now[0] += timeout
            raise TimeoutError("timed out")

        with patch.object(smoke.time, "monotonic", side_effect=lambda: now[0]), patch.object(smoke.time, "sleep", side_effect=lambda delay: now.__setitem__(0, now[0] + delay)), patch.object(smoke, "request", side_effect=fail) as request:
            with self.assertRaisesRegex(TimeoutError, "not ready after 15s"):
                smoke.wait_for_ready("/ready", timeout=15)
            self.assertEqual(now[0], 15)
            self.assertEqual([call.kwargs["timeout"] for call in request.call_args_list], [10, 3])

    def test_swagger_endpoints_wait_independently(self):
        with patch.dict(smoke.os.environ, {"BOOTSTRAP_NICKNAME": "test", "BOOTSTRAP_PASSWORD": "test"}), patch.object(smoke, "install_opener"), patch.object(smoke, "wait_for_ready", side_effect=[({"accessToken": "token"}, {}), *[({"openapi": "3.0.1"}, {})] * 3]) as ready, patch.object(smoke, "request", side_effect=RuntimeError("stop after readiness")):
            try:
                with self.assertRaisesRegex(RuntimeError, "stop after readiness"):
                    smoke.main()
                self.assertEqual([call.args[0] for call in ready.call_args_list], [
                    "/api/v1/auth/login", "/v3/api-docs/project",
                    "/v3/api-docs/tracking", "/v3/api-docs/registry",
                ])
            finally:
                smoke.TOKEN = None

    def test_http_error_preserves_status(self):
        error = HTTPError("http://localhost/test", 503, "Unavailable", {}, io.BytesIO(b"{}"))
        with patch.object(smoke, "urlopen", side_effect=error) as opener:
            with self.assertRaises(smoke.UnexpectedStatus) as result:
                smoke.request("http://localhost", "/test")
            self.assertEqual(result.exception.status, 503)
            opener.assert_called_once()

    def test_expected_error_status_is_accepted(self):
        error = HTTPError("http://localhost/test", 403, "Forbidden", {}, io.BytesIO(b"{}"))
        with patch.object(smoke, "urlopen", side_effect=error):
            self.assertEqual(smoke.request("http://localhost", "/test", expected=403), ({}, {}))


if __name__ == "__main__":
    unittest.main()
