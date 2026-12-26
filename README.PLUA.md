# BYDMate PLUA — testowanie forka

Wersja z asystentem głosowym po polsku i ukraińsku. Rozpoznawanie mowy, rozumienie i głos działają w aucie:
po jednorazowym pobraniu modeli polecenia do auta nie wymagają internetu, a PL/UA nie korzystają z chmury,
nawet gdy w ustawieniach są klucze API.

Asystenta sprawdzano na komputerze, na głosach syntetycznych. **W prawdziwym aucie nie był jeszcze sprawdzony.**

## Co nowego w asystencie
- Mów po swojemu: „zimno mi”, „zrób o dwa stopnie chłodniej”, „szyby mi parują”.
- Widać, czyja kolej: duża karta mówi, czy asystent słucha, pracuje, pyta czy kończy.
- Gdy nie jest pewien, pyta. Odpowiadasz głosem albo dotykiem.
- Gdy nie zrozumie, proponuje do trzech możliwości i zapamiętuje wybór.
- „Cofnij to” przywraca poprzedni stan.
- Czego nie umie, mówi wprost i podpowiada, co może zrobić zamiast tego.
- Przycisk „Mów” na pulpicie, mikrofon przy widżecie i kafelek „Asystent”.
- Prostszy pierwszy start po polsku lub ukraińsku.

**Po aktualizacji:** jeśli aplikacja była po polsku lub ukraińsku, a język asystenta nie był nigdy wybrany
(czyli działał rosyjski), teraz włączy się asystent PL/UA. Trzeba pobrać jego modele (najlepiej przez Wi-Fi).

## Jak zacząć
1. Na pierwszym ekranie wybierz „Polski” albo „Українська”. Dalej: taryfy i waluta, ADB, autostart.
2. Daj zgodę na mikrofon i okno nad innymi aplikacjami.
3. Pobierz rozpoznawanie (ok. 640 MB) i głos (ok. 145 MB). Przerwane pobieranie rozpoznawania
   zaczyna się od miejsca, w którym stanęło. Poza Wi-Fi aplikacja najpierw pyta.
4. Powiedz zdanie na próbę.

Asystenta wywołasz przyciskiem na kierownicy, przyciskiem „Mów” na pulpicie, mikrofonem przy widżecie,
skrótem „Mów do auta”, kafelkiem „Asystent” albo systemowym gestem asystenta.

Jeden asystent rozumie oba języki: cyrylica to ukraiński, alfabet łaciński to polski. Odpowiada w języku pytania.

## Czyja kolej
Na ekranie jest jedna karta. Kolor, ikona i napis mówią, co się dzieje, a pasek pod tytułem pokazuje, czy mikrofon działa.

| Kolor | Znaczenie |
|---|---|
| Zielony | Mówisz Ty („Słucham – mów”) albo „Zrobione” |
| Niebieski | Asystent pracuje lub mówi albo „Brak danych z auta” |
| Żółty | Pytanie do Ciebie albo „Nie rozumiem” |
| Czerwony | Nie może tego zrobić |
| Szary | Koniec rozmowy |

- Cisza: na pierwsze zdanie czeka 12 s, po wykonaniu 10 s, na odpowiedź 15 s.
- Włącznik „Kończ po poleceniu” sprawia, że rozmowa kończy się po udanym poleceniu, gdy asystent odpowie.
- Przycisk na kierownicy, gdy asystent mówi: milknie i słucha. Gdy słucha lub pracuje: kończy rozmowę.
- Na karcie są przyciski: „Zakończ”, „Przerwij i mów”, „Cofnij” oraz odpowiedzi na pytania.

## Mów po swojemu
To tylko przykłady. Pełna lista jest na ekranie „Co mogę powiedzieć” (można go też otworzyć głosem),
gdzie zdanie ze strzałką wykonasz dotknięciem.

| Sprawa | Po polsku | Українською |
|---|---|---|
| Okna i dach | „uchyl trochę okna”, „otwórz okno na 30 procent”, „zamknij wszystko” | „привідкрий трішки вікна”, „відкрий вікно на 30 відсотків”, „закрий все” |
| Ciepło i chłód | „zimno mi”, „zrób o dwa stopnie chłodniej”, „szyby mi parują”, „odśnież szybę” | „мені холодно”, „зроби на два градуси прохолодніше”, „скло запотіло”, „очисти скло” |
| Fotele i kierownica | „podgrzej mi fotel”, „nagrzej kierownicę” | „підігрій моє крісло”, „погрій кермо” |
| Pytania o auto | „ile przejadę”, „czy wszystko zamknięte”, „jakie jest ciśnienie w oponach” | „скільки проїду”, „чи все закрито”, „який тиск у шинах” |
| Podróże i ładowania | „ile przejechałem dzisiaj”, „podsumuj ostatnią podróż”, „kiedy ostatnio ładowałem” | „скільки проїхав сьогодні”, „підсумуй останню поїздку”, „коли востаннє заряджав” |
| Nawigacja | „nawiguj do Krakowa”, „jedź do pracy” | „навігуй до Львова”, „їдь на роботу” |
| Muzyka i aplikacje | „puść muzykę Kult”, „ścisz muzykę”, „uruchom Spotify” | „пусти Скрябін”, „тихіше”, „запусти Спотіфай” |
| Kilka rzeczy naraz | „okna i dach zamknij, a potem włącz klimę” | „вікна і люк закрий, а потім увімкни клімат” |
| Po poprzednim poleceniu | „z tyłu też”, „trochę mocniej”, „cofnij to” | „ззаду теж”, „трохи сильніше”, „скасуй це” |

Zwykłe prośby działają jak dokładne polecenia: „chcę klimę”, „potrzebuję nawiewu”, „bez ogrzewania”, „klima za
zimna” (robi cieplej), „хочу клімат”, „клімат занадто холодний”. Na samą nazwę rzeczy („klima”) asystent najpierw pyta.
W próbach na komputerze na wymyślonych zdaniach (tekst, nie nagrania z auta) rozumiał ok. 95–99% zwykłych próśb po
polsku i ukraińsku; z 2444 zdań, których nie wolno wykonać (przeczenia, opowieści, „jak włączyć…?”, polecenia na
później), nie wykonał żadnego.

- Powód, grzeczność i wołanie auta obok polecenia nie przeszkadzają: „hej auto, zimno mi, włącz ogrzewanie, dzięki”,
  „дитина спить, зроби тихіше”.
  Powód ani fakt nie zmienia polecenia („gorąco tu, bo stałem na słońcu, włącz klimę”), czasem asystent tylko dopyta.
  Przy czasie trwania („podgrzej fotel na 10 minut”) pyta o samo włączenie i sam po czasie nie wyłączy. Z „na chwilę” / „на хвильку” wykonuje od razu.
- Kilka poleceń w zdaniu wykonuje po kolei, także bez „i”: „zamknij okna, ustaw 22 stopnie” / „закрий вікна, постав
  22 градуси”, „prowadź do Krakowa, włącz radio”. Czasownik może stać na końcu. W „otwórz okna i dach do połowy” miara
  dotyczy obu.
- „Zamknij wszystko, a dach zostaw” / „закрий усе, а люк залиш” oraz „oprócz mojego” / „крім мого” nie ruszają tej
  rzeczy. Przy zakazie obok polecenia („włącz klimę, nie otwieraj okien”) zakazanej rzeczy nigdy nie zrobi, a o resztę
  może dopytać. „Jej fotel” / „її сидіння” to fotel pasażera.
- Możesz poprawić się w tym samym zdaniu: „zamknij okna, nie, dach”, „ustaw 22 stopnie, znaczy 23” / „постав 22
  градуси, тобто 23”. Liczy się ostatnie słowo.
- Ile i jak: „otwórz okna, ale nie całe” (do połowy), „włącz klimę, ale cicho” (słabszy nawiew), „puść muzykę głośno”,
  „podgrzej fotel, ale nie za mocno”.
- Dopowiedzenia: „za dużo” / „jeszcze trochę” po oknie, „stop” po oknie lub trasie cofa, „wystarczy” zatrzymuje dach
  i roletę, „a w środku?”, „drugi też”; „забагато”, „ще трохи”, „стоп”, „досить”, „друге теж”.
- „Powtórz”, „co powiedziałeś?”, „повтори”, „не почув” powtarza ostatnią odpowiedź lub pytanie, bez działania w aucie.
  „Jeszcze raz” / „ще раз” powtarza ostatni krok (np. o stopień cieplej).
- Rozmowę kończy też „wystarczy”, „dość”, „wyłącz się” / „досить”, „вимкнись”.

Do samego asystenta: „słyszysz mnie?” („Tak, słucham”), „dzięki” („Proszę”), „kim jesteś?”. Na „super” nie
odpowiada. Po „źle”, „nie to” albo samym „nie” / „ні” po poleceniu pyta, czy cofnąć; samo „tak” nic nie robi. Te
zwroty niczego nie robią w aucie i nie kasują otwartego pytania.

Ogrzewanie tylnej szyby i lusterek to jedno polecenie i tak samo nazywa się w Automatyzacjach.

Miejsce zapiszesz słowami „zapisz to miejsce jako działka” / „збережи це місце як дача”. Zapisane miejsca
i włączone automatyzacje wołasz po nazwie.

## Pytania asystenta
- Asystent pyta, gdy nie jest pewien, gdy trzeba wybrać (np. które okno, światło albo tryb po „zmień tryb jazdy”)
  albo brakuje liczby. Po trzech liczbach spoza zakresu z rzędu przestaje pytać.
- Gdy nie wie, w którą stronę, pyta „Co zrobić?” i pokazuje dwa przyciski („Włączyć klimatyzację”, „Wyłączyć
  klimatyzację”).
- Pytanie „jak włączyć…?” zamienia na propozycję „Włączyć…?”, a przy rzeczach ryzykownych nic nie robi. Opowieści,
  przeczeń („nie otwieraj okna”) i zdań o kimś innym nie wykonuje.
- Odpowiadasz „tak”, „nie”, nazwą opcji, liczbą albo przyciskiem na karcie. Możesz poprawić: „nie, pasażera”.
- Nowe polecenie zamiast odpowiedzi zostaje wykonane, a pytanie znika.
- Bez odpowiedzi nic się nie zmienia.
- Odblokowanie drzwi, bagażniki, tryby jazdy, spoiler, wyłączenie świateł dziennych i trybu wartownika
  powiedziane własnymi słowami zawsze wymagają potwierdzenia.
- Bramki bezpieczeństwa auta (np. prędkość) działają zawsze, także po „tak”.

## Cofanie
„Cofnij to” (albo przycisk „Cofnij”) przywraca stan sprzed ostatniej zmiany: raz i do 5 minut po niej. Tak samo, bez
pytania, działają „anuluj”, „jednak nie”, „nie rób tego” / „скасуй”, „відміна”, „все таки ні”. Po „jedź do domu”
zamyka całą nawigację (wcześniejsza trasa nie wraca). Ciąg poleceń cofa w całości albo wcale.
„Stop”, „przestań”, „dość” przed poleceniem nic nie zmieniają („przestań, włącz klimę” włącza), a „włącz klimę, stop”
odwołuje polecenie. „Zatrzymaj szyberdach, stop” zatrzymuje dach.
Działa tylko tam, gdzie znany jest poprzedni stan. Głośność wraca do poprzedniego poziomu, wyciszenie też da się
cofnąć. Zamków, bagażników, trybu wartownika i trybów terenowych nie cofa. Gdy nie da się cofnąć, asystent to mówi.

## Gdy nie umie
- Niezrozumiane zdanie: proponuje do trzech możliwości („Co zrobić?”). Odpowiadasz nazwą, „pierwsze / drugie /
  trzecie”, „żadne” albo dotykiem. Gdy jest prawie pewny, pyta tylko o jedną rzecz („tak” / „nie”).
- Wybór zapamiętuje („Zapamiętam to”) i następnym razem robi od razu; „cofnij” w ciągu 5 minut także zapomina
  zwrot. Lista i usuwanie: Dziennik głosu → „Moje zwroty”. Nie zapamiętuje otwierania kilku okien naraz; jedno okno i szyberdach zapamiętuje.
- W propozycjach po niezrozumianym zdaniu nigdy nie ma odryglowania, bagażników, spoilera, wyłączenia świateł
  dziennych, trybów jazdy ani wyłączenia trybu wartownika. Gdy zdanie samo na to wskazuje („wysiadam”, „ślisko”),
  może o to zapytać; bez „tak” nic nie robi.
- Na niezrozumiane pytanie o auto odpowiada od razu, gdy zgadnięcie jest dość pewne.
- Bez dobrej propozycji mówi „Nie rozumiem”, raz na 10 minut z przykładem. Gdy słucha dalej po poleceniu,
  proponuje tylko przy prawie pewnym zgadnięciu, inaczej pokazuje to na karcie, a drugie takie z rzędu kończy
  rozmowę (żeby nie wtrącać się w rozmowy i radio).
- Gdy zgadywanie jest prawie pewne czegoś zupełnie innego niż reguły, asystent zwykle pyta zamiast wykonać.
- Nie dzwoni, nie wysyła wiadomości, nie sprawdza pogody, nie przełącza Wi-Fi, Bluetootha, świateł drogowych,
  mijania i przeciwmgielnych, koloru oświetlenia, jasności ekranu, klaksonu ani wycieraczek (tryb serwisowy działa),
  nie składa lusterek i nie wyłącza automatyzacji. Mówi to wprost i, gdzie się da, proponuje coś w zamian.
- Nie planuje na później: na „za godzinę wyłącz klimę” odpowiada, że może to zrobić teraz, ale na później nie
  zaplanuje. Tak samo traktuje porę i warunek: „wieczorem włącz ogrzewanie”, „wyłącz klimę, jak dojedziemy”, „jak
  będzie zimno, włącz ogrzewanie” / „увечері увімкни обігрів”. Na „zawsze zamykaj okna, gdy pada” / „завжди закривай
  вікна, коли дощ” odpowiada, że stałej reguły głosem nie ustawi, i odsyła do Automatyzacji. Przypomnień, minutnika ani
  budzika nie ustawia i też to mówi.
- Po okoliczności bez godziny („po przyjeździe”, „o świcie”, „w tunelu” / „після приїзду”, „у тунелі”) pyta, czy zrobić
  to teraz. Przy rzeczach, które zawsze wymagają potwierdzenia (np. bagażnik), odpowiada, że na później nie zaplanuje.
- Zapis ukraińskiej mowy literami łacińskimi nie jest obsługiwany.

## Niepotwierdzone w aucie
Masaż foteli (wyjątki od blokady dev 1023 zatwierdzone przez właściciela forka 2026-12-08), temperatura pasażera
(`ac_temp_deputy`, dev 1000, 16-33) i jasność ambientu 1-3 (wpisy w `WriteAllowlist.kt`; poziom 4 to „włącz ambient”).

## Model mowy
Jeden wspólny dla PL i UK: NVIDIA Parakeet TDT 0.6b v3 (int8, sherpa-onnx), ok. 640 MB, sprawdzany sumą SHA-256.
Licencja CC-BY-4.0, autor wag: NVIDIA (`https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3`). Z tego samego modelu
pochodzi słownik `app/src/main/resources/voice/parakeet_bpe.vocab` (ta sama licencja i autor).
Głos: Supertonic 3, lokalnie. Kto ma starszy model Parakeet, używa go dalej, a nowy pobiera się w tle tylko
w sieci bez limitu danych. Pamięć i szybkość na DiLink: niezmierzone.

Propozycje daje mały plik `app/src/main/resources/voice/guess.bin` (ok. 4 MB), działający lokalnie. Uczony wyłącznie
na zdaniach napisanych dla tego projektu oraz na słowniku i leksykonie aplikacji: bez obcych danych, obcych wag
i nagrań użytkowników.

## Funkcje wymagające internetu
Rozumienie jest lokalne, ale wykonuje to inna aplikacja. Brak aplikacji daje komunikat „Nie widzę aplikacji …”,
bez cichego zastępstwa.
- Nawigacja do miejsca: „nawiguj do Krakowa”. Domyślnie Waze → Google Maps → Yandex; wybrany w ustawieniach
  nawigator ma pierwszeństwo. „Zakończ nawigację” / „закінчи навігацію” zamyka działającą nawigację.
- Muzyka z tytułem: „puść muzykę Kult”, „puść Kult na YouTube”. Aplikacja z ustawień, a gdy nie wybrano:
  Spotify → YouTube Music → aktualny odtwarzacz.
- Aplikacje: „uruchom Spotify”, „zamknij Spotify”, „zainstaluj aplikację Spotify” (otwiera wyszukiwanie w sklepie;
  asystent sam niczego nie instaluje).
- Aplikacje auta po nazwie (tylko te, które auto ma): kamera, rejestrator, ustawienia auta, pliki, przeglądarka,
  telefon, odtwarzacz, tryby jazdy, np. „pokaż kamerę cofania”. Aplikacji będących częścią auta i systemu głosem
  nie zamyka.

Następny utwór i pauza działają na aktualnym odtwarzaczu bez internetu.

## Nauka zwrotów i ustawienia
- Dziennik głosu: przy niezrozumianej wypowiedzi „Naucz” zapisuje własny zwrot dla istniejącej komendy.
  Zwrot działa tylko na wypowiedź słowo w słowo; najwyżej 20 słów i 100 zwrotów. „Moje zwroty”: lista i usuwanie.
  Zwroty są w kopii ustawień.
- Ustawienia asystenta: włącznik, mówione odpowiedzi, „Kończ po poleceniu”, głos, próba, „Co mogę powiedzieć”.
- Przycisk „Otwórz wybór języka” (Ustawienia, sekcja „System samochodu”) otwiera fabryczne okno BYD z listą
  języków. Tylko oprogramowanie UI7. Aplikacja sama języka auta nie zmienia.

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
- Kreator i Ustawienia: preset regionalny Polska (PLN, język asystenta PL) lub Ukraina (UAH, język asystenta UK);
  jednostki km i bar. Nie zmienia języka ani strefy czasowej samochodu (`data/settings/RegionalPreset.kt`).
- Szablony komfortu (`ui/automation/RuleTemplates.kt`), wyłączone domyślnie: „Profil zimowy”, „Profil letni”,
  „Przeciw parowaniu”. Każdy startuje przyciskiem widżetu lub frazą głosową (np. „profil zimowy”).
- Automatyzacje mają akcje multimedialne: następny i poprzedni utwór.
- Dziennik automatyzacji (`data/automation/RuleJournal.kt`) zapisuje też pominięcia: cooldown, „tylko na P”, raz na podróż,
  reguła już działa. Najwyżej jeden wpis na regułę i powód na 30 minut; tylko przy zmianie false→true.
- Ustawienia mają wyszukiwarkę (od 2 znaków, `ui/settings/SettingsSearch.kt`): wynik przenosi do sekcji lub podstrony,
  bez przewijania do wiersza. Wyszukiwanie ignoruje wielkość liter i polskie znaki diakrytyczne („ł” = „l”; cyrylica bez zmian).
  Tak samo działa filtr ekranu „Co mogę powiedzieć”.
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

- Mówione ostrzeżenia (tylko PL i UA, wyłączone domyślnie, `ui/automation/SpokenAlertTemplates.kt`):

| Ostrzeżenie | Warunek | Nie częściej niż |
|---|---|---|
| Deszcz, a okna otwarte | w chwili, gdy zaczyna padać, otwarte jest okno lub szyberdach (mówi raz) | 10 min |
| Otwarte okna na postoju | P, drzwi kierowcy otwarte i coś jest otwarte | 2 min |
| Otwarty bagażnik na postoju | P, drzwi kierowcy i bagażnik otwarte | 2 min |
| Mróz na drodze | na zewnątrz ≤ 0°C, auto jedzie | 1 godz., raz na podróż |
| Słaby akumulator 12 V | < 11,8 V | 1 godz. |
| Słaba bateria kluczyka | zgłasza ją auto, auto jedzie | 1 godz., raz na podróż |
| Powitanie w drodze (bateria, zasięg, temperatura) | auto jedzie | 1 godz., raz na podróż |
- Pulpit hybrydy: karta „Przepływ energii” (`energyFlowUi`): tryb (postój, EV, wymuszony EV, HEV), kierunek i moc baterii,
  praca silnika. Bez mocy silnika i generatora — brak odczytu.
- Ustawienia: lista zapisanych profili z podglądem przed zastosowaniem (`SettingsPluaService.kt`); wiersz „Zgodność”
  (model, wersja oprogramowania, „niepotwierdzone”); w oknie aktualizacji przycisk kopii — tylko ręczna, nigdy automatyczna.

## Czego nie ma i dlaczego
- Profil nocny / przyciemnianie ekranu: brak API jasności (akcja ekranu tylko włącza i wyłącza podświetlenie).
- Opisy kodów usterek: tylko EN/ZH i bez porad — dane nie zawierają wagi usterki ani tłumaczeń.
- Widżet ma 4 przyciski automatyzacji; więcej się nie mieści.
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
1. Przejdź pierwszy start po polsku lub ukraińsku; pobierz rozpoznawanie i głos.
2. Sprawdź kartę: czy „Słucham” pojawia się, gdy mikrofon działa, i czy widać pytanie, wynik oraz koniec.
3. Wyłącz internet. Sprawdź przycisk kierownicy, pytania o auto i komendy: okna, szyberdach i roleta, fotele,
   kierownica, lusterka, klimatyzacja i nawiew, światła, bagażnik, zamki, tryby jazdy, głośność, nawigacja
   dom/praca. Mów też po swojemu i kilka rzeczy naraz.
4. Sprawdź odrzucanie nieznanych i zanegowanych poleceń oraz liczb spoza zakresu.
   Nie wykonuj pierwszych prób podczas jazdy.
5. Przy braku danych porównaj odczyty z oryginalnym ekranem pojazdu i dziennikiem BYDMate.
6. Zmień język mówienia PL/UA i ponownie sprawdź rozpoznawanie oraz odpowiedź.
7. „Zimno mi”, potem „cofnij to”; „ustaw temperaturę” i podaj liczbę; odpowiedz na pytanie dotykiem.
8. Z internetem i zainstalowanym Waze/Google Maps/Spotify/YouTube Music: nawigacja do miejsca, muzyka z tytułem,
   YouTube, uruchomienie i zamknięcie aplikacji po nazwie, wyszukiwanie w sklepie. Odinstalowana aplikacja musi dać komunikat, nie inną aplikację.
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
