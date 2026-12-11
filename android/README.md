# Husky Chat Room for Android

The native client uses the existing Husky HTTPS API. It targets Android 16 and runs on Android 12 or later. Android protects chat screens with a secure window, and room sharing sends the invite code and link. The app keeps the Husky session encrypted with Android Keystore and reads messages while a room is open.

Husky for Android is for users 18 and older. The app uses https://chat-room-ee5.pages.dev. Signed-out users choose **Sign in** or **Sign up** on the welcome screen, and users with a valid saved session go directly to their rooms. The app does not ask for an age, date of birth, identity document, or server address.

## Build

Use JDK 17 or later, Gradle 8.14.6, and Android SDK platform 36.

    gradle :app:assembleDebug :app:lintDebug

Set the HTTPS origin at build time to use a different Husky server for development or testing.

    gradle :app:assembleDebug -PhuskyBackendUrl=https://your-project.pages.dev

GitHub Actions builds and lints an APK on pushes to main. The repository variable HUSKY_BACKEND_URL overrides the production address in Actions.

## Play internal testing

Set the HUSKY_UPLOAD_KEYSTORE, HUSKY_UPLOAD_STORE_PASSWORD, HUSKY_UPLOAD_KEY_ALIAS, and HUSKY_UPLOAD_KEY_PASSWORD environment variables with the Play upload key configuration. Build an AAB with an increasing version code.

    gradle :app:bundleRelease -PhuskyVersionCode=4 -PhuskyVersionName=0.2.2

Upload app/build/outputs/bundle/release/app-release.aab to the internal track in Play Console and share its opt-in link with the invited Google accounts.

To enable subsequent automatic releases, configure a Play Developer API service account with release access to this app and add these secrets to the GitHub environment play-internal.

- HUSKY_PLAY_SERVICE_ACCOUNT_JSON
- HUSKY_UPLOAD_KEYSTORE_BASE64
- HUSKY_UPLOAD_STORE_PASSWORD
- HUSKY_UPLOAD_KEY_ALIAS
- HUSKY_UPLOAD_KEY_PASSWORD

Set the repository variable HUSKY_PLAY_INTERNAL_ENABLED to true. Set HUSKY_BACKEND_URL only to override the built-in production address. Push a tag such as android-v1.2.3 to send the signed bundle to the internal track. The tag's version code is major × 1,000,000 + minor × 1,000 + patch and must exceed the existing Play version code.

## Device verification

Sign in or register, create a room, share the invite, and join from a second client. Verify that received text cannot be selected, that screenshots and media projection omit the app, and that Android Overview hides the conversation. The browser uses its existing web controls.

Open **Settings → Privacy and safety** to review the bundled policies. Message actions include reporting to Husky Support and blocking on the phone. Verify that public policy links, support intake, and manual deletion fulfilment work before distribution. See the [launch compliance notes](COMPLIANCE.md).
