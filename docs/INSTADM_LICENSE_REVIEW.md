# InstaDM combined Android build: preliminary licensing and release review

**Status: review incomplete; no combined APK is approved for distribution.** This is an engineering inventory, not legal advice. The pinned source is GoldRift/InstaDM commit `58362f7e5ba498815726a18f22d08f94360d8939`. Its `NOTICE` states AGPL-3.0-or-later, and its Go core links `go.mau.fi/mautrix-meta`, also listed by upstream as AGPL-3.0-or-later. The app builds the Go core into a gomobile AAR and packages it in the same APK. Do not assume that reflection or the on/off switch avoids copyleft requirements for this combined work. Scope and compatibility need a qualified review.

## Evidence retained

- The pinned upstream `LICENSE`, `NOTICE` and `THIRD_PARTY_NOTICES.md` are reproduced verbatim under `third_party/instadm/` with their origin. The upstream notices say their Go table describes `igcli`, not necessarily the exact mobile-linked dependency graph.
- The pinned Go module inputs are `go-core/go.mod` and `go-core/go.sum` at the upstream commit. They include an explicit replacement of `github.com/imroc/req/v3` with `github.com/beeper/req/v3`. The upstream notices identify AGPL, MPL-2.0, Apache-2.0, MIT, BSD and other licenses; some require further notice/license text. That list has not been independently audited against the mobile AAR.
- MAGIN X Android dependencies come from `maginx/build.gradle.kts` and `gradle/libs.versions.toml`. Transitive dependencies and bundled assets need their own license/notice and compatibility inventory; upstream InstaDM's Android table is not a MAGIN X inventory.
- This repository currently has no top-level license granting rights in MAGIN X. A public source repository by itself is not an AGPL license grant. The rights holders' authorization is needed before promising to license any covered MAGIN X work under AGPL. Do not add a blanket license on their behalf.
- `maginx/src/main/assets/knowledge/psych2e.md` identifies third-party material as CC BY-NC-SA 4.0; assess how that material is packaged and licensed separately, its attribution and noncommercial/share-alike obligations, and its relationship to the combined code. Do not presume compatibility or incompatibility without review. Other assets and contributors also need review.
- The existing public repository contains a bundled knowledge file with personal information. Before offering any source archive, check whether it should contain that data and whether the relevant rights/privacy permissions are in place; do not silently publish extra copies or remove features without an informed decision.

## Before any combined APK is given to another recipient

1. Confirm exactly what constitutes the covered combined work, obtain rights-holder authorization for the applicable AGPL terms, and identify other contributors or material that cannot be licensed as required. Decide whether separately licensed assets may remain and carry their own terms.
2. Prepare the exact corresponding source for the actual APK, including applicable modified components, build/control scripts, dependency versions and required notices/license texts; make it available to recipients in a manner satisfying the applicable AGPL provisions. A link to an unlicensed mutable branch or merely an upstream source link is not by itself a completed compliance process. Consider section 13 if a covered program is modified and used for remote network interaction.
3. Review whether section 6 installation-information requirements apply to the distribution and product transaction. Do not claim every APK distribution requires publishing a private signing key; applicability and the method of compliance need review.
4. Inventory actual Go mobile and Gradle runtime dependencies, their pinned versions, texts, NOTICE files and source obligations; verify the exact source/archive and APK contents. Include accessible notices and source instructions with the eventual build.
5. Sign with an appropriate key and compare it with the installed APK before advising an upgrade. A public debug test key offers no production signing security. Never ask the user to uninstall a mismatched package without a backup.
6. Complete the Android login/session and draft/send safety review, real-device testing plan, and the remaining group-membership issue. User authorization for a license does not make the connector reliable or legally audited.

## What the offline build probe does

`.github/workflows/instadm-integration-probe.yml` can compile the pinned AAR into a temporary optimized APK, inspect signatures and ABI contents, and install it on a network-disabled emulator. It does not publish or upload the APK or source. The generated test signing key is ephemeral, Google sign-in configuration is not injected, and no actual Instagram login or message is tested. This is an internal build probe, not a distribution, legal clearance, production signing, or a phone-ready APK.
