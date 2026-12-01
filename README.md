<p align="center">
  <img src="docs/visuels/light.svg" alt="Light — Espace d'étude Android" width="100%" />
</p>

<h1 align="center">Light</h1>

<p align="center">
  <strong>Espace d'étude Android — planning, focus immersif et suivi de progression.</strong><br/>
  Démarrage immédiat en mode local sans compte, avec synchronisation Cloud Firestore et assistant IA en option.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-1.3.0-6366F1?style=flat-square" alt="Version 1.3.0" />
  <img src="https://img.shields.io/badge/Android-API%2026%2B%20(target%2035)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android API 26+" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%C2%B7%20Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Java-17-ED8B00?style=flat-square" alt="Java 17" />
</p>

---

## Aperçu

**Light** centralise l'organisation d'étude sur Android :
- **Accueil** (`HomeDashboardScreen.kt`) : tâches du jour, progression vers l'objectif et raccourcis.
- **Planning & Tâches** (`PlannerScreen.kt`, `TaskCreationScreen.kt`) : planification quotidienne, création et suivi des tâches.
- **Focus & Mode Deep** (`FocusScreen.kt`) : minuteur Pomodoro / Deep Code / chronomètre avec fonds immersifs personnalisables (`FocusCustomization.kt`) et audio d'ambiance (`FocusAudioEngine.kt`).
- **Matrice d'Eisenhower & Projets** (`EisenhowerScreen.kt`, `ProjectsKanbanScreen.kt`) : priorisation par urgence/importance et tableau Kanban des tâches par projet.
- **Habitudes, Progression & Échéances** (`HabitsScreen.kt`, `ProgressScreen.kt`, `CountdownScreen.kt`, `FocusAnalyticsScreen.kt`).
- **Bibliothèque & Assistant IA** (`LibraryScreen.kt`, `AgentChatScreen.kt`, `LocalDocumentExtractor.kt`) : import de documents locaux et assistance en ligne.
- **Personnalisation & Thèmes** (`SettingsScreen.kt`, `Theme.kt`) : thèmes clair, sombre, OLED et dégradés dynamiques.

---

## Architecture

Les écrans Jetpack Compose observent l'état exposé par [`StudyViewModel`](app/src/main/java/com/example/ui/StudyViewModel.kt) via Kotlin `Flow`. [`MainActivity`](app/src/main/java/com/example/MainActivity.kt) sélectionne l'implémentation de [`StudyWorkspaceRepository`](app/src/main/java/com/example/data/repository/StudyWorkspaceRepository.kt) dans la version de production :

| Mode | Implémentation | Stockage |
| --- | --- | --- |
| **Connecté (Google / Firebase)** | [`StudyRepository`](app/src/main/java/com/example/data/repository/StudyRepository.kt) | Cloud Firestore + cache persistant |

> **Note :** la version de production n'embarque aucune implémentation locale ou factice — [`LocalTestStudyRepository`](app/src/test/java/com/example/data/repository/LocalTestStudyRepository.kt) vit dans les sources de test (hors APK) et ne sert qu'aux tests unitaires.

> L'assistant (`AiAgentRepository.kt`) nécessite toujours une connexion et une configuration fournisseur ; il n'existe pas de mode IA local.

---

## Structure du projet

```text
app/src/main/java/com/example/
├── MainActivity.kt                 # Point d'entrée, navigation et sélection du dépôt
├── audio/FocusAudioEngine.kt       # Moteur audio pour les sessions Focus
├── data/
│   ├── document/                   # Extraction de documents locaux
│   ├── model/                      # Modèles métier et navigation
│   ├── preferences/                # Préférences DataStore (thèmes, réglages)
│   └── repository/                 # Contrats et implémentations (Local / Firestore / IA)
└── ui/
    ├── StudyViewModel.kt           # État UI et actions utilisateur
    ├── components/                 # Composants réutilisables (cartes, graphiques, focus)
    ├── screens/                    # Écrans Compose (Accueil, Focus, Planning, Paramètres…)
    └── theme/                      # Thèmes Material 3, typographie et palettes
```

---

## Démarrage rapide

### Prérequis
- **JDK 17** (`sourceCompatibility` / `targetCompatibility` = `JavaVersion.VERSION_17`)
- **Android SDK** (`compileSdk 36`, `minSdk 26`, `targetSdk 35`)

### Commandes

```bash
# Cloner le dépôt
git clone https://github.com/joynagassi-cyber/Light.git
cd Light

# Compiler l'APK Debug
./gradlew assembleDebug

# Lancer les tests unitaires
./gradlew testDebugUnitTest
```

### Configuration optionnelle (Firebase & Release)
- **Firebase** : placer `google-services.json` dans `app/` (voir [`firebase-blueprint.json`](firebase-blueprint.json) et [`firestore.rules`](firestore.rules)).
- **Signature Release** : consulter [`LIGHT_SECRETS_AND_KEYSTORE.md`](LIGHT_SECRETS_AND_KEYSTORE.md) et [`app/build.gradle.kts`](app/build.gradle.kts).
