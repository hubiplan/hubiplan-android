# Bedienung im Einzelnen

Ergänzung zur Übersicht im [README](../README.md): wie sich einzelne Bereiche der App verhalten.
Jeder Abschnitt hat am Ende eine englische Kurzfassung.

## Passwort vergessen

Trage unter „Oder mit E-Mail und Passwort anmelden“ zuerst die gültige Adresse deines Vereins
ein. „Passwort vergessen? Im Browser zurücksetzen“ öffnet die vorhandene
Passwortwiederherstellung genau dieser Instanz. E-Mail und Passwort werden nicht im
Browserlink mitgegeben. Setze das Passwort dort zurück, kehre zur App zurück und melde dich
mit dem neuen Passwort an. Ist kein Browser verfügbar, zeigt die App die kopierbare
Zieladresse. Fehlt die Adresse oder ist sie ungültig bzw. unverschlüsseltes HTTP, bleibt der
Knopf trotzdem antippbar: Die App springt dann ins Adressfeld und sagt dort, was fehlt. Genauso
zeigt „Anmelden“ bei leeren Feldern einen Hinweis am Feld. Nur während der Anmeldung sind beide
Knöpfe gesperrt.

**English:** Under “Or sign in with email and password”, first enter your club’s valid
address. “Forgot password? Reset in browser” opens that instance’s existing password recovery
page without adding your email or password to the link. Reset the password there, return to
the app and sign in with the new password. If no browser is available, the app displays a
selectable destination address. If the address is missing, invalid or plain HTTP, the button
still responds: the app moves to the address field and explains what is missing there. “Sign
in” likewise shows a hint next to empty fields. Both buttons are only disabled while signing in.

## Navigation

Die Leiste unten (auf dem Tablet seitlich) hat für alle dieselben fünf Reiter mit kurzen,
einzeiligen Beschriftungen: **Start**, **Termine**, **Neues** (Mitteilungen, Pinnwand, Umfragen),
**Verein** (Mitmachen, Noten, Aufgaben, Versammlungen, Dokumente) und **Ich** (Ausweis, Geld,
Meine Daten). Das Symbol **Verwaltung** im Kopf wechselt in den Arbeitsbereich Verwaltung: Die
Leiste zeigt dann **Zu tun**, die Bereiche der Rechte wie bei Konten ohne Mitgliederbereich und
**Mitglied**, das zurückführt; Zurück führt aus „Zu tun“ ebenfalls zurück. Bei großer Schrift werden die
Beschriftungen bei Bedarf etwas kleiner statt umzubrechen. Der aktive Reiter ist farbig
hinterlegt; in Noten und Aufgaben ist es „Verein“. In jeder Detailansicht stehen der Pfeil zurück
und der Titel oben in der Kopfleiste; System-Zurück führt
ebenfalls eine Ebene zurück, aus Noten und Aufgaben zu „Verein“ und aus jedem anderen Reiter zu
„Start“. Ab 840 dp Breite (Tablet
quer) stehen Liste und Detail nebeneinander. Aufbau und Gestaltung im Einzelnen:
[gestaltung.md](gestaltung.md).

Oben auf „Start“ sucht **In der App suchen** ab zwei Zeichen in den Bereichen der App (auch über
Stichworte, etwa „Protokoll“ für Versammlungen), in den zuletzt geladenen Terminen und in den
Mitteilungen auf dem Gerät; je Gruppe höchstens fünf Treffer. Regeln in `ui/AppSuche.kt`.

Termin und Mitteilung öffnen auf dem Telefon als hohes Blatt über der Liste (`ListDetail(blatt =
true)`); Wischen nach unten, Zurück oder der Pfeil im Blatt schließt es, ein angefangenes Formular
fragt vorher nach. Ab 840 dp bleiben Liste und Detail nebeneinander.

**Widgets** (`widget/`): „Nächster Termin“ zeigt Titel, Zeit und Ort des nächsten Termins im
gewählten Zugang; ist eine Rückmeldung erbeten, stehen „Zusagen“ und „Absagen“ darunter (gesendet
wie aus der Benachrichtigung, ohne Netz später). „Ausweis“ öffnet den Ausweis und zeigt weder Namen
noch Mitgliedsnummer. Den Stand schreibt die App beim Laden der Termine und beim Abgleich im
Hintergrund; beim Abmelden wird er geleert. Antworten und Öffnen prüfen den Startschlüssel der App.

**English:** The bar at the bottom (at the side on tablets) has the same five tabs for everyone,
with short single-line labels: **Start**, **Events**, **News** (messages, pinboard, surveys),
**Club** (taking part, sheet music, tasks, meetings, documents) and **Me** (ID card, money, my
data). The **Admin** icon in the top bar switches to the admin workspace with its own bar: **To
do**, the areas of your rights and **Member** to switch back. Every detail view shows the back arrow and
title in the top bar; system back goes up one level, from sheet music and tasks to “Club” and from
any other tab to “Start”. From
840 dp (tablet landscape) list and detail sit side by side.

At the top of “Start”, **Search the app** searches from two characters on in the app's areas
(also by keywords such as “minutes” for meetings), the most recently loaded events and the
messages on the device; at most five hits per group.

On phones, an event or message opens as a tall sheet over the list; swiping down, Back or the
arrow in the sheet closes it, and a started form asks first.

**Widgets**: “Next event” shows the next event of the selected access with accept and decline
when a reply is requested; “Card” opens the membership card without showing name or number.

## Konten ohne Mitgliederbereich

Ein Konto mit Rolle, aber ohne Zugang zum Mitgliederbereich (zum Beispiel ein Kassierer, der
selbst kein Mitglied ist, oder eine Einheit, die nur das Kassenbuch nutzt), sieht in der Leiste
statt Start, Termine und Neues die Verwaltung: **Zu tun** (Zu erledigen, Neu, Kacheln), in der
Mitte bis zu drei Reiter und **Ich** (Mein Konto). Bei höchstens drei Bereichen bekommt jeder
Bereich einen Reiter (etwa Kassenbuch, Rechnungen, Partner); bei mehr werden die Gruppen der
Startliste zu Reitern, ab vier Gruppen stehen die letzten unter „Mehr“. Die Reiter richten sich
nach der gewählten Einheit. Solange die Verwaltung gesperrt ist, zeigt jeder Reiter außer „Ich“
das Freischalten. Zurück führt aus jedem Reiter zuerst zu „Zu tun“. Dafür braucht die Instanz
die Funktion `app-nur-verwaltung`; ältere Instanzen verbinden solche Konten nicht.

Unter „Mein Konto › Einstellungen › Mitteilungen“ steht für Konten mit Verwaltungsrechten der
Schalter „Hinweise der Verwaltung („Zu erledigen“)“: Ist er an, meldet sich das Telefon, wenn in
einer verwalteten Einheit etwas Neues wartet (zum Beispiel eine eingegangene Rechnung). Der
Hinweis nennt nur Art und Einheit; der Schalter gilt je Gerät.

## Reiter „Verein“ und „Ich“

Die Bereiche von „Mein Bereich“ im Browser stehen auf zwei Reiter verteilt. **Verein** zeigt unter
„Mitmachen“ zuerst **Aufgaben** (mit den Helferdiensten), dann Training, Mannschaften,
Wettbewerbe, Abwesenheiten, Belegung und zuletzt **Noten**; darunter „Versammlungen und
Dokumente“. **Ich** zeigt den Ausweis und die Gruppen „Geld“ (Rechnungen, Beitragsnachweise,
Bestellungen, Verzehrkonto, Auslagen) und „Meine Daten“. Gibt es unter „Verein“ nichts, sagt der
Reiter das. Die Punkte im Einzelnen: Ganz oben der **Mitgliedsausweis**; Tippen zeigt ihn groß, ohne Netz den zuletzt
gespeicherten. Lange auf das App-Symbol drücken bietet „Ausweis zeigen“, das ihn direkt groß
öffnet. Darunter eine Liste mit Kurzstand rechts und der Zahl offener Punkte:

- **Meine Daten**: Anschrift, Telefon, Foto, „Änderung melden“. Erlaubt der Verein das Kündigen im
  Mitgliederbereich, steht darunter „Mitgliedschaft kündigen“: frühestes Datum nach der Regel des
  Vereins, ein späteres ist wählbar, dazu eine Nachricht an den Verein. Eine offene Kündigung
  lässt sich zurücknehmen, bis der Vorstand entschieden hat.
- **Rechnungen**: offene zuerst mit Betrag und Fälligkeit, „PDF ansehen“, darunter Beiträge über
  eine Sammelrechnung und das Lastschriftmandat (nur ansehen; erteilen, ändern und widerrufen im
  Browser). PDFs öffnet die App nur online; sie liegen nur kurz im Cache und werden beim nächsten
  Öffnen, spätestens nach etwa einer Stunde, beim Start und beim Abmelden gelöscht.
- **Versammlungen**: Einladungen mit Ort, Zeit und Tagesordnung, „Antrag stellen“ bis zur Frist,
  eigene Anträge mit Stand und „Antrag zurückziehen“, darunter freigegebene Protokolle als PDF.
  Läuft eine Versammlung, meldet „QR-Code scannen: Ich bin da“ mit dem wechselnden Code vom
  Bildschirm der Leitung an; erlaubt der Verein die Teilnahme aus der Ferne, geht das auch mit
  „Online teilnehmen“. In der Versammlungsansicht stimmt das Mitglied bei laufenden Abstimmungen
  ab (für jede Vollmacht eine eigene Stimme, nicht änderbar), sieht danach das Ergebnis und meldet
  sich mit „Ich gehe“ ab. Die Ansicht fragt alle vier Sekunden nach (HUBIplan ab Versammlungen V7).
- **Wettbewerbe**: oben „Gemeldet“ (wofür der Verein das Mitglied gemeldet hat, mit Mannschaft
  oder Liste, Position, Ersatz und Bestätigung des Veranstalters), darunter Plätze, Werte, Titel
  und Ranglisten.
- **Abwesenheiten** (für Musiker): Zeiträume eintragen, ändern oder entfernen, in denen man nicht
  mitspielen kann, ohne Begründung. Bestehende Einteilungen bleiben; dort zusätzlich absagen.
- **Belegung** (wenn der Verein Objekte zum Anfragen freigibt): belegte Zeiten je Woche, eine
  Anfrage für Vereinsheim, Räume oder Material stellen (Zweck, Zeit oder ganztägig, Notiz) und
  eigene Anfragen oder Buchungen stornieren. Die Verwaltung bestätigt oder lehnt per Mail ab.
- **Training** (wenn der Verein das Modul Training nutzt): „QR-Code scannen und einchecken“ liest
  den QR-Code der Übungsleitung und trägt dich als anwesend ein; darunter, wie oft du dieses Jahr
  da warst. Mit Schießsport auch das eigene Schießbuch mit dem Stand nach § 14 WaffG (Erwerb und
  Besitz) und „Schießtermin melden“ für Termine in anderen Vereinen oder bei Wettkämpfen; noch
  nicht bestätigte Meldungen lassen sich zurückziehen. Wer Trainings leiten darf, legt unter
  „Trainings leiten“ einen Übungsabend für heute an, hakt die Anwesenden ab und zeigt den QR-Code
  zum Einchecken, auch bildschirmfüllend (HUBIplan ab Training B1).
- **Umfragen**: Umfragen und Meinungsbilder des Vereins, offene zuerst, mit der Zahl der Umfragen,
  die noch auf deine Antwort warten. Antworten (Auswahl, Ja/Nein/Enthaltung, Terminfindung,
  Mengen wie die Essenswahl, Freitext), ändern oder zurückziehen bis zum Ende, Ergebnis je nach
  Einstellung, bei anonymen Umfragen erst ab fünf Antworten. Ist aus einer Terminfindung ein
  Termin entstanden, übernimmt „Zusage übernehmen“ die Zusage. Neue Umfragen und Erinnerungen
  kommen als Hinweis (HUBIplan ab Umfragen U1).
- **Auslagen** (wenn der Verein das Modul Auslagen erstatten nutzt, nur mit Amt oder Rolle im
  Verein): selbst bezahlte Ausgaben melden, mit Foto des Belegs aus der Kamera oder der Galerie
  (verkleinert, ohne Standortdaten), Betrag, Zweck und Bankverbindung; Fahrtkosten mit Strecke und
  Kilometern. Einreichen oder als Entwurf speichern, Rückfragen der Kasse beantworten, Beleg
  ergänzen, zurückziehen. Ohne Verbindung bleiben die Angaben stehen; erneutes Senden legt keine
  doppelte Auslage an. Prüfen und auszahlen macht die Kasse im Browser (HUBIplan ab Auslagen A1).
- **Helferdienste**: führt in den Reiter „Aufgaben“ zu den Helferdiensten.
- **Dokumente**: freigegebene Dokumente des Vereins, nur lesen.

Es erscheinen nur Punkte, deren Modul der Verein eingeschaltet hat. Pfeil oder System-Zurück
führen aus einer Unterseite zurück zur Liste.

**English:** The areas of “My area” in the browser are split across two tabs. **Club** lists
tasks (with volunteer duties), training, teams, competitions, absences, bookings and sheet music,
then meetings and documents. **Me** holds the ID card, money and my data. Your
**membership card** is at the top; tap it to show it large, offline the last saved one.
Long-pressing the app icon offers “Show ID card”, which opens it large straight away. Below is a
list with a short status on the right and the number of open items: **My data** (address, phone,
photo, “Report change”), **Invoices** (open ones first with amount and due date, “View PDF”,
fees via a collective invoice and your direct debit mandate, view only), **Meetings**
(invitations with agenda, “Submit a motion” until the deadline, your motions with status and
“Withdraw motion”, released minutes as PDF), **My results**, **Volunteer duties** (opens them in
the “Tasks” tab) and **Documents** (read only). PDFs open only online and are kept in the cache
only briefly. Only items whose module is switched on appear.

## Noten und Notenpult

Für Musiker (Modul Musik und Notenarchiv an, aktives Musikerprofil) gibt es den Bereich **Noten**:
oben Favoriten und zuletzt gespielte Stücke, darunter die festen **Notenmappen** des Vereins
(Marschbuch, Repertoire …) und die eigenen **Proben und Auftritte** in Programmreihenfolge. Die
App zeigt nur die Dateien der eigenen Stimme, so wie der Server sie freigibt. Das Suchfeld findet
Stücke über alle Mappen nach Titel, Komponist oder Nummer, ohne Netz, Umlaute tolerant und nach
Wortanfängen („alte kam“ findet „Alte Kameraden“).

- **Für unterwegs laden** legt alle Noten einer Mappe verschlüsselt auf das Gerät (nicht in
  Downloads oder Galerie). Feste Mappen bleiben dann dauerhaft dort; Proben und Auftritte lädt die
  App am Vortag über WLAN selbst (abschaltbar). Was der Server nicht mehr liefert (Stimme entfernt,
  Freigabe entzogen, Termin abgesagt oder älter als 7 Tage), löscht der nächste Abgleich; beim
  Abmelden ist alles weg.
- **Spielen** öffnet das **Notenpult** im Vollbild. Der Bildschirm bleibt an. Blättern: Tippen
  (linkes Drittel zurück, sonst vor), Wischen, Lautstärketasten (leiser = vor) oder ein
  Bluetooth-Fußpedal (Pfeiltasten, Bild auf/ab, Leertaste). Am Ende eines Stücks geht es ins
  nächste. Langes Drücken des Pedals öffnet die Schnellwahl.
- Tipp in die Bildmitte zeigt die Kopfzeile: Stück, Seite, Uhr, Akku, **Stück wählen**
  (Nummernfeld, Suche, Liste, „Zurück zu …“), **Sperren** (Tippen und Wischen aus, lang drücken
  entsperrt), **Anhören** (Hörbeispiel oder aus MusicXML gesetztes MIDI, Tempo 50–100 %),
  Transponieren bei MusicXML-Noten und Einstellungen: Nachtmodus, volle Helligkeit, Ränder
  abschneiden, halbe Seite wenden, zwei Seiten nebeneinander (Tablet quer), Drehung sperren,
  Blätterwege, Lautstärketasten vertauschen.
- **Leitung:** Wer Musik bearbeiten darf oder für die Mappe bzw. den Termin als Leitung
  eingetragen ist, sieht **An alle senden**. Alle Geräte mit derselben Mappe zeigen dann
  „Dirigent: Nr. 27 · Alte Kameraden“ und springen nach 3 Sekunden dorthin, außer man tippt
  **Bleiben** (auf „nur anzeigen“ umstellbar).
- Während das Notenpult offen ist, meldet sich HUBIplan nur still. „Bitte nicht stören“ für andere
  Apps schaltet man selbst ein; die App bietet einen Knopf zu den Einstellungen.

**English:** Musicians (music and score modules on, active musician profile) get **Sheet music**:
favourites and recently played pieces, the club's fixed **music folders** (march book,
repertoire …) and their own **rehearsals and performances** in programme order, always only the
files of their own part. Search works across all folders, offline, by title, composer or number.
**Download for offline use** stores a folder encrypted on the device; rehearsals and performances
are fetched the day before over Wi-Fi. Anything the server no longer delivers is deleted at the
next sync, and everything on logout. **Play** opens the full-screen **music stand**: the screen
stays on; turn pages by tapping, swiping, volume keys or a Bluetooth foot pedal; the next piece
follows at the end. Tap the middle for the header with **Choose piece** (number pad, search),
**Lock**, **Listen**, transposition for MusicXML and display settings. Leaders can **Send to
everyone**; other devices jump to the piece after 3 seconds unless you tap **Stay**.

## Aufgaben im Mitgliederbereich

Der Bereich **Aufgaben** zeigt ausdrücklich zugewiesene Aufgaben und offene Angebote deiner
aktuell gewählten Mitgliedschaft. Du kannst ein Angebot übernehmen und, soweit freigegeben,
erledigen oder wieder öffnen. Eine noch offene Übernahme kannst du zurückgeben. Dafür ist kein
Vorstandszugang nötig; Verwaltungsrechte werden dadurch nicht erteilt. Anhänge öffnest du über
den Browser im selben Mitgliederbereich.

Aufgabenhinweise öffnen genau das betroffene Konto und den freigegebenen Mitgliedszugang. Ein
nicht mehr verfügbarer Zugang fällt nicht auf eine andere Mitgliedschaft oder die Verwaltung
zurück. Die App lädt die Berechtigung und den Aufgabenstand frisch; nach Fehlern werden alte
Inhalte verworfen. Aufgaben werden nur im Arbeitsspeicher gehalten. Auch gemeinsame
Instanzaufgaben lassen sich bei ausgefallener Quelle nicht scheinbar offline erledigen.
Instanzübergreifende Aufgaben gleicht der eigene HUBIplan-Server ab; die App verbindet sich
weiterhin nur mit der eigenen Instanz.

**English:** The **Tasks** tab lists tasks assigned to the selected membership and open
offers you can take on, complete or reopen where permitted. This grants no administration
rights. Task notifications open exactly the affected account and membership; content is
reloaded and kept in memory only.

## Helferdienste im Mitgliederbereich

Nutzt der Verein Helferdienste, schaltet der Bereich **Aufgaben** oben zwischen „Aufgaben“ und
„Helferdienste“ um; ohne Modul Aufgaben zeigt er nur die Helferdienste. Unter **Meine Dienste**
stehen die eigenen Schichten; bis zur Frist des Plans lassen sie sich mit **Dienst absagen**
zurückgeben, danach nur über die Verwaltung. Darunter zeigen die veröffentlichten Dienstpläne
freie Schichten mit Ort und Mindestalter; mit **Mich eintragen** trägst du dich ein, wenn der
Plan das Selbsteintragen erlaubt. Die Kalenderdatei „Meine Dienste“ gibt es über **Im Browser
öffnen**. Inhalte werden nur im Arbeitsspeicher gehalten.

**English:** If the club uses volunteer shifts, the **Tasks** tab switches between tasks and
shifts. **My shifts** lists your own shifts, which you can cancel until the plan’s deadline;
published plans show open shifts you can sign up for when self sign-up is allowed.

## Mitteilungen lesen und Anhänge öffnen

Der Eingang **Mitteilungen** (in der Leiste unten „Neues“) enthält dieselben empfangenen Schreiben wie **Mein Bereich ›
Mitteilungen** im Web. Absätze, fett/kursiv, Listen und sichere Web-/E-Mail-Links werden nativ
dargestellt. Die Dateinamen der Anhänge stehen bei der Mitteilung. **Diese Mitteilung mit Anhängen
im Browser öffnen** führt zur ausgewählten Mitteilung und zum Mitgliederzugang. Eine nötige
Browseranmeldung bleibt unabhängig von der App und führt danach zum Ziel zurück. Fehlt ein
Browser, lässt sich die angezeigte Zieladresse kopieren.

Terminantworten und Aufgabenaktionen bestätigen einen erfolgreichen Serverabschluss als
höfliche Statusmeldung. Fehler entfernen vorherige Erfolge und bleiben mit Korrektur- oder
Wiederholungsmöglichkeit sichtbar.

Im Termin stehen Ort, Anfahrt und der Knopf **Navigation starten** (öffnet die Navigations-App
des Telefons), dazu **Route in OpenStreetMap** und **Route in Google Maps**, wenn der Verein den
Ort angegeben hat. Anhänge des Termins öffnen sich direkt in der App. Bis zum Anmeldeschluss
lässt sich die Rückmeldung jederzeit ändern; erlaubt der Termin es, gibt es **Vielleicht** und
eine Bemerkung (auf Wunsch mit eigener Frage). Einladungen und Rundschreiben zu einem Termin
kommen als Benachrichtigung mit den Knöpfen Zusage, Absage und gegebenenfalls Vielleicht.

**English:** The event shows place, directions and **Start navigation**, plus route links to
OpenStreetMap and Google Maps. Event attachments open in the app. Replies can be changed until
the deadline; where allowed there is **Maybe** and a comment. Invitations and circulars about an
event arrive as notifications with accept, decline and, if allowed, maybe buttons.

**English:** **Messages** shows the same received circulars as the member area on the web,
with native formatting. Attachments open in the browser for the selected message and
membership.

## Aktualisieren, Fehler und ohne Netz

Termine, Mitteilungen, Aufgaben, Helferdienste und die Listen der Verwaltung lädst du neu, indem
du die Liste nach unten ziehst. Über der Liste steht, von wann der Stand ist („Stand: 14:32 Uhr“);
mit TalkBack bietet diese Zeile die Aktion „Aktualisieren“ an. Beim Aktualisieren bleibt die
bisherige Liste sichtbar. Ohne Netz erscheint ein grauer Hinweis mit Wolke, z. B. „Offline – du
siehst den Stand von 14:32 Uhr.“, mit „Erneut laden“. Andere Fehler stehen in einer roten Fläche
in Alltagssprache („HUBIplan antwortet gerade nicht.“); den Statuscode des Servers zeigt
„Details“.

Den Vorschlag „Auf den Startbildschirm legen?“ zeigt die App nur in der Terminliste und nur
beim ersten Mal; später geht es über „Mein Konto › Konto“.

„Mein Konto“ zeigt oben Name, Adresse und Verein und darunter drei Unterseiten: **Konto**
(weitere Konten, Startbildschirm, Abmelden, Konto und Daten löschen), **Einstellungen** (Sprache,
Gerätekalender, Mitteilungen, Hinweise) und **Über und Rechtliches** (Hilfe, Datenschutz,
Impressum, Lizenzen, Quellcode, Version). Jede Einstellung ist so in zwei Tipps erreichbar.

Hat das Telefon keine Bildschirmsperre, führt in der Verwaltung der Knopf „Bildschirmsperre
einrichten“ direkt in die Systemeinstellung. Danach prüft die App beim Zurückkehren von selbst
erneut. In „Zu erledigen“ heißen gemeldete Änderungen der Mitglieder „Datenänderungen“; das
Verteilen von Aufgaben heißt „Aufgaben verteilen“, damit es sich vom Reiter „Aufgaben“ (deine
eigenen) unterscheidet. Unter „Wettbewerbe“ steht bei jedem Wert die Einheit („27 Ringe“),
Telefonnummer und E-Mail-Adresse unter „Meine Daten“ lassen sich antippen.

**English:** Pull a list down to reload events, messages, tasks, helper duties and the admin
lists. A line above the list shows when it was loaded (“As of 14:32”); with TalkBack this line
offers the action “Refresh”. The previous list stays visible while reloading. Without a
connection a grey banner with a cloud appears, e.g. “Offline – you are seeing the data from
14:32.”, with “Reload”. Other errors appear in a red box in plain language (“HUBIplan is not
responding right now.”); “Details” shows the server status code. The suggestion “Add to home
screen?” appears only in the event list and only the first time; later use “My account”. If the
phone has no screen lock, the admin area offers “Set up screen lock”, which opens the system
setting; the app checks again when you return. Member-reported changes are called “Data
changes”, and distributing tasks is “Assign tasks”, distinct from the “Tasks” tab. Every value
under “My results” has its unit (“27 rings”); phone number and email under “My data” can be tapped.

## Einheit in der Verwaltung

Wer mehrere Einheiten verwaltet, wählt sie oben in der **Verwaltung**. Die App merkt sich je
Konto die zuletzt gewählte Einheit und öffnet die Verwaltung beim nächsten Mal dort. Gibt es
die Einheit nicht mehr oder fehlen die Rechte, startet sie in der ersten. Die Auswahl bleibt
nur auf dem Gerät und wird beim Abmelden gelöscht.

**English:** If you manage several units, choose one at the top of **Administration**. The
app remembers the unit you chose last for each account and opens Administration there next
time. If that unit is gone or you lack the rights, it starts with the first one. The choice
stays on the device and is deleted when you sign out.

## Aufgaben in der Verwaltung

Unter **Verwaltung › Aufgaben verteilen** wählst du die Einheit oder Abteilung und „Offen“ oder
„Erledigt“. Eine neue Aufgabe ist zunächst privat. Eine Uhrzeit braucht ein Datum; die Frist
gilt in der angezeigten Zeitzone Europe/Berlin. Zum Teilen und für Anhänge, Serienregeln und
Verteilung über Ebenen dient die Aufgabenansicht im Browser. In der App lassen sich auch
freigegebene Aufgaben und lokale Ausgaben solcher Serien erledigen, soweit der Server es
erlaubt. Eine zentrale Vorlage für einzelne Zielkopien wird nicht als Ganzes erledigt.
Wiederöffnen kann bei einer bereits bearbeiteten Folgeausgabe abgelehnt werden; dann neu
laden. Bei einem Versionskonflikt wird keine Änderung erzwungen.

Push-Hinweise für Verwaltungsaufgaben öffnen die konkrete Aufgabe im zugehörigen Konto und
Bereich nach der Verwaltungsentsperrung. Die App lädt Inhalt und Rechte neu; alte Hinweise oder
entzogene Freigaben geben keinen Zugriff. Auf dem Sperrbildschirm steht standardmäßig nur ein
neutraler Hinweis. Bildschirmfotos und die Vorschau in der App-Übersicht sind in der ganzen App
gesperrt; unter „Mein Konto“ lässt sich das mit „Bildschirmfotos erlauben“ abschalten. Der groß
gezeigte Ausweis lässt sich immer fotografieren, der Verwaltungsbereich nie. Beim Abmelden
löscht die App auch den Speicher der eingebetteten Webansicht (Standmodus). Titel und Versandkanäle kannst du unter „Mein Konto › Benachrichtigungen“
in HUBIplan einstellen, den Android-Kanal „Aufgaben“ in den Systemeinstellungen. Ohne Push
werden Aufgaben beim Öffnen oder Aktualisieren der Liste geladen. Aufgabeninhalte und Entwürfe
werden nicht lokal gespeichert. Vor dem Verlassen eines Formulars fragt die App nach; eine
Gerätesperre verwirft den privaten Entwurf. Nach einem Verbindungsabbruch beim Anlegen zuerst
die Liste aktualisieren, bevor du dieselbe Aufgabe erneut anlegst: Es kann sein, dass sie den
Server bereits erreicht hat.

**English:** In **Administration › Tasks**, choose a unit or department and view open or
completed tasks. Create a private task with an optional due date and time (Europe/Berlin), or
complete and reopen tasks when permitted. Sharing, attachments, recurrence rules and
distribution are managed in the browser. Push opens the exact task in the matching account
after administration is unlocked; current permissions are always checked by the server. Task
contents and drafts are kept only in memory. Leaving a form requires confirmation; locking
administration discards the draft. If creating a task loses connection, refresh the list
before trying again.

## Geschäftspartner nachschlagen

Wer im Verein das Recht „Geschäftspartner“ hat (lesen oder bearbeiten), findet in der
Verwaltung den Bereich „Geschäftspartner“. Die Suche findet Name, Ort und Ansprechpartner. Die
Akte zeigt Rollen, Telefon, E-Mail und Anschrift des Partners und seine Ansprechpartner; Tippen
auf Telefon oder E-Mail ruft an bzw. öffnet das Mailprogramm. Anlegen und ändern geht nur im
Browser. Braucht HUBIplan ab der Fassung mit Geschäftspartnern (November 2026).

**English:** Whoever has the right “Business partners” in the club (view or edit) finds
the area “Business partners” in Admin. The search finds name, town and contact persons. The
record shows the partner's roles, phone, e-mail and address and its contact persons; tapping
the phone or e-mail calls or opens the mail program. Creating and changing is only possible in
the browser. Needs a HUBIplan version with business partners (November 2026).

## Mitarbeitende und „Meine Leitung“

Beschäftigt der Verein Menschen, die keine Mitglieder sind (Modul Mitarbeitende), verbinden auch sie
die App mit ihrem Konto. „Meine Leitung“ zeigt, was sie leiten: **Training** (Anwesenheit, Einchecken
per QR-Code), **Kurse** (Anwesenheit je Kurstag, ab dem Kurstag), **Mannschaften** (Zu- und Absagen,
Aufstellung) und **Meine Dienste**. Ohne Rolle in der Verwaltung steht das unter „Start“, mit Rolle
unter „Mein Konto“. Dort finden es auch Mitglieder, die ein Training oder einen Kurs leiten. Wen
der Verein wofür einträgt, entscheidet er im Browser; endet die Beschäftigung, endet der Zugriff.

Wer „Rollen und Rechte“ sehen darf, findet in der Verwaltung den Bereich „Mitarbeitende“ zum
Nachschlagen: Tätigkeit, Zeitraum, Rollen, Telefon und E-Mail. Aufnehmen, ändern und beenden geht
im Browser. Braucht HUBIplan ab der Fassung mit Mitarbeitenden (Dezember 2026).

**English:** People who work for the club without being members can connect the app too. “What I
lead” shows their training sessions, courses, teams and duties, under “Start” or, with a role in
the administration, under “My account”. Whoever may view roles finds the area “Staff” in Admin to
look up job, period, roles, phone and email. Changes are made in the browser. Needs a HUBIplan
version with staff (December 2026).

## Mitgliedsanträge, Belegung und Versammlungen

Wer Mitglieder lesen darf, findet in der Verwaltung „Mitgliedsanträge“ (Name wie im Browser): offene Online-Anträge
mit Stand und dem, was noch fehlt. Im Antrag stehen die Angaben, mögliche Treffer (schon oder
früher Mitglied, anderswo aktiv) und die bisherigen Zustimmungen. Zustimmende tippen „Zustimmen“
oder „Nicht zustimmen“; wer Mitglieder bearbeiten darf, nimmt mit Eintrittsdatum auf, lehnt ab
(auf Wunsch mit Absage per Mail) oder stellt eine Rückfrage. Offene Anträge erscheinen auch unter
„Zu erledigen“.

Mit dem Recht „Belegung bearbeiten“ zeigt „Belegung“ die offenen Anfragen für
Schützenhaus, Stand oder Material mit Zeitraum und Anfragendem; „Freigeben“ oder „Ablehnen“
entscheidet, die Anfragenden bekommen wie im Browser Bescheid. Wurde die Anfrage inzwischen
geändert, lädt die Liste neu.

Mit dem Recht „Versammlungen bearbeiten“ öffnet „Versammlungen“ eine laufende oder kommende
Versammlung: Anmeldung per App öffnen und den wechselnden QR-Code zeigen (auch groß; der
Bildschirm bleibt dabei an), Teilnahme aus der Ferne erlauben, Abstimmungen zu Beschlüssen und
Wahlen anlegen, starten, beenden und als Beschluss übernehmen. Wer auch Mitglieder lesen darf,
führt die Anwesenheit: Haken setzen, Gäste eintragen und am Eingang Mitgliedsausweise scannen.
Vorbereiten, Einladen, Vollmachten und Protokoll bleiben im Browser. Braucht HUBIplan ab der
Fassung vom 21.11.2026.

**English:** With the right to view members, Admin shows “Membership applications”: open online
applications with status and what is still missing. An application shows the details, possible
matches and earlier approvals. Approvers tap “Approve” or “Do not approve”; whoever may edit
members accepts with a joining date, rejects (optionally with an email) or asks a question.
“Bookings” lists open requests for the clubhouse, range or equipment to approve or reject.
“Meetings” opens app check-in with the changing QR code, allows remote participation and
creates, starts, closes and applies votes; with the right to view members also attendance, guests
and scanning membership cards at the entrance. Preparing, inviting, proxies and minutes stay in
the browser. Needs HUBIplan from 21 November 2026.

## Haushalte, Qualifikationen und Fristen

In der Mitgliedsakte steht unter „Haushalt und Firma“, zu welchem Haushalt oder welcher Firma
das Mitglied gehört, mit Rolle, Datum und den übrigen Mitgliedern; Tippen öffnet deren Akte.
Ist das Modul Qualifikationen an, zeigt die Akte die aktuellen Nachweise mit Stand und
Gültigkeit, und die Verwaltung hat den Bereich „Qualifikationen“ (Vorgabe: was bald abläuft
oder abgelaufen ist; „Alle“ zeigt alle maßgeblichen Nachweise). Wer den Fristenkalender lesen
darf, findet den Bereich „Fristenkalender“: überfällige und bald fällige Pflichten zuerst, mit Frist,
zuständiger Rolle, Hinweis und Verlauf. Alles nur lesen; gepflegt wird im Browser.

Ansprechpartner einer Firma, die für Mitarbeiter zahlt, sehen unter „Ich“ den Bereich
„Mitarbeiter“: für wen die Firma zahlt (Name, seit wann, ob über die Firma) und ein Formular, um
einen neuen Mitarbeiter mit Name und Mail zu melden. Die Zahlung für jemanden beenden geht im
Browser. Braucht HUBIplan ab der Fassung mit Haushalten (November 2026).

**English:** The member record shows under “Household and company” which household or company
the member belongs to, with role, date and the other members; tapping opens their record. With
the Qualifications module on, the record shows current records with status and validity, and
Admin has the area “Qualifications” (default: what expires soon or has expired; “All” shows all
relevant records). Whoever may read the deadline calendar finds the area “Deadline calendar”: overdue
and soon due obligations first, with deadline, responsible role, note and history. All of this
is read only; changes are made in the browser. Contact persons of a company that pays for
employees see the area “Employees” under “Me”: who the company pays for and a form to report a
new employee with name and email. Ending the payment for someone is done in the browser.

## Schießen auswerten (Standmodus)

Wer „Ergebnisse erfassen“ oder „Wettbewerbe verwalten“ darf, sieht in der Verwaltung den
Bereich „Wettbewerbe“ (nur, wenn das Modul eingeschaltet ist). Er listet die eigenen, noch
nicht abgeschlossenen Wettbewerbe, heute zuerst.

- „Standmodus öffnen“ legt einen Standzugang bis zum Ende des Wettbewerbstags an und zeigt den
  Standmodus von HUBIplan im Vollbild in der App. Öffnet man denselben Wettbewerb erneut, nimmt
  die App denselben Zugang, damit offline erfasste Eingaben weiter übertragen werden.
- Der Standmodus arbeitet mit dem Standzugang, nicht mit dem Vorstandsschlüssel; die Sperre der
  Verwaltung nach 5 Minuten Pause schließt ihn deshalb nicht.
- Die eingebettete Ansicht lädt nur Seiten der eigenen Instanz; andere Links öffnet der Browser.
  Kamera (Scheibenfoto, Live-Kamera) gibt die App nach Rückfrage frei, Fotos bleiben nur kurz im
  Cache. Der Bildschirm bleibt an.
- Zurück oder ✕ fragen nach, wenn noch Eingaben auf die Übertragung warten.
- „QR-Code für weiteres Gerät“ zeigt einen neuen Standzugang als QR-Code; „Stand-QR scannen“
  (auch „Ausweis prüfen“ erkennt ihn) öffnet einen solchen Code im Standmodus der App.
- „Standzugang beenden“ beendet alle aktiven Standzugänge des Wettbewerbs.

Unter „Ich › Wettbewerbe“ zeigt „Ranglisten“ die Wettbewerbe so, wie die Webseite des Vereins sie zeigt
(nur veröffentlichte, Preisplätze oder ganze Rangliste). Laufende Wettbewerbe fragen alle 15
Sekunden nach einem neuen Stand.

## Kassenmodus am Fest

In „Quittung“ und „Einlass“ der Verwaltung schaltet **Kassenmodus** ein Vollbild ein: ohne
Reiterleiste, Kopfleiste und Einheitenwahl, der Bildschirm bleibt an. Nach „Fertig“ (und bei
Zurück) beginnt gleich die nächste Quittung; im Einlass verlässt Zurück die Liste nicht.
„Kassenmodus beenden“ oben beendet ihn mit einem Tipp. Die Sperre nach 5 Minuten Pause gilt
weiter und beendet auch den Kassenmodus. Regeln in `logik/Kassenmodus.kt`.

**English:** In the admin “Receipt” and “Check-in” views, **Till mode** switches to full screen
without tab bar, top bar and unit picker, and keeps the screen on. After “Done” (and on Back) the
next receipt starts; at check-in, Back does not leave the list. “End till mode” at the top ends
it with one tap. The lock after 5 minutes without use still applies and also ends till mode.

## Unterschrift auf dem Display

Beim Unterschreiben passen sich die Aktionsknöpfe dem verfügbaren Platz an. Bei großer Schrift
stehen sie bei Bedarf in mehreren Zeilen; die Beschriftungen bleiben zusammenhängend. Die
Hilfslinie bleibt oberhalb der Rollenbezeichnung. Du kannst weiterhin hochkant unterschreiben.

**English:** Signature actions adapt to the available space and move onto additional rows
with large text, keeping each label intact. The guide line stays above the role label. Signing
in portrait remains available.

## Benachrichtigungen und Kontowechsel

Benachrichtigungen gehören zu genau einer Server-/Geräteverbindung. Beim Abmelden oder
erneuten Verbinden werden ihre Hinweise entfernt; ein alter Hinweis öffnet kein neu belegtes
Konto. Beim ersten Start einer Fassung mit dieser Zuordnung werden ältere, noch nicht
zugeordnete HUBIplan-Hinweise einmal entfernt. Hinweise anderer Konten bleiben bei späteren
Abmeldungen erhalten. Eine neue Verbindung erhält eigene Einstellungen.

Verspätete Hintergrundantworten dürfen nach dem Abmelden oder erneuten Verbinden weder das
neue Konto entfernen noch Kalender, Hinweise oder den letzten Abgleich verändern. Lokale
Seiteneffekte werden mit dem Kontowechsel serialisiert; Netzwerkabrufe laufen außerhalb dieser
kurzen Sperren.

**English:** Notifications target a specific server/device identity and are cleared when that
connection is removed or replaced. Old notifications cannot open a reused account slot. Legacy
unassigned HUBIplan notifications are cleared once after upgrading. Later logout only clears
that account's notifications. A new connection starts with its own settings. Late background
responses cannot remove a replacement account or update its calendar, notifications or sync
timestamp. Local effects are serialized with account replacement; network calls run outside
those locks.
