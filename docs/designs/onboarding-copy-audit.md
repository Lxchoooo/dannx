# Onboarding copy audit (unslop-anything, treat)

Scope: first-run welcome (`OnboardingScreen.kt` + `onboarding_*` strings).
Method: detector run on the screen (0 findings — the code patterns are
clean) plus a manual read of the copy. The visual/motion design was not
changed here; previous rounds already reviewed those parts.

## Findings (manual, copy only)

1. Page 1 message ("picked by people / save what you love") was generic
   app-store filler and the claim was vague (which people?).
2. Page 2 title ("Finding one takes seconds") is an uncounted speed
   claim, and the message was a feature list ending in a stock promise
   ("a new wallpaper every day").
3. Page 3 title ("Then it's in your hands") said nothing, and the
   message's "straight from its page" was filler.
4. The start CTA ("Step in" / "Entrar") was generic and did not echo the
   final page's invitation to explore.

Pages 4–5 copy (personalize, privacy) was already concrete and kept.

## Rewritten (EN shown; ES/FR/PT-BR rewritten to match)

- `onboarding_message_1`: "One person curates this feed — no algorithm,
  no endless stock warehouse. Browse a little, save what you like,
  move on."
- `onboarding_title_2`: "Search by color, not by luck."
- `onboarding_message_2`: "Type a word, tap a color in the tray, or hit
  Surprise me and let the phone choose."
- `onboarding_title_3`: "Applying takes one tap."
- `onboarding_message_3`: "Pick home, lock screen, or both — and preview
  it first, so nothing changes by accident."
- `onboarding_start`: "Start exploring"

Rules applied: every claim names a real control or outcome of the app
(the tray, Surprise me, the preview), nothing is promised that the app
does not do, and each locale keeps its existing voice (rioplatense ES,
FR/PT equivalents). Screenshot goldens still need regeneration (they
capture the page counter and the old copy).

## Update: quote edition

The maintainer judged even the rewritten copy as generic product
explanation, and asked for the opposite register: no explanation is
needed on first run (the visual strips already show the app silently).
Titles and messages are now short public-domain literary quotes in each
locale own canon, with the attribution as the message line:

- EN: Blake, Keats, Dickinson, Thoreau, Whitman.
- ES: Becquer, Machado (x2), Calderon de la Barca, Manrique.
- FR: Pascal, Gautier, Verlaine, Baudelaire, Rimbaud.
- PT: Caeiro/Pessoa, Camoes, Goncalves Dias, Alvaro de Campos/Pessoa,
  Ricardo Reis/Pessoa.

The start CTA stays action-oriented. Screenshot goldens still need
regeneration.

## Update: random pool, hold-to-reveal author, permission page

The maintainer then asked for the author to stay hidden until the quote
is long-pressed, for a much larger and randomized quote pool (Greek,
Roman and own-canon classics, all public domain), and for one extra
setup page that asks for the notification permission inside the welcome
instead of popping up over Home right after it. Implementation:

- 20 quotes per locale in string arrays; each install shuffles and shows
  five distinct ones (nanoTime seed in production, fixed seed in tests).
- Long-press toggles a mini banner sliding up from the quote with the
  attribution (spring, fade-only in reduce motion, LongPress haptic,
  TalkBack custom action, auto-hide after 4 seconds).
- Sixth page asks for POST_NOTIFICATIONS (API 33+) with Enable / Not now;
  the AppRoot auto-request no longer fires once onboarding handled it.

Screenshot goldens still need regeneration.
