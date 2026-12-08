# Easycontrol EN Wave 1 changes

- Added a GitHub Actions build, CJK gate, APK signing and verification, artifact upload, and tag release.
- Set the application ID to `io.github.nashthuo.easycontrol` and the label to Easycontrol EN. Set both build versions to `10012` / `1.0.12-en`.
- Ported matching English strings from upstream [10507](https://github.com/mingzhixian/Easycontrol/releases/tag/10507) and translated the remaining app UI, diagnostics, and server text.
- Kept the base Chinese strings in `values-zh`, forced English in activities and overlay inflation, and added the CJK source check.
- Kept the upstream README credit and added a short fork section.
- Showed phone approval instructions during ADB public-key auth and allowed 60 seconds for the reply on the same connection.
- Added plain-English connection, authorization, and server startup errors.
- Added a per-session display guard that restores normal power on server pipe EOF, including when the main server gets SIGKILL.
- Ported scoped server exit and adapted the backlight restore fix from upstream [10402](https://github.com/mingzhixian/Easycontrol/commit/991295d).
- Ported replacement of a previous session for the same saved device and the startup dimension check from upstream [10313](https://github.com/mingzhixian/Easycontrol/commit/e0b25efd945def57a0ffae2be075a8d831c06ab0).
- Ported default AVC decoder selection for unknown decoder names from upstream [10370](https://github.com/mingzhixian/Easycontrol/commit/2bee94bfe115309bbe7c8e552ef6279988e98d61). Try another compatible AVC decoder if default setup fails.
- Adapted the white-screen startup fix from upstream [10402](https://github.com/mingzhixian/Easycontrol/releases/tag/10402) for the fork's AVC-only stream. Send the codec setup and first sync frame explicitly, then submit packets in receive order and time out if the decoder produces no frame.
- Ported idempotent client close, error-driven reconnect, and bounded startup waits from upstream [10502](https://github.com/mingzhixian/Easycontrol/commit/c33a27f41687aac7cb6f429f5e685335c8033aa6).
- Made ADB stream close wake blocked readers. Bounded connection and stream-open waits, validated packet lengths, capped stream buffers, and installed the versioned server file after a successful upload.
- Kept the server in its ADB shell until session teardown and used a separate socket per attempt.
- Timed out optional Opus setup and kept video available if audio negotiation failed.
- Opened the default device on app launch after overlay permission is available. Added a switch that defaults to on.
- Added Volume up, Volume down, Power, and Wake to the mirror controls. Added a persistent Close and showed controls for three seconds after opening.
- Kept the mirror window visible during retry, with a tap to cancel. Used delays of 2, 4, 8, 16, then 30 seconds for up to ten minutes.
- Saved an optional fallback address per device with a version 1 to version 2 database migration. Tried the primary address before the fallback on initial connection and retry.

## Review fixes (Claude, 2026-11-25)
- CI: call sdkmanager by full path; build the server and the app in two Gradle runs.
- Display guard runs as `ec_display_guard`, so the stock app's `grep easycontrol | kill` cannot stop it; a hung guard is destroyed before restore.
- adb stream open waits 10 s (was 1 s), for Wi-Fi power save and Tailscale relays.
- versionCode adds the CI run number, so each build pushes a fresh server jar to the phone.
- A decoder error after video starts now reconnects instead of ending the session.
- Decoder input buffer sized for large key frames.
- Known behaviour: after a Power or Wake press, "turn off phone screen" stays paused for the rest of that session.
- Startup sends the first frame when SPS, PPS and the IDR arrive in one buffer (Qualcomm OMX); the loop reads the NAL types, not only the flags.

## Wave 2

- Docked the mirror control bar on the side with free space (right in landscape, bottom in portrait). It never hides. Added Fit to screen and Rotate phone (control message 6; the server restores the phone rotation settings on exit).
- Saved the floating window position and size per tablet orientation.
- LAN scan reads the subnet from the Wi-Fi network (not the Tailscale VPN), probes with normal routing, and skips the tablet itself.
- Reuse the live ADB transport for the same address and close the mirror streams between attempts.
- Add a live Sync clipboard setting for both directions. It defaults to on.
- Prefer hardware AVC decoders in Auto mode, offer a manual choice, and retry codecs without rejected latency hints.
- Use the display guard to restore the previous size and density, including overrides, when the server ends.
- Save an optional app package per device and mirror it on a virtual display with touch and key input. Fall back to the whole screen if Android cannot start the app display.
- Prevented device-row long-presses from opening a mirror and ignored repeat opens for the same device within one second.
- Added opt-in Tasker broadcasts to open or close mirrors and send keys, with Power blocked.
- Added a Wi-Fi subnet scan for port 5555 in the add and edit device dialog.
- Added file transfer to the phone's Download folder from the device menu and Android share sheet, with a 512 MB limit.

## Wave 3a

- Added Black screen (`BlackScreenActivity`) and Night clock (`NightClockActivity`) for a tablet with no working power button. Both are full screen, immersive sticky, keep the screen on, and set the brightness of their own window only (0.0 and 0.02). No system setting, wake lock, alarm or device admin is used. Any touch or key down ends them, and the event does not reach the app below. Night clock shows HH:mm (24 h), the date and the battery percent in dim red-grey, moves a few dp each minute, and updates on `ACTION_TIME_TICK`.
- Both activities use `singleTask`, `excludeFromRecents`, `noHistory`, their own task affinity and `exported="true"`, with no launcher entry. They are static shortcuts (`res/xml/shortcuts.xml`) and can be pinned from Settings ("Add Black screen to home", "Add Night clock to home") with `ShortcutManager.requestPinShortcut`. They send no key and start no mirror, so the automation gate is not involved.
- Added `AddressFinder` and the pure `AddressPlan`. Each connection attempt, including every reconnect try, builds the list: first address, fallback address, Wi-Fi gateway on the saved port (phone is the hotspot), last good address. It probes them together (TCP, 1.5 s), uses the first in list order that answers, and scans the own /24 on the saved port (at most 4 s) only when none answers.
- Safety: the phone serial (`ro.serialno`) is saved at the first good connection on address 1 or 2. An address that is not 1 or 2 is used only when the adb device on it has that serial; a different or unreadable serial closes the link and the next candidate is tried. Without a saved serial only addresses 1 and 2 are used. Such addresses never get an approval prompt from this tablet (`Adb.connect(..., askApproval=false)`). The serial is never logged.
- Database version 4 adds `serial` and `lastAddress` and keeps every row. The edit dialog keeps both values unless an address was changed.
- File send uses the same finder.
- `tools/AddressPlanSelfTest.java` is a plain `main` self-test of the pure rules (no device, no library).
- Behaviour change: a failure after the link opened but before the first video frame no longer jumps to the fallback address inside the same open. The finder already tried every candidate before connecting.

## Wave 3a review fixes (1.0.14-en)

- Black screen and Night clock close every open mirror when they start (`Client.releaseAll()` in `BlackScreenActivity.onStart`). Before, a full mirror that lost focus became a floating overlay window: it drew over the black screen, kept the screen on, took touches and decoded video all night. To mirror again after the clock, open the phone from the device list.
- The finder saves the Wi-Fi gateway of each good connection (`lastGateway`, database version 5, which only adds a column and keeps every row). The last good address (candidate 4) and the subnet scan are used only while the current Wi-Fi gateway equals the saved one. The tablet signs its adb key for a host before it can read the serial, so on another network it no longer signs for strangers. The gateway host itself (the phone is the hotspot) is still tried on any network.
- Known behaviour: after a connection on the phone's hotspot, the saved gateway is the hotspot. Back on the home Wi-Fi, the last address and the scan stay off until address 1 or 2 connects there once.
- The subnet scan covers only the tablet's own subnet and never more than its /24 (`AddressPlan.scanRange`). A prefix below /16 or above /30 scans nothing. This applies to the finder and to the scan button in the device dialog.
- A new adb transport replaces the live one only after the finder proves it (connected, right serial). Before, the old good link was closed as soon as a new candidate started to open. A transport that is still opening is closed on cancel, timeout or release.
- Second review (Codex) fixes: the pending transport belongs to its own attempt, so a stale worker cannot clear a newer attempt's link. A timeout drops the reusable transport only when that attempt was using it. What the finder learns (serial, last address, gateway) is saved in one write, and only while the saved row still has the addresses of that connection (an edit to another phone during a connection is not overwritten).
- CI runs `tools/AddressPlanSelfTest.java`, now with checks for the same-network rule and the scan range.
