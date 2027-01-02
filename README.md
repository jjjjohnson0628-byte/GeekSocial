# GeekSocial

GeekSocial is Joseph Johnson’s social app: posts, comments, likes, follows, and messages. This repository now includes the desktop client, the server, and a first Android release.

The desktop look is unchanged. Android uses the same plain purple and green layout.

## What to read first

- [docs/BUGS_FIXED.md](docs/BUGS_FIXED.md) — bugs fixed in this pass
- [docs/DATABASE_SETUP.md](docs/DATABASE_SETUP.md) — MongoDB Atlas on Render, local file fallback
- [docs/PLAY_STORE_CHECKLIST.md](docs/PLAY_STORE_CHECKLIST.md) — what Joseph must do to publish
- [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) — privacy policy draft
- [docs/STORE_LISTING.md](docs/STORE_LISTING.md) — Play listing draft
- [docs/ADMIN_PASSWORD_RESET.md](docs/ADMIN_PASSWORD_RESET.md) — owner-only password reset

## Server

The server defaults to `https://geeksocial.onrender.com` for clients.

```bash
# Local development (JSON files under data/)
bash scripts/run-server.sh

# Permanent storage
export MONGODB_URI='mongodb+srv://USER:PASSWORD@CLUSTER.mongodb.net/?retryWrites=true&w=majority'
export MONGODB_DB=geeksocial
bash scripts/run-server.sh
```

Health check: `GET /api/health`

Passwords are stored with salted PBKDF2. Login returns a bearer token. User APIs no longer return password hashes.

Play safety pages served by the same server: `/terms`, `/privacy`, `/delete-account`, and owner-only `/moderation`.

Owner-only password reset is documented in [docs/ADMIN_PASSWORD_RESET.md](docs/ADMIN_PASSWORD_RESET.md). Set `ADMIN_API_KEY` on Render, then call `POST /api/admin/reset-password` with header `X-Admin-Key`. This is not available in the app UI. After restoring old accounts such as PimpKalone, Rockstar1897, User1, and test, set strong new passwords. Those accounts predate salted hashing and their old hashes were in public files.

## Desktop client

JavaFX 25 needs JDK 23 or newer.

```bash
bash scripts/build-desktop.sh
# Windows: keep using Build.bat / SocialApp.bat after compiling with a current JDK
```

Online mode now points at the Render server by default. Set `LOCAL_SERVER=true` to use `http://127.0.0.1:8080`. Set `SOCIAL_APP_SERVER` to override the host.

## Android app

First release: sign up / log in, feed and posts, comments, and messages. Camera and live streaming are later work.

- applicationId: `com.geeksocial.app`
- versionCode: `1`
- versionName: `1.0.0`
- targetSdk: `36`
- HTTPS only

```bash
cd android
./gradlew assembleDebug
```

Release signing reads a keystore from environment variables. Do not commit the keystore:

```bash
export GEEKSOCIAL_KEYSTORE=/absolute/path/to/upload-keystore.jks
export GEEKSOCIAL_KEYSTORE_PASSWORD=...
export GEEKSOCIAL_KEY_ALIAS=upload
export GEEKSOCIAL_KEY_PASSWORD=...
./gradlew bundleRelease
```

The Android app needs the updated server from this branch. The current live Render deploy still uses the old file-backed API until Joseph attaches MongoDB Atlas and redeploys.

## Tests

```bash
bash scripts/test.sh
# optional MongoDB pass
TEST_MONGODB_URI=mongodb://127.0.0.1:27017 python3 tests/run-api-tests.py
```

## Security notes

Committed account files were removed from tracking and added to `.gitignore`. Those files still exist in older git history. Purging them requires rewriting history (`git filter-repo` or BFG) and a force-push, then rotating any passwords that were exposed. That history rewrite was not done here.

## Later work

- Camera capture
- Live streaming
- Media upload/download on the server
- Push notifications
