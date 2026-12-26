# Mapa projektu

Cel: głosowe i ekranowe sterowanie autem BYD. Wejście: mowa, dotyk, odczyty auta. Wynik: akcja w aucie, głos, karta.

## Przepływ mowy PL/UA (lokalnie)
nagranie → `voice/ContinuousAsr` (Parakeet) → `voice/session/*` (kolej, pytania, koniec) → `voice/free/LocalUnderstanding`
→ `voice/LocalTurn` (+ `voice/guess/*`: propozycje, zapamiętywanie, drugie sprawdzenie) → `voice/LocalDoer` / `LocalWork` / `LocalRunner` + `voice/run/*` → `data/automation/ActionDispatcher` (bramki) → auto.
Odpowiedź: `voice/speech/*`, `voice/answers/*` → głos i karta `ui/overlay/*`.
Inne języki: słownik → agent w chmurze (`agent/*`).

Ścieżki Kotlin liczone od `app/src/main/kotlin/com/bydmate/app/`.

| Ścieżka | Odpowiedzialność | Dlaczego osobno |
|---|---|---|
| `voice/` | mowa, rozumienie, sesja, odpowiedzi | logika testowalna bez ekranu |
| `data/vehicle/` | zapisy i odczyty auta | jedna lista dozwolonych zapisów |
| `data/automation/` | reguły i wykonanie akcji | wspólne bramki dla głosu i reguł |
| `ui/` | ekrany, karta, widżet, kreator | tylko prezentacja i wejście |
| `agent/` | asystent w chmurze | nie dla PL/UA |
| `helper/` | procesy z uprawnieniami ADB | działają poza aplikacją |
| `app/src/main/resources/voice/` | słowniki, przykłady, odpowiedzi | dane bez kompilacji reguł |
| `bydauto-stubs/` | zaślepki API BYD | kompilacja bez urządzenia |

W `voice/free/` szukaj: cięcia zdania (`Utterance`), kilku poleceń (`Parts`), słów obok polecenia (`Frills`, `Grievance`,
`Aside`, `Backdrop`), ile i jak (`Manner`), dopowiedzeń (`After`); testy `SentenceRulesTest.kt` i `AfterCommandTest.kt`,
dane w `app/src/test/resources/voice/sentence_rules/`. Tam też: próśb zwykłym zdaniem (`PlainWish`, `AskedFor`), kierunku włącz/wyłącz (`Direction`, `Moves`),
skarg (`Complaint`, `Mood`), zwrotów do asystenta (`Courtesies`), wstrzymań: zakaz, opowieść, „na później” (`Brake`, `Exit`).
Dalej: powód i fakt (`Reason`, `Fact`), warunek i pora (`Condition`, `PutOff`), „zawsze…” (`Standing`), czas trwania
(`Lasting`), kto prosi (`Asker`), przeróbki zdania (`Reworded`), wybór i ciąg poleceń (`Judge`, `Series`).
Okoliczność bez godziny → pytanie (`Circumstance`), słowa końca i „dalej” obok polecenia (`Interjection`), pytanie za
opowieścią (`LastQuestion`), „moje okna” i zwrot do osoby (`Whose`). Powód podobny do miejsca lub pory, np. „z powodu deszczu”
(`Cause`), godzina powiedziana dowolnie (`Clock`); test `PlacesAndHoursTest.kt`, dane `sentence_rules/places_{pl,uk}.txt`.
Człon między przecinkami jako pora („jutro u babci, …”) i „jak + rzecz” (`Member`); co wisi na przyimku, a co jest
czasownikiem (`Phrases`).
Kilka poleceń i poprawki: czasownik na końcu listy (`Led`), wyjątek, wspólna miara i przecinek w środku nazwy
(`Regrouped`, `Tail`), koniec celu lub tytułu na przecinku (`Apart`), „zostaw…” i zakaz obok polecenia (`Kept`), „nie, …”
i „znaczy …” (`Slip`), powód za poleceniem (`Why`), wyjątek przy swojej rzeczy (`Beside`), „proszę zamknąć” jak „zamknij” (`Polite`). Źle usłyszane słowo: test `voice/free/MisheardWordsTest.kt`, dane
`sentence_rules/heard_{pl,uk}.txt`.
Wyniki `Courtesy` i `CloseNavigator`: odpowiedź w `voice/LocalCourtesy.kt`, nawigacja w `voice/run/LocalGoals.kt`.
Próby próśb: `voice/free/PlainRequestsTest.kt` (w `app/src/test/kotlin/com/bydmate/app/`), dane w
`app/src/test/resources/voice/plain_requests/`.

## Źródła prawdy
- Komendy: `resources/voice/{pl,uk}_commands.txt`; pojęcia: `free_{pl,uk}.txt`; pomoc: `help_{pl,uk}.txt`.
- Wypowiadane zdania: `speech_{pl,uk}.tsv`. Modele mowy: `voice/AsrModelSpec.kt`.
- Zgadywanie: `resources/voice/guess.bin`, powstaje poza repo w `toolchain/guess` obok niego (tam README).
  Po większej zmianie reguł lub zwrotów trzeba go nauczyć ponownie; pilnuje tego test zgodności.
- Dozwolone zapisy: `data/vehicle/WriteAllowlist.kt`. Wersja: `app/build.gradle.kts`.

## Umowy i stan
- Każda fraza z `help_*.txt` musi być rozumiana (`VoiceHelpTest`).
- PL i UK bez chmury. Ryzykowne akcje ze swobodnej mowy wymagają pytania.
- Rzeczy z `NEVER_SUGGESTED_COMMANDS` nigdy nie są proponowane.
- Baza: `data/local/database/AppDatabase.kt`. Ustawienia głosu: prefs `voice`. Modele: `filesDir/asr/`.
- Pamięć rozmowy 60 s, cofanie 5 min i raz (`voice/session/TurnRecall.kt`, `UndoSlot.kt`).
- Działanie w aucie niepotwierdzone, o ile nie zapisano inaczej.

## Komendy
Buildy wyłącznie na `gmktec`, pojedynczo.
- Start: instalacja APK debug na urządzeniu (`./gradlew :app:assembleDebug`).
- Test celowany: `./gradlew :app:testDebugUnitTest --tests 'com.bydmate.app.voice.VoiceHelpTest'`
- Pełna kontrola: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:assembleDebug --stacktrace`

## CI i wydanie
- `.github/workflows/ci.yml`: `test`, potem `release`; runner `[self-hosted, linux, gmktec, bydmate-ci]`.
  Limit `test`: 90 minut. `release` ma krok `Compile release` przed budową podpisanego pliku.
- Push na `offline-pl-uk` (także `main`) wydaje APK; numer = wersja aplikacji + numer biegu.
- `main` bez zgody właściciela nietykany. Opis dla użytkownika: [README.PLUA.md](README.PLUA.md).
