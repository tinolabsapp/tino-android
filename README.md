<div align="center">

# Tino

**Gasta con tino.** · **Spend with sense.**

A spend tracker that keeps your money data on your phone.
Free, open source, no ads, no accounts, no tracking.

[![CI](https://github.com/tinolabsapp/tino-android/actions/workflows/ci.yml/badge.svg)](https://github.com/tinolabsapp/tino-android/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

[English](#english) · [Español](#español)

</div>

---

## English

### What this is

Tino is a personal spend tracker for Android. You record what you spend; Tino shows you where it went. That's the whole product.

What makes it different is what it *doesn't* do. Tino has no account to create, no bank connection, no analytics, no advertising SDK, and no server to send your data to. Your spending record lives in a database on your phone and nowhere else.

### Why it's free

Tino costs nothing and never will. There is no premium tier, no subscription, and no "unlock full version." Instead, the About screen carries a link to a charity we're supporting that month. If Tino saved you money and you feel like passing some of that on, the link is there. You donate directly to the charity — no money passes through this app or through us.

### Privacy, concretely

Claims are cheap, so here's what you can verify in this repository:

| Claim | How to check |
|---|---|
| No data leaves your device | Read `AndroidManifest.xml` — look at the requested permissions |
| No analytics or crash reporting | Search the dependency list for Firebase, Crashlytics, Sentry, Amplitude, Mixpanel |
| No advertising | Search for AdMob, AppLovin, Unity Ads |
| No account required | There is no auth module |

If you find something that contradicts any of the above, that's a bug and a serious one — please open an issue.

See [`THREAT_MODEL.md`](THREAT_MODEL.md) for an honest account of what Tino protects you from and, just as importantly, what it doesn't.

### Building

```bash
git clone https://github.com/tinolabsapp/tino-android.git
cd tino-android
./gradlew assembleDebug
```

Requires JDK 17 and the Android SDK. Open the project in Android Studio and it should configure itself.

### Contributing

Bug reports, translations and accessibility fixes are all welcome. Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) first — in particular, contributions must be signed, and features that would introduce a network call or a third-party SDK need to be discussed in an issue before you write the code.

### Licence

GPL-3.0. You can read, build, modify and redistribute Tino. What you cannot do is ship a closed-source version — which is the point: a privacy app that can't be audited is just a promise, and the licence is what keeps every derivative auditable too.

---

## Español

### Qué es esto

Tino es una app de control de gastos para Android. Tú registras lo que gastas; Tino te muestra a dónde se fue. Eso es todo el producto.

Lo que lo hace diferente es lo que *no* hace. Tino no tiene cuenta que crear, ni conexión bancaria, ni analítica, ni SDK de publicidad, ni servidor al que enviar tus datos. Tu registro de gastos vive en una base de datos en tu teléfono y en ningún otro sitio.

### Por qué es gratis

Tino no cuesta nada y nunca costará. No hay versión premium, ni suscripción, ni "desbloquea la versión completa". En su lugar, la pantalla Acerca de incluye un enlace a una organización benéfica que apoyamos ese mes. Si Tino te ayudó a ahorrar y quieres pasar algo de eso adelante, ahí está el enlace. Donas directamente a la organización — ningún dinero pasa por esta app ni por nosotros.

### Privacidad, en concreto

Las promesas son baratas, así que esto es lo que puedes verificar tú mismo en este repositorio:

| Afirmación | Cómo comprobarlo |
|---|---|
| Ningún dato sale de tu dispositivo | Lee `AndroidManifest.xml` — mira los permisos solicitados |
| Sin analítica ni informes de fallos | Busca Firebase, Crashlytics, Sentry, Amplitude o Mixpanel en las dependencias |
| Sin publicidad | Busca AdMob, AppLovin, Unity Ads |
| No requiere cuenta | No existe ningún módulo de autenticación |

Si encuentras algo que contradiga lo anterior, es un error, y grave — por favor abre un issue.

Consulta [`THREAT_MODEL.md`](THREAT_MODEL.md) para una explicación honesta de qué te protege Tino y, sobre todo, qué no.

### Compilar

```bash
git clone https://github.com/tinolabsapp/tino-android.git
cd tino-android
./gradlew assembleDebug
```

Requiere JDK 17 y el SDK de Android.

### Contribuir

Se agradecen informes de errores, traducciones y mejoras de accesibilidad. Lee primero [`CONTRIBUTING.md`](CONTRIBUTING.md).

### Licencia

GPL-3.0. Puedes leer, compilar, modificar y redistribuir Tino. Lo que no puedes hacer es publicar una versión de código cerrado — y ese es justamente el objetivo: una app de privacidad que no se puede auditar es solo una promesa.
