# Mitwirken an der HUBIplan-App

Danke für dein Interesse! Fehlermeldungen, Verbesserungsvorschläge und Pull Requests sind
willkommen. Contributions in English are welcome as well.

## Bevor du loslegst

- **Fehler und Ideen** als [Issue](https://github.com/hubiplan/hubiplan-android/issues) melden. Für
  größere Änderungen bitte zuerst ein Issue eröffnen und den Weg absprechen, damit keine
  Arbeit umsonst ist.
- **Sicherheitslücken** nie öffentlich, sondern wie in [SECURITY.md](SECURITY.md) beschrieben.
- **Nur erfundene Daten**: in Code, Tests, Beispielen, Bildschirmfotos und Fehlerberichten
  nie echte Namen, Anschriften, Bankverbindungen oder Fotos von Vereinsmitgliedern.
- **Keine Geheimnisse**: keine Passwörter, Signaturschlüssel, `keystore.properties`,
  `firebase.properties` oder `.env`-Dateien einchecken.
- **Öffentliche Unterlagen neutral halten**: keine internen Chat- oder Sitzungslinks,
  nicht öffentlichen Hostnamen, persönlichen Rechnerpfade oder echten Betriebsdaten in
  Dateien, Commit-Nachrichten oder Pull Requests.

## Pull Requests

1. Repository forken, einen Branch anlegen, Änderung mit Tests umsetzen.
2. Prüfen:
   ```bash
   scripts/test.sh          # Unit-Tests, Lint, Debug-APKs, Prüfung „foss ohne Google“
   ```
3. Pull Request gegen `main` öffnen und kurz beschreiben, was sich ändert und warum.
   Den Abschnitt „Für die Änderungshinweise“ der Vorlage auf Deutsch und Englisch ausfüllen.

Hinweise zum Stil:

- Oberfläche, Dokumentation und Commit-Nachrichten sind **deutsch**, in einfacher Sprache.
- Namen im Code: **Fachbegriffe deutsch**, wie Vereine sie sagen (`auskunft`, `beitragslauf`,
  `ueberweisung`), **technische Begriffe englisch** (`view`, `serializer`, `cache`, `retry`).
  Das gilt für neue Namen; bestehende werden nicht eigens umbenannt, nur wenn ohnehin an der
  Stelle gearbeitet wird.
- Fremde Dateien (Schriften, Bilder, übernommener Code) mit Rechteinhaber und Lizenz in
  `REUSE.toml` eintragen; `reuse lint` prüft das (REUSE 3.3, Lizenztexte in `LICENSES/`).
- **Keine proprietären Google-Dienste in `foss`**: Firebase und Play-Dienste nur in `play`
  (`app/src/play/`). Freie Bibliotheken unter Apache-2.0 (z. B. AndroidX) sind in Ordnung.
- Die App spricht nur mit der HUBIplan-Instanz des Mitglieds (`/api/app/v1/`,
  `/api/portal/…`), nie mit Analyse-, Werbe- oder anderen Fremddiensten. Neue Endpunkte
  entstehen zuerst in [hubiplan](https://github.com/hubiplan/hubiplan).
- Neue Funktionen allgemein halten: Die App soll für Vereine jeder Art passen.
- Verhalten und Formate gelten auch für die iOS-App: Änderungen in
  [hubiplan-ios](https://github.com/hubiplan/hubiplan-ios) nachziehen oder im Pull Request
  darauf hinweisen; gleiche Fälle bekommen dort gleiche Tests.
- Neue Abhängigkeiten müssen mit der AGPL-3.0 verträglich sein (z. B. MIT, BSD, Apache-2.0,
  LGPL, MPL-2.0). Nicht möglich: GPL-2.0-only, SSPL, „nur nicht-kommerziell“, proprietär.
  Jede neue Bibliothek braucht einen Eintrag in der Lizenzzuordnung, sonst bricht der Bau ab;
  siehe [docs/lizenzen.md](docs/lizenzen.md). Neue oder geänderte Abhängigkeiten brauchen
  außerdem ihre Prüfsummen in `gradle/verification-metadata.xml` (`scripts/pruefsummen.sh`).
- Gestaltung „Frisch mobil“: neue Bildschirme aus den Bausteinen in `Bausteine.kt`; Farben,
  Abstände und Symbole stehen in `app/src/main/assets/design/` und sind mit der iOS-App
  gemeinsam (`DesignWerteTest`), siehe [docs/gestaltung.md](docs/gestaltung.md). Formulare
  schützen angefangene Eingaben (`rememberFormDraft`, geprüft von `FormulareTest`).
- Jeder neue Text in der App gleich auch auf Englisch: `tr(…)`/`trn(…)` und ein Eintrag in
  `app/src/main/assets/texte/en.json`; `TexteTest` schlägt sonst fehl.
- Es gibt keine automatische CI; vor dem Merge testet der Betreuer jeden Pull Request lokal
  mit `scripts/test.sh`.

## Beitragsbedingungen

Die App steht wie HUBIplan unter der AGPL-3.0-or-later, mit einer
[Zusatzerlaubnis nach § 7](README.md#zusätzliche-erlaubnis-für-google-bibliotheken-agpl--7)
für die Google-Bibliotheken der Variante `play`. Damit das Projekt auch künftig auf veränderte
Anforderungen reagieren kann (z. B. weitere Zusatzerlaubnisse nach AGPL § 7 oder eine
spätere Lizenzanpassung), gelten für jeden Beitrag diese Bedingungen. Mit dem Einreichen eines Pull Requests stimmst du ihnen zu:

1. **Eigene Arbeit.** Der Beitrag stammt von dir, oder du bist berechtigt, ihn unter diesen
   Bedingungen einzureichen. Enthält er fremden Code, nennst du Herkunft und Lizenz. Gehört
   dein Beitrag rechtlich deinem Arbeitgeber oder Auftraggeber, hat dieser zugestimmt.
2. **Lizenz.** Du stellst den Beitrag unter die AGPL-3.0-or-later, wie das übrige Projekt,
   und zwar einschließlich der Zusatzerlaubnis nach AGPL § 7 für die Google Play-Dienste und
   Firebase, die im README steht.
3. **Zusätzliches Nutzungsrecht.** Du räumst Ralf Philipsen (Philipsen EDV) als Herausgeber
   zusätzlich ein einfaches, zeitlich und räumlich unbeschränktes, unentgeltliches und
   unwiderrufliches Recht ein, deinen Beitrag auch unter anderen Lizenzbedingungen zu nutzen,
   zu bearbeiten und weiterzugeben, einschließlich Zusatzerlaubnissen nach AGPL § 7. Dieses
   Recht darf er an Nachfolger in der Herausgeberschaft übertragen. Im Gegenzug sagt der
   Herausgeber zu, deinen Beitrag stets auch unter einer von der Free Software Foundation
   oder der Open Source Initiative anerkannten freien Lizenz zugänglich zu halten.
4. **Deine Rechte bleiben.** Du behältst dein Urheberrecht und darfst deinen Beitrag
   weiterhin beliebig selbst nutzen.
5. **Nennung.** Du wirst über die Git-Historie als Urheber genannt.
6. **Keine Gewährleistung.** Du gibst den Beitrag ohne Gewährleistung, soweit das Gesetz
   dies zulässt.

Die Pull-Request-Vorlage fragt die Zustimmung mit einem Häkchen ab.

> **English summary:** By submitting a pull request you confirm that you have the right to
> contribute it, you license it under AGPL-3.0-or-later including the additional permission
> under section 7 for the Google Play services and Firebase libraries stated in the README,
> and you additionally grant Ralf Philipsen (Philipsen EDV) a non-exclusive, perpetual,
> irrevocable, royalty-free right to use and distribute your contribution under other
> license terms as well (including additional permissions under AGPL section 7); in return
> your contribution always stays available under a free software license. You keep your
> copyright. The German text above is binding.
