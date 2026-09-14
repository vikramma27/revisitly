# Revisitly — Engineering & Design Contract

## Product intent
Revisitly is a calm, personal knowledge library. Its job is to help a person save learning material under meaningful topics and return to it later without friction.

## Non-negotiable design philosophy: 2027, not AI slop

Do not produce generic AI-dashboard aesthetics. Specifically avoid:
- purple/blue gradient backgrounds
- excessive glassmorphism
- giant hero illustrations
- fake KPI cards with meaningless numbers
- rounded cards around every tiny element
- emoji as primary interface icons
- excessive shadows
- rainbow accent systems
- “AI” labels everywhere
- dashboard layouts copied from SaaS templates
- decorative text that doesn't improve a decision

Aim for a mature 2027 product language:
- quiet, editorial, tactile
- strong typography hierarchy
- restrained color
- generous but intentional whitespace
- information density that scales from phone to laptop
- clear hierarchy over decoration
- motion only when it communicates state or continuity
- accessible contrast and touch targets
- keyboard-friendly web behavior
- native-feeling Android interaction patterns

## UX principles
1. Every screen must have one obvious primary job.
2. Saving a resource should take seconds.
3. A user must always understand where a resource lives.
4. Search should be global and forgiving.
5. Revisit is a first-class workflow, not a badge.
6. Empty states should teach the next action, not advertise features.
7. Never fabricate user data, metrics, sync status, or AI results.
8. Offline/local state must remain useful.
9. Sync must be deterministic and explain conflicts.
10. Never block basic library browsing because an optional cloud service is unavailable.

## Architecture
- Expo + React Native + Expo Router.
- Android and web share the same application source.
- Expo Go is the default development path.
- Web exports to `dist` and may be hosted on Vercel.
- Local persistence uses Expo SQLite.
- Google identity and Drive sync are separate concerns.
- Google Drive application data should use the narrowest practical scope.
- OAuth secrets/tokens must never be committed.

## Screen inventory
Required product screens:
- Library
- Topic detail
- Add resource
- Revisit queue
- Search results
- Resource detail/edit
- Settings
- Sign-in/connect Google
- Sync/error/conflict states
- First-run onboarding

## Component rules
Prefer small, composable components. Keep route files focused on composition. Put reusable components outside `app/`.

Every important interactive element needs:
- clear pressed/disabled state
- accessible label when its purpose is not obvious
- touch target around 44px or larger
- keyboard interaction on web where relevant

## Responsive rules
Phone is primary. Laptop/web should not merely stretch the phone UI.
At larger widths use a readable content column, optional secondary rail, and stable navigation. Avoid excessive full-width text lines.

## Data rules
Resource IDs must be stable. Timestamps are ISO strings. Schema changes require migrations. Never overwrite newer local data with older remote data without an explicit conflict strategy.

## Sync contract
The production sync engine must have:
- local change tracking
- remote revision/version tracking
- idempotent writes
- retry/backoff
- conflict detection
- clear last-synced state
- recoverable partial failures
- explicit sign-out behavior

## AI features
AI is optional enhancement, never the foundation. If introduced, it should help classify, summarize, extract tags, create revisit prompts, or find relationships. AI output must be editable, attributable, and never silently replace user-authored information.

## Definition of done
A feature is not done merely because a screen renders. It must work on Android and web, have loading/empty/error states, preserve data, handle long text, respect accessibility, and avoid platform-specific regressions.
