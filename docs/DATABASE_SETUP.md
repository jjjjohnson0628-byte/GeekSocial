# Database setup for GeekSocial

The server stores accounts, posts, comments, messages, follows, and login sessions.

## Production (Render)

1. Create a free PostgreSQL database on Render, Neon, or Supabase.
2. Copy the connection URL. It usually looks like:
   `postgres://USER:PASSWORD@HOST:5432/DBNAME`
3. In the Render web service, add environment variables:
   - `DATABASE_URL` = that URL
   - `ADMIN_API_KEY` = a long random secret for owner-only password resets
4. Redeploy the service.

On startup the server creates tables if they do not exist. You do not need to run a separate migration for the first deploy.

If `DATABASE_URL` is missing, the server uses local JSON files. Free Render disks are wiped on redeploy, so production must set `DATABASE_URL`.

## Local development

Leave `DATABASE_URL` unset. The server writes JSON files under `data/` (or `DATA_DIR` if you set it). Those files are gitignored.

To test Postgres locally:

```bash
export DATABASE_URL=postgresql://USER:PASSWORD@127.0.0.1:5432/geeksocial
bash scripts/run-server.sh
```

## Health check

`GET /api/health` reports whether the process is using PostgreSQL or local files.
