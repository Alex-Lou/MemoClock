# MemoClock

Un réveil tout doux pour Android, de la même famille que Kit-nNote : alarmes,
horloge, minuteurs et chrono. Pas de pub, pas de compte.

- **Alarmes** à l'heure pile : heure, jours de répétition, nom, son, vibreur,
  montée douce du son, **Répéter 10 min**. Elles sonnent téléphone en veille,
  après un redémarrage (même avant le premier déverrouillage), un changement
  d'heure ou une mise à jour.
- **Horloge** en forme de tête de chat, heure et date.
- **Minuteurs** : plusieurs à la fois, durées rapides en un tap ou sur mesure,
  pause, +1 min. Ils sonnent même app fermée.
- **Chrono** au centième, avec tours.
- **Sons maison** (carillon, boîte à musique, ronron, gouttes) ou sonnerie du
  téléphone.
- Thèmes **Nuit** et **Papier**, comme Kit-nNote.

## Stack

Kotlin + Jetpack Compose, 100 % natif (une app d'alarme a besoin des API
système). Aucune dépendance en dehors d'AndroidX et kotlinx.

```
app/src/main/java/app/memoclock/
  alarm/    modèle, calcul de la prochaine sonnerie, AlarmManager, récepteurs
  ring/     service qui sonne + écran de sonnerie (par-dessus l'écran verrouillé)
  timer/    minuteurs et chrono (logique pure)
  state/    ClockStore : l'état unique, en JSON, stockage « device protected »
  ui/       écrans Compose, thème (mêmes tokens que Kit-nNote)
app/src/main/res/raw/   sons (générés par tools/make_sounds.py)
art/                    sources SVG des illustrations et de l'icône
landing/                page de présentation (GitHub Pages)
```

## Comment une alarme sonne

1. `Scheduler` arme chaque alarme et chaque minuteur avec
   `AlarmManager.setAlarmClock` : exact, jamais retardé par la mise en veille,
   affiché par le système comme prochaine alarme.
2. À l'heure, `AlarmReceiver` démarre `RingingService` (service au premier
   plan) : son sur le canal alarme, montée progressive, vibration, notification
   plein écran qui ouvre `RingingActivity` par-dessus le verrouillage.
3. Arrêter / Répéter 10 min / +1 min, ou n'importe quel bouton du téléphone
   pour arrêter (`AnyButton` : volume, allumage, Retour, Accueil, casque) ; sans réponse au bout de 10 min, le son
   s'arrête et une notification « Alarme manquée » reste.
4. `RearmReceiver` réarme tout après un redémarrage, une mise à jour, un
   changement d'heure ou de fuseau.

L'écran Alarmes signale ce qui empêcherait une alarme de sonner (notifications
coupées, volume d'alarme à zéro, optimisation de batterie…) avec le bouton
pour le régler.

## Développer

```bash
./gradlew testDebugUnitTest   # tests : prochaine sonnerie (dont heure d'été), minuteurs, chrono
./gradlew assembleDebug       # APK de debug
python3 tools/make_sounds.py  # régénère les sons (numpy + ffmpeg)
```

## Obtenir l'APK

Chaque push lance `.github/workflows/android.yml` : tests, APK signé, publié
sur GitHub. Depuis la branche par défaut, c'est la **dernière release** :

    https://github.com/Alex-Lou/MemoClock/releases/latest/download/MemoClock.apk

Le numéro du run sert de `versionCode` ; l'app le compare à la dernière
release pour afficher « Nouvelle version disponible » (seul appel réseau).

### Clé de signature (une seule fois)

Trois secrets dans *Settings → Secrets and variables → Actions* :
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`.
Toujours la même clé, sinon une nouvelle version ne s'installe plus par-dessus.
Garder le `.jks` en lieu sûr, hors du repo.

## Landing

`landing/` (HTML + CSS), publiée par `.github/workflows/landing.yml`. Une fois :
*Settings → Pages → Source : GitHub Actions*.

## Licences

Polices Inter, Space Grotesk et Caveat : SIL Open Font License (voir
`FONTS-LICENSE.txt`). Sons et illustrations : faits pour ce projet.
