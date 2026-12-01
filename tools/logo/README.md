# Badge artwork

`make_logo.py` generates the MAAN badge — `MAAN-logo-*.png`, and the `splash_badge.png` and
`ic_launcher_badge.png` resources under `app/src/main/res/`.

    python3 make_logo.py

## The portrait

`portrait.png` is the line drawing that goes in the medallion. The generator uses it as drawn:
the strokes are recoloured to the badge's portrait tone, the paper around them is made
transparent so the badge's own interior shows through, the ink is thickened in proportion to how
far the drawing is being reduced, and the result is fitted and masked to the medallion.

Replacing the portrait means replacing that file — nothing in the script needs editing. Three
environment variables tune the result without changing code:

| variable | effect |
|---|---|
| `MAAN_PORTRAIT` | use a different file |
| `MAAN_PORTRAIT_CROP` | `left,top,right,bottom` as fractions, to trim anything drawn around the head |
| `MAAN_PORTRAIT_WEIGHT` | dilation passes before the reduction; higher is heavier line work |

Delete `portrait.png` and the script falls back to drawing the portrait itself.

## Banner

`make_banner.py` draws the README's header banner, in a light and a dark variant, into
`.github/assets/`. It places the badge, so run `make_logo.py` first.

    python3 make_banner.py

## Fonts

Two fonts are needed beside the script and are **not** committed, because redistributing them
means shipping their licence too:

- `NotoSans.ttf`
- `NotoSansDevanagari.ttf`

Both are Noto, under the SIL Open Font License 1.1, from https://fonts.google.com/noto — take the
variable (single-file) builds and the accompanying `OFL.txt`.

Nothing in this badge uses the State Emblem, any Reserve Bank device, or any wording that would
let it be mistaken for an official Reserve Bank of India publication. The app is not one.
