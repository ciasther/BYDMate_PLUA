# BYDMate PLUA — testowanie forka

Wersja z lokalnym rozpoznawaniem mowy PL/UA (NVIDIA Parakeet TDT 0.6b v3 INT8, sherpa-onnx),
lokalną syntezą Supertonic 3 i deterministycznym słownikiem poleceń.
PL/UA nie korzystają z agentów i TTS online, nawet przy zachowanych kluczach API.
Po pierwszym pobraniu modelu ASR, VAD i TTS polecenia samochodu nie wymagają internetu.
Nawigacja pozostaje osobną aplikacją i może wymagać internetu.

## Co działa głosowo (PL/UA)
- Słowniki `pl_commands.txt` i `uk_commands.txt` (`app/src/main/resources/voice/`) to pełny port
  `ru_commands.txt`, bez Yandex Music. Komendy: okna, szyberdach i roleta, fotele, kierownica,
  lusterka, klimatyzacja i nawiew, światła, bagażnik i przedni bagażnik, zamki, tryby jazdy,
  głośność, nawigacja dom/praca.
- Język wypowiedzi wybierany automatycznie: cyrylica → ukraiński, alfabet łaciński → polski.
  Odpowiedź w języku pytania.
- Dopasowanie dokładne, słowo w słowo. Polecenia zanegowane („nie otwieraj…”) i liczby spoza zakresu
  są odrzucane. Bramki bezpieczeństwa pojazdu bez zmian.
- Tolerancja drobnych przekręceń (do 2 pomyłek w słowie): tylko dla pytań o stan auta, temperatury,
  głośności, klimatyzacji, ogrzewania/wentylacji foteli, ogrzewania kierownicy oraz zamykania
  i blokowania. Słowa chronione (np. włącz/wyłącz, otwórz/zamknij, lewy/prawy) muszą być dokładne.
  Otwieranie, odblokowanie, bagażnik, światła, spoiler, lusterka, HUD, tryby jazdy, muzyka, nawigacja
  i wyłączenie nawiewu na przednią szybę: tylko dokładne zdanie.
- Wypowiedź dłuższa niż 20 słów lub 200 znaków nie jest dopasowywana rozmycie i nie dostaje propozycji.
- „Czy chodziło o: …?”: gdy asystent nie rozumie, proponuje najbliższą komendę. Proponuje tylko:
  pytania o stan auta, temperaturę, głośność, klimatyzację, fotele, kierownicę, zamykanie i blokowanie
  oraz otwieranie/uchylanie szyb, szyberdachu i rolety (z bramką prędkości). Nigdy nie proponuje:
  odblokowania drzwi, bagażników, trybów jazdy, świateł, spoilera, lusterek, HUD, nawigacji, muzyki.
  „Tak” wykonuje, „nie” anuluje; liczy się tylko, gdy zostało nagrane po zadaniu pytania.
  Propozycja ważna 15 s i tylko dla następnej wypowiedzi. Bramki prędkości działają także po „tak”.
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
- Model mowy PL i UK: jeden wspólny Parakeet TDT 0.6b v3 (int8). Pobieranie 487 MB, na dysku ok. 640 MB,
  sprawdzana suma SHA-256. Zastąpił Whisper Base. Licencja CC-BY-4.0, autor wag: NVIDIA
  (`https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3`).
- Pomiar (głos syntetyczny, cisza, komputer x86, nie auto): Whisper Base 8/24 polskich zdań bezbłędnie,
  Parakeet 23/24 PL i 10/14 UK. Pamięć i szybkość na DiLink: niezmierzone, wymaga testu w aucie.
  Nierozpoznana fraza daje „Nie rozumiem”.
- Słownik komend w pamięci (pomiar na JVM, nie w aucie): PL 31 MB, UK 33 MB. Ładuje się tylko język z ustawień;
  drugi dociąga się przy pierwszej wypowiedzi w tym języku.
- Przycisk „Otwórz wybór języka” (Ustawienia, sekcja „System samochodu”) otwiera fabryczne okno BYD
  z listą języków. Tylko oprogramowanie UI7. Aplikacja sama języka auta nie zmienia.

## Kompilacja
```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:assembleDebug --stacktrace
```
CI działa wyłącznie na własnym runnerze `gmktec-bydmate-ci` (`runs-on: [self-hosted, linux, bydmate-ci]`).
Nie używa artefaktów Actions. APK debug zostaje na runnerze w `app/build/outputs/apk/debug/`.
Po zielonych testach każdego pusha (`main`, `offline-pl-uk`) CI publikuje podpisany APK w Releases forka.

## Instalacja
- APK debug jest wyłącznie do testów. Wersja zachowuje applicationId `com.bydmate.app`,
  aby nie zmieniać istniejącej integracji z DiLink.
- Podpis oryginalnego BYDMate jest inny. Android nie zainstaluje forka jako aktualizacji
  oryginału. Przed ewentualnym odinstalowaniem należy wyeksportować ustawienia i wykonać kopię danych.
- Wydania mają wersję `4.7.1.<numer biegu CI>`. CI trzyma 5 najnowszych.
- Klucz podpisu jest tylko na runnerze (`/srv/byd-ci/signing/`); kopia u właściciela. Nie jest w repozytorium ani w sekretach GitHuba.
- Pierwsza instalacja wymaga odinstalowania aplikacji z innym podpisem (oryginał lub build debug).
- Kolejne aktualizacje: z poziomu aplikacji. Aktualizator czyta wyłącznie wydania forka `ciasther/BYDMate_PLUA`.
  Automatyczne sprawdzanie jest domyślnie wyłączone.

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

Wszystko powyżej jest niepotwierdzone na fizycznym DiLink.
Testy JVM nie potwierdzają działania bibliotek JNI, mikrofonu ani dostępu do danych
na konkretnej wersji firmware DiLink. Wymagana jest weryfikacja na urządzeniu.
