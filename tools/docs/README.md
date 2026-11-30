# Documentation artefacts

Two generated documents, kept out of the repository itself (see the root `.gitignore`) because
they are outputs, not source:

    python3 make_pdf.py     # -> ~/Downloads/MAAN-Technical-Interview.pdf
    python3 make_deck.py    # -> ~/Downloads/MAAN.pptx

`content_a.py` and `content_b.py` hold the interview text — sections 01–06 and 07–12. The deck's
copy lives inline in `make_deck.py`.

Both carry the app's own palette. Green and amber are deliberately absent from the furniture: in
this app green means full value and amber means half, so spending either on a heading would put a
verdict colour where no verdict is being reported.

The PDF needs the same two Noto fonts as the badge generator (see `../logo/README.md`) plus a
serif and a monospace face; `make_pdf.py` names the paths it expects. The cover and the deck's
title slide embed the badge from `~/Downloads/MAAN-logo/`, and fall back to type if it is absent.

Figures that have to be re-checked when the app changes: the test count, the denominations on
each refund table, and the "where it stands" lists on the last slide.
