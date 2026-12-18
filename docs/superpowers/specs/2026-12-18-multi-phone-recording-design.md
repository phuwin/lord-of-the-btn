# Multi-phone recording design

Date: 2026-12-18

## Problem

The band records each session with many phones.
A person must press the record button on each phone for each take.
This work uses time, and the clips have no common names.

## Goal

One button on a laptop starts and stops the recording on all phones.
The laptop receives all clips and gives them a common take name.

## Constraints

- The phones are a mix of iPhone and Android phones.
- The shoot location has a Wi-Fi router and no internet connection.
- A laptop is present at each shoot.
- The necessary video quality is 1080p with automatic exposure.
- Some phone stands permit only the front camera. Other phone stands permit only the back camera.
- The phones must not need an app installation.

## Terms

- Server: the Node program that operates on the laptop.
- Control page: the web page that the operator uses on the laptop.
- Camera page: the web page that each phone opens.
- Take: one recording that starts and stops on all phones together.
- Chunk: one part of a clip that contains approximately one second of video.
- Tile: the rectangle on the control page that shows the status of one phone.

## Architecture

The system has three parts.

### Server

The operator starts the server with one command.
The server supplies the control page and the camera page through HTTPS.
The server uses a self-signed certificate, because the browser permits camera access only on a secure page.
The server sends messages between the control page and the camera pages through WebSocket connections.
The server writes each chunk that it receives to a file on the laptop disk.

### Control page

The control page shows these items:

- A QR code that contains the address of the camera page.
- A grid that has one tile for each phone.
- A text field for the take name.
- One button that starts and stops the take.

Each tile shows these items:

- The last picture from the phone.
- The phone name.
- The camera that the phone uses, front or back.
- The battery level, if the browser on the phone supplies it.
- A red mark while the phone records.
- A red border when the phone has no connection.

### Camera page

The camera page uses HTML and JavaScript without a framework.
The camera page shows the camera picture, a name field, and a camera selector.
The camera page stores the phone name and the camera selection in the browser storage.
The camera page uses the Wake Lock API to keep the phone screen on.

## Phone preparation

1. The user scans the QR code with the phone.
2. The user accepts the certificate warning one time.
3. The user types a phone name, for example "drums".
4. The user selects the front camera or the back camera.
5. The user puts the phone on the stand.

## Take sequence

1. The operator types a take name or keeps the automatic take number.
2. The operator presses the Record button.
3. The server sends a start message with a start time that is 0.5 seconds in the future.
4. Each phone starts the recording at the start time.
5. Each phone sends one chunk to the server each second.
6. The server adds each chunk to the file for that phone.
7. Each phone sends one small JPEG picture each second for its tile.
8. The operator presses the Stop button.
9. Each phone sends the last chunk.
10. The server closes the files.

Each phone measures the difference between its clock and the server clock before the take.
The phone uses this difference to calculate the local start time.
The expected start difference between phones is 0.1 to 0.2 seconds.
The video editor aligns the clips with the audio.

## Files

The server writes one folder for each take.
The file name is the phone name.

Example: `recordings/2026-12-18/take-03/drums.mp4`

An iPhone supplies an MP4 file.
A recent Android Chrome version supplies an MP4 file.
An old Android Chrome version supplies a WebM file.
If the video editor rejects WebM files, a separate ffmpeg command can convert them.

## Failure conditions

| Condition | System response |
|---|---|
| A phone loses the Wi-Fi connection during a take. | The tile shows a red border. The phone continues the recording and keeps the chunks. The phone sends the chunks after it connects again. |
| The camera page closes or the phone locks during a take. | The tile shows a red border. The server keeps the chunks that it received before the failure. |
| No phone is ready. | The control page disables the Record button. |
| A phone is not ready. | The tile shows the cause, for example "no camera permission". |

## Build sequence

1. Test the chunk recording on one iPhone and one Android phone. This test is first because it is the largest risk.
2. Write the server and the file assembly with automated tests.
3. Write the control page and the tiles.
4. Test the full system with all phones on the Wi-Fi router of the band.

## Tests

- Automated tests examine the file assembly. The tests send chunks in sequence and compare the file with the input.
- Automated tests examine the message flow between the control page and the camera pages.
- A manual test on real phones examines the camera, the recording, and the screen lock.

## Risks

- Safari on iPhone may not supply chunks that the server can join into a valid MP4 file. Build step 1 tests this risk.
- A long take may fill the phone memory if the phone has no connection for a long time.
- Many phones on one router may decrease the upload speed. The 1 picture each second rate for tiles keeps this load low.

## Not in this design

- Smooth live video on the control page.
- A Record button on a phone.
- 4K video.
- Manual exposure and manual focus.
- Automatic conversion of WebM files.
