# Tinkers Overdrive — правила для Claude

Аддон Forge 1.12.2 к Tinkers' Construct для сборки пользователя. Пользователь пишет по-русски, отвечать по-русски.

## Стек сборки пользователя
Minecraft 1.12.2, Forge 14.23.5.2860, TConstruct 2.13.0.183, Mantle 1.3.3.55, MixinBooter 10.7,
TinkersAddons 1.0.7-stackable, ConArm 1.2.5.10. На ПК пользователя: `C:\minecraft-server` (рабочий сервер),
исходники мода в `C:\minecraft-server\tinkers-overdrive`. Полная сборка ~195 модов.

## Код
- `src/main/java/overdrive` — мод (Mixins через MixinBooter + FMLCorePlugin `overdrive.EarlyMixins`).
- `src/srg/java/overdrive/MinecraftRuntime.java` — мост, компилируется против SRG-имён (func_/field_).
- `src/main/resources/mixins.tinkersoverdrive.json` — список миксинов; новый миксин добавлять сюда.
- `tests/overdrivecheck` — серверный тест-мод: пробы пишут маркеры `OVERDRIVE_*_OK` / `*_FAIL` в лог.
- `build.ps1`, `tools/*.ps1` — сборка и установка на Windows у пользователя.
- `tools/cloud` — скрипты облачной сборки и тестов (см. docs/HANDOFF.md). Пути в них — `/home/claude/...`, поправь под свою песочницу.

## Сборка в облаке (кратко)
Gradle/ForgeGradle не используется. Компиляция `javac -source 8 -target 8` против classpath:
SRG-переименованные `mc-srg.jar`, `forge-srg.jar`, `mcdump-fixed.jar` + библиотеки сервера + JAR модов.
Эти JAR сторонние и **не лежат в git** — бери из файлов проекта (`/mnt/project-files`) или попроси пользователя.
Клиентские классы (`TinkersOverdrive.java`, оверлеи) в облаке не компилируются: `final.sh` подставляет
`TinkersOverdrive.class` из прошлой Windows-сборки и меняет версию через ASM (`tools/cloud/patchver`).
Если правишь `TinkersOverdrive.java` — сообщи, что нужна сборка у пользователя `build.ps1`, или перенеси логику в серверный класс.

## Обязательные правила
- Не трогать рабочий сервер, миры, конфиги и моды пользователя; не перезапускать сервер. Тесты — только на копиях.
- Не ставить экспериментальную сборку поверх рабочей без резервной копии (`tools/Install-Overdrive.ps1` / `Undo-Overdrive.ps1`).
- Не менять стоимость слотов модификаторов: слоты дают пластины TinkersAddons. `unlimitedFreeModifierSlots` по умолчанию false.
- Не публиковать токены, пароли, файлы мира и сторонние JAR. В релиз идут только наш JAR и архив исходников.
- Не выдумывать результаты тестов: «проверено» — только с маркерами из лога. Клиент в облаке не тестируется.
- Не ломать прошлые исправления (ghost blocks, Luck, LevelsPerCraft, урон). После правок прогонять весь набор проб.
- Файлы README/CHANGELOG в CRLF — правь, сохраняя переносы (`tools/cloud/edit.py`).
- Версия, CHANGELOG и README обновляются вместе с изменением поведения.

## Выпуск
JAR `tinkersoverdrive-<ver>.jar` + SHA-256 → GitHub Release (prerelease) в `masterRaizer/Mods-Forge-1.12.2-`,
тег `tinkers-overdrive-v<ver>`. Ветка кода: `tinkers-overdrive` (в `main` лежит другой мод — Citadels, его не трогать).

## Дополнительно от пользователя (13.12.2026)
- В F:\minecraft-mods разрешено записывать и тестировать.
- Каждое изменение проверять самому: Checks, AreaThroughputProbe, VirtualClientProbe (гост-блоки) на ядре и полной сборке; результаты — только реальные маркеры OVERDRIVE_*_OK.
