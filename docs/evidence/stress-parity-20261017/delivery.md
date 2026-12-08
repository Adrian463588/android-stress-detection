# Verified delivery — 18 October 2026

- Branch: `android-devsecops-20260808`.
- Code/spec/evidence commit: `52f67398206ce5dc12b85e11210442cd7658cdb5`.
- `git ls-remote` confirmed the pushed branch and tag `android-v0.1.5` at that
  exact code commit before this documentation-only receipt update.
- [Published prerelease](https://github.com/HRVSkripsi/CleaningDataAdrian/releases/tag/android-v0.1.5),
  with `isDraft=false`, targets that code commit. No remote build was used.
- [Phone APK](https://github.com/HRVSkripsi/CleaningDataAdrian/releases/download/android-v0.1.5/app-production-debug.apk):
  version 0.1.5 / code 6, 253,430,766 bytes.
- GitHub reports the uploaded APK digest as
  `073531f002e8f9a41fd600a0629b43916331c0bac0ccb68cff7abafae9f838d3`.
- `gh release download` independently retrieved the APK and checksum asset into
  a new private backup directory. `certutil -hashfile ... SHA256` matched the
  local build, GitHub digest, published checksum file, and Xiaomi installed
  `base.apk` hash (`adb shell toybox sha256sum`). Downloaded size also matches.
- [Published SHA-256 file](https://github.com/HRVSkripsi/CleaningDataAdrian/releases/download/android-v0.1.5/SHA256SUMS-0.1.5.txt)
  and [repository checksum record](SHA256SUMS-0.1.5.txt) agree.
- The repository is private; download access requires an authorized account.
- Existing 0.1.4/older download links remain in the Android README. The pulled
  pre-update 0.1.4 APK and device evidence remain private outside Git.
- Companion Watch 0.1.1 is unchanged; no new Watch binary is published here.

Preflight checked the branch, intended file list, diff/stat, whitespace and
explicit secret patterns. Only the 35 scoped code/spec/documentation files were
included in the code commit. Eleven pre-existing, untracked permission PNGs
were left untouched. This follow-up records delivery and measured parity/limits;
it does not modify the tested application or model artifacts.

The release is a debug prototype, not complete physical/clinical acceptance.
See the [acceptance matrix and open items](acceptance.md#acceptance-checklist):
fresh capture NO_GO, IR gap, Red duplicate-boundary follow-up, short-gap timing,
model generalization and unrelated full-app/accessibility acceptance remain
explicit. No release publication or unit-test pass overrides those conditions.
