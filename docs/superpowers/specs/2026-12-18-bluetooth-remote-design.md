# Bluetooth remote design

Date: 2026-12-18

This spec replaces the laptop design in `2026-12-18-multi-phone-recording-design.md`. The laptop design stays in the folder as a parked document.

## Problem

The band records each session with many phones. A person must press the record button on each phone for each take. This work uses time, and the clips have no common start.

## Goal

One press on one Android phone starts the recording on all other phones. A second press stops the recording on all other phones. The other phones use the camera app that the manufacturer supplies.

## Constraints

- The camera phones are a mix of iPhone and Android phones.
- The camera phones do not install an app.
- The shoot location has no laptop and no internet connection.
- Some stands permit only the front camera. Other stands permit only the back camera. The operator selects the camera in the camera app.

## Terms

- Remote phone: the Android phone that operates the app.
- Camera phone: a phone that records video with its camera app.
- Remote role: the Bluetooth Low Energy function in which a device sends key presses to a phone. The Bluetooth standard names this function HID over GATT.
- Press: one "volume up" key message, which contains a key down event and a key up event.
- Pair: the procedure in Bluetooth settings that connects a camera phone to the remote phone for the first time.

## Mechanism

The camera app on iPhone and on Android starts a video when the user presses the volume up key. The camera app stops the video on the subsequent press. A Bluetooth shutter remote uses this behavior. The app gives the remote role to the remote phone. Thus each camera phone sees the remote phone as a shutter remote.

Bluetooth Low Energy permits one device to hold connections to many phones at the same time. Thus the app sends the press to all camera phones in one operation.

## Architecture

The system has one part: an Android app on the remote phone. The app uses Kotlin and the Android Bluetooth interfaces. The system has no server and no network connection.

### App components

- Support check: examines the remote phone at the start. It tells the operator if the phone does not support the remote role.
- Advertiser: makes the remote phone visible to other phones with the name "onlyCam".
- Remote service: supplies the HID service, the device information service, and the battery service to each camera phone. It keeps the list of connected camera phones.
- Press sender: sends the press to one camera phone or to all connected camera phones.
- Screen: shows the list of camera phones, the main button, and the timer.

### Screen

- A list of the camera phones, with the name of each phone.
- A red mark on a camera phone that has no connection.
- The number of connected camera phones.
- One large button that sends the press to all connected camera phones.
- One small button for each camera phone. This button sends the press to that phone only.
- A status text: "Recording" or "Stopped".
- A timer that shows the time since the last press of the large button.

The status text is an estimate. The camera phones do not send their recording status to the app.

## Preparation of a camera phone

The operator does this procedure one time for each camera phone.

1. Open the app on the remote phone.
2. Open the Bluetooth settings on the camera phone.
3. Select "onlyCam" and accept the pair request.
4. Make sure that the app shows the name of the camera phone.
5. On an Android camera phone, open the camera settings. Set the function of the volume key to "record video" or "shutter".
6. Set the automatic screen lock to the longest time or to "never".

At subsequent sessions, the camera phone connects to the remote phone automatically.

## Take sequence

1. The operator opens the app on the remote phone.
2. The operator opens the camera app on each camera phone.
3. The operator selects the front camera or the back camera and selects the video mode.
4. The operator puts each camera phone on its stand.
5. The operator makes sure that the app shows all camera phones as connected.
6. The operator presses the large button. Each camera phone starts the recording.
7. The operator makes sure that each camera phone shows its recording indication.
8. The operator presses the large button again. Each camera phone stops the recording.

Each camera phone saves its clip in its own gallery.

## Failure conditions

| Condition | System response | Operator action |
|---|---|---|
| The remote phone does not support the remote role. | The app shows a message at the start and disables the large button. | Use a different Android phone as the remote phone. |
| Bluetooth is off or the permission is not given. | The app shows the cause and a button that opens the settings. | Set Bluetooth to on and give the permission. |
| A camera phone loses the connection. | The app shows a red mark on that phone. The app keeps the phone in the list. | Move the phone nearer. The phone connects again automatically. |
| A camera phone does not receive a press. | The app does not know this. That phone records when the other phones stop. | Press the small button of that phone one time. |
| The camera app closes or the screen locks. | The app does not know this. The press changes the volume and no recording starts. | Open the camera app again. |
| No camera phone has a connection. | The app disables the large button. | Connect a camera phone. |

## Build sequence

1. Write a test app that has the remote role and one button. Test it with one iPhone and one Android phone. This step tests the largest risk. Work stops here until the two phones record.
2. Add the connections to many camera phones and the list on the screen.
3. Add the small buttons, the status text, the timer, and the red mark.
4. Do a full test with all phones of the band.

## Tests

- Unit tests examine the report data of the press and the logic of the phone list. These tests do not use Bluetooth.
- A manual test on real phones examines the pair procedure, the press, and the connection after a restart of the app.
- The full test measures the difference between the start times of the clips.

## Risks

- Some Android phone models do not support the remote role, or they support only a small number of connections. Build step 1 tests this risk on the remote phone of the band.
- An iPhone can refuse the remote phone as a shutter remote. Build step 1 tests this risk.
- The camera phones can start at different times. The expected difference is 0.1 to 0.3 seconds. The video editor aligns the clips with the audio.
- The press is a toggle. A missed press puts one camera phone out of step with the other phones. The small button corrects this.

If build step 1 fails, the alternatives are classic Bluetooth with one connection at a time, or an ESP32 board that has the remote role.

## Not in this design

- Take names and automatic file names.
- A picture from each camera on the remote phone.
- Transfer of the clips to one device.
- A feedback signal from the camera phones.
- An app for iPhone.
