# BYDMate PLUA — testowanie forka

Wersja z lokalnym rozpoznawaniem mowy PL/UA (Whisper Base INT8, sherpa-onnx),
lokalną syntezą Supertonic 3 i deterministycznym słownikiem poleceń.
PL/UA nie korzystają z agentów i TTS online, nawet przy zachowanych kluczach API.
Po pierwszym pobraniu modelu ASR, VAD i TTS polecenia samochodu nie wymagają internetu.
Nawigacja pozostaje osobną aplikacją i może wymagać internetu.

## Co działa głosowo (PL/UA)
- Słowniki `pl_commands.txt` i `uk_commands.txt` (`app/src/main/resources/voice/`) to pełny port
  `ru_commands.txt`, bez Yandex Music. Komendy: okna, szyberdach i roleta, fotele, kierownica,
  lusterka, klimatyzacja i nawiew, światła, bagażnik i przedni bagażnik, zamki, tryby jazdy,
  głośność, nawigacja dom/praca.
- Dopasowanie dokładne, słowo w słowo. Polecenia zanegowane („nie otwieraj…”) i liczby spoza zakresu
  są odrzucane. Bramki bezpieczeństwa pojazdu bez zmian.
- Pytania lokalne z odczytów auta (sekcja Questions w słownikach):

| Kategoria | PL | UK |
|---|---|---|
| Bateria | „ile procent baterii ma samochód”, „ile mam baterii”, „jaki jest stan baterii” | „який заряд батареї”, „скільки відсотків заряду”, „на скільки заряджена батарея” |
| Zasięg | „jaki jest zasięg auta”, „ile mam zasięgu”, „ile kilometrów mogę przejechać” | „який запас ходу”, „скільки у мене запасу ходу”, „скільки кілометрів я можу проїхати” |
| Temperatura zewn./kabina | „jaka jest temperatura na zewnątrz”, „ile jest stopni w środku” | „яка температура зовні”, „скільки градусів в салоні” |
| Klimatyzacja | „jaka jest ustawiona temperatura”, „na ile stopni jest ustawiona klimatyzacja” | „яка встановлена температура”, „на скільки градусів стоїть кондиціонер” |
| Paliwo i zasięgi hybrydy | „ile paliwa mam”, „jaki jest zasięg na paliwie”, „jaki jest zasięg na prądzie” | „скільки у мене пального”, „який запас ходу на бензині”, „який запас ходу на електриці” |

- „ile kilometrów zostało” / „скільки залишилося кілометрів” celowo nie jest pytaniem o zasięg (trasa).
- Ignorowane wypełniacze: PL „proszę, poproszę, dziękuję, hej, powiedz (mi)”;
  UK „будь ласка, дякую, скажи (мені), гей”.
- Komendy złożone: PL „i / oraz / a także”, UK „і / та / а також”.
- Ograniczenie (zmierzone na głosie syntetycznym, nie ludzkim): Whisper Base często myli polskie
  i ukraińskie słowa. Nierozpoznana fraza daje „Nie rozumiem”.

## Kompilacja
```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:assembleDebug --stacktrace
```
CI działa wyłącznie na własnym runnerze `gmktec-bydmate-ci` (`runs-on: [self-hosted, linux, bydmate-ci]`).
Nie publikuje artefaktów na GitHubie. APK zostaje na runnerze w `app/build/outputs/apk/debug/`.

## Instalacja
- APK debug jest wyłącznie do testów. Wersja zachowuje applicationId `com.bydmate.app`,
  aby nie zmieniać istniejącej integracji z DiLink.
- Podpis oryginalnego BYDMate jest inny. Android nie zainstaluje forka jako aktualizacji
  oryginału. Przed ewentualnym odinstalowaniem należy wyeksportować ustawienia i wykonać kopię danych.
- Debug APK z różnych maszyn mają różne podpisy. Do stabilnych aktualizacji
  potrzebny jest osobny, prywatny klucz podpisujący forka. Nie należy publikować klucza ani haseł.
- Aktualizator wskazuje wyłącznie wydania tego forka. Automatyczne sprawdzanie jest domyślnie wyłączone.

## Test na DiLink (na postoju)
1. Wybierz Polski lub Українська, tryb offline, głos Mark/Sofia.
2. Pobierz model mowy i TTS; sprawdź komunikat gotowości.
3. Wyłącz dostęp do internetu. Sprawdź przycisk kierownicy, pytania (bateria, zasięg, temperatury,
   temperatura klimatyzacji, paliwo, zasięg elektryczny i benzynowy) oraz komendy: okna, szyberdach
   i roleta, fotele, kierownica, lusterka, klimatyzacja i nawiew, światła, bagażnik, zamki,
   tryby jazdy, głośność, nawigacja dom/praca. Sprawdź komendy złożone („i / oraz / a także”).
4. Sprawdź odrzucanie nieznanych i zanegowanych poleceń oraz liczb spoza zakresu.
   Nie wykonuj pierwszych prób podczas jazdy.
5. Przy braku danych porównaj odczyty z oryginalnym ekranem pojazdu i dziennikiem BYDMate.
6. Zmień język PL/UA i ponownie sprawdź rozpoznawanie oraz odpowiedź.

Testy JVM nie potwierdzają działania bibliotek JNI, mikrofonu ani dostępu do danych
na konkretnej wersji firmware DiLink. Wymagana jest weryfikacja na urządzeniu.
