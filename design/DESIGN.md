# Palengke design: Resibo

Approved 2026-12-26 (look A in `mockups/looks.html`). Icon: `icon.svg`.

**Idea:** The shopping list is a paper receipt with dashed lines and a torn bottom edge that adds itself up. Everything else stays quiet: plain rows and thin lines, no cards inside cards.

## Colours

| Role | Light | Dark |
|---|---|---|
| Background | `#EAF4E4` | `#000000` |
| Panels and bars | `#FFFFFF` | `#0F1C13` |
| Text | `#17301F` | `#EAF6EA` |
| Quiet text | `#4C6653` | `#A2B9A6` |
| Lines | `#C3D8C0` | `#26382B` |
| Main | `#23703F` | `#7ED598` |
| On main | `#FFFFFF` | `#06250F` |
| Highlight | `#F0A332` | `#F5B44E` |
| Urgent or error | `#B5301C` | `#FF9A87` |

Colour never carries meaning alone. A word, sign or shape always says the same thing.

## Type

Bricolage Grotesque, bundled in the app (Open Font License). Digits line up in columns.
Screen title 26 / 800. Section title 17 / 700. Body 16 / 400, names 650. Small 14 / 400.

## Spacing and shape

Screen edge 20 on phones, 36 on tablets. Rows at least 58 high. Tap targets at least 48.
Corners: buttons 12, add button 18.

## Layout

- Phone: bottom bar with four places, add button bottom right.
- From 700 dp wide: side bar and two columns. Tablet: receipt on the left, pantry on the right.
- Short landscape screens scroll as one page. Nothing is pinned over the content except the bars.
