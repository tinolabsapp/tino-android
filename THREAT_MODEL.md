# Threat model

*What Tino protects you from, and what it does not. Written to be honest rather than reassuring — a privacy claim you can't check is worth nothing.*

Last reviewed: 2026-08-16

---

## What Tino is trying to protect

Your spending record. Not because individual purchases are dramatic, but because the aggregate is unusually revealing: where you live, where you work, when you travel, what you drink, whether you're ill, whether you're struggling. A year of transactions is one of the most detailed portraits of a life that exists in ordinary data.

## Design decisions that follow from that

| Decision | Consequence |
|---|---|
| No account, no login | There is no identity to link your data to, and no database of users to breach |
| No network calls for user data | There is no transmission to intercept and no server to compromise |
| No analytics or crash SDK | No third party receives behavioural telemetry, not even aggregated |
| No advertising SDK | No ad network builds a profile from your device |
| No bank connection | Tino never holds credentials that could move money |
| Open source, GPL-3.0 | Every claim above is checkable, and stays checkable in any fork |

## What Tino protects you from

**Us.** We cannot see your data. Not because we promise not to look, but because it never reaches us. There is no admin panel, because there is nothing to administer.

**A server breach.** There is no server holding your records, so there is nothing to breach.

**Third-party trackers.** Nothing in the app reports your behaviour to anyone.

**A change of heart.** This is the one people forget. Plenty of privacy-friendly apps get acquired, change their terms, and start monetising the data they collected. Tino has no collected data to monetise, and the GPL means a fork that adds tracking must publish the code that does it.

---

## What Tino does NOT protect you from

This section matters more than the one above. Please read it.

**Someone with your unlocked phone.** Tino's data is readable by anyone holding your device unlocked. Your device lock screen is the real boundary — use a strong one. If you share a phone, Tino is not a secret.

**Someone with physical access and forensic tools.** Android app-private storage is protected by the OS sandbox and by full-disk encryption when the device is locked. That is meaningful protection, but it is not absolute against a determined, well-resourced adversary with the device in hand.

**A rooted or compromised device.** Root access defeats the app sandbox. If malware has root, it can read Tino's database, and nothing Tino does at the application layer can prevent that.

**Your own backups.** If Android auto-backup is enabled, app data may be copied to your Google account. Check `res/xml/backup_rules.xml` in this repository to see exactly what is included, and review your device backup settings. **This is the most common way people accidentally send local-only data to a cloud.**

**Screenshots and screen recording.** Other apps with the right permissions, and Android's own recents screen, may capture what's on display.

**Your bank, your card issuer, your payment app.** They see your transactions regardless of what Tino does. Tino is a private record of spending you already made through other channels; it does not make the spending itself private.

**Traffic analysis of app *installation*.** The Play Store knows you installed Tino. If merely being known to use a budgeting app is a risk for you, consider installing from F-Droid or building from source.

**You, telling someone.** Exports, screenshots and shared devices are all outside the app's control.

---

## Known limitations we intend to address

- [ ] At-rest encryption of the local database with a user-supplied passphrase, for users who want protection beyond the device lock screen
- [ ] Optional app-level biometric lock
- [ ] `FLAG_SECURE` option to block screenshots and hide the app in the recents view
- [ ] Reproducible builds, so a published APK can be verified against this source

Nothing on this list is implemented yet. It is here so that the gap is visible rather than implied away.

---

## Reporting a problem

If you find something that breaks a claim on this page, please read [`SECURITY.md`](SECURITY.md) and report it privately rather than opening a public issue.

## A note on scope

Tino is a small app built by a very small team. This threat model describes an honest attempt at a sensible design, not a formally verified system, and it has not been independently audited. If you face a serious targeted adversary — a stalker with device access, a hostile state, a legal opponent with discovery powers — do not rely on this app as a protection measure. Talk to someone who does this professionally.
