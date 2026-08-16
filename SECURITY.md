# Security policy

## Reporting a vulnerability

**Please do not open a public issue for a security problem.**

Report it privately through GitHub's [Private vulnerability reporting](https://github.com/tinolabsapp/tino-android/security/advisories/new), or by email to **tinolabs.app@gmail.com**.

Please include:

- What the issue is and roughly how severe you think it is
- Steps to reproduce, or a proof of concept
- The app version and Android version you saw it on
- Whether you intend to disclose publicly, and on what timeline

### What to expect

| | |
|---|---|
| Acknowledgement | Within 5 days |
| Initial assessment | Within 14 days |
| Fix or mitigation plan | Communicated once assessed |

Tino is maintained by one person in their spare time, so these are honest targets rather than a commercial SLA. If you haven't heard back within the acknowledgement window, please chase — it means the message went astray, not that it was ignored.

We will credit you in the release notes unless you'd rather stay anonymous.

## Scope

**In scope** — anything that breaks a claim in [`THREAT_MODEL.md`](THREAT_MODEL.md):

- Any unintended network transmission of user data
- Any path by which another app on the device can read Tino's data
- Data leaking via backups, exports, logs or intents beyond what's documented
- Vulnerable dependencies with a realistic exploitation path in this app
- Anything in the release or signing pipeline that could let a third party ship a build as us

**Out of scope:**

- Attacks requiring a rooted device or an already-compromised OS
- Attacks requiring physical access to an unlocked device
- Anything already listed under "What Tino does NOT protect you from" in the threat model
- Social engineering of the maintainer
- Reports from automated scanners with no demonstrated impact on this app

## Supported versions

Only the latest release is supported. Please reproduce on the current version before reporting.

## Safe harbour

We will not pursue legal action against good-faith security research that respects user privacy, avoids degrading the service for others, and gives us a reasonable chance to fix the problem before public disclosure. Test against your own device and your own data.
