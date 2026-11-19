"""Shared JWT-aware smoke client; standard library only."""
import json
import os
import uuid
from urllib.error import HTTPError
from urllib.request import Request, build_opener, ProxyHandler

BASE = os.getenv("GATEWAY_URL", "http://localhost:8080").rstrip("/")
OPENER = build_opener(ProxyHandler({}))


def request(path, method="GET", body=None, expected=200, token=None):
    headers = {"Accept": "application/json", "Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = None if body is None else json.dumps(body).encode()
    try:
        response = OPENER.open(Request(BASE + path, data=data, headers=headers, method=method), timeout=30)
    except HTTPError as error:
        response = error
    with response:
        payload = response.read()
        assert response.code == expected, (method, path, response.code, expected)
        return (json.loads(payload) if payload else None), response.headers


def login(nickname, password):
    data, _ = request("/api/v1/auth/login", "POST", {"nickname": nickname, "password": password})
    return data["accessToken"]


def scenario():
    supervisor = login(os.environ["BOOTSTRAP_NICKNAME"], os.environ["BOOTSTRAP_PASSWORD"])
    suffix = uuid.uuid4().hex[:12]
    password = uuid.uuid4().hex
    users, tokens = {}, {"SUPERVISOR": supervisor}
    for role in ("ML_ENGINEER", "REVIEWER"):
        nickname = role.lower() + "_" + suffix
        user, _ = request("/api/v1/users", "POST", {"nickname": nickname, "password": password, "role": role}, 201, supervisor)
        assert "password" not in user and "passwordHash" not in user
        users[role] = user
        tokens[role] = login(nickname, password)
    engineer = tokens["ML_ENGINEER"]
    project, _ = request("/api/v1/projects", "POST", {"name": "smoke-" + suffix}, 201, engineer)
    request("/api/v1/projects/" + project["id"] + "/members", "POST",
            {"userId": users["REVIEWER"]["id"], "role": "EDITOR"}, 201, engineer)
    experiment, _ = request("/api/v1/projects/" + project["id"] + "/experiments", "POST", {"name": "baseline"}, 201, engineer)
    return users, tokens, project, experiment
