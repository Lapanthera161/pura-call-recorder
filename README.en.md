# Pura Call Recorder 2.2.1 · test build 2212

**One paragraph per speaker turn.** Consecutive lines by the same speaker now appear together. Tap the speaker label to correct the entire paragraph or a single timed fragment. Saved transcripts work without running recognition again.

Pura adds punctuation to Russian transcripts and summary quotes on the phone, including saved results. Rules can miss questions conveyed by intonation.

If two people appear as three or more voices, listen to the lines first. Tap **Two people in this call**, select every voice that belongs to you and tap **Apply**. Check any suggestions from your voice sample. The other caller's name appears only if contact names are enabled and a match is available. The feature is unavailable for conferences. [Build map](single/README.md) · [Tests](TEST.md#сборка-2212)

This branch removes the three-minute transcription limit. Open a recording and tap **Transcript → Start transcription**. Keep the screen open until saving finishes. Reopening the same recording brings back the encrypted transcript, notes and speaker corrections. **Delete transcript** keeps the audio and voice profile. Removing a recording in Pura also removes its transcript. Clearing app data or uninstalling Pura removes all saved results.

## Stable release 2.2.0 · build 2202

The downloads and limitations below apply to the published version 2.2.0.

[Русский](README.md) · [Install](#installation) · [Wi-Fi auto-start](#wi-fi-auto-start) · [Troubleshooting](#troubleshooting) · [Source code](https://github.com/Lapanthera161/pura-call-recorder/tree/v2.2.0)

Record both sides of SIM calls on compatible Huawei phones using the built-in **Record** button. Recordings stay on the phone. Inspired by native call recording on Honor and Huawei through Android 12 and on the Huawei MatePad Mini running HarmonyOS 7.

**Author and developer — La_panthera.** Independent project.

**[Pura License](LICENSE)** · You can use Pura Call Recorder and Pura Start free of charge at home and at work. You can share official release links and redistribute unchanged release files for free with the license and required notices.

You need **prior written consent from La_panthera** to release your own app using protected Pura code or distribute a modified build, even for free. [Request permission](https://github.com/Lapanthera161/pura-call-recorder/issues). [Third-party components](https://github.com/Lapanthera161/pura-call-recorder/tree/v2.2.0/notices) retain their own licenses.

| Android phone | Windows x64 | Setup guides |
| --- | --- | --- |
| [Signed APK](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.0/Pura-2.2.0.apk) | [Pura Start](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.0/PuraStart-2.2.0-Windows-x64.zip) | [English PDF](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.0/Pura-2.2.0-Setup-EN.pdf) · [Русский PDF](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.0/Pura-2.2.0-Setup-RU.pdf) |

[Release notes](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v2.2.0) · [SHA-256 checksums](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.0/SHA256SUMS.txt) · [Wi-Fi library source](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.0/spake2-android-2.2.1-source.zip) · [Test report in Russian](TEST.md#сборка-2202) · [Third-party notices](https://github.com/Lapanthera161/pura-call-recorder/releases/download/v2.2.0/Pura-2.2.0-Notices.zip)

Get everyone’s consent before recording. Pura does not notify participants automatically. If you have a working Huawei HwCallRecorder, keep it. The two apps use the same package name with different signatures. You may be unable to restore the native module after uninstalling it.

## What’s new in 2.2.0

- **Offline Russian transcription.** Open a recording and select the transcript below the waveform. GigaAM runs locally on arm64 for recordings up to three minutes. Allow about 271 MB extra for model files on first use.
- **Speakers and My voice.** Continuous speech is grouped by speaker. Tap a line to listen or its label to correct it. Under Settings, read a short sample or select your own speech from one to three calls. A confident match can label you and show the other person’s name when contacts are enabled. The encrypted voice profile stays on the phone and can be deleted. Only the spoken sample needs microphone access.
- **Summary and calendar.** Review up to three original quotes, possible agreements and dates. Relative dates use the day of the call. Open a calendar draft, verify the time, choose a reminder and save it yourself. Pura sends no contact name or call text to the calendar.
- **Updates.** Set your preference separately on Android and Windows. Manual is the default. Notifications check the latest stable release once a day on launch. Automatic download adds a verified download, on unmetered networks only for Android. The Windows ZIP stays in memory until exit. Installation requires confirmation. GitHub sees your IP address.

> The transcript, summary and corrections disappear when you leave the transcript. The recording remains. Check important wording, speaker labels and dates against the audio. The in-app PDF still covers 2.1.0. Use the guides above for 2.2.0.

## Earlier changes in 2.1.1

- **Sync with Calls.** Save your mode. Between calls, open **Settings → Recording settings → Sync with Calls**. If Huawei lacks `enable_record_auto_key`, only **Create and verify** authorizes Pura to create it. Pura reads the value back. Automatic modes use `1`, manual mode and pause use `0`.
- **Diagnostics** show the latest check under **Huawei auto-recording status**. Check **Service connected** separately. Sync may affect call transfer. Before uninstalling, disable sync with the service connected and check the result. If the value still matches, Pura tries to restore the previous value or remove the setting it created.
- **Setup.** The service prepares `Sounds/CallRecord` before the first call. Updating in place preserves the trusted Wi-Fi auto-start configuration.
- **Windows.** Version 2.1.1 introduced a daily update check at startup. Upgrade both apps manually to move to 2.2.0.

### Device checks

On **Huawei Mate 80 Pro**, build 2111 returned `NO_VALUE`. After updating to 2112, the tester confirmed creation and saw automatic call recording shown as on in Huawei Calls. A repeat check read 1 and returned `UNCHANGED`.

For **Huawei nova 16s Pro (C636)** we inspected the firmware and found the recorder integration. Two-way recording on that model with build 2112 remains unverified.

<img src="docs/ui/wizard2103-en.png" width="216" alt="Setup wizard with Start setup button"> <img src="docs/ui/settings2103-en.png" width="216" alt="Language, Wi-Fi auto-start, Call shortcuts and Setup wizard"> <img src="docs/ui/about2103-en.png" width="216" alt="Version, build and English PDF under About">

## Installation

**Updating from 2.1.1?** Back up important recordings. Install the APK over Pura without uninstalling. Finish pairing, close Pura Start and replace it with the matching version. Keep Platform Tools 37.0.1. If your trusted Wi-Fi does not restore the service, run Pura Start over USB between calls. If you already have build 2202, no reinstall is needed.

1. Open the APK from Downloads in the owner profile. Open Pura and choose **Service connection** in the wizard. Tap **Start setup**. On upgrade, the wizard is available under **Settings → Setup wizard**. A separate Shizuku installation is unnecessary.
2. Select **Contact names** to display names and **Call log** to identify incoming and outgoing calls. You can enable both. For the player, grant access to **Internal storage → Sounds → CallRecord**. If the folder does not exist yet, start the service and tap Select CallRecord. File deletion requires separate access.
3. On the phone, open **Settings → About phone** and tap **Build number** seven times if Developer options are hidden. Under **System & updates → Developer options**, turn on all three switches — **Developer options**, **USB debugging** and **Allow ADB debugging in charge only mode**. Wording varies by firmware.
4. Go to **Settings → Apps → App launch**. Disable automatic management for Pura only. Under **Manage manually**, enable Auto-launch, Secondary launch and Run in background.
5. On a trusted Windows x64 PC with .NET Framework 4.8, extract Pura Start. The Windows executable is unsigned. Check the ZIP against the published SHA-256. Review [Google’s terms](https://developer.android.com/tools/releases/platform-tools) and download [Platform Tools 37.0.1 for Windows](https://dl.google.com/android/repository/platform-tools_r37.0.1-win.zip) separately if needed. Extract the entire `platform-tools` folder next to `PuraStart.exe`. Check for `platform-tools/adb.exe`.
6. Open Pura. Connect one unlocked phone with a USB data cable and select **Charge only**. **Cancel** the Huawei PC Manager prompt with the laptop. In the separate Android USB debugging dialog, authorize only your own trusted PC.
7. Run `PuraStart.exe` and wait for **Ready to record**. Set up Wi-Fi below if you wish. Unplug USB, wait 30 seconds and check **Pura → four dots → Diagnostics → Service connected**.

> Previously authorized computers can access a phone with debugging enabled, even in charging mode. On some firmware, disabling any of the three switches stops the service. Restoring the switches alone may not restart it. Run Pura Start again if needed. Disable debugging once you stop using Pura.

## Wi-Fi auto-start

Optional. You can always start via USB. Wi-Fi setup grants secure settings access and local ADB shell privileges. While wireless debugging is on, previously authorized devices may connect. Use only a trusted home WPA2 or WPA3 network.

1. Keep USB connected and the Pura home screen open. In Pura Start, click **Set up Wi-Fi**. Check the access point address against your router before trusting it and approving permissions.
2. Tap **Pair** on the phone within 90 seconds. If no prompt appears, open **Settings → Wi-Fi auto-start → Enter code** or **Pair again**. Enter the ten digits from the PC and tap **Pair**. Never share this code.
3. Wait for confirmation on your phone. Click **Finish** on the PC and verify wireless debugging is off. If you cannot confirm that, disconnect Wi-Fi and check the setting.
4. Unplug USB, reboot, unlock and wait for the same Wi-Fi network. After a minute check the service. Once the service is running, recording works without USB or Wi-Fi. Outside your trusted network, use USB to restart.

<img src="docs/ui/start2112-en.png" width="356" alt="Pura Start showing Ready to record, Set up Wi-Fi and Revoke access">

To reuse a valid pairing, tap **Enable with the saved key**. To revoke access, turn off auto-start in Pura and select **Revoke access** in Pura Start over USB. Android stores trust for the network and key separately.

## Recording and playback

- Under **Settings → Recording settings**, choose Manual, All calls, Selected contacts and numbers, or Not in contacts. Save and confirm automatic recording if selected. In manual mode, tap **Record** in the Huawei dialer after the other person answers. Check the timer and both voices in a test call.
- Tap play on the right to listen in the list. Tap the title for the full player at the same position. It supports tags, speed controls and silence skipping. Long-press to select files. Original M4A filenames may expose a phone number when shared.
- Under **Settings → Call shortcuts**, choose the player, the list or both. Grant CallRecord access. Under **Accessibility → Installed services** or **Downloaded apps**, enable **Pura · Call shortcuts** and go back. This optional service checks the Recorder window and presses Back to switch to Pura. It does not read text. Recording and playback within Pura work without it.
- In Calls, tap play beside a specific call or use the four dots → **Call recordings**. Huawei decides which calls show a play icon. For Russian numbers, dialing 8 when a contact is saved with +7 may hide the icon. Pura can group both formats under **Details → All recordings for this number**.

## Troubleshooting

If Pura Start reports RNDIS, disconnect PC Manager, USB tethering and screen sharing, reconnect using Charge only, then retry. Check all three developer switches and the App launch settings. If the service or recording stops, choose **Diagnostics → Copy report** before restarting. Pura Start has its own **Copy report** button. Review the text before sharing. Neither report needs phone numbers, pairing codes or audio.

On Pura 90s Pro Max with EMUI 16 (C10), trusted Wi-Fi recovery after reboot and two-way SIM call recording were verified with [build 2103](TEST.md#сборка-2103).

## How Pura started

[Pura 1.0.0](https://github.com/Lapanthera161/pura-call-recorder/releases/tag/v1.0.0) used a separate [Shizuku](https://github.com/RikkaApps/Shizuku) app (Apache 2.0), distributed as [thedjchi’s build](https://github.com/thedjchi/Shizuku/releases/tag/v13.7.0-thedjchi). The integrated recorder now uses AIDL 13.1.5 and adapts the UserService approach from [Shizuku API](https://github.com/RikkaApps/Shizuku-API) by RikkaW and contributors ([MIT](https://github.com/RikkaApps/Shizuku-API/blob/master/LICENSE)). Thank you to both projects. Pura adds Huawei dialer integration, call log shortcuts and automatic recording status sync, including support for a missing setting on Mate 80 Pro. There is no need to install Shizuku separately. [Component notices](https://github.com/Lapanthera161/pura-call-recorder/tree/v2.2.0/notices).

## What’s next

We plan to test longer calls with headsets and service recovery on more Huawei firmware versions. We are also exploring separate controls for messenger calls and whether Android permits capture of both voices. This release supports SIM calls only. There is no timeline for messenger support.

[Version history](VERSIONS.md) · [Code map](https://github.com/Lapanthera161/pura-call-recorder/blob/v2.2.0/single/README.md) · [Report an issue](https://github.com/Lapanthera161/pura-call-recorder/issues). Build the tagged source with `single/Build.ps1`. The default branch retains the original 1.0.0 code.
