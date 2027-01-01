# GeekSocial Privacy Policy (Draft)

**Last updated:** January 1, 2027  
**App:** GeekSocial  
**Developer:** Joseph Johnson  
**Contact:** Replace this line with the support email you will publish on Google Play.

This draft describes how the GeekSocial Android app and the GeekSocial server handle information. Host this page at a public HTTPS URL before submitting the app to Google Play.

## What GeekSocial is

GeekSocial is a social app. People can create an account, publish posts, comment, like posts, follow other users, and send direct messages.

## Information we collect

When you use GeekSocial, the app and server collect:

- **Account information:** username, password (stored only as a salted hash), optional display name or profile photo path, terms-acceptance time, and ban status.
- **Posts and comments:** text you publish, likes, and comment text.
- **Messages:** direct messages you send or receive, including sender, recipient, message text, time, and read status.
- **Safety data:** reports you submit, users you block, and account-deletion requests.
- **Session data:** a login token stored on your device so you stay signed in.

The first Android release does **not** use the camera, microphone, location, contacts, or live streaming.

## How we use information

We use this information only to:

- create and sign in to your account
- show the feed, comments, follows, and messages
- keep you signed in
- review reports, enforce the terms of use, and process deletion requests
- operate and secure the service

We do not sell personal information. We do not use the first Android release for advertising or third-party analytics.

## Where information is stored

Account, post, comment, message, report, and block data is stored on the GeekSocial server at `https://geeksocial.onrender.com`. Production data is intended to live in MongoDB Atlas configured with the `MONGODB_URI` environment variable. The Android app talks to that server over HTTPS only.

A login token and username are stored on the device in app-private storage.

## Sharing

Other signed-in users can see your username, display name, public posts, comments, likes, and follow lists, unless they are blocked or the content is hidden after a report. Direct messages are shown to the sender and recipient.

We may disclose information if required by law.

## Retention and deletion

You can delete your account in the Android app from **Account → Delete Account**. You can also delete or request deletion without the app at:

`https://geeksocial.onrender.com/delete-account`

Deletion removes the account, posts, comments, likes, messages, follows, blocks, and sessions. Open reports may be kept only as long as needed to finish a moderation review.

## Children

GeekSocial is not directed at children under 13. Do not create an account if you are under 13.

## Security

Passwords are stored with a salted PBKDF2 hash. Network traffic from the Android app uses HTTPS. No security measure is perfect; use a unique password.

## Changes

If this policy changes, the updated draft will be posted at the same public URL and the “Last updated” date will change.

## Contact

Joseph Johnson  
Support email: **[add your Play Console support email]**
