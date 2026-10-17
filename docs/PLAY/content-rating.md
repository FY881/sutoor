# Play Console — Content rating (IARC) questionnaire, draft answers for Sutoor 1.0.0

Nothing submitted. Omar answers this in Play Console (Policy › App content › Content rating). Wording of the questions
changes over time; match by meaning.

## Category
**Reference, News, or Educational** — Sutoor is an e-book / PDF / comic / audiobook reader. The only text it ships is the
Qur'an text used by the Qur'an reading mode (bundled asset) and its own help/licence pages; readers open their own files or public-domain catalogs (Project Gutenberg, Standard Ebooks,
Feedbooks public domain) through OPDS.
(Alternative if the reviewer form steers elsewhere: "Utility, Productivity, Communication, or Other".)

## Answers
| Topic | Answer | Why |
|---|---|---|
| Violence / blood / gore | No | no such content in the app itself |
| Fear / horror | No | |
| Sexuality / nudity | No | |
| Profanity / crude humour | No | |
| Controlled substances (drugs, alcohol, tobacco) | No | |
| Gambling / simulated gambling | No | |
| Discrimination / hate | No | |
| Does the app let users interact or exchange content with other users? | **No** | no chat, no social, no user profiles; feedback goes only to the developer |
| Does the app share the user's current physical location with other users? | No | |
| Does the app allow users to purchase digital goods? | **No for 1.0** (Plus billing is not live). **Change to Yes** when Play Billing for Sutoor Plus is enabled. | |
| Does the app contain or link to unrestricted internet content / a web browser? | **No built-in browser.** Links open in the user's own browser. Note: OPDS catalogs can download books from the catalog the user opens. | if the form asks about "user-loaded content", answer that the app displays files the user chooses |
| Generative AI features | **Yes — AI tools explain/summarize/translate text the user selects** (Sutoor gateway or the user's own key). | Play's AI-Generated Content policy asks for an in-app way to **report/flag offensive AI output** — not present in 1.0.0-rc3 (see release-checklist.md, risk R3). |
| Is the app a "Designed for Families" app / targets children? | **No** | see target audience below |

## Expected result
IARC "Everyone" / PEGI 3 / ESRB Everyone (or the equivalent "Rated for 3+"), possibly with the interactive element
"Digital purchases" once Plus billing is on.

## Target audience and content (separate Play section)
- Target age groups: **13–15, 16–17, 18+** (do **not** tick under-13 groups: that puts the app under the Families policy,
  which requires certified ad/analytics SDKs, a teacher-approved review, etc.).
- "Appeals to children?" — **No**. Kids mode is a parent-controlled shelf, not a child-directed product; say so in the
  explanation box if asked: *"Kids mode lets a parent restrict the library shown on the parent's device. The app is
  designed for teens and adults; it collects no personal data from anyone."*
