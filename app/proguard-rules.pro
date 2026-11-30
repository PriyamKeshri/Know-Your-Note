# Default rules are sufficient; add app-specific keeps here if minification is enabled.

# No keep rules have been needed. The app has no reflection of its own: the report is written as
# plain strings rather than through a serialiser, and the rules layer is ordinary Kotlin. ML Kit
# and CameraX ship their own consumer rules. Verified on a device against a shrunk release build —
# if a future change adds reflection or a serialisation library, this file is where its keeps go.
