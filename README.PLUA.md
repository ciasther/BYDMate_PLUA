# BYDMate PLUA — testowanie forka

Wersja z lokalnym rozpoznawaniem mowy PL/UA (NVIDIA Parakeet TDT 0.6b v3 INT8, sherpa-onnx),
lokalną syntezą Supertonic 3 i deterministycznym słownikiem poleceń.
PL/UA nie korzystają z agentów i TTS online, nawet przy zachowanych kluczach API.
Nierozpoznana fraza nigdy nie trafia do agenta online (`VoiceController.refuseWithoutAgent`): odpowiedź „Nie rozumiem”.
Po pierwszym pobraniu modelu ASR, VAD i TTS polecenia samochodu nie wymagają internetu.
Funkcje z wolnym tekstem (nawigacja do miejsca, muzyka, YouTube) wymagają innych aplikacji i internetu — patrz „Funkcje online”.

## Co działa głosowo (PL/UA)
- Słowniki `pl_commands.txt` i `uk_commands.txt` (`app/src/main/resources/voice/`) opisują lokalne komendy.
  Komendy: okna, szyberdach i roleta (otwórz, zamknij, uchyl, połowa, procent, pozycja komfortowa, stop),
  fotele przednie i tylne (ogrzewanie), kierownica (poziomy 1-5), lusterka, klimatyzacja
  (auto, ręczna) i nawiew, światła (w tym awaryjne, ambient, DRL, tylne logo), lodówka, podgrzewanie baterii,
  bagażnik i przedni bagażnik, zamki, HUD, tryby jazdy, głośność, multimedia (następny, poprzedni,
  pauza, graj), nawigacja dom/praca.
- Przykłady nowych komend:

| Komenda | PL | UK |
|---|---|---|
| Światła awaryjne | „włącz światła awaryjne” | „увімкни аварійку” |
| Lodówka | „włącz lodówkę” | „увімкни холодильник” |
| Podgrzewanie baterii | „włącz podgrzewanie baterii” | „увімкни підігрів батареї” |
| Szyberdach stop | „zatrzymaj szyberdach” | „зупини люк” |
| Multimedia | „następny utwór”, „pauza”, „graj dalej” | „наступний трек”, „пауза” |

- Język wypowiedzi wybierany automatycznie: cyrylica → ukraiński, alfabet łaciński → polski.
  Odpowiedź w języku pytania.
- Dopasowanie dokładne, słowo w słowo. Polecenia zanegowane („nie otwieraj…”) i liczby spoza zakresu
  są odrzucane. Bramki bezpieczeństwa pojazdu bez zmian.
- Wypełniacze są pomijane. PL: „proszę, poproszę, dziękuję, hej, powiedz (mi), możesz, czy możesz, mógłbyś,
  czy mógłbyś, bardzo, no, to, weź, teraz, słuchaj, dobra, okej”. UK: „будь ласка, дякую, скажи (мені), гей,
  прошу, можеш, чи можеш, ану, ну, слухай, добре, окей”.
- Komendy złożone: PL „i / oraz / a także”, UK „і / та / а також”.
- „zimniej” / „холодніше” (i „cieplej” / „тепліше”) zmienia temperaturę klimatyzacji o 1 stopień.
- Kontekst (`voice/VoiceContext.kt`), ważny 30 s: „jeszcze” („ще”, „jeszcze raz”, „bardziej”) powtarza
  ostatni krok temperatury albo głośności. Nigdy nie powtarza komendy otwierającej lub odblokowującej.
  Gdy brakuje liczby („ustaw temperaturę”, „ustaw siłę nawiewu”), asystent pyta o nią; sama liczba
  w zakresie (temperatura 16-33, nawiew 1-7) jest odpowiedzią.
- Tolerancja drobnych przekręceń (do 2 pomyłek w słowie): tylko dla pytań o stan auta, temperatury,
  głośności, klimatyzacji, ogrzewania/wentylacji foteli przednich, ogrzewania kierownicy oraz zamykania
  i blokowania. Słowa chronione (np. włącz/wyłącz, otwórz/zamknij, lewy/prawy) muszą być dokładne.
  Otwieranie, odblokowanie, bagażnik, światła, tylne fotele, spoiler, lusterka, HUD, tryby jazdy, muzyka,
  nawigacja i wyłączenie nawiewu na przednią szybę: tylko dokładne zdanie.
- Wypowiedź dłuższa niż 20 słów lub 200 znaków nie jest dopasowywana rozmycie i nie dostaje propozycji.
- „Czy chodziło o: …?”: gdy asystent nie rozumie, proponuje najbliższą komendę. Proponuje tylko:
  pytania o stan auta, temperaturę, głośność, klimatyzację, fotele przednie, kierownicę, zamykanie
  i blokowanie oraz otwieranie/uchylanie szyb, szyberdachu i rolety (z bramką prędkości). Nigdy nie proponuje:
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
| Ciśnienie opon | „jakie jest ciśnienie w oponach” | „який тиск у шинах” |
| Przebieg | „jaki jest przebieg” | „який пробіг” |
| Temperatura baterii | „jaka jest temperatura baterii” | „яка температура батареї” |
| Ładowanie | „czy auto się ładuje” | „чи заряджається авто” |
| Energia | „ile energii mam” | „скільки енергії залишилося” |
| Czy wszystko zamknięte | „czy wszystko zamknięte” | „чи все зачинено” |
| Tryb pracy | „jaki mam tryb pracy” | „який режим роботи” |

- Pytania o ostatnią podróż (`voice/VehicleQuestionTrip.kt`): dystans, zużycie, podsumowanie. Lokalnie z bazy podróży;
  brakujące pole jest pomijane, brak podróży → brak odpowiedzi z danymi.
  PL „podsumuj ostatnią podróż”, UK „підсумуй останню поїздку”.
- „ile kilometrów zostało” / „скільки залишилося кілометрів” celowo nie jest pytaniem o zasięg (trasa).
- Model mowy PL i UK: jeden wspólny Parakeet TDT 0.6b v3 (int8). Pobieranie 487 MB, na dysku ok. 640 MB,
  sprawdzana suma SHA-256. Zastąpił Whisper Base. Licencja CC-BY-4.0, autor wag: NVIDIA
  (`https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3`).
- Pomiar (głos syntetyczny, cisza, komputer x86, nie auto): Whisper Base 8/24 polskich zdań bezbłędnie,
  Parakeet 23/24 PL i 10/14 UK. Pamięć i szybkość na DiLink: niezmierzone, wymaga testu w aucie.
  Nierozpoznana fraza daje „Nie rozumiem”.
- Słownik komend w pamięci (pomiar na JVM, nie w aucie): PL 37 MB, UK 41 MB. Ładuje się tylko język z ustawień;
  drugi dociąga się przy pierwszej wypowiedzi w tym języku.
- Korpus naturalnej mowy (test `NaturalSpeechCorpusPlUkTest`, sam tekst, bez mikrofonu): PL 182 wypowiedzi,
  UK 154. Wymagane (PL 142, UK 114) muszą dać dokładnie oczekiwaną komendę, np. „otwórz mi okno”,
  „włącz mi klimę”. Zakazane (36 na język: negacje, literówki przy zamkach, liczby poza zakresem) muszą zostać
  odrzucone. Zwroty niejednoznaczne („ustaw dwadzieścia dwa”, „podkręć klimę”) celowo nie są komendą.
- Przycisk „Otwórz wybór języka” (Ustawienia, sekcja „System samochodu”) otwiera fabryczne okno BYD
  z listą języków. Tylko oprogramowanie UI7. Aplikacja sama języka auta nie zmienia.

## Funkcje online (poza lokalnym asystentem)
Wymagają innych aplikacji i internetu. Rozpoznanie i interpretacja są lokalne
(`voice/VoiceTailCommands.kt`, `VoiceTailPrefixes.kt`), wykonanie idzie przez intencje i deep linki
(`voice/VoiceOnlineActions.kt`). Brak aplikacji → komunikat „Nie zainstalowano aplikacji …”, bez cichego zastępstwa.
- Nawigacja do miejsca: prefiks + wolny tekst (do 12 słów), np. PL „nawiguj do Krakowa”, UK „навігуй до Львова”.
  Dom i praca zostają w słowniku. Domyślnie Waze → Google Maps → Yandex (`data/automation/RouteNavigatorChoice.kt`);
  wybrany nawigator w ustawieniach ma pierwszeństwo.
- Muzyka z tytułem: PL „puść muzykę Kult”, UK „увімкни музику Океан Ельзи”; aplikację można nazwać na końcu
  („… na Spotify”, „… na YouTube Music”). Bez nazwy: aplikacja z ustawień (`data/automation/MusicApps.kt`:
  Spotify, YouTube Music, Yandex Music, aktualny odtwarzacz), a gdy nie wybrano: Spotify → YouTube Music → aktualny
  odtwarzacz. Aktualny odtwarzacz nie szuka tytułu: asystent prosi o wybór aplikacji muzycznej.
- YouTube: PL „znajdź na YouTube …”, UK „знайди на ютубі …”.
- Multimedia następny/poprzedni/pauza/graj działają lokalnie na aktualnym odtwarzaczu, bez internetu.

## Rozmowa telefoniczna i projekcja telefonu
Strażnik (`voice/PhoneSessionGuard.kt`) rozpoznaje rozmowę (tryb audio) i aplikację projekcji na ekranie:
DiPlay `com.shihab.diplay`, fabryczny CarPlay `com.byd.carplay.ui` oraz własne pakiety z ustawień.
- Rozmowa: klawisz głosu jest pochłaniany, trwająca sesja głosowa kończy się, asystent nie słucha i nie mówi,
  automatyzacje nie mówią (akcja pominięta).
- Projekcja na ekranie: asystent nie słucha, widżet i nakładki są ukryte. Klawisz głosu na kierownicy trafia do
  projekcji (domyślnie); po wyłączeniu „Oddaj klawisz głosu projekcji” jest pochłaniany bez akcji.
- Ustawienia → „Projekcja telefonu (DiPlay, CarPlay)”: przełączniki „Zgodność z projekcją telefonu” (domyślnie
  włączony; wyłączenie wyłącza strażnika), „Oddaj klawisz głosu projekcji” (domyślnie włączony), lista własnych pakietów.
- Zgodność z DiPlay i CarPlay jest NIEPOTWIERDZONA w samochodzie.

## Interfejs i kreator
- Interfejs po ukraińsku (`values-uk`): tłumaczenie bez korekty native speakera.
- Kreator (ekran powitalny) i Ustawienia: preset regionalny Polska (PLN, język asystenta PL) lub Ukraina
  (UAH, język asystenta UK); jednostki km i bar. Język głosu przełącza `VoiceLanguageSwitcher`.
  Nie zmienia języka ani strefy czasowej samochodu (`data/settings/RegionalPreset.kt`).
- Szablony komfortu (`ui/automation/RuleTemplates.kt`), wyłączone domyślnie: „Profil zimowy”, „Profil letni”,
  „Przeciw parowaniu”. Każdy startuje przyciskiem widżetu lub frazą głosową (np. „profil zimowy”).
- Automatyzacje mają akcje multimedialne: następny i poprzedni utwór.
- Alerty jako gotowe reguły (`alertTemplates`), wyłączone domyślnie, progi do edycji. Akcje: mowa + powiadomienie.
  Najwyżej raz na 30 min (cooldown 1800 s). Odpalają tylko na przejściu przez próg (silnik reguł: false→true).

| Alert | Próg |
|---|---|
| Niski poziom baterii | SOC < 20% |
| Mało paliwa (parametr `FuelPercent`) | < 15% |
| Niskie ciśnienie w oponach | którekolwiek koło < 200 kPa |
| Naładowano | SOC >= 80% i ładowanie w toku |

  Brak alertu „niedomknięte przy wyłączeniu auta” — silnik reguł tego nie wykonuje.
- Pulpit hybrydy: karta „Przepływ energii” (`energyFlowUi`): tryb (postój, EV, wymuszony EV, HEV), kierunek i moc baterii,
  praca silnika. Bez mocy silnika i generatora — brak odczytu.
- Ustawienia: lista zapisanych profili z podglądem przed zastosowaniem (`SettingsPluaService.kt`); wiersz „Zgodność”
  (model, wersja oprogramowania, „niepotwierdzone”); w oknie aktualizacji przycisk kopii — tylko ręczna, nigdy automatyczna.

## Czego nie ma i dlaczego
- Profil nocny / przyciemnianie ekranu: brak API jasności (akcja ekranu tylko włącza i wyłącza podświetlenie).
- Opisy kodów usterek: tylko EN/ZH i bez porad — dane nie zawierają wagi usterki ani tłumaczeń.
- Widżet ma 4 przyciski; więcej się nie mieści.
- Automatyczna kopia przed aktualizacją: nie, bo kopia trafia do publicznego folderu.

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
- Wydania mają wersję `4.7.1.<numer biegu CI>`. CI trzyma 5 najnowszych wydań CI; wydań z innym wzorem tagu nie kasuje.
- Runner ma klucz podpisu. Repo wymaga zgody na biegi od zewnętrznych autorów — nie zatwierdzaj cudzych biegów.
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
7. Kontekst: „zimniej”, potem „jeszcze” (w ciągu 30 s); „ustaw temperaturę” i podaj liczbę.
8. Z internetem i zainstalowanym Waze/Google Maps/Spotify/YouTube Music: nawigacja do miejsca, muzyka z tytułem
   i nazwą aplikacji, YouTube. Odinstalowana aplikacja musi dać komunikat, nie inną aplikację.
9. Projekcja i rozmowa: uruchom DiPlay lub CarPlay, naciśnij klawisz głosu (ma trafić do projekcji),
   sprawdź ukrycie widżetu i nakładek. Podczas rozmowy asystent i automatyzacje nie mówią.
   Sprawdź oba przełączniki w „Projekcja telefonu”.
10. Alerty: włącz regułę (np. próg baterii podniesiony powyżej bieżącego SOC). Ma odezwać się mową i powiadomieniem
    raz, przy przejściu przez próg, nie częściej niż co 30 min.
11. Pytania o podróż: „podsumuj ostatnią podróż” / „підсумуй останню поїздку”; porównaj z listą podróży.
12. Hybryda: karta „Przepływ energii” — porównaj tryb, kierunek mocy baterii i pracę silnika z ekranem pojazdu.

Wszystko powyżej jest niepotwierdzone na fizycznym DiLink.
Testy JVM nie potwierdzają działania bibliotek JNI, mikrofonu ani dostępu do danych
na konkretnej wersji firmware DiLink. Wymagana jest weryfikacja na urządzeniu.
