# MRZKit and personal data

This page describes what MRZKit does with data, so that you can describe it correctly in your app's privacy information and in the Data safety section of Google Play.

## What stays on the device

Everything about the document:

- camera frames and photos passed to the scanner,
- the recognised text,
- the scan result (names, document number, dates, and every other field).

MRZKit does not store any of these, does not write them to disk, and does not send them anywhere. They exist in memory while a scan runs and are returned to your app. What your app does with the result afterwards is your responsibility.

Text recognition is done by Google's ML Kit with a model that is part of your app; see [Google's ML Kit terms and privacy information](https://developers.google.com/ml-kit/terms) for what ML Kit itself collects.

## What is sent to the licence server

MRZKit contacts the licence server when it is activated and then at most once an hour while the app is in use. Each request contains only:

| Data | Purpose |
|---|---|
| The serial | Identifies the licence. |
| The app's package name | The serial is valid only for the apps it was issued for. |
| An installation identifier | Counts installations against the device limit of the serial. It is a one-way hash of the app's package name and the identifier Android gives your app on this device (`ANDROID_ID`, which is different for every app signing key and is reset by a factory reset). The `ANDROID_ID` itself is never sent, and the identifier is used for nothing else. It is not an advertising identifier and it is not the same in another developer's app. |
| SDK version and platform (`android`) | Support and compatibility. |
| Usage counts | How many scans gave a valid reading, an invalid one or none; how many camera frames were looked at; how many valid readings there were per document format; how many scans the licence refused; how often the licence server could not be reached. These are plain numbers collected since the previous request. They contain nothing from any document and are not linked to a person. They show the licence provider where scanning or licensing fails. |

As with any internet request, the server also sees the IP address the request comes from. It is not stored with the licence records.

The server answers with a signed licence token, which MRZKit keeps in the app's private storage together with the installation identifier. The file is excluded from backups.

## What MRZKit does not do

- No advertising or tracking, and no third-party analytics. The only statistics are the usage counts listed above.
- No access to contacts, location, photos (other than an image your app hands to it) or any other user data.
- No third-party services. The only third-party code is ML Kit's on-device text recognition.

## Permissions

MRZKit adds the `INTERNET` permission to your app, for the licence check. It does not ask for the camera: the camera screen is yours.

## Google Play Data safety

MRZKit collects no data linked to the user. The installation identifier is derived from a device identifier and is sent to the licence server; whether and how you declare it depends on your own assessment (it corresponds most closely to "Device or other IDs", collected for "App functionality", not shared with third parties other than the licence provider and not used for tracking). The usage counts correspond most closely to "App interactions" under "App activity", collected for "Analytics", not linked to the user.
