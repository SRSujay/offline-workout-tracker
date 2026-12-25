# Logo (2026-11-03)

A "W" drawn as a single rising lift line, white with a soft rose glow, on the near-black
surface lit from the top-left (ember → rose). It is the Today screen reduced to one mark.

- `foreground.svg`, `background.svg` — design sources on the 108-unit adaptive-icon canvas.
  Only the centre 72 units are visible on a launcher; the W stays inside the 66-unit safe zone.
- `preview-circle.png`, `preview-square.png` — rendered under the two common launcher masks.
- `launcher-emulator.png` — how it actually renders on the API 35 Pixel launcher.
- App resources: `app/src/main/res/drawable/ic_launcher_{background,foreground,monochrome}.xml`
  and `mipmap-anydpi-v26/ic_launcher.xml`. Keep the foreground a **vector**: with a bitmap
  foreground the Pixel launcher painted a white disc and dropped the background layer.
