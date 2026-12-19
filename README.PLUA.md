# BYDMate PLUA — testowanie forka

Wersja z lokalnym rozpoznawaniem mowy PL/UA (NVIDIA Parakeet TDT 0.6b v3 INT8, sherpa-onnx),
lokalną syntezą Supertonic 3 i deterministycznym słownikiem poleceń.
PL/UA nie korzystają z agentów i TTS online, nawet przy zachowanych kluczach API.
Nierozpoznana fraza nigdy nie trafia do agenta online (`VoiceController.refuseWithoutAgent`): odpowiedź „Nie rozumiem”,
z dopiskiem „Powiedz: co mogę powiedzieć” najwyżej raz na 10 minut (`VoiceRefusalText.HintGate`).
Po pierwszym pobraniu modelu ASR, VAD i TTS polecenia samochodu nie wymagają internetu.
Funkcje z wolnym tekstem (nawigacja do miejsca, muzyka, YouTube, sklep z aplikacjami) wymagają innych aplikacji i internetu — patrz „Funkcje online”.

## Co działa głosowo (PL/UA)
- Słowniki `pl_commands.txt` i `uk_commands.txt` (`app/src/main/resources/voice/`) opisują lokalne komendy.
  Komendy: okna, szyberdach i roleta (otwórz, zamknij, uchyl, połowa, procent, pozycja komfortowa, stop),
  fotele przednie i tylne (ogrzewanie), kierownica (poziomy 1-5), lusterka, klimatyzacja
  (auto, ręczna) i nawiew, światła (w tym awaryjne, ambient, DRL, tylne logo), lodówka, podgrzewanie baterii,
  bagażnik i przedni bagażnik, zamki, HUD, tryby jazdy (w tym skalny), głośność, multimedia (następny, poprzedni,
  pauza, graj), nawigacja dom/praca; wycieraczki (serwis / powrót), lodówka z temperaturą, jasność ambientu 1-4,
  masaż fotela kierowcy i pasażera, temperatura pasażera, tryb wartownika, ekran, hotspot, obraz na zegarach,
  ekran główny, wstecz, podział ekranu, uruchamianie aplikacji, wyszukiwanie w sklepie, pomoc „co mogę powiedzieć”.
- Słowniki mają sekcję „More ways to say it”: potoczne warianty istniejących komend, bez nowych funkcji auta:

| Grupa | PL | UK |
|---|---|---|
| Okna | „odsuń okno”, „uchyl trochę okno”, „zamknij wszystko” (okna i szyberdach) | „закрий все”, „відкрий всі чотири вікна” |
| Szyberdach, roleta | „otwórz szyber”, „zasłoń dach” | „зашторь дах” |
| Fotele | „podgrzej mi fotel”, „przewietrz fotel pasażera” | „підігрій мені крісло”, „охолоди крісло пасажира” |
| Temperatura | „daj 22 stopnie”, „za zimno” | „дай 22 градуси” |
| Głośność | „za głośno”, „pogłośnij” | „занадто гучно”, „додай гучності” |
| Muzyka | „stop” (pauza), „puść muzyczkę” (też z tytułem: „puść muzyczkę Zenka”) | „стоп” (pauza), „пусти музичку” (też z tytułem) |
| Mapa | „pokaż mapę” | „покажи карту” |
| Dom/praca | „wracam do domu” | „їду додому” |
| Pytania | „ile przejadę” | „скільки проїду” |

- Ograniczenia: „radio” nie jest komendą (zostaje tytułem: „puść radio zet”). „otwórz wszystko” nie istnieje celowo. Odblokowanie auta nie dostało nowych zwrotów.
- Przykłady nowych komend:

| Komenda | PL | UK |
|---|---|---|
| Światła awaryjne | „włącz światła awaryjne” | „увімкни аварійку” |
| Lodówka | „włącz lodówkę” | „увімкни холодильник” |
| Podgrzewanie baterii | „włącz podgrzewanie baterii” | „увімкни підігрів батареї” |
| Szyberdach stop | „zatrzymaj szyberdach” | „зупини люк” |
| Multimedia | „następny utwór”, „pauza”, „graj dalej” | „наступний трек”, „пауза” |
| Wycieraczki (serwis / powrót) | „włącz tryb serwisowy wycieraczek”, „wyłącz tryb serwisowy wycieraczek” | „увімкни сервісний режим двірників”, „вимкни сервісний режим двірників” |
| Tryb skalny | „tryb skalny” | „скельний режим” |
| Lodówka z temperaturą | „ustaw lodówkę na 4 stopnie”, „podgrzej lodówkę do 40 stopni” | „постав холодильник на 4 градуси”, „підігрій холодильник до 40 градусів” |
| Jasność ambientu (1-4) | „ustaw jasność ambientu na 3” | „постав яскравість підсвітки на 3” |
| Masaż | „włącz masaż kierowcy”, „włącz masaż pasażera na 2”, „włącz masaż kierowcy w trybie fali”, „wyłącz masaż kierowcy” | „увімкни масаж водія”, „увімкни масаж пасажира на 2”, „увімкни масаж водія в режимі хвилі”, „вимкни масаж водія” |
| Temperatura pasażera | „ustaw temperaturę pasażera na 22” | „постав температуру пасажира на 22” |
| Tryb wartownika | „włącz tryb wartownika”, „wyłącz tryb wartownika” | „увімкни режим охорони”, „вимкни режим охорони” |
| Ekran, hotspot | „wyłącz ekran”, „włącz hotspot” | „вимкни екран”, „увімкни хотспот” |
| Obraz na zegarach | „pokaż mapę na zegarach” | „покажи мапу на панелі приладів” |
| Ekran główny, podział ekranu | „przejdź do ekranu głównego”, „podziel ekran”, „wyłącz podział ekranu” | „перейди на головний екран”, „поділи екран”, „вимкни поділ екрана” |
| Pomoc | „co mogę powiedzieć”, „lista komend” | „що я можу сказати”, „список команд” |

- „wstecz” (np. „przycisk wstecz”) wykonuje powrót w systemie; w tabeli brak przykładu w `help_pl.txt`.
- Niepotwierdzone w aucie (wpisy w `WriteAllowlist.kt`): masaż (wyjątki od blokady dev 1023 zatwierdzone przez właściciela forka 2026-12-08),
  temperatura pasażera (`ac_temp_deputy`, dev 1000, 16-33), jasność ambientu poziomy 1-3 (poziom 4 to „włącz ambient”).
  NIEPOTWIERDZONE w aucie.

- Język wypowiedzi wybierany automatycznie: cyrylica → ukraiński, alfabet łaciński → polski.
  Odpowiedź w języku pytania.
- Dopasowanie toleruje przekręcenia ASR (`voice/Near.kt`). Porównanie po literach, spacje pomijane.
  Polecenia zanegowane („nie otwieraj…”, także sklejone „nieotwieraj”) i liczby spoza zakresu są odrzucane.
  Bramki bezpieczeństwa pojazdu bez zmian.
- Wykonanie bez pytania: budżet edycji wg liczby liter frazy (5-9: 1, 10+: 2, krócej: 0), słowa chronione
  (włącz/wyłącz, otwórz/zamknij, lewy/prawy…) muszą się zgadzać, żadna inna fraza o innym skutku nie jest równie blisko
  i komenda jest na liście bezpiecznej (`FUZZY_SAFE_COMMANDS`): zamykanie szyb, szyberdachu, rolety i zamków,
  klimatyzacja, nawiew, fotele przednie, kierownica, światła w kabinie i ambient, pytania o stan, temperatura, głośność.
- Pytanie „Czy chodziło o: …?”: najbliższe frazy w paśmie 30% liter (2-4 edycje, min. 5 liter) muszą wskazywać
  jedną komendę; remis → brak pytania. Nigdy nie proponuje (`NEVER_SUGGESTED_COMMANDS`): odblokowania drzwi,
  bagażników, trybów jazdy, spoilera, wyłączenia świateł dziennych. „Tak” wykonuje, „nie” anuluje; liczy się tylko
  nagrane po pytaniu. Ważne 15 s, tylko dla następnej wypowiedzi. Bramki prędkości działają także po „tak”.
- Pytanie „Które: …?” (`PendingKind.Choice`): gołe „lewe okno” / „lewa szyba” (przednie czy tylne) oraz
  „włącz / wyłącz światła” (kabina, ambient, dzienne). Odpowiedź: nazwa jednej opcji (np. „przednie”, „w kabinie”).
  Ważne 15 s. Odpowiedź nie jest brana za echo mowy asystenta. Zdanie złożone z taką częścią nie jest rozpoznawane.
- Wypowiedź dłuższa niż 20 słów lub 200 znaków nie jest dopasowywana rozmycie i nie dostaje propozycji.
- Bufor początku mowy: 400 ms na wszystkich jednostkach (`SPEECH_PRE_ROLL_MS`).
- UK: rosyjskie litery z rozpoznawania są składane: ы→и, э→е, ъ usuwane. Zapis łaciński ukraińskiej mowy nie jest
  transliterowany (znane ograniczenie).
- Wypełniacze są pomijane (`VoiceLangPack.kt`, pełne listy: `PL_SINGLE_FILLERS`, `PL_FILLER_SEQUENCES`, `UK_SINGLE_FILLERS`, `UK_FILLER_SEQUENCES`). PL pojedyncze, np. „proszę, poproszę, dziękuję, hej, powiedz, możesz, no, to, weź, teraz, już, szybko, cześć, dzięki, kurde, oj, zaraz, więc, spróbuj, umiesz, potrafisz, ten / te / tego”; sekwencje, np. „czy możesz (mi), mógłbyś mi, proszę cię, bądź tak miły, jeśli możesz, powiedz mi, poproszę o, da się, na chwilę, od razu, po prostu, czy dasz radę, czy umiesz” oraz powody „bo…”: „bo zimno, bo mi zimno, bo wieje, bo pada, bo słońce razi, bo gorąco, bo duszno, bo śmierdzi, bo ciemno, bo za głośno, bo marznę, bo ciągnie”. UK pojedyncze, np. „дякую, скажи, прошу, можеш, ну, слухай, добре, вже, швидко, привіт, блін, ой, просто, спробуй, вмієш, зможеш, цей / це / цього”; sekwencje, np. „чи можеш (мені), чи міг би ти, прошу тебе, якщо можеш, будь ласка, скажи мені, на хвилинку, чи зможеш, чи вмієш” oraz powody „бо…”: „бо холодно, бо мені холодно, бо дує, бо сонце сліпить, бо жарко, бо душно, бо смердить, бо темно, бо занадто голосно, бо мерзну, бо протяг”. „mi” (PL) i „мені” (UK) poza sekwencjami nie są pomijane.
- Komendy złożone: PL „i / oraz / a także / a potem / i potem / potem / następnie”, UK „і / й / та / а також / а потім / і потім / потім / а тоді / а пізніше”.
- „zimniej” / „холодніше” (i „cieplej” / „тепліше”) zmienia temperaturę klimatyzacji o 1 stopień.
- Kontekst (`voice/VoiceContext.kt`), ważny 30 s: „jeszcze” („ще”, „jeszcze raz”, „bardziej”) powtarza
  ostatni krok temperatury albo głośności. Nigdy nie powtarza komendy otwierającej lub odblokowującej.
  Gdy brakuje liczby („ustaw temperaturę”, „ustaw siłę nawiewu”), asystent pyta o nią; sama liczba
  w zakresie (temperatura 16-33, nawiew 1-7) jest odpowiedzią.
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
- Pytania o historię (`voice/VehicleQuestionHistory.kt`, lokalnie z bazy, brakująca wartość nie jest zmyślana):
  przejechane km i koszt przejazdów za dzień / tydzień / miesiąc oraz ostatnie ładowanie (koszt, kiedy):

| Pytanie | PL | UK |
|---|---|---|
| Dystans | „ile przejechałem dzisiaj”, „ile przejechałem w tym tygodniu” | „скільки проїхав сьогодні”, „скільки проїхав на цьому тижні” |
| Koszt przejazdów | „ile kosztowały przejazdy w tym miesiącu” | „скільки коштували поїздки за місяць” |
| Ostatnie ładowanie | „ile kosztowało ostatnie ładowanie”, „kiedy ostatnio ładowałem” | „скільки коштувало останнє заряджання”, „коли востаннє заряджав” |
| Wydatki na ładowanie | „ile wydałem na ładowanie w tym miesiącu” | „скільки витратив на заряджання за місяць” |

- Zwroty „Tym aplikacja nie steruje: …” (UK „Цим застосунок не керує: …”): słownik rozpoznaje funkcję, której aplikacja nie
  steruje, i nic nie wysyła. Powód: brak komendy zapisu w aucie. Id w `voice/VoiceUnsupported.kt`: światła drogowe,
  światła mijania, światła przeciwmgielne, kolor ambientu, klimatyzacja dwustrefowa, automatyczne światła dzienne.
- Odmowy: gdy auto nie poda własnego powodu, asystent mówi ogólny („auto nie wykonało polecenia” / „авто не виконало команду”,
  `VoiceRefusalText.noReason`).
- „ile kilometrów zostało” / „скільки залишилося кілометрів” celowo nie jest pytaniem o zasięg (trasa).
- Model mowy PL i UK: jeden wspólny Parakeet TDT 0.6b v3 (int8). Pobieranie 487 MB, na dysku ok. 640 MB,
  sprawdzana suma SHA-256. Zastąpił Whisper Base. Licencja CC-BY-4.0, autor wag: NVIDIA
  (`https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3`).
- Pomiar przekręceń ASR (głos syntetyczny, komputer, nie auto; test `AsrConfusionCorpusTest`):
  z 106 polskich przekręceń 13 to dokładna fraza, 37 wykonuje się bez pytania, 36 po pytaniu, 1 pytanie o inną
  komendę, 0 wykonań innej komendy, 32 nierozpoznane. Z 142 ukraińskich: 14 / 33 / 42 / 3 / 0 / 64.
  Zachowanie w aucie niepotwierdzone.
- Pomiar (głos syntetyczny, cisza, komputer x86, nie auto): Whisper Base 8/24 polskich zdań bezbłędnie,
  Parakeet 23/24 PL i 10/14 UK. Pamięć i szybkość na DiLink: niezmierzone, wymaga testu w aucie.
  Nierozpoznana fraza daje „Nie rozumiem” (z podpowiedzią raz na 10 min).
- Słownik komend w pamięci (pomiar na JVM, nie w aucie): PL 37 MB, UK 41 MB (stan przy 236 719 / 264 067 kluczy; obecnie PL 244 639, UK 272 010 kluczy, MB nie zmierzono ponownie). Ładuje się tylko język z ustawień;
  drugi dociąga się przy pierwszej wypowiedzi w tym języku.
- Korpus naturalnej mowy (test `NaturalSpeechCorpusPlUkTest`, sam tekst, bez mikrofonu): PL 649 wypowiedzi,
  UK 612. Wymagane (PL 552, UK 523) muszą dać dokładnie oczekiwaną komendę, np. „otwórz mi okno”,
  „okno w dół”, „zamknij okno bo zimno”, „zamknij okna a potem włącz klimę”. Zakazane (PL 93, UK 85: negacje, literówki przy zamkach, liczby poza zakresem, same łączniki)
  muszą zostać odrzucone. Aspiracyjne (PL 4, UK 4) nie są wymagane. Zwroty niejednoznaczne („ustaw dwadzieścia dwa”, „podkręć klimę”) celowo nie są komendą.
- Przycisk „Otwórz wybór języka” (Ustawienia, sekcja „System samochodu”) otwiera fabryczne okno BYD
  z listą języków. Tylko oprogramowanie UI7. Aplikacja sama języka auta nie zmienia.

## Funkcje online (poza lokalnym asystentem)
Wymagają innych aplikacji i internetu. Rozpoznanie i interpretacja są lokalne
(`voice/VoiceTailCommands.kt`, `VoiceTailPrefixes.kt`), wykonanie idzie przez intencje i deep linki
(`voice/VoiceOnlineActions.kt`). Brak aplikacji → komunikat „Nie zainstalowano aplikacji …”, bez cichego zastępstwa.
- Nawigacja do miejsca: czasownik × przyimek + wolny tekst (do 12 słów). Czasowniki m.in. PL „dawaj”, „lecimy”, „ruszamy”,
  „kierunek”; UK „давай”, „гайда”, „рушаймо”, „рушаємо”. PL: „nawiguj do Krakowa”, „zabierz mnie do Gdyni”,
  „kieruj do Gdańska”, „prowadź na dworzec”, „jedź w stronę Łodzi”. UK: „навігуй до Львова”, „веди до Києва”,
  „їдь на вокзал”. Dom i praca działają z każdym czasownikiem („prowadź do domu”, „веди додому”).
  Literówka w prefiksie nawigacji jest tolerowana (tylko nawigacja). „Pokaż / znajdź na mapie” („покажи на карті”)
  tylko wyszukuje; czasowniki jazdy w Waze startują trasę do pierwszego wyniku. Domyślnie Waze → Google Maps → Yandex (`data/automation/RouteNavigatorChoice.kt`);
  wybrany nawigator w ustawieniach ma pierwszeństwo.
- Muzyka z tytułem: PL „puść muzykę Kult”, UK „увімкни музику Океан Ельзи”; aplikację można nazwać na końcu
  („… na Spotify”, „… na YouTube Music”). Bez nazwy: aplikacja z ustawień (`data/automation/MusicApps.kt`:
  Spotify, YouTube Music, Yandex Music, aktualny odtwarzacz), a gdy nie wybrano: Spotify → YouTube Music → aktualny
  odtwarzacz. Aktualny odtwarzacz nie szuka tytułu: asystent prosi o wybór aplikacji muzycznej.
- YouTube: PL „znajdź na YouTube …”, UK „знайди на ютубі …”. Muzyka „na YouTube”: PL „puść Kult na YouTube”,
  UK „зіграй Скрябін на ютубі”.
- Aplikacje (`voice/VoiceAppActions.kt`, `LauncherApps.kt`): PL „uruchom Spotify”, „odpal aplikację Waze”,
  UK „запусти Спотіфай”, „відкрий застосунок Вейз”. Nazwa pasuje do etykiety aplikacji z launchera: najpierw równa, inaczej od początku dowolnego słowa etykiety,
  bez polskich znaków diakrytycznych (`VoiceText.searchKey`). Brak lub kilka trafień →
  odmowa „Nie znalazłem aplikacji …”, bez zgadywania.
- Sklep: PL „zainstaluj aplikację Spotify”, „znajdź w sklepie Spotify”, UK „встанови застосунок Спотіфай”,
  „знайди в магазині Спотіфай”. Otwiera wyszukiwanie `market://search` (Aurora Store, jeśli zainstalowany, inaczej dowolny
  handler `market://`; `data/automation/StoreSearchAction.kt`). Aplikacja sama niczego nie instaluje. Brak sklepu → „Nie zainstalowano sklepu z aplikacjami”.
- Multimedia następny/poprzedni/pauza/graj działają lokalnie na aktualnym odtwarzaczu, bez internetu.

## Nauka zwrotów i pomoc
- Ekran „Co mogę powiedzieć” (`ui/voicehelp/`): przykłady z `help_pl.txt` / `help_uk.txt`, wyszukiwarka. Wejście: Ustawienia asystenta
  albo głosem („co mogę powiedzieć”, „lista komend”).
- Dziennik głosu (Ustawienia): przy nierozpoznanej wypowiedzi przycisk „Naucz” zapisuje własną frazę (alias) wskazującą
  istniejącą komendę (`voice/VoiceAliasStore.kt`). Alias działa tylko na wypowiedź równą słowo w słowo (bez znaczenia wielkość liter i znaki interpunkcyjne); cel idzie zwykłą drogą z bramkami bezpieczeństwa.
  Tylko PL/UK. Odrzucane: pusta fraza, ponad 20 słów, zawiera przeczenie, już jest komendą, już jest zwrotem automatyzacji,
  odpowiedź tak/nie lub „jeszcze”, nieznany cel, duplikat. Limit 100 aliasów. „Moje zwroty” w Dzienniku: lista i usuwanie.
  Aliasy są w kopii ustawień. Przy wczytaniu kopii przechodzą tylko kontrolę formy (język PL/UK, niepuste, do 20 słów, najwyżej 100);
  przy użyciu `substitute` sprawdza je tą samą walidacją co wpisane ręcznie (przeczenie, komenda, automatyzacja, tak/nie, cel nadal się parsuje).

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
- Dziennik automatyzacji (`data/automation/RuleJournal.kt`) zapisuje też pominięcia: cooldown, „tylko na P”, raz na podróż,
  reguła już działa. Najwyżej jeden wpis na regułę i powód na 30 minut; tylko przy zmianie false→true.
- Ustawienia mają wyszukiwarkę (od 2 znaków, `ui/settings/SettingsSearch.kt`): wynik przenosi do sekcji lub podstrony,
  bez przewijania do wiersza. Wyszukiwanie ignoruje wielkość liter i polskie znaki diakrytyczne („ł” = „l”; cyrylica bez zmian).
  Tak samo działa filtr ekranu „Co mogę powiedzieć”.
- Okno asystenta głosowego (`ui/overlay/OverlayCard.kt`, `OverlayStatus.kt`): jedna duża karta, stan = tytuł, ikona i kolor ramki.
  Słucham (zielony, mikrofon, podpowiedź „Powiedz komendę”), Nie usłyszałem (żółty, przekreślony mikrofon, „Powtórz komendę”),
  Rozpoznaję (niebieski), Wykonuję (niebieski, z cytatem frazy), Zrobione (zielony, ptaszek), Nie rozumiem (żółty, znak zapytania,
  fraza i podpowiedź), Nie udało się (czerwony, ostrzeżenie, powód), Odpowiedź (turkusowy, treść). Kolory nie są unikalne: zielony
  to Słucham i Zrobione, żółty Nie usłyszałem i Nie rozumiem, niebieski Rozpoznaję i Wykonuję. Stany końcowe wracają do „Słucham”
  po 2,5 s + 45 ms na znak (maks. 12 s). Teksty: `values-pl/strings_plua_overlay.xml`.
- Wi-Fi i USB po wyłączeniu auta (Ustawienia → karta w sekcji serwisowej pod „Wi-Fi w chmurze”;
  `ui/settings/OffWifiKeepAliveCard.kt`). Dwa niezależne przełączniki, domyślnie wyłączone: „Wi-Fi po wyłączeniu auta”
  i „USB po wyłączeniu auta”. Wspólny limit czasu: 30 min, 1, 2, 4, 8, 24 godz. albo „Bez limitu” (domyślnie bez limitu).
  Po wyłączeniu auta helper startuje jedną sesję z blokadą wybudzenia (`helper/offreport/OffWifiKeepAlive.kt`, `OffWifiDaemon.kt`).
  - Wi-Fi: co 60 s włącza Wi-Fi, jeśli jest wyłączone; nigdy go nie wyłącza.
  - USB: brak komendy sterującej portem USB. Helper trzyma komputer ekranu wybudzony (`OffAwake.kt`): wybudzenie przy starcie sesji,
    sygnał aktywności co 10 s, ponowne wybudzenie co 48. sygnał (ok. 8 min). Zasilanie USB ma iść za wybudzeniem.
  - Koniec sesji: auto włączone, limit czasu, dwa kolejne odczyty 12 V poniżej 11,8 V (`PowerOffArmer.OFF_WIFI_MIN_VOLTAGE_MILLI`)
    albo rozbrojenie (wyłączenie obu przełączników).
  Karta pokazuje stan, napięcie 12 V i powód ostatniego zatrzymania.
  Ograniczenia: EKSPERYMENTALNE, NIEPOTWIERDZONE w aucie; na nowszych DiLink USB może mimo to gasnąć; ekran może się zaświecić
  na postoju; po restarcie helpera w trakcie postoju sesja nie wraca (następna zaczyna się przy kolejnym wyłączeniu auta).
- Podróże i ładowania: własny zakres dat; filtr ładowań po miejscu (ładowania bez współrzędnych nie pasują do żadnego miejsca);
  przycisk CSV zapisuje do „Pobrane” plik `bydmate_<rodzaj>_<data>.csv` (zajęta nazwa → `_2`, `_3`…).
  Format (`data/export/CsvExport.kt`): UTF-8 z BOM, separator `;`, końce linii CRLF, czas ISO z offsetem, liczby z kropką.
  Podróże: `start, end, distance_km, kwh, kwh_per_100km, cost, fuel_liters, fuel_cost, soc_start, soc_end`.
  Ładowania: `start, end, type, kwh, cost, soc_start, soc_end, max_power_kw, lat, lon`.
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
CI działa wyłącznie na własnym runnerze `gmktec-bydmate-ci` (`runs-on: [self-hosted, linux, gmktec, bydmate-ci]`).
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
   i nazwą aplikacji, YouTube, uruchomienie aplikacji po nazwie, wyszukiwanie w sklepie. Odinstalowana aplikacja musi dać komunikat, nie inną aplikację.
9. Projekcja i rozmowa: uruchom DiPlay lub CarPlay, naciśnij klawisz głosu (ma trafić do projekcji),
   sprawdź ukrycie widżetu i nakładek. Podczas rozmowy asystent i automatyzacje nie mówią.
   Sprawdź oba przełączniki w „Projekcja telefonu”.
10. Alerty: włącz regułę (np. próg baterii podniesiony powyżej bieżącego SOC). Ma odezwać się mową i powiadomieniem
    raz, przy przejściu przez próg, nie częściej niż co 30 min.
11. Pytania o podróż: „podsumuj ostatnią podróż” / „підсумуй останню поїздку”; porównaj z listą podróży.
12. Hybryda: karta „Przepływ energii” — porównaj tryb, kierunek mocy baterii i pracę silnika z ekranem pojazdu.
13. Nowe zapisy: masaż fotela, temperatura pasażera, jasność ambientu 1-3 — NIEPOTWIERDZONE w aucie; sprawdzaj na postoju.
14. Wi-Fi i USB po wyłączeniu auta: włącz „Wi-Fi po wyłączeniu auta”, wyłącz auto, sprawdź czy Wi-Fi wraca w ciągu ok. 60 s
    i czy sesja kończy się po limicie. Osobno włącz „USB po wyłączeniu auta”, wyłącz auto, sprawdź czy port USB ma zasilanie
    (np. ładuje telefon) po kilku minutach, także po ok. 8 min, i czy ekran się nie zaświeca.

Wszystko powyżej jest niepotwierdzone na fizycznym DiLink.
Testy JVM nie potwierdzają działania bibliotek JNI, mikrofonu ani dostępu do danych
na konkretnej wersji firmware DiLink. Wymagana jest weryfikacja na urządzeniu.
