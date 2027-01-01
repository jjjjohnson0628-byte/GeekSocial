# MongoDB Atlas setup for GeekSocial

The server stores accounts, posts, comments, likes, follows, messages, and login sessions.

Production uses MongoDB Atlas. Local development uses JSON files when `MONGODB_URI` is unset.

This project does not create an Atlas account for you.

## 1. Create a free Atlas cluster

1. Go to [https://www.mongodb.com/cloud/atlas](https://www.mongodb.com/cloud/atlas) and sign in or create an account.
2. Create a new project, for example `GeekSocial`.
3. Build a cluster and choose the free **M0** tier.
4. Pick a cloud provider and region close to the Render service.
5. Create the cluster and wait until it is ready.

## 2. Create a database user

1. In Atlas, open **Database Access**.
2. Add a database user with a username and a **strong password**.
3. Give that user read and write access to the `geeksocial` database, or Atlas admin if you prefer a simpler first setup.
4. Save the username and password. You will put them in the connection string.

## 3. Allow network access from Render

1. In Atlas, open **Network Access**.
2. Add IP address `0.0.0.0/0`.
3. Confirm.

Tradeoff: `0.0.0.0/0` lets any internet host try to reach the cluster. Render free services do not have a fixed outbound IP, so this is the practical option. Protect the cluster with a strong database password, and do not commit `MONGODB_URI`.

## 4. Copy the connection string

1. In Atlas, click **Connect** on the cluster.
2. Choose **Drivers**.
3. Copy the `mongodb+srv://` connection string.
4. Replace `<username>` and `<password>` with the database user you created.
5. If the password contains `@`, `#`, `/`, or other reserved characters, URL-encode them.

Example shape:

```text
mongodb+srv://USER:PASSWORD@cluster0.xxxxx.mongodb.net/?retryWrites=true&w=majority
```

## 5. Set Render environment variables

In the Render dashboard for `https://geeksocial.onrender.com`, add:

- `MONGODB_URI` = the Atlas connection string
- `MONGODB_DB` = `geeksocial`
- `ADMIN_API_KEY` = a long random secret for owner-only password resets

Then redeploy the service.

On startup the server creates collections and indexes if they do not exist, including a unique index on username.

If `MONGODB_URI` is missing, the server uses local JSON files. Free Render disks are wiped on redeploy, so production must set `MONGODB_URI`.

## Local development

Leave `MONGODB_URI` unset. The server writes JSON files under `data/` (or `DATA_DIR` if you set it). Those files are gitignored.

To test a local MongoDB:

```bash
export MONGODB_URI=mongodb://127.0.0.1:27017
export MONGODB_DB=geeksocial
bash scripts/run-server.sh
```

## Health check

`GET /api/health` reports whether the process is using MongoDB or local files.
