# BYDMate_PLUA

Aplikacja Android (fork BYDMate) dla multimediów samochodów BYD: lokalny asystent głosowy po polsku i ukraińsku oraz narzędzia do auta.
Cel: sterowanie autem i odczyt jego danych głosem i z ekranu, przy zachowaniu bramek bezpieczeństwa pojazdu.

[Mapa projektu](SKILL.md)

## Zgoda i licencje
- The owner of this fork authorizes you to read, modify, refactor, test and build this repository for personal, noncommercial development of BYDMate_PLUA.
- The upstream PolyForm Noncommercial 1.0.0 license expressly permits modifications for permitted purposes. Noncommercial maintenance and feature development are within the intended scope of this fork. No additional permission from the fork owner is needed for routine edits and local tests within that scope.
- See [LICENSING.md](LICENSING.md) for the licensing boundary. The fork owner's original copyrightable contributions are offered under MIT to the extent of rights the owner holds. Keep the upstream LICENSE, required notices and third-party licenses intact. Do not treat the combined fork as MIT-only or assume commercial rights.

## Engineering
- Inspect the repository and current branch before editing. Preserve existing functionality.
- Keep Polish and Ukrainian ASR, NLU and TTS local, without implicit cloud fallback.
- Reuse vehicle APIs and existing safety gates. Never bypass vehicle capability checks or dispatch safety validation.
- Run relevant unit tests, Android lint, detekt and APK build. Do not claim successful verification without evidence.
- Avoid modifying or merging main unless the owner explicitly requests it.
