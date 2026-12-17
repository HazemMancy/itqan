# Releasing a new version

Every release must be signed with the same key, or phones that have Itqan cannot update. The key is not in this repository.

## One-time setup: repository secrets

In GitHub: Settings → Secrets and variables → Actions → New repository secret. Add four secrets:

| Secret | Value |
| --- | --- |
| `ITQAN_KEYSTORE_BASE64` | the release keystore file, base64-encoded (`base64 -w0 itqan-release.jks`) |
| `ITQAN_KEYSTORE_PASSWORD` | the keystore password |
| `ITQAN_KEY_ALIAS` | `itqan` |
| `ITQAN_KEY_PASSWORD` | the key password |

To get the base64 text of the keystore:

- Windows (PowerShell): `[Convert]::ToBase64String([IO.File]::ReadAllBytes("itqan-release.jks")) | Set-Clipboard`
- macOS: `base64 -i itqan-release.jks | pbcopy`
- Linux: `base64 -w0 itqan-release.jks`

Keep a private backup of the keystore and its passwords. If the key is lost, existing installs can't be updated; users would have to uninstall and reinstall.

## Each release

1. Raise `itqan.versionName` in `gradle.properties` (for example `1.0.1`). The versionCode is derived from it.
2. Add a `## 1.0.1` section to `CHANGELOG.md`. Its text becomes the release notes that the app shows. End it with one line on the open-issues list (`OPEN-ISSUES.md`): how many items are open now, how many this release closed, by type. Rebuild the list first with `python3 tools/open-issues/build.py REVIEW_DIR .`.
3. Merge to `main`. (Pushing a `v1.0.1` tag also works.)
4. The **Release** workflow sees that 1.0.1 has no release yet, runs the tests, builds and signs `itqan-1.0.1.apk`, writes `itqan-1.0.1.apk.sha256` and publishes the GitHub release with both files.

The app's updater reads `releases/latest`, so drafts and pre-releases are ignored. A release without the `.sha256` file is refused by the app.

## Preview builds

If the `ITQAN_KEYSTORE_BASE64` secret is missing, the workflow publishes a pre-release named `v<version>-preview` instead. It is the debug build, signed with a temporary key, installs as a separate app named "Itqan (preview)", and never updates itself. The in-app updater ignores pre-releases. Once the secret is added, the next push to `main` publishes the signed release.
