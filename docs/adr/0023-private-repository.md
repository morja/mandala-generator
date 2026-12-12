# ADR-0023 · The repository becomes private; the apps stay available as ready builds

Status: accepted, 5 December 2026 (Mathis' decision). Replaces ADR-0008 (GPL-3.0) and ADR-0009 (one public repository) from the day the repository is switched to private; until that day both still describe the published state.

## Decision

1. `morja/mandala-generator` becomes a private repository. Versions released after the switch are no longer published under the GPL and their source is no longer offered. What was published until then stays under GPL-3.0 with the section 7 permission for everyone who has it.
2. The Android and iPhone apps are sold as before (free app, one-time Pro unlock).
3. The macOS app stays publicly available, without being open source: a download from tearoom.one, built on the Mac, signed with Developer ID and notarised by Apple (`mac/build_app.sh --notarize`), the way Paperboat ships its Mac app. The Mac App Store may follow later. The GitHub workflow that built the Mac releases is removed.
4. The apps no longer show the licence section in About (copyright line, "free software" paragraph, source link, GPL link, section 7 permission); version, privacy and libraries stay. The store texts lose the sentence "Dahlia is open source under the GNU GPL 3.0" with its link.

## Order

The switch to private is the last step. The iPhone version in review on 5 December 2026 links to the repository from About and from its description, and so do the installed Android versions and both store texts; a link that leads nowhere during a review risks a rejection.

1. In the repository (5 December 2026): this ADR, About without the licence section on Android and iPhone, the store texts without the open-source sentence (29 Android and 11 iPhone languages), the local notarised Mac build, the workflow removed.
2. Release Android 1.9.2 with the new About ahead of the iPhone launch to protect existing favourites and their photos (Mathis’ decision, 12 December 2026). Keep iPhone 1.0 in review. As soon as it is live, follow with iPhone 1.0.1 and the updated store descriptions for both platforms.
3. The Mac download: set the version in `mac/Info.plist` (it says 1.0 although the last release was v1.5.0), build and notarise, put the zip on the app page of tearoom.one, and change the links on tearoom.one that point to the repository or its releases. Blog articles are Mathis' own texts: propose the change, do not rewrite them.
4. Switch the repository to private, on Mathis' word at that moment. In the same step: `LICENSE`, the licence parts of `README.md`, `mac/README.md` and `AGENTS.md`. Then decide whether the two public kits (`tearoom-android-kit`, `tearoom-ios-kit`) stay public.

## Reasons

- The public repository has bothered Mathis from the start (his words on 5 December 2026).
- Agents write QA reports, plans and store notes into the repository. In a public repository every one of them has to be checked for private details; on 5 December 2026 test accounts and order numbers had to be removed from the history (REV-6, finding 1).
- The benefit so far is small: two stars, no forks, no contributions from others, two downloads of the Mac release.
- Mathis is the only author (ADR-0008), so he can choose another licence for later versions.

## Consequences

- Nobody can build the apps from source after the switch; what ADR-0008 says about outside builds and copies ends there.
- The GitHub releases of the repository (the Mac zip of v1.5.0, two Android release pages) are no longer public after the switch.
- The Mac app is built and notarised on the Mac; nothing is built on a GitHub runner any more.
- App versions installed before the update keep the source link in About; after the switch it leads to a missing page.
- This is not legal advice (as in ADR-0008).

## Open

- Whether the kits stay public.
- The Mac App Store (sandbox, store entry, review), later.
