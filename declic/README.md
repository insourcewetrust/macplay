# Déclic

**Reprends le contrôle de ton temps d'écran. Un jour après l'autre.**

Déclic est une app Android (APK) de gestion du temps d'écran pensée comme un programme de sevrage :
on analyse ton usage réel, on fixe un objectif final, et l'app t'accompagne semaine après semaine
pour y arriver, avec des limites qui tiennent vraiment.

100 % local : aucun compte, aucun serveur, aucune donnée ne quitte le téléphone.
Le filtre web confie les requêtes DNS à Android, sans passer par un service tiers.

---

## 1. Plan complet des fonctionnalités

### A. Analyse de l'usage
| Fonction | Statut |
|---|---|
| Lecture de l'historique Android (UsageStatsManager) : temps par app, nombre d'ouvertures, répartition heure par heure | ✅ v0.1 |
| Reconstruction des sessions à partir des événements bruts (plus précis que les stats agrégées) | ✅ v0.1 |
| Historique long terme : Déclic enregistre chaque journée lui-même (Android ne garde qu'environ 7 à 10 jours de détail) | ✅ v0.1 |
| Repli sur les stats agrégées pour les jours plus anciens | ✅ v0.1 |
| Mode observation si pas d'historique : plan provisoire, recalibrage automatique après 3 jours | ✅ v0.1 |
| Catégorisation des apps (base d'apps connues + catégorie Play Store) | ✅ v0.1 |
| Insights « effet miroir » : jours par an, écart avec ton estimation, pic horaire, usage nocturne, part des apps addictives | ✅ v0.1 |
| Temps passé par catégorie de sites web (lu dans la barre d'adresse des navigateurs) | ✅ v0.1 |

### B. Questionnaire et recommandations intelligentes
| Fonction | Statut |
|---|---|
| Questionnaire : objectifs (sommeil, concentration, proches, stress, temps pour soi, addiction), estimation, objectif final, catégories problématiques, moments à risque, déclencheurs, horaires de sommeil, rythme | ✅ v0.1 |
| Score de nuisance par app : temps x risque de la catégorie x pondération selon tes objectifs x ce que tu as déclaré + poids des ouvertures | ✅ v0.1 |
| Limite quotidienne recommandée, proportionnelle à ton objectif global et plus sévère sur les catégories à risque | ✅ v0.1 |
| Nombre d'ouvertures max recommandé (plus strict si tu ouvres « par réflexe ») | ✅ v0.1 |
| Enveloppes hebdomadaire (un jour léger sur 7) et mensuelle (environ un jour léger par semaine), calculées sur les limites réellement en vigueur chaque jour | ✅ v0.1 |
| Blocage direct pour le contenu adulte et, selon ton profil, les paris | ✅ v0.1 |
| Plages sans écran proposées selon tes réponses (coucher, réveil, repas, focus travail) | ✅ v0.1 |
| Explication en clair de chaque recommandation | ✅ v0.1 |

### C. Limites qui tiennent vraiment
| Fonction | Statut |
|---|---|
| Blocage plein écran quand une limite est atteinte (temps, ouvertures, hebdo, mensuel, budget du jour, plage horaire, focus) | ✅ v0.1 |
| **Aucun bouton « +15 min »**. Une limite atteinte, c'est fini pour la journée | ✅ v0.1 |
| Durcir une règle : immédiat. L'assouplir : délai de réflexion (24 h, 3 jours ou 7 jours selon le rythme), annulable | ✅ v0.1 |
| **Mode Béton** (1 à 90 jours) : aucun assouplissement possible, pages des réglages permettant de désactiver ou désinstaller Déclic fermées automatiquement | ✅ v0.1 |
| Anti-désinstallation via administrateur de l'appareil | ✅ v0.1 |
| Pause d'intention : écran de respiration de 8 s avant d'ouvrir une app piégeuse, avec « Je laisse tomber » | ✅ v0.1 |
| Alertes « plus que 5 min » et « plus qu'1 min » | ✅ v0.1 |
| Session focus non interruptible | ✅ v0.1 |
| Apps essentielles toujours accessibles (téléphone, SMS, réveil, GPS...) | ✅ v0.1 |
| Mode Device Owner (via ADB, une fois) : verrouillage quasi total, désinstallation impossible | 🔜 v0.3 |
| Détection de changement d'heure système (triche) | 🔜 v0.2 |

### D. Blocage web sur tous les navigateurs
| Fonction | Statut |
|---|---|
| Groupes de sites : jeux vidéo, réseaux sociaux, vidéo, adulte, paris, shopping, actus, rencontres | ✅ v0.1 |
| Lecture de l'adresse dans Chrome, Firefox, Samsung Internet, Brave, Edge, Opera, DuckDuckGo, Vivaldi, Kiwi, Ecosia... : temps mesuré et limite par catégorie | ✅ v0.1 |
| Filtre DNS local (VPN local, résolution confiée à Android) : bloque les domaines dans **tous** les navigateurs et dans les apps que Déclic ne gère pas déjà (ni limitées, ni exclues, ni essentielles) | ✅ v0.1 |
| Les catégories dont la limite du jour est atteinte sont coupées automatiquement au niveau DNS | ✅ v0.1 |
| Pendant une plage sans écran ou un focus : toutes les catégories coupées | ✅ v0.1 |
| Listes de domaines étendues et mises à jour, sites personnalisés | 🔜 v0.2 |

### E. Programme de sevrage (comme pour la cigarette)
| Fonction | Statut |
|---|---|
| Point de départ mesuré, objectif final choisi, nombre de semaines calculé selon le rythme | ✅ v0.1 |
| Paliers hebdomadaires à décroissance géométrique (chaque marche « paraît » de la même taille) | ✅ v0.1 |
| Toutes les limites d'apps descendent en même temps que le budget global | ✅ v0.1 |
| Semaine réussie (4 jours sur 7 sous le budget) : palier suivant. Sinon : on consolide, sans culpabiliser | ✅ v0.1 |
| Mode maintien une fois l'objectif atteint | ✅ v0.1 |
| Bilan du matin, bilan du soir (humeur, envies, note), coach contextuel | ✅ v0.1 |
| Série de jours réussis, score Déclic sur 100, temps regagné et équivalents (livres, films, km, nuits) | ✅ v0.1 |
| 15 badges | ✅ v0.1 |
| Graphiques jour par jour avec ligne de budget, courbe du programme | ✅ v0.1 |
| Widget d'écran d'accueil | 🔜 v0.2 |
| Gestion des notifications (regrouper / couper celles des apps limitées) | 🔜 v0.2 |
| Mode niveaux de gris le soir (nécessite une autorisation ADB) | 🔜 v0.3 |
| Partenaire de responsabilité (un proche reçoit un résumé hebdo) | 🔜 v0.3 |

---

## 2. Ce qu'on peut faire, et ce qu'on ne peut pas

**Possible sur Android (et fait) :**
- Lire l'historique d'utilisation, après autorisation « Accès aux données d'utilisation ».
- Savoir quelle app est ouverte et la bloquer instantanément grâce au service d'accessibilité.
- Lire l'adresse des sites dans les navigateurs (accessibilité) et bloquer des domaines dans tous les navigateurs (VPN DNS local).
- Rendre la triche pénible : délai de réflexion, Mode Béton, fermeture automatique des pages de désactivation, administrateur de l'appareil.

**Impossible ou limité (Android ne le permet pas à une app normale) :**
- Empêcher à 100 % la désinstallation : le mode sans échec ou un ordinateur avec ADB contournent toujours une app. Seul le mode « Device Owner » (installation via ADB) s'en approche.
- Bloquer une partie d'un site (ex : YouTube oui, Shorts non) via le DNS : on bloque des domaines entiers. La lecture de la barre d'adresse permet un peu plus de finesse, à venir.
- Un navigateur configuré avec un DNS chiffré personnalisé échappe au filtre DNS (mais pas à la lecture de la barre d'adresse).
- Un seul VPN peut être actif à la fois sur Android.
- Publication sur le Play Store : Google encadre très strictement l'usage de l'accessibilité et du VPN. L'app est donc pensée pour être installée en APK.

**Sur Android 13+, pour une app installée en APK** : le service d'accessibilité est grisé par défaut.
Il faut ouvrir *Paramètres > Applications > Déclic > menu ⋮ > Autoriser les paramètres restreints*, puis l'activer. L'app guide l'utilisateur.

---

## 3. Architecture

```
app/src/main/java/app/declic/
├── model/       Données (profil, limites, programme, historique, état)
├── data/        Store (état JSON local), lecture de l'usage, historique, catalogues apps et domaines
├── logic/       Analyzer (analyse), Recommender (plan), ProgramEngine (sevrage, score, badges), Policy (règles et anti-contournement)
├── service/     GuardService (accessibilité), DnsVpnService (filtre web), admin et démarrage
├── work/        Tâche de fond horaire (historique, paliers, bilans), notifications
└── ui/          Jetpack Compose : onboarding, Aujourd'hui, Progrès, Limites, Moi, écrans de blocage et de pause
```

Kotlin, Jetpack Compose (Material 3), WorkManager, kotlinx.serialization. minSdk 26 (Android 8), targetSdk 35.

## 4. Compiler l'APK

- **Automatique** : chaque push sur `declic/` lance le workflow GitHub Actions « Declic Android APK ». L'APK est téléchargeable dans l'onglet *Actions* > dernier run > *Artifacts* > `declic-apk`.
- **En local** (Android Studio ou SDK installé) : `cd declic && ./gradlew assembleDebug`, puis `app/build/outputs/apk/debug/app-debug.apk`.
