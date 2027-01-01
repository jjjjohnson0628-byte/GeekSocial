# Joseph’s Google Play checklist

This repository is ready for you to publish. Nothing has been published, and no cloud accounts were created.

## 1. Play Console developer account
- Create a Google Play Console developer account at https://play.google.com/console
- Pay the one-time registration fee
- Use a personal account only if that is the account type you want. New personal accounts have extra testing rules (see step 10).

## 2. Generate the upload keystore
On your computer, create a keystore that you will keep private:

```bash
keytool -genkeypair -v -keystore geeksocial-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

Do **not** commit the `.jks` file. Store it and the passwords somewhere safe. If you lose the upload key, Play App Signing recovery is painful.

Set these environment variables when building a release:

```bash
export GEEKSOCIAL_KEYSTORE=/absolute/path/to/geeksocial-upload.jks
export GEEKSOCIAL_KEYSTORE_PASSWORD=...
export GEEKSOCIAL_KEY_ALIAS=upload
export GEEKSOCIAL_KEY_PASSWORD=...
```

Then build:

```bash
cd android
./gradlew bundleRelease
```

The Play upload file will be `android/app/build/outputs/bundle/release/app-release.aab`.

## 3. Host the privacy policy
- Edit `docs/PRIVACY_POLICY.md` and add your support email
- Host it at a public HTTPS URL (GitHub Pages, your site, or similar)
- Paste that URL into Play Console

## 4. Data safety form
In Play Console, declare that the app collects:
- Account username and password
- User-generated posts, comments, and messages
- App activity needed to run the feed and inbox

Say the data is used for app functionality, transmitted over HTTPS, and not sold. The first Android release does not collect location, camera, microphone, or contacts.

## 5. Content rating
Complete the IARC questionnaire. Mention user-generated posts and messages. Camera and live streaming are not in this release.

## 6. Screenshots and graphics
Capture phone screenshots of:
- Login
- Sign up
- Feed
- Comments
- Messages

Also prepare a 512×512 Play icon. The repo currently has a plain placeholder icon.

## 7. Database and Render environment variables
The live server currently stores data on local files, and free Render hosting wipes those files on every redeploy. Before real users sign up:

1. Create a free Postgres database (Render Postgres, Neon, or Supabase). This project does not create that account for you.
2. Copy the database URL.
3. In the Render service for `https://geeksocial.onrender.com`, set:
   - `DATABASE_URL` = the Postgres URL
   - `ADMIN_API_KEY` = a long random secret used only for owner password resets
4. Redeploy the server from this branch after the pull request is merged.
5. Confirm `https://geeksocial.onrender.com/api/health` returns success.

Until `DATABASE_URL` is set, the server falls back to local JSON files, which is fine for development and not durable on free Render.

See `docs/DATABASE_SETUP.md`.

## 8. Deploy the updated server
The Android app and the updated desktop client need the new API (login tokens, hashed passwords, no leaked password hashes). Deploy this server before asking testers to use the Android app.

Existing accounts created with unsalted SHA-256 hashes can still sign in once; the server upgrades the hash after a successful login. Because the current live server was empty when this work started, restore old names such as PimpKalone with the owner-only reset in `docs/ADMIN_PASSWORD_RESET.md`, and give those accounts strong new passwords.

## 9. Closed testing build
- Create the app in Play Console with application id `com.geeksocial.app`
- Upload the signed `.aab` to a closed testing track
- Add the store listing text from `docs/STORE_LISTING.md`

## 10. 12 testers for 14 days
If your Play Console account is a **personal** account created after November 13, 2023, Google requires a closed test with **at least 12 testers opted in continuously for 14 days** before you can apply for production access.

- Testers must stay opted in for the whole 14 days
- After that, apply for production access from the Play Console dashboard
- Organization accounts and older personal accounts may not have this requirement; check the current Play Console Help page for your account

## 11. Do not publish until you are ready
This work does not upload a build, create a Play listing, or deploy the server. You do those steps yourself after reviewing the pull request.
