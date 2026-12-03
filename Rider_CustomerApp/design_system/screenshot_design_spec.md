# rider Screenshot-Derived UI Specification

The attached screenshots are the source of truth. This document records only
patterns visible in that set; it does not introduce a new style.

## Visual tokens

- Canvas: white for auth, forms, profile detail and search sheets.
- App background: very pale cool gray (`#F6F7FB`) for lists and tab roots.
- Primary action and selected state: signal orange (`#F28C18`).
- Black: titles, primary labels and the `RAIL` wordmark.
- Gray: secondary labels, placeholders, inactive navigation and dividers.
- Supporting blue: railway utility icons only.
- Supporting green: availability, success and phone actions.
- Supporting red/pink: destination pins, danger and destructive actions.
- Supporting violet: pickup marker and camera action.
- Cards: white, 14–20px radius, 1px pale gray border, minimal shadow.
- Bottom sheets: white, 28px top radius, gray drag handle and dimmed scrim.
- CTA: 56–64px height, orange fill, white medium/bold label, 16–24px radius.
- Layout rhythm: primarily 8, 12, 16, 20, 24 and 32px increments.
- Typography: Android-style neutral sans serif; bold titles, medium controls,
  regular body. Logo typography is custom and must not define body styles.

## Navigation patterns

- Persistent bottom tabs: Home, Bookings, Support, Profile.
- Selected tab: orange icon, black bold label.
- Secondary pages: centered title with circular back control.
- Search and selection tasks: modal bottom sheet over a dimmed parent screen.
- Primary task completion: full-width orange CTA pinned near the safe area.
- Back from Home: exit-confirmation bottom sheet.
- Onboarding: horizontal image carousel, dots, Skip and circular next action;
  final page replaces the next action with a full-width Get Started CTA.

## Core flows

1. Splash → onboarding → login → country picker → OTP → Home.
2. Home → cab location selection → route confirmation → ride selection →
   confirmation → driver search → live ride → feedback.
3. Home → rider Trains → station search → train results → train schedule.
4. Bottom Bookings → Train Bookings or Cab Bookings.
5. Bottom Support → raise/track ticket → support sheet/contact details/FAQ.
6. Bottom Profile → profile detail/photo source, favorites/offers, FAQ,
   privacy, terms, delete account and logout.

## Reusable components

- `riderWordmark`
- `riderTravelSkyline`
- circular back/action button
- location pair card
- orange primary CTA
- bordered selection card
- rounded search bottom sheet
- station result tile and station code badge
- vehicle option tile
- train result card and availability pill
- profile menu group
- support quick-action card
- destructive confirmation form
- animated purple cab waiting state

## Missing-screen inference rules

- Empty states use centered gray illustration/icon, short black title and gray
  body copy. Add an orange CTA only when an immediate recovery action exists.
- Loading states use the purple cab asset, optional pale orange circle and
  concise route-oriented copy.
- Errors retain the current page shell and replace data with a centered error
  message plus orange Retry button.
- Search uses the same rounded sheet, 2-character minimum hint and list-card
  results as station search.
- Payment screens use white cards, black amounts, orange confirmation and
  green success.
- Driver screens reuse the route card, pale gray map canvas, white bottom
  sheet, vehicle/driver row and orange action.
