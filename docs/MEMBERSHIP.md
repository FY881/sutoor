# سطور — العضوية / Membership

> **Superseded 2026-12-14: Sutoor is fully free.**
> قرار عمر (2026-12-14): لا توجد عضويات ولا اشتراكات ولا «سطور بلس». كل ميزة في التطبيق مجانية للجميع، ولم تُحذف أي ميزة.
>
> **Rationale.** Sutoor's promise is a reader with no ads, no sign-up and no data collection. A paid tier added billing,
> account and entitlement complexity (Play Billing, server membership, upsell UI) for a project with no running costs that
> need to be recovered from readers. Making everything free keeps that promise simple, removes every paywall/upsell from
> the UI, and lets every reader use the full app — including the features once planned as Plus (background read-aloud,
> audio export, audiobook sync, AI tools, heatmap/year card, light diacritics, vocabulary SRS, all themes and icons,
> paper-curl, custom theme builder, advanced notes export, quote-card templates, unlimited on-device OCR, ink, reflow).
>
> Every reference to "Plus" / "Free vs Plus" in older docs (docs/FINAL_PLAN.md tables, track reports) is historical.

## What this means in the code

- `plus/Entitlements.kt`: `FreeEntitlements` — `has()` is `true` for every `PlusFeature`, `isPlus` is a constant `true`.
  The interface stays so existing call sites compile; `PlusFeature` is only a catalogue of the features once planned as paid.
- The legacy seams `PlusGate` (integration), `PlusAccess` (design) always answer yes. No debug Plus toggle exists any more.
- `Tier.PLUS` on themes, icons and reading modes is kept only as a catalogue grouping («مجموعة إضافية» / "More themes");
  nothing is locked by it.
- AI: one generous daily fair-use limit for everyone, `AiQuota.FAIR_USE_PER_DAY` (60 actions/day on the shared provider);
  own-key users are not limited. Wording: «حد الاستخدام العادل اليومي» — no mention of paid tiers.
- On-device OCR is unlimited (it never leaves the phone).
- `Remote.tierProvider` always sends `free`; any server-side membership fields are ignored by the app.
- No badge, lock icon, upgrade dialog or "Plus" string is shown anywhere in the UI.
