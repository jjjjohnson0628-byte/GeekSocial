# Bugs fixed

## Build
- Desktop compile failed on JDK 21 because the bundled JavaFX 25 SDK needs JDK 23+. Documented and verified the desktop build on JDK 25.
- `StartServer.sh` compiled only `SocialAppServer.java` and missed `NetworkClient` / Gson on the lib path.
- `build.sh` packaged `data/users.json` and `data/posts.json` into the desktop JAR.

## Client / server connection
- Desktop online mode defaulted to `http://127.0.0.1:8080`.
- Cloud fallback pointed at `https://socialsapp-cloud.herokuapp.com`, which no longer exists.
- Default server is now `https://geeksocial.onrender.com`.
- Cloud requests used a 5 second timeout, which is too short for a sleeping Render free instance.
- Query parameters were not URL-encoded.
- Server availability checked `/api/users/list` instead of a health endpoint.

## Desktop logic
- Online failures silently fell back to local files, so posts and logins could appear to succeed on one machine only.
- Profile save and follow/unfollow did not call the server in online mode.
- There was no Follow action in the followers dialog.
- Feed crashed if a post author could not be loaded.
- Profile screen crashed if the user record was missing.
- Unread badges counted the other person’s inbox instead of messages sent to the current user.
- Opening a conversation did not mark messages read on the server.
- LoginPanel had no card name, so screen lookup could fail.
- Post and comment text was inserted into HTML without escaping.

## Server
- Handlers ignored non-POST methods and left the connection hanging.
- User APIs returned `passwordHash`.
- Passwords used unsalted SHA-256, and a hash failure fell back to storing the raw password.
- No input validation for usernames, passwords, posts, comments, or messages.
- Anyone could post, like, comment, follow, or read any inbox without signing in.
- Accounts, posts, and messages lived in local files that Render wipes on redeploy.
- Media upload/download endpoints pretended to succeed.
- There was no owner-only way to reset a forgotten password after hashes became unrecoverable.

## Security / repo
- `users.json`, `users.dat`, `data/users.json`, and related post/profile files with account names and password hashes were committed.
- Those files are now untracked and gitignored. They remain in git history until history is rewritten.
