# DESIGN.md

Direction for the Termux Android shell. The terminal is the product; the shell is
chrome around it.

## Identity

- A terminal emulator for Android power users. It should read as a tool that is
  already running, not as a landing page.
- The shell defaults to dark to match the terminal, but honours Appearance › App
  theme › Brightness: Light, Dark or System. The selected brightness applies to
  all shell chrome, dialogs and secondary screens.
- Identity comes from restraint: black surfaces, neutral greys, monospace only
  where text is actually terminal output. Colour is reserved for terminal content
  and for state that needs attention.

## Audience

Developers, system administrators and Android users who run command line tools.
They use hardware and software keyboards, large font scales, screen readers and
switch access. Dense information is expected; decoration is not.

## Palette

- Base: black `#000000`, surface `#000000`, surface variant `#202020`.
- Content: `#E0E0E0` primary, `#BDBDBD` secondary, `#8A8A8A` outline.
- Alert accent: `#D32F2F` (`red_400`) for primary surfaces with white text
  (4.98:1), `#C4001D` (`red_800`) for the dialog title panel with white text
  (6.24:1).
- Error text: the Material theme error token. Do not place raw error red on a
  dark surface unless it clears 4.5:1.
- ANSI colours belong to the terminal and to terminal previews. They are content,
  not shell chrome, and must not become the shell accent.
- On API 31 and above the Compose chrome may follow the user's Material You palette.
  The monochrome fallback is the canonical Termux look; dynamic colour is a user
  preference on top of it, not a rebrand.

## Typography

- Chrome: the platform sans (Roboto or the OEM equivalent). No custom display
  face, no wide-tracked uppercase labels.
- Terminal and terminal previews: the user's monospace font, or the platform
  monospace. Monospace is used because the content is a terminal, not as a
  decorative "tech" costume.
- Body sizes follow Material 3 type roles. Labels may be small but must keep the
  contrast ratios below.

## Shape and spacing

- Radius is a hierarchy tool, not one default: 16dp session tabs, 20dp command
  palette, 12dp search bar and floating window, 8dp colour preset cards, 1dp
  active tab indicator.
- Spacing uses 4, 8, 12, 16, 24dp steps. A bar is one 48dp touch target tall.
- Every interactive target is at least 48dp, including colour swatches and key
  chips.
- **Extra-keys exception:** extra-key row height (37.5dp default) and the
  page-dots pill thickness with its 28dp-tall touch targets (flush with the bar's
  top edge, above the key grid) are intentionally kept at their existing dp
  sizing for dense terminal typing. Never change extra-keys dp row-size values,
  the page-dots pill/target thickness, or "fix" them to 48dp.

## Motion

- Motion exists to explain a state change: a bar fades because its height change
  would repaint the terminal, a tab lifts because it is being dragged, the
  floating window grows from 92 percent so it does not pop.
- Respect the system animator scale. When animations are off, state changes are
  instant.
- No perpetual decorative loops. The only infinite animation is the splash
  cursor blink, and it is bounded to the intro and disabled with reduced motion.
- Durations: 120 to 200ms for fades and colour, springs for placement, and no
  scale overshoot above 3 percent.

## Components

- Primary surfaces are flat. Shadow marks only a floating or dragged element.
- Glass or blur appears only when the user chooses a terminal background image.
- Badges are functional status only ("Low contrast", "In use"), never decoration.
- Icons are Material glyphs chosen for meaning. No mixed text glyphs where an
  icon exists.
- Dialogs and secondary activities follow the shell brightness selected in
  Appearance. A forced light dialog over a dark shell, or a forced dark dialog over
  a light shell, is a defect.

## Accessibility

- Normal text 4.5:1, large text 3:1, component boundaries and states 3:1.
- Verify every colour pair with the contrast checker, including pressed and
  active states.
- Keyboard and switch access must reach every control. Dialogs close on Escape.
- The theme root provides `onBackground` as the default content colour. Screens
  must not rely on the platform black default; use Surface or Card when a
  different local content colour is needed.
- Empty, loading and error states name the cause and the next action.

## Dials

ENERGY 1, RHYTHM 2, MOTION 2.

ENERGY 1: calm, utility first. RHYTHM 2: mostly consistent chrome with deliberate
breaks (terminal fills the screen, overlays float). MOTION 2: short purposeful
transitions, never a show.
