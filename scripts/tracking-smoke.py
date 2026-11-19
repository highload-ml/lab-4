#!/usr/bin/env python3
"""B1–B2 HTTP scenario against the stack; leaves uniquely named demo data."""
from smoke_client import request as call, scenario

users, tokens, project, experiment = scenario()
user = users["ML_ENGINEER"]
engineer, reviewer = tokens["ML_ENGINEER"], tokens["REVIEWER"]


def request(path, method="GET", body=None, expected=200, token=engineer):
    return call(path, method, body, expected, token)


experiments = "/api/v1/projects/" + project["id"] + "/experiments"
collection = "/api/v1/experiments/" + experiment["id"] + "/runs"
request(collection, "POST", {"name": "forbidden"}, 403, reviewer)
run, headers = request(collection, "POST", {"name": "training"}, 201)
assert headers["Location"].endswith("/api/v1/runs/" + run["id"])
path = "/api/v1/runs/" + run["id"]
request(path + "/start", "POST", expected=403, token=reviewer)
request(path + "/start", "POST")
request(path + "/metrics/batch", "POST", {"metrics": [{"name": "loss", "value": 0.2, "step": 0}, {"name": "loss", "value": 0.1, "step": 1}]}, 201)
rows, headers = request(path + "/metrics?size=1")
assert len(rows) == 1 and headers["X-Total-Count"] == "2"
request(path + "/metrics/batch", "POST", {"metrics": [{"name": "accuracy", "value": 0.9, "step": 0}, {"name": "loss", "value": 0.1, "step": 1}]}, 409)
_, headers = request(path + "/metrics")
assert headers["X-Total-Count"] == "2", "Failed batch must be rolled back"
artifact, _ = request(path + "/artifacts", "POST", {"name": "model", "type": "MODEL", "path": "local/model.bin", "sizeBytes": 42}, 201)
request(path + "/complete", "POST")
request(path + "/metrics", "POST", {"name": "loss", "value": 0.05, "step": 2}, 422)
request(path + "/artifacts/" + artifact["id"])
rows, headers = request(collection + "?page=0&size=1")
assert len(rows) == 1 and headers["X-Has-Next"] == "false" and "X-Total-Count" not in headers
request("/internal/artifacts/" + artifact["id"], expected=403)
request(experiments + "/" + experiment["id"], "DELETE", expected=204)
request(collection, "POST", {"name": "after-delete"}, 404)
request(path)  # History survives experiment soft deletion.
print("Tracking B1–B2 smoke checks passed")
