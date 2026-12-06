# BYDMate PLUA — testowanie forka

Wersja z lokalnym rozpoznawaniem mowy PL/UA (Whisper Base INT8, sherpa-onnx),
lokalną syntezą Supertonic 3 i deterministycznym słownikiem poleceń.
PL/UA nie korzystają z agentów i TTS online, nawet przy zachowanych kluczach API.
Po pierwszym pobraniu modelu ASR, VAD i TTS polecenia samochodu nie wymagają internetu.
Nawigacja pozostaje osobną aplikacją i może wymagać internetu.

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
3. Wyłącz dostęp do internetu. Sprawdź przycisk kierownicy, baterię, temperatury,
   poziom paliwa, zasięg elektryczny i benzynowy, klimatyzację oraz głośność.
4. Sprawdź odrzucanie nieznanych i zanegowanych poleceń. Nie wykonuj pierwszych prób podczas jazdy.
5. Przy braku danych porównaj odczyty z oryginalnym ekranem pojazdu i dziennikiem BYDMate.
6. Zmień język PL/UA i ponownie sprawdź rozpoznawanie oraz odpowiedź.

Testy JVM nie potwierdzają działania bibliotek JNI, mikrofonu ani dostępu do danych
na konkretnej wersji firmware DiLink. Wymagana jest weryfikacja na urządzeniu.
