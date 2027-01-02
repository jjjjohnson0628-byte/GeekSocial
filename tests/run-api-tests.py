#!/usr/bin/env python3
"""API tests for GeekSocial server. Starts a local server process."""
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PORT = os.environ.get("TEST_PORT", "18080")
BASE = f"http://127.0.0.1:{PORT}/api"
DATA_DIR = os.environ.get("TEST_DATA_DIR", "/tmp/geeksocial-test-data")


def request(method, path, body=None, token=None, admin_key=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    if admin_key:
        req.add_header("X-Admin-Key", admin_key)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        payload = e.read().decode()
        try:
            parsed = json.loads(payload) if payload else {}
        except json.JSONDecodeError:
            parsed = {"message": payload}
        return e.code, parsed


def wait_for_server():
    for _ in range(40):
        try:
            status, body = request("GET", "/health")
            if status == 200 and body.get("success"):
                return
        except Exception:
            time.sleep(0.25)
    raise SystemExit("server did not start")


def expect(cond, message):
    if not cond:
        raise AssertionError(message)


def run_suite(label):
    print(f"== {label} ==")
    suffix = uuid.uuid4().hex[:8]
    alice_name = "alice_" + suffix
    bob_name = "bob_" + suffix
    status, health = request("GET", "/health")
    expect(status == 200 and health.get("success"), "health")

    status, body = request("POST", "/users/register", {"username": "ab", "password": "secret1", "acceptedTerms": True, "acceptedPrivacy": True})
    expect(status == 400, "short username rejected")
    status, body = request("POST", "/users/register", {"username": "carol_" + suffix, "password": "secret1", "acceptedTerms": True})
    expect(status == 400, "privacy consent required")

    status, body = request("POST", "/users/register", {"username": alice_name, "password": "secret1", "acceptedTerms": True, "acceptedPrivacy": True})
    expect(status == 200 and body.get("success"), f"register alice: {body}")
    status, body = request("POST", "/users/register", {"username": bob_name, "password": "secret2", "acceptedTerms": True, "acceptedPrivacy": True})
    expect(status == 200 and body.get("success"), f"register bob: {body}")
    status, body = request("POST", "/users/register", {"username": alice_name, "password": "secret1", "acceptedTerms": True, "acceptedPrivacy": True})
    expect(status == 400, "duplicate username")

    status, body = request("POST", "/users/login", {"username": alice_name, "password": "nope"})
    expect(status == 401, "bad login")

    status, alice = request("POST", "/users/login", {"username": alice_name, "password": "secret1"})
    expect(status == 200 and alice.get("token"), f"login alice: {alice}")
    expect("passwordHash" not in alice.get("user", {}), "login leaked hash")
    alice_token = alice["token"]

    status, bob = request("POST", "/users/login", {"username": bob_name, "password": "secret2"})
    bob_token = bob["token"]

    status, listed = request("GET", "/users/list")
    expect(status == 200, "list users")
    for user in listed.get("users", []):
        expect("passwordHash" not in user, "list users leaked hash")

    status, created = request("POST", "/posts/create", {"text": "hello from alice"}, alice_token)
    expect(status == 200 and created.get("success"), f"create post: {created}")
    post_id = created["post"]["id"]

    status, denied = request("POST", "/posts/create", {"text": "no auth"})
    expect(status == 401, "unauthenticated post rejected")

    status, liked = request("POST", "/posts/like", {"postId": post_id}, bob_token)
    expect(status == 200, f"like: {liked}")
    status, commented = request("POST", "/posts/comment", {"postId": post_id, "text": "nice"}, bob_token)
    expect(status == 200, f"comment: {commented}")

    status, feed = request("GET", "/posts/list")
    expect(status == 200, "feed")
    post = next(p for p in feed["posts"] if p["id"] == post_id)
    expect(post["text"] == "hello from alice", "feed text")
    expect(post["likes"] == [bob_name], "like stored")
    expect(post["comments"][0]["text"] == "nice", "comment stored")

    status, sent = request("POST", "/messages/send", {"recipient": bob_name, "text": "hi bob"}, alice_token)
    expect(status == 200, f"send: {sent}")
    status, unread = request("GET", f"/messages/unread?from={alice_name}", token=bob_token)
    expect(unread.get("unreadCount") == 1, f"unread: {unread}")
    status, convo = request("GET", f"/messages/get?user1={alice_name}&user2={bob_name}", token=bob_token)
    expect(status == 200 and convo["messages"][0]["text"] == "hi bob", f"convo: {convo}")
    status, _ = request("POST", "/messages/read", {"sender": alice_name}, bob_token)
    status, unread = request("GET", f"/messages/unread?from={alice_name}", token=bob_token)
    expect(unread.get("unreadCount") == 0, "marked read")

    status, stolen = request("GET", f"/messages/get?user1={alice_name}&user2={bob_name}", token=None)
    expect(status == 401, "conversation requires auth")

    status, followed = request("POST", "/users/follow", {"followee": bob_name}, alice_token)
    expect(status == 200, f"follow: {followed}")

    admin_key = os.environ.get("ADMIN_API_KEY", "")
    status, denied = request("POST", "/admin/reset-password", {"username": alice_name, "newPassword": "resetpw1"})
    expect(status == 401, "reset without key rejected")
    status, denied = request(
        "POST", "/admin/reset-password",
        {"username": alice_name, "newPassword": "resetpw1"},
        admin_key="wrong-key",
    )
    expect(status == 401, "reset with wrong key rejected")
    status, reset = request(
        "POST", "/admin/reset-password",
        {"username": alice_name, "newPassword": "resetpw1"},
        admin_key=admin_key,
    )
    expect(status == 200 and reset.get("success"), f"admin reset: {reset}")
    status, old_login = request("POST", "/users/login", {"username": alice_name, "password": "secret1"})
    expect(status == 401, "old password no longer works")
    status, new_login = request("POST", "/users/login", {"username": alice_name, "password": "resetpw1"})
    expect(status == 200 and new_login.get("token"), f"login after reset: {new_login}")
    status, stale = request("GET", "/messages/contacts", token=alice_token)
    expect(status == 401, "old session cleared after reset")

    restored = "PimpKalone"
    status, created = request(
        "POST", "/admin/reset-password",
        {"username": restored, "newPassword": "ownerpw1"},
        admin_key=admin_key,
    )
    expect(status == 200 and created.get("success"), f"restore missing account: {created}")
    status, restored_login = request("POST", "/users/login", {"username": restored, "password": "ownerpw1"})
    expect(status == 200, f"login restored account: {restored_login}")
    restored_token = restored_login["token"]
    status, blocked_post = request("POST", "/posts/create", {"text": "no terms yet"}, restored_token)
    expect(status == 400, "posting requires terms")
    status, _ = request("POST", "/users/accept-terms", {}, restored_token)
    expect(status == 200, "accept terms")

    status, report = request(
        "POST", "/reports",
        {"targetType": "post", "targetId": post_id, "targetUsername": alice_name, "reason": "spam"},
        bob_token,
    )
    expect(status == 200, f"report: {report}")
    status, blocked = request("POST", "/users/block", {"username": alice_name}, bob_token)
    expect(status == 200, f"block: {blocked}")
    status, feed_after_block = request("GET", "/posts/list", token=bob_token)
    expect(all(p.get("author") != alice_name for p in feed_after_block.get("posts", [])), "blocked author hidden")
    status, dm_blocked = request("POST", "/messages/send", {"recipient": alice_name, "text": "nope"}, bob_token)
    expect(status == 400, "blocked dm rejected")

    status, reports = request("GET", "/admin/reports", admin_key=admin_key)
    expect(status == 200 and reports.get("reports"), f"admin reports: {reports}")
    status, hidden = request("POST", "/admin/content/hide", {"targetType": "post", "targetId": post_id}, admin_key=admin_key)
    expect(status == 200, f"hide post: {hidden}")

    victim = "dave_" + suffix
    status, _ = request("POST", "/users/register", {"username": victim, "password": "secret9", "acceptedTerms": True, "acceptedPrivacy": True})
    expect(status == 200, "register delete victim")
    status, deleted = request("POST", "/account/delete-with-password", {"username": victim, "password": "secret9"})
    expect(status == 200, f"web delete: {deleted}")
    status, gone = request("POST", "/users/login", {"username": victim, "password": "secret9"})
    expect(status == 401, "deleted account cannot login")
    print(f"PASS {label}")


def start_server(extra_env):
    env = os.environ.copy()
    env.update(extra_env)
    env["PORT"] = PORT
    env["HOST"] = "127.0.0.1"
    env["ADMIN_API_KEY"] = os.environ.get("ADMIN_API_KEY", "test-admin-key-not-for-production")
    classpath = f"{ROOT}/out/server:{ROOT}/lib/*"
    proc = subprocess.Popen(
        ["java", "-cp", classpath, "SocialAppServer"],
        cwd=str(ROOT),
        env=env,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
    )
    return proc


def compile_server():
    out = ROOT / "out" / "server"
    out.mkdir(parents=True, exist_ok=True)
    sources = [
        "PasswordHasher.java",
        "Validation.java",
        "PolicyVersions.java",
        "Models.java",
        "DataStore.java",
        "FileDataStore.java",
        "MongoDataStore.java",
        "DataStores.java",
        "SocialAppServer.java",
    ]
    cmd = [
        "javac",
        "-cp",
        f"{ROOT}/lib/gson-2.10.1.jar:{ROOT}/lib/bson-5.17.0.jar:{ROOT}/lib/mongodb-driver-core-5.17.0.jar:{ROOT}/lib/mongodb-driver-sync-5.17.0.jar:{ROOT}/lib/slf4j-api-2.0.5.jar",
        "-d",
        str(out),
        *[str(ROOT / s) for s in sources],
    ]
    subprocess.check_call(cmd)


def main():
    os.environ.setdefault("ADMIN_API_KEY", "test-admin-key-not-for-production")
    compile_server()
    Path(DATA_DIR).mkdir(parents=True, exist_ok=True)
    for leftover in Path(DATA_DIR).glob("*"):
        leftover.unlink()

    proc = start_server({"DATA_DIR": DATA_DIR})
    try:
        wait_for_server()
        run_suite("local-file-store")
    finally:
        proc.terminate()
        proc.wait(timeout=5)

    mongo_uri = os.environ.get("TEST_MONGODB_URI")
    if mongo_uri:
        db_name = os.environ.get("TEST_MONGODB_DB", "geeksocial_test")
        proc = start_server({"MONGODB_URI": mongo_uri, "MONGODB_DB": db_name})
        try:
            wait_for_server()
            run_suite("mongodb-store")
        finally:
            proc.terminate()
            proc.wait(timeout=5)
    else:
        print("SKIP mongodb-store (set TEST_MONGODB_URI to run)")

    print("All API tests passed")


if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        print("TEST FAILURE:", e, file=sys.stderr)
        sys.exit(1)
