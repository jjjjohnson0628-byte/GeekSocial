# Owner-only password reset

Joseph can set a new password for an account without knowing the old password. This is **not** in the desktop or Android UI.

The server accepts the reset only when `ADMIN_API_KEY` is set on the server **and** the request sends the same value in the `X-Admin-Key` header. Requests with a missing or wrong key are rejected. The key is not stored in this repository and is never printed by the server.

If the username does not exist yet, the reset creates that account. That lets Joseph restore names such as `PimpKalone`, `Rockstar1897`, `User1`, and `test` after the old file-backed data was wiped.

The new password is stored with the salted PBKDF2 hash. Existing login sessions for that user are cleared. The reset writes to MongoDB when `MONGODB_URI` is set.

## 1. Set the key on Render

1. Generate a long random secret, for example:
   ```bash
   python3 -c "import secrets; print(secrets.token_urlsafe(32))"
   ```
2. In the Render dashboard for the GeekSocial service, add:
   - `ADMIN_API_KEY` = that secret
   - `MONGODB_URI` = the Atlas connection string
   - `MONGODB_DB` = `geeksocial`
3. Redeploy the service after this pull request is merged.

Do not commit the key. Do not put it in the Android or desktop apps.

See `docs/DATABASE_SETUP.md` for the Atlas cluster, database user, and network-access steps.

## 2. Reset a password

```bash
export ADMIN_API_KEY='paste-the-same-secret-here'
bash scripts/admin-reset-password.sh --username PimpKalone --password 'a-new-strong-password'
```

Or with curl:

```bash
curl -sS -X POST "https://geeksocial.onrender.com/api/admin/reset-password" \
  -H "Content-Type: application/json" \
  -H "X-Admin-Key: $ADMIN_API_KEY" \
  -d '{"username":"PimpKalone","newPassword":"a-new-strong-password"}'
```

Repeat for `Rockstar1897`, `User1`, `test`, and any other account you still need.

## 3. Use strong new passwords

The old accounts were created before salted hashing, and account files with password hashes were committed publicly. After this upgrade, set a **new strong password** for every restored account. Do not reuse the old passwords.
