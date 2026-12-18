# Lord of the Buttons

One button to rule them all.

Lord of the Buttons is an Android app that starts and stops video on many phones with one press.
The app is for band sessions where many phones record the same take.

<img src="docs/screenshot.png" alt="The app screen with the ring button and two camera phones in the Nazguls list" width="320">

The screenshot shows the remote phone with two camera phones that have a connection.

## How it works

The app makes one Android phone a Bluetooth Low Energy shutter remote.
This phone is the remote phone.
Each phone that records video is a camera phone.
A camera phone connects to the remote phone as it connects to a Bluetooth shutter button.

A press on the ring sends a volume-up key to all connected camera phones.
The stock camera app on each camera phone starts or stops the video when it receives this key.
The camera phones need no app installation.
The app needs no Wi-Fi network and no internet connection.

## Requirements

- One Android phone with Android 9 or later for the remote phone.
- A remote phone that supports the Bluetooth Low Energy peripheral role. The app shows a message if the phone does not support this role.
- Camera phones with iOS or Android and a stock camera app that records on a volume key.
- JDK 17 and the Android SDK platform 35 for the build.

## Build and installation

1. Connect the remote phone to the computer with a USB cable.
2. Set `JAVA_HOME` to a JDK 17 folder.
3. Set `ANDROID_HOME` to the Android SDK folder.
4. Build the app:

   ```bash
   ./gradlew assembleDebug
   ```

5. Install the app:

   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## Preparation of a camera phone

Do this procedure one time for each camera phone.

1. Open the app on the remote phone.
2. Give the Bluetooth permission to the app.
3. Open the Bluetooth settings on the camera phone.
4. Select the name of the remote phone in the list of devices.
5. Accept the pair request on the two phones.
6. Make sure that the camera phone shows in the Nazguls list of the app.

On an Android camera phone, open the camera settings and set the function of the volume key to video or shutter.

## Operation

1. Open the app on the remote phone.
2. Open the camera app in video mode on each camera phone.
3. Make sure that each camera phone shows in the Nazguls list with a connection.
4. Press the ring to start the video on all camera phones.
5. Press the ring again to stop the video on all camera phones.

Each camera phone saves its clip in its own gallery.

To send a press to one camera phone only, tap its card in the list.
Use this tap to test a connection, or to correct a camera phone that is out of step.

To remove a camera phone from the list, push its card to the side and select Remove.
To add this camera phone again, remove the remote phone in the Bluetooth settings of the camera phone.
Then do the preparation procedure again.

## Limits

- The camera phones send nothing back to the app. The app does not know if a camera phone records.
- A press is a toggle. A camera phone that does not receive a press is out of step with the other camera phones.
- The camera app must be open on the camera phone. A locked camera phone ignores the press.
- The camera phones can start at different moments. Align the clips with the audio in the video editor.
- Android limits the number of Bluetooth connections. The test of this app used two camera phones.

## Tests

```bash
./gradlew testDebugUnitTest
```

The unit tests examine the report data and the logic of the phone list.
The Bluetooth connection has no automatic test.

## Font license

The app uses the Ringbearer font by Pete Klassen.
The license permits private use only.
The license does not permit commercial use.
The license permits distribution only with the full original archive.
The folder `third_party/ringbearer` contains this archive.

## Design documents

The folder `docs/superpowers/specs` contains the design specification of this app.
The folder also contains a different design that uses a laptop and a Wi-Fi network.
That design is not in use.
