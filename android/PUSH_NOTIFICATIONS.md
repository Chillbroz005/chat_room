# Background message notifications

The Android app now supports Firebase Cloud Messaging (FCM). Users need only Android notification permission; they do not need a Firebase account. Push is optional until the owner configures it. Without configuration, foreground chat and polling still work, but background delivery is not reliable.

## Owner setup

1. Create a project in https://console.firebase.google.com/ and add an Android app with package name `com.chillbroz.huskychat`. Google Analytics is not required for this integration.
2. Download the Android `google-services.json`. For local builds put it at `android/app/google-services.json`. For GitHub builds store the complete JSON as repository Actions secret `HUSKY_FIREBASE_CONFIG`. The workflow passes it to all APK/AAB build jobs.
3. Enable Firebase Cloud Messaging API (HTTP v1) for that project. Create a service account authorized to send FCM messages (Firebase Cloud Messaging API Admin). Generate its JSON key and save the complete JSON as the Cloudflare Pages secret `FCM_SERVICE_ACCOUNT`, for the deployment environment you are testing. Keep this private key out of Git, APKs, and chat.
4. Apply `migrations/0011_push_subscriptions.sql` to the existing D1 database before enabling the server secret. Use the same database/binding as the other migrations. Redeploy Pages.
5. Build/install a new APK with the Firebase Android configuration and allow notifications. Enter a room while online so the device can register its FCM token.
6. Open Settings > Notifications. Choose a sound if the existing Android channel was silent. Use Android notification settings to check that messages are allowed and alerting; use Send test notification to verify the local preview and sound.
7. With two separate users/devices, background the receiver, turn off its screen, and send a text message and GIF from the other device. Verify the room title, message preview, sound, and tap-to-open. Also verify muted alerts, blocked senders, leaving/expired rooms and sign-out.

FCM data messages are sent only to registered, current room members, excluding blocked members and the sender's own account. The app shows previews with private lock-screen visibility, honors its notification toggle and Android channel settings, and suppresses duplicate background polling alerts once registration succeeds. Tokens expire from eligibility after 30 days without registration; FCM-invalid tokens are deleted. The subscription follows the active room and is cleared when leaving it.

Changing the sound explicitly creates a new Android channel because an existing channel's sound cannot be changed by the app. Existing Android mute settings are otherwise preserved. DND, device volume, OEM restrictions and Android force-stop can still prevent alerts. Force-stopped apps must be opened again.

## Validation and limits

Local notification logic and server behavior are covered by checks, but live FCM delivery requires the real project configuration, server secret, and a Google Play services device. FCM delivery is best effort. The initial server implementation sends up to 100 room subscriptions per message with bounded concurrency; larger rooms need a queue-based fan-out before expanding that limit.

References:
- https://firebase.google.com/docs/cloud-messaging/android/receive-messages
- https://firebase.google.com/docs/cloud-messaging/send/v1-api
