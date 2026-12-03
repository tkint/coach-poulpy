---
status: accepted
date: 2026-12-03
---

# A screen with overlays and states is one page

A phone screen mockup that has sheets, dialogs, menus or states draws the screen once, in one markup file. Its overlays and states are switched inside that page, so a tap opens the share sheet on the recap in the workshop, and a change to the screen reaches every state at once ([#353](https://github.com/tkint/coach-poulpy/issues/353)). This refines [ADR 0029](./0029-mockups-are-stories-in-the-component-workshop.md) and replaced the `?embedded` stopgap of [#350](https://github.com/tkint/coach-poulpy/issues/350), which framed a screen behind each sheet. The stopgap is gone: the nine overlay mockups that used it moved into their screens' pages.

[ADR 0016](./0016-mockups-are-plain-html-in-the-repo.md), which this issue named, is already superseded: mockups are stories now, not files under `design/mockups/`, and `design/check-mockups.mjs` is gone. The accessibility check on every story and the story's `play` function took its place.

## The pattern

- The markup is a Vue template, as before. `Screen` gives it two values, `state` and `open`, both empty strings to begin with.
- The template draws the states and overlays from them: `v-if="state !== 'full'"` for a part that exists in one state, `:class` and `:style` for a part that changes, `v-if="open === 'share'"` for an overlay, and `@click="open = 'share'"` on the button that opens it. A scrim, a Close button or Cancel sets `open = ''`.
- A story chooses where the page starts: `screen(html, { state: 'full' })` or `screen(html, { open: 'share' })`. One story per state or overlay stays, so each has its own name, its docs entry and its `play` function, as ADR 0029 asks. They all share the same file.
- In the workshop the page is live: the handle opens the list, the Share and Delete buttons open their overlay, the scrim closes it.
- Sheets and dialogs sit above the screen's floating buttons (`z-index` in `screens.css`), so the overlay can be a sibling of the screen's content inside the same `.phone`.

## What was decided, and what was rejected

- **Overlays in the same page, driven by Vue state.** The template compiler is already there and a mockup's buttons are real `<button>`s, so nothing new is shipped. Rejected: `:target` (it does not cross the shadow root a screen is drawn in, and it changes the workshop's URL), `<dialog>` (the native top layer escapes the phone frame), and a shared script of `data-*` attributes (a second language for what Vue directives already say).
- **States share one file when they are one screen.** The half and full recap, and the screen with and without a sheet, are one file. A state that changes most of the page (an empty or an error screen) stays its own file, because a `v-if` over the whole screen only hides the difference. The workshop lists every state as a story under the screen's title, so no separate index is needed.
- **Checks.** Every story is already axe-checked and run in Chromium. A page with overlays has a `play` function that opens and closes each one. The old check's rules stay story rules: real elements, `data-component`, tokens only.
- **Migration.** The owner agreed the session recap pilot, and the other overlay mockups moved in one PR: the workout page's menu, export sheet, delete dialog, plan sheet and exercise sheet into its page, and the free walk's menu into its recap. The `?embedded` frame and its CSS are removed.

## Consequences

- A new mockup with an overlay is written in the pattern from the start.
- A state that changes most of the page stays its own file: the workout page with a pain or with its plan card is separate from the half and full pages.
- The delete dialogs' button follows its Cancel neighbour's shape (rounded square), not the pill it had.
- The Screens page and the area rules say how to write a screen with overlays.
