#!/usr/bin/env python3
"""Verify delivery from Tracking and Registry through the notifications API."""

import json
import time
from urllib.request import Request
from uuid import uuid4

from smoke_client import BASE, OPENER, request, scenario


def wait_for_notification(token, event_type, project_id, resource_id):
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        entries, _ = request("/api/v1/notifications", token=token)
        for entry in entries:
            if (entry["eventType"] == event_type and entry["projectId"] == project_id
                    and resource_id in entry["message"]):
                return entry
        time.sleep(1)
    raise AssertionError(f"Missing {event_type} for {resource_id}")


def upload_model(project_id, token):
    boundary = f"smoke-{uuid4().hex}"
    model = b"notification-smoke-model"
    body = (f"--{boundary}\r\n"
            'Content-Disposition: form-data; name="file"; filename="model.bin"\r\n'
            "Content-Type: application/octet-stream\r\n\r\n").encode()
    body += model + f"\r\n--{boundary}--\r\n".encode()
    url = f"{BASE}/api/v1/projects/{project_id}/files"
    headers = {"Authorization": f"Bearer {token}",
               "Content-Type": f"multipart/form-data; boundary={boundary}"}
    with OPENER.open(Request(url, data=body, headers=headers), timeout=30) as response:
        assert response.status == 201
        uploaded = json.load(response)
    assert uploaded["sizeBytes"] == len(model)
    return uploaded["fileId"]


def main():
    _, tokens, project, experiment = scenario()
    engineer, reviewer = tokens["ML_ENGINEER"], tokens["REVIEWER"]
    project_id = project["id"]

    run, _ = request(f"/api/v1/experiments/{experiment['id']}/runs",
                     "POST", {"name": "notification-source"}, 201, engineer)
    path = f"/api/v1/runs/{run['id']}"
    request(path + "/start", "POST", token=engineer)
    file_id = upload_model(project_id, engineer)
    artifact, _ = request(path + "/artifacts", "POST",
                          {"name": "model.bin", "type": "MODEL", "fileId": file_id}, 201, engineer)
    request(path + "/complete", "POST", token=engineer)

    versions = f"/api/v1/projects/{project_id}/model-versions"
    version, _ = request(versions, "POST", {"artifactId": artifact["id"]}, 201, engineer)
    version_path = f"{versions}/{version['id']}"
    request(version_path + "/stage", "POST", token=reviewer)
    request(version_path + "/promote", "POST", token=reviewer)

    completed = wait_for_notification(engineer, "RunStatusChanged", project_id, run["id"])
    promoted = wait_for_notification(reviewer, "ModelPromoted", project_id, version["id"])
    author_entries, _ = request("/api/v1/notifications", token=engineer)
    reviewer_entries, _ = request("/api/v1/notifications", token=reviewer)
    assert [entry["eventId"] for entry in author_entries] == [completed["eventId"]]
    assert [entry["eventId"] for entry in reviewer_entries] == [promoted["eventId"]]
    request("/api/v1/notifications", expected=401)

    spec, _ = request("/v3/api-docs/notifications")
    assert "/api/v1/notifications" in spec["paths"]
    print("Tracking and Registry notification smoke checks passed")


if __name__ == "__main__":
    main()
