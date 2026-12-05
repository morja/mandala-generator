#!/bin/bash
# Builds "Mandala Generator.app" from the Swift package, next to this script.
#   mac/build_app.sh             -> the app as it is, for this Mac
#   mac/build_app.sh --notarize  -> the same, signed with Developer ID and the hardened runtime, notarised by Apple
#                                   and stapled, plus mac/dist/Mandala-Generator.zip for the download on tearoom.one
#                                   (ADR-0023). Needs the "Developer ID Application" certificate and the team's
#                                   notarytool profile in the Keychain: NOTARY_PROFILE, by default paperboat-notary,
#                                   which was set up for Paperboat and holds for every app of the team.
set -e
cd "$(dirname "$0")"

NOTARIZE=false
if [ "${1:-}" = "--notarize" ]; then NOTARIZE=true; fi
NOTARY_PROFILE=${NOTARY_PROFILE:-paperboat-notary}

APP_NAME="Mandala Generator"
BUNDLE_NAME="MandalaGenerator"
APP="$APP_NAME.app"

echo "🔨 Building release binary..."
swift build -c release

echo "📦 Packaging .app bundle..."
rm -rf "$APP"
mkdir -p "$APP/Contents/MacOS"
mkdir -p "$APP/Contents/Resources"

cp .build/release/$BUNDLE_NAME "$APP/Contents/MacOS/$BUNDLE_NAME"
cp Info.plist "$APP/Contents/Info.plist"
cp AppIcon.icns "$APP/Contents/Resources/AppIcon.icns"
cp -R Sources/MandalaGenerator/Resources/StylePreviews "$APP/Contents/Resources/StylePreviews"

if [ "$NOTARIZE" = false ]; then
  echo "✅ Done: $APP"
  echo "👉 Double-click '$APP' to launch, or:"
  echo "   open \"$APP\""
  exit 0
fi

# Developer ID: opens on other Macs without a warning once Apple has notarised it.
IDENTITY=$(security find-identity -v -p codesigning | awk '/Developer ID Application/ { print $2; exit }')
if [ -z "$IDENTITY" ]; then
  echo "No \"Developer ID Application\" certificate in the Keychain." >&2
  echo "Create it in Xcode: Settings > Accounts > Manage Certificates > + > Developer ID Application." >&2
  exit 1
fi

echo "🔏 Signing with Developer ID and the hardened runtime..."
codesign --force --options runtime --timestamp --sign "$IDENTITY" "$APP"
codesign --verify --strict --deep "$APP"

# Apple checks the zipped app; the ticket is then stapled to the app, so it opens offline too.
ZIP="dist/Mandala-Generator.zip"
mkdir -p dist
rm -f "$ZIP"
ditto -c -k --keepParent "$APP" "$ZIP"

echo "📮 Sending to Apple for notarisation (a few minutes)..."
xcrun notarytool submit "$ZIP" --keychain-profile "$NOTARY_PROFILE" --wait
xcrun stapler staple "$APP"

# The zip for the download holds the stapled app; Gatekeeper has to accept it as a notarised Developer ID app.
rm -f "$ZIP"
ditto -c -k --keepParent "$APP" "$ZIP"
spctl --assess --type execute -vv "$APP"

echo "✅ Built and notarised: $APP, for the download: mac/$ZIP"
