# Contributing to Tino

Thanks for looking. Tino is small and intends to stay small, so the most useful contributions are usually the unglamorous ones: bug reports with clear reproduction steps, translation fixes, and accessibility improvements.

## Before you write code

**Open an issue first** for anything beyond a small fix. It's a bad experience for everyone when a well-built pull request gets declined because it doesn't fit the project's direction, and that's on us to prevent by talking first.

Some changes need discussion **before** any code is written, because they cut against what the app is for:

- Anything that adds a network call
- Anything that adds a third-party SDK or a new dependency
- Anything that adds a permission to the manifest
- Anything that collects, aggregates or exports user behaviour
- Anything that adds an account, a login or a sync feature

None of these are automatically refused, but each one has to justify itself against [`THREAT_MODEL.md`](THREAT_MODEL.md). "It would be convenient" is not enough on its own. A dependency is a party you're asking every user to trust.

## Setup

```bash
git clone https://github.com/tinolabsapp/tino-android.git
cd tino-android
./gradlew assembleDebug
```

JDK 17 and the Android SDK. Android Studio should configure the rest itself.

## Signed commits are required

`main` requires signed commits, so set signing up before your first PR or the push will be rejected.

SSH signing is the simplest route if you already have an SSH key:

```bash
git config --global gpg.format ssh
git config --global user.signingkey ~/.ssh/id_ed25519.pub
git config --global commit.gpgsign true
```

Then add the same key to GitHub under **Settings → SSH and GPG keys** as a **signing key** (this is a separate entry from the authentication key, even for the same key file).

This isn't bureaucracy for its own sake. For an app whose whole proposition is "you can verify what we ship," an unverifiable commit history undermines the claim.

## Pull requests

- One logical change per PR. Split unrelated work.
- Make sure `./gradlew build` and `./gradlew test` pass locally before opening.
- Update tests for behaviour you change.
- **Keep `values/` and `values-es/` in sync.** If you add an English string, add the Spanish one. If you can't translate it, say so in the PR and we'll sort it out — just don't leave it silently missing.
- Describe what you changed and why. The "why" is the part reviewers can't reconstruct.

## Translations

Spanish and English are the launch languages and both are first-class — neither is a translation of the other in principle, though in practice English usually lands first.

Other languages are very welcome. Copy `res/values/strings.xml` to `res/values-<code>/strings.xml` and translate. Please translate from meaning rather than word-for-word, especially the tagline: *Gasta con tino* is an idiom, not a literal phrase, and a good translation of it in your language probably won't mention the app's name at all.

## Style

Follow the existing code. Kotlin official style, and let Android Studio format. There's no separate style guide and there won't be one — if a change is only a reformat, please leave it out, since it makes review harder for no benefit.

## Reporting bugs

Use the issue template. The three things that make a report actionable: what you did, what you expected, what happened instead. Android version and device help. Screenshots help more.

**For anything security-related, don't open a public issue** — see [`SECURITY.md`](SECURITY.md).

## Licence

Contributions are licensed under GPL-3.0, same as the project. By opening a pull request you confirm you have the right to contribute the code and are happy for it to be released under that licence.

## Conduct

Be decent. Assume good faith. This is a free app that gives money to charity — there is nothing here worth being unpleasant over.
