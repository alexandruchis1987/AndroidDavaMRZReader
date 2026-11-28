# MRZKit for Android

Reads the machine readable zone (MRZ) of passports, ID cards and visas from a camera frame or a photo, on the device.

- Passports (TD3), ID cards (TD1, TD2), visas (MRV-A, MRV-B) and the older French ID card.
- Check digits verified; common OCR misreads repaired only when the check digits confirm the repair.
- Images and scan results never leave the device. The only network traffic is the licence check described under [Privacy](#privacy), which also carries anonymous usage counts.
- Android 8.0 (API 26) or later. One dependency: Google's ML Kit text recognition with its bundled model, so nothing is downloaded at first use.

MRZKit is commercial software. It needs a serial number issued for your app's package name; see [LICENSE.md](LICENSE.md).

## Install

Add the repository to `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://raw.githubusercontent.com/alexandruchis1987/AndroidDavaMRZReader/main/maven") }
    }
}
```

and the library to the `build.gradle.kts` of your app module:

```kotlin
dependencies {
    implementation("com.dava:mrzkit:0.9.2")
}
```

The library adds the `INTERNET` permission (for the licence check) and about 4 MB per processor architecture for ML Kit's text recognition model. Your project needs Kotlin 2.1 or later; from Java the same classes are used as shown below, with the callback form of `activate`.

## Activate

Call `activate` once at launch with your serial. The serial only works in an app whose package name (`applicationId`) it was issued for.

```kotlin
import android.app.Application
import com.dava.mrzkit.MRZLicense

class YourApp : Application() {
    override fun onCreate() {
        super.onCreate()
        MRZLicense.activate(this, "MRZ-XXXXX-XXXXX-XXXXX-XXXXX") { error ->
            // Called on the main thread; error is null when the installation is licensed.
        }
    }
}
```

In a coroutine you can call the suspending form instead, which throws an `MRZLicenseException` on failure:

```kotlin
lifecycleScope.launch {
    try {
        MRZLicense.activate(applicationContext, "MRZ-XXXXX-XXXXX-XXXXX-XXXXX")
    } catch (e: MRZLicenseException) {
        // e.reason says why
    }
}
```

What to expect:

- **First launch** needs an internet connection once. Until activation succeeds, scanning throws an `MRZLicenseException` with the reason `NOT_ACTIVATED`. If the connection fails, the SDK retries each time the app comes to the foreground.
- **After that** the licence is checked on the device before every scan, with no network call. Calling `activate` at every launch is safe: it reports success immediately when the installation is already licensed.
- **Renewal** happens in the background when the app comes to the foreground, at most once an hour. Each renewal extends the licence on the device to 10 days from that moment, so an app that goes offline keeps scanning for up to 10 days.
- **Installations** are counted against the device limit of your serial. Reinstalling the app on the same device does not use another place. Clearing the app's data removes the licence from the device; the next activation needs a connection and uses the same place.

To show the state in your own interface, read `MRZLicense.status(context)` (no network):

| Status | Meaning |
|---|---|
| `MRZLicenseStatus.NotActivated` | Activation has not succeeded yet on this installation. |
| `MRZLicenseStatus.Active(validUntil)` | Scanning works. Without any contact with the licence server it keeps working until this moment. |
| `MRZLicenseStatus.Expired` | The licence ended, or the device has been offline for more than 10 days. |
| `MRZLicenseStatus.Revoked` | The licence server refused the serial. |
| `MRZLicenseStatus.ClockSetBack` | The device clock is earlier than a time the SDK has already seen. |

`activate` reports an `MRZLicenseException`; its `reason` is one of:

| Reason | Meaning |
|---|---|
| `INVALID_SERIAL` | The serial does not exist. |
| `PACKAGE_NAME_NOT_ALLOWED` | The serial was not issued for this app's package name. |
| `DEVICE_LIMIT_REACHED` | The serial is active on as many installations as it allows. |
| `EXPIRED`, `REVOKED` | The licence has ended or was withdrawn. |
| `NETWORK` | The licence server could not be reached; retried automatically. |
| `SERVER` | The licence server gave an unexpected answer; `httpStatus` holds its status code. |
| `NOT_ACTIVATED`, `CLOCK_SET_BACK` | Thrown by `scan`; see the status table. |

Add an `else` branch when you switch over these values: later versions may add more.

## Scan

`MRZScanner` has two `scan` methods. Both block while text recognition runs, so call them off the main thread. Both return `null` when no MRZ was found and throw an `MRZLicenseException` when the licence does not allow scanning. Close the scanner when you no longer need it.

### A photo

```kotlin
val scanner = MRZScanner(context)

suspend fun read(bitmap: Bitmap): MRZResult? = withContext(Dispatchers.Default) {
    scanner.scan(bitmap)
}
```

The photo may be sideways or upside down: all four rotations are tried. Apply the EXIF orientation when you decode the file, and decode at about 3,000 pixels on the longer side; larger images only cost time. `ImageLoader.kt` in the [Example](Example) app does both.

A still picture is read more than once, and a reading counts as confirmed when two versions of the picture agree. A reading that passed every check digit but that no second reading confirmed is returned with a failed `MRZCheck.Kind.SECOND_READING` check, so its `isValid` is `false`.

### Camera frames

MRZKit does not include a camera screen. Feed it the frames of your own camera; with CameraX:

```kotlin
private val scanner = MRZScanner(context)
private val voter = FrameVoter()

@OptIn(ExperimentalGetImage::class)
private fun analyse(frame: ImageProxy) {
    try {
        val image = frame.image ?: return
        val result = scanner.scan(image, frame.imageInfo.rotationDegrees) ?: return
        val accepted = voter.add(result) ?: return
        // Hand `accepted` to the main thread and stop the camera.
    } catch (e: MRZLicenseException) {
        // No licence: see MRZLicense.status(context).
    } finally {
        frame.close()
    }
}
```

`rotationDegrees` is the clockwise rotation that makes the frame upright, as CameraX reports it. A frame of 1920 × 1080 is enough.

A single frame can be misread, so do not accept the first result. `FrameVoter` returns a reading once two frames gave exactly the same valid result (or six frames the same result with a failed check, which you should show with a warning).

The [Example](Example) app has a complete camera screen (`CameraScanner.kt`, `ScannerScreen.kt`) and a photo picker that you can copy.

## The result

| Property | Type | Content |
|---|---|---|
| `format` | `MRZResult.Format` | `TD1`, `TD2`, `TD3`, `MRV_A`, `MRV_B` or `FRENCH_ID` |
| `documentType` | `String` | Document code, such as `P`, `ID`, `I`, `V` |
| `issuingCountry` | `String` | Three-letter code of the issuing state, such as `ROU` |
| `surname` | `String` | Surname, parts separated by spaces |
| `givenNames` | `String` | Given names, separated by spaces |
| `documentNumber` | `String` | Passport or card number |
| `nationality` | `String` | Three-letter nationality code |
| `birthDate` | `MRZDate?` | Date of birth; `null` when unreadable or partly unknown |
| `sex` | `MRZResult.Sex` | `MALE`, `FEMALE` or `UNSPECIFIED` |
| `expiryDate` | `MRZDate?` | Date of expiry |
| `optionalData` | `String` | Optional field; a personal number in many countries |
| `optionalData2` | `String` | Second optional field (TD1 only) |
| `checks` | `List<MRZCheck>` | Each check that was made, and whether it passed |
| `isValid` | `Boolean` | `true` when every check passed |
| `validCheckCount` | `Int` | How many checks passed |
| `hasWellFormedNames` | `Boolean` | `false` when the name field looks misread |
| `rawLines` | `List<String>` | The MRZ lines as read, after repair |

`MRZDate` has `year`, `month`, `day` and `isoString` (`1987-01-02`). The MRZ holds two-digit years; the SDK resolves the century (a birth date is never in the future; an expiry date is at most 50 years ahead). Days are only checked to be between 1 and 31.

Names in an MRZ are transliterated to A–Z and cut off when they do not fit, so they can differ from the printed name. The name field has no check digit: when names matter, show them to the user for confirmation.

A result with `isValid == false` is still returned from `scan(bitmap)` so that you can show a partial reading; do not rely on its fields.

## Accuracy

Measured with the released code on a public dataset of synthetic documents (MIDV-2020), with ML Kit running on an Android 14 arm64 emulator:

| Dataset | Images | Result |
|---|---|---|
| Flat scans with an MRZ | 400 | 400 with every field correct |
| Hand-held photographs with an MRZ | 400 | 347 with every field correct, 3 more correct except for the name, 3 that passed every check with a wrong character, 29 partial, 18 not read |
| Documents without an MRZ (scans and photographs) | 1,200 | no false reading |

A check digit cannot catch every misreading: in the photographs above, 3 readings passed every check and were confirmed by a second reading while one field was wrong. When a wrong document number would matter, show the result to the user for confirmation.

Sharp, evenly lit, glare-free images read best. Strong glare across the MRZ, heavy blur and steep angles are the usual reasons for a missing reading.

## Privacy

Text recognition is done by ML Kit on the device. MRZKit never sends an image, a camera frame, or any part of a scan result anywhere.

The licence check sends, to the licence server only:

- the serial,
- the app's package name,
- an identifier of this installation (a hash; see [PRIVACY.md](PRIVACY.md) for how it is made),
- the SDK version and the platform name (`android`).
- anonymous usage counts: how many scans succeeded, failed or were refused by the licence. Numbers only, with nothing from any document.

It happens at activation and then at most once an hour while the app is in use. See [PRIVACY.md](PRIVACY.md) for wording you can use in your own privacy information.

## Example app

Open the `Example` folder in Android Studio, change `applicationId` in `app/build.gradle.kts` to the package name your serial was issued for, and put the serial in `MainActivity.kt`. The app has two buttons: scan with the camera, and choose a photo.

The example reports its own crashes with Firebase Crashlytics, configured by `app/google-services.json` for the package name `com.dava.mrzkit.example`. This is part of the example only: MRZKit does not contain or need Firebase. If you change `applicationId`, replace that file with one from your own Firebase project, or remove the Firebase plugins and dependencies from the two `build.gradle.kts` files.

## Troubleshooting

MRZKit writes to Logcat with the tag `MRZKit`.

- By default it writes only problems: an activation that failed and why, a licence that expired or was revoked, a scan that was refused, a failure of text recognition or of storing the licence.
- With the debug level it writes every step: what was sent to the licence server and what it answered, when the licence is valid until, and for every scan the image size, how much text was found, the document format and which checks failed.

```kotlin
MRZLicense.activate(this, "MRZ-XXXXX-XXXXX-XXXXX-XXXXX", MRZLogLevel.DEBUG) { error -> }

// or, in a coroutine
MRZLicense.activate(applicationContext, "MRZ-XXXXX-XXXXX-XXXXX-XXXXX", MRZLogLevel.DEBUG)
```

When something does not work, activate with `MRZLogLevel.DEBUG`, run the app from Android Studio, reproduce the problem, type `tag:MRZKit` in the filter field of Logcat, and send us those lines:

```
I  activate: MRZKit 0.9.2, android 15 (API 35, Google Pixel 8), package name com.yourcompany.app, serial …XXXXX (27 characters), installation 1c9e02ab
I  asking the licence server: v1/activate
I  the licence server answered HTTP 403 in 212 ms
E  activation failed: the serial …XXXXX (27 characters) was not issued for package name com.yourcompany.app
E  scan refused: the licence is not activated (MRZLicense.activate has not succeeded yet). Further scans are refused without another line until this changes.
```

The log never holds anything read from a document, and of the serial only the last five characters. The debug level writes several lines per scan, so use the default in the build you publish.

## Support

Serials, licence questions and bug reports: open an issue in this repository or use the contact you received with your serial.
