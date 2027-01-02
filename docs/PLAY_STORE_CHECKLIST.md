# Joseph’s Google Play checklist

This repository is **not** fully ready to publish yet. The code now includes the Play user-generated-content and account-deletion pieces, but Joseph still has to host pages, finish Play Console forms, connect MongoDB, and run closed testing. Nothing has been published, and no cloud accounts were created.

## What the app now includes
- Signup requires agreement to the Terms of Use and Privacy Policy
- Existing users who have not accepted the current policy version see the combined consent screen on next login
- Terms of use must be accepted before an account can post, comment, or message
- In-app reporting for posts, comments, and users
- In-app blocking
- A phone-friendly moderation page at `/moderation` for Joseph
- In-app account deletion
- A web deletion page at `/delete-account`

## 1. Play Console developer account
- Create a Google Play Console developer account at https://play.google.com/console
- Pay the one-time registration fee
- Use a personal account only if that is the account type you want. New personal accounts have extra testing rules (see step 11).

## 2. Generate the upload keystore
On your computer, create a keystore that you will keep private:

```bash
keytool -genkeypair -v -keystore geeksocial-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

Do **not** commit the `.jks` file. Store it and the passwords somewhere safe.

```bash
export GEEKSOCIAL_KEYSTORE=/absolute/path/to/geeksocial-upload.jks
export GEEKSOCIAL_KEYSTORE_PASSWORD=...
export GEEKSOCIAL_KEY_ALIAS=upload
export GEEKSOCIAL_KEY_PASSWORD=...
cd android
./gradlew bundleRelease
```

## 3. Host the privacy policy and deletion page
- After this server is deployed, the public privacy policy is `https://geeksocial.onrender.com/privacy`
- The public terms are `https://geeksocial.onrender.com/terms`
- The deletion page is `https://geeksocial.onrender.com/delete-account`
- Put the privacy and deletion URLs in Play Console. The deletion URL must work without the app installed.
- Contact email on those pages: jjjjohnson0628@gmail.com

## 4. Data safety form
Declare that the app collects:
- Account username, hashed password, display name, and profile photo path
- User-generated posts, comments, likes, follows, and messages
- Reports, blocks, and account deletion requests
- Login tokens
- Hosting logs that Render or MongoDB Atlas may keep, which can include IP addresses

Say the data is used for app functionality, transmitted over HTTPS, and not sold. Complete the Data deletion questions: users can delete the account in the app and at the web deletion URL.

## 5. Content rating and UGC
Complete the IARC questionnaire. Mention user-generated posts, comments, and messages. Confirm the app has terms, reporting, blocking, and moderation.

## 6. Screenshots and graphics
Capture phone screenshots of login, signup with the Terms and Privacy agreement, feed, comments, messages, report/block, and account deletion. Replace the placeholder icon.

## 7. MongoDB Atlas and Render
Follow `docs/DATABASE_SETUP.md`. Set `MONGODB_URI`, `MONGODB_DB`, and `ADMIN_API_KEY`, then redeploy **after** this pull request is reviewed and merged. Merging to main auto-deploys, so do not merge until you are ready.

## 8. Moderation from your phone
1. Open `https://geeksocial.onrender.com/moderation`
2. Enter `ADMIN_API_KEY`
3. Hide reported posts or comments, ban users, or fulfill deletion requests

## 9. Deploy the updated server
The Android app needs this server, including terms, reports, blocks, and deletion. Restore old account names with `docs/ADMIN_PASSWORD_RESET.md` and give them strong new passwords.

## 10. Closed testing build
- Create the app with application id `com.geeksocial.app`
- Upload the signed `.aab` to a closed testing track
- Add the store listing text from `docs/STORE_LISTING.md`

## 11. 12 testers for 14 days
If your Play Console account is a personal account created after November 13, 2023, Google requires a closed test with at least 12 testers opted in continuously for 14 days before production access.

## 12. Do not publish until you are ready
This work does not upload a build, create a Play listing, or deploy the server.
