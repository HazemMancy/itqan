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

## Updates reach phones by themselves

From 1.18.0 the app installs a new release by itself, so a mistake in one reaches everybody. `data/catalog.json` on `main` holds the two brakes, and a phone reads it before each download and each install:

- `app.waitHours` (24): a release reaches phones by itself only this long after it was published. The button in Settings doesn't wait, so a release can be tried on one's own phone first.
- `app.stop`: versions that no phone may download or install. To stop a release, add its number and push: `"stop": ["1.18.1"]`. Phones that already have it keep it (Android can't go back a version): publish a higher one.

`targetSdk` must stay within what Android asks of an app that updates itself without a question (see `PackageInstaller.SessionParams.setRequireUserAction`), or phones will ask again.

## Newer data without a release

`items` in the same file lists newer copies of the app's data. Keys: a pack's folder (`hadith`, `hadith-more`, `rijal`, `rijal-more`, `isnad`, `sharh-fath`..., `tafsir/saadi`...), `file:<path in assets>` for the texts in `DataFiles`, `adhan:<id>`.

```json
"tafsir/saadi": {
  "version": 2, "name": "saadi-v2.db",
  "urls": ["https://raw.githubusercontent.com/HazemMancy/itqan/resources/tafsir/v2/saadi-v2.db.gz"],
  "gzBytes": 0, "gzSha256": "", "bytes": 0, "sha256": ""
}
```

- `version` must be higher than the copy's in the app. Without `gzBytes` and `gzSha256` the address is the file itself. Only addresses in this repository are taken.
- `with` names the parts a copy goes with and their lowest versions; they go in together or not at all. The narrator links and the unsettled list count places in the hadith texts, the sharh index names entries of the sharh packs, and the Taqrib's years belong to one `rijal` pack (whose file name they hold): a new copy of one needs the others checked and named here.
- Ids of hadiths, narrators and entries must stay as they are: readers' marks and the links use them.
- To undo a copy, list the old file again under a higher version.
- When a later app version brings the same file, keep its name and version, so phones that have it don't download it again. When a file in `DataFiles` changes in the app, raise its version there.

## Preview builds

If the `ITQAN_KEYSTORE_BASE64` secret is missing, the workflow publishes a pre-release named `v<version>-preview` instead. It is the debug build, signed with a temporary key, installs as a separate app named "Itqan (preview)", and never updates itself. The in-app updater ignores pre-releases. Once the secret is added, the next push to `main` publishes the signed release.
