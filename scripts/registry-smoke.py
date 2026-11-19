#!/usr/bin/env python3
"""Registry B3 scenario through Gateway. Creates uniquely named demo data."""
from smoke_client import request as call, scenario

users, tokens, project, experiment = scenario()
user = users["ML_ENGINEER"]
engineer, reviewer = tokens["ML_ENGINEER"], tokens["REVIEWER"]


def request(path, method="GET", body=None, expected=200, token=engineer):
    return call(path, method, body, expected, token)


experiments = "/api/v1/projects/" + project["id"] + "/experiments"
versions = "/api/v1/projects/" + project["id"] + "/model-versions"


def source(name):
    run, _ = request("/api/v1/experiments/" + experiment["id"] + "/runs", "POST", {"name": name}, 201)
    path = "/api/v1/runs/" + run["id"]
    request(path + "/start", "POST")
    artifact, _ = request(path + "/artifacts", "POST", {"name": "model", "type": "MODEL", "path": "local/model.bin", "sizeBytes": 42}, 201)
    request(path + "/complete", "POST")
    return artifact


previous = None
for number in (1, 2):
    artifact = source("training-" + str(number))
    request(versions, "POST", {"artifactId": artifact["id"]}, 403, reviewer)
    version, headers = request(versions, "POST", {"artifactId": artifact["id"]}, 201)
    assert version["version"] == number and version["state"] == "NEW"
    assert headers["Location"].endswith(versions + "/" + version["id"])
    path = versions + "/" + version["id"]
    request(path + "/promote", "POST", expected=422, token=reviewer)
    request(path + "/stage", "POST", expected=403)
    request(path + "/stage", "POST", token=reviewer)
    request(path + "/promote", "POST", token=reviewer)
    current, _ = request(versions + "/production")
    assert current["id"] == version["id"]
    if previous:
        old, _ = request(versions + "/" + previous)
        assert old["state"] == "ARCHIVED"
    request(versions, "POST", {"artifactId": artifact["id"]}, 409)
    previous = version["id"]

# Historical source lookup must survive an experiment's soft deletion.
artifact = source("historical-training")
request(experiments + "/" + experiment["id"], "DELETE", expected=204)
request(versions, "POST", {"artifactId": artifact["id"]}, 201)
rows, headers = request(versions + "?size=1")
assert len(rows) == 1 and rows[0]["version"] == 3 and headers["X-Total-Count"] == "3"
print("Registry B3 smoke checks passed")
