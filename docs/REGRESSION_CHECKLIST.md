# CASPER regression and release checklist

This checklist is the release gate for the local-first Android rebuild. A successful Gradle build is necessary but does not replace device testing.

## Preserve existing working behavior

- [ ] Install over the existing CASPER build without clearing app data.
- [ ] Confirm Room conversations, saved memories, avatar selection, voice settings, provider selection, server URL, and app preferences remain available.
- [ ] Open Android Accessibility settings from CASPER and confirm the CASPER screen-reader service is listed and can be enabled.
- [ ] With the service enabled, navigate between screens and confirm visible, non-password text reaches CASPER's screen-text panel.
- [ ] Confirm password fields are never included in captured text.
- [ ] Confirm the screen-reader service still works after force-stop/relaunch and device restart.
- [ ] Confirm screen text is not silently uploaded; only send it when the user explicitly invokes an action.

## Chat and AI providers

- [ ] Switch between CASPER and ChatGPT using شو شو.
- [ ] Confirm provider choice persists after app restart.
- [ ] Confirm CASPER cloud requests use the configured server and device binding.
- [ ] Confirm a rejected device binding shows the server's safe diagnostic detail (not a misleading generic provider error).
- [ ] Confirm ChatGPT requests use server-side credentials only; no provider secret is embedded in the APK.
- [ ] Confirm a ChatGPT upstream failure is surfaced and does not silently fall back to a local answer.

## GEMI and diagnostics

- [ ] Open GEMI and confirm the local crash log is preloaded.
- [ ] Confirm logs remain local until the user explicitly sends a report.
- [ ] Trigger a controlled test error and verify it is recorded and readable.
- [ ] Confirm diagnostic responses distinguish verified facts from hypotheses.
- [ ] Confirm file changes require an explicit approval step and preserve a backup/diff.

## Local inference and workspace

- [ ] Confirm the local model catalog and model storage are accessible.
- [ ] Confirm an installed compatible GGUF model can be selected and used.
- [ ] Confirm the workspace keeps immutable revisions and can restore a backup.
- [ ] Confirm workspace operations cannot overwrite the installed app or unrelated user files.

## Updates and installation

- [ ] Check for an update without downloading or installing an unrelated/older build.
- [ ] Verify the downloaded APK's package name, signing certificate, version, and integrity before offering installation.
- [ ] Confirm Android's standard package-installer consent flow is used.
- [ ] Confirm updating preserves app data and that downgrade/incompatible-signature cases are handled clearly.
- [ ] Document that standalone Android code/resource components cannot be installed as arbitrary files. Use a supported modular delivery design (such as Play Feature Delivery) or a verified full-APK update.
- [ ] Test the in-app update flow from a published release, not only a CI artifact.

## Release gate

- [ ] ./gradlew --no-daemon testDebugUnitTest assembleDebug succeeds on the final commit.
- [ ] Inspect the final APK manifest and verify the accessibility service and FileProvider declarations.
- [ ] Complete the device checks above on a real Android device.
- [ ] Publish a clearly versioned release APK only after all required checks pass.
- [ ] Keep the previous known-good APK and a data backup available for recovery.
