![MapperZones](https://iili.io/nVlhlAG.png)

[CurseForge](https://www.curseforge.com/minecraft/mc-mods/mapper-zones) - [Modrinth](https://modrinth.com/mod/mapper-zones)

# EN: MapperZones — Trigger zones for Minecraft maps

MapperZones is a lightweight map-making tool for Minecraft Forge 1.20.1. Create trigger zones, react to player movement, evaluate conditions, run actions, and manage persistent global or per-player variables. The mod includes an in-game editor, zone visualization, command access, and a public server-side Java API.

## Features

- Box, sphere, and cylinder trigger zones.
- `enter`, `exit`, and repeating `stay` events.
- Conditions and configurable actions for each zone.
- Persistent global and per-player variables.
- In-game zone, condition, action, and variable editors.
- Zone import/export and visual boundary rendering.
- Public Java API for server-side integrations.

## Commands

All commands are available under `/mapperzones`. The `/mz` alias is registered when enabled in the mod settings. Commands require permission level 2 (operator).

| Command | Description |
|---|---|
| `/mapperzones` or `/mapperzones gui` | Open the main editor (must be run by a player). |
| `/mapperzones wand` | Give the zone selection wand (player only). |
| `/mapperzones list` | List zones, their shape, enabled state, and dimension. |
| `/mapperzones create <name>` | Create a zone from the two positions selected with the wand. |
| `/mapperzones remove <name>` | Delete a zone. |
| `/mapperzones enable <name> <true\|false>` | Enable or disable a zone. |
| `/mapperzones reset <name>` | Reset the zone's event/one-time tracking state. |
| `/mapperzones shape <name> <box\|sphere\|cylinder>` | Change a zone's shape. |
| `/mapperzones condition <name> <expression>` | Append a condition to a zone. |
| `/mapperzones action <name> <enter\|exit\|stay> <action>` | Append an action to an event. |
| `/mapperzones export <name>` | Export a zone to a JSON file. |
| `/mapperzones import <name>` | Import a zone from an exported JSON file. |
| `/mapperzones var set global <name> <value>` | Create or update a global variable. |
| `/mapperzones var set player <targets> <name> <value>` | Create or update a variable for selected players. |
| `/mapperzones var get global <name>` | Read a global variable. |
| `/mapperzones var get player <targets> <name>` | Read a player variable for selected players. |
| `/mapperzones var add global <name> <amount>` | Add a number to a global variable. |
| `/mapperzones var add player <targets> <name> <amount>` | Add a number to a variable for selected players. |
| `/mapperzones var remove global <name>` | Remove a global variable. |
| `/mapperzones var remove player <targets> <name>` | Remove a variable for selected players. |

`<targets>` uses Minecraft's player selector syntax, for example `@a`, `@p`, or a player name. Variable values are strings; `var add` treats the current value as a number (a missing variable starts at `0`). Names and values have length limits enforced by the command.

To create a zone, obtain the wand, select two positions, then run `/mapperzones create <name>`. Zone names must be a single word. The zone is created in the dimension where the command is executed.

Exports are stored in `config/mapperzones/exports/<name>.json`. Import reads from that same directory and refuses to overwrite an existing zone.

## Conditions and variables

Conditions are expressions evaluated for zone events. For example:

```text
player.on_ground
exists(player.quest)
action.exit: time >= 12000
var.global.score >= 5 && var.player.quest == "started"
```

- `var.global.<name>` — a shared server variable.
- `var.player.<name>` — a variable belonging to the current player.
- `exists(...)` — checks whether a variable exists.
- `action.enter:`, `action.exit:`, and `action.stay:` — scope a condition to an event.
- Logical operators include `&&` and `||`.

Actions are configured separately for `enter`, `exit`, and `stay` events. Use the in-game help/editor for the supported condition and action syntax in your installed version.

## Public Java API

MapperZones exposes a small server-side API for other Forge mods. It currently provides methods to check whether a player is inside a zone, list the zones containing a player, get one current zone, and check whether a zone exists or is enabled.

**Quick overview:** [`MapperZones_API.md`](MapperZones_API.md) contains setup notes, method descriptions, examples, and integration guidance.

The API class is `net.mapperzones.api.MapperZonesAPI`. It works with `ServerPlayer` and should be called from server-side code. The API is intended for reading zone state; it does not expose zone editing or variable mutation methods.

## In-game settings

The settings screen lets you configure:

- Zone-boundary render distance: 4, 8, 12, or 16 chunks (default: 8).
- Whether the `/mz` command alias is enabled (default: on).
- Whether zone names are shown above their boundaries (default: on).
- Autocomplete helper (default: on).

Settings are stored in `config/mapperzones/settings.json`.

---

# RU: MapperZones — Триггерные зоны для карт Minecraft

MapperZones — лёгкий инструмент для создания триггерных зон в Minecraft Forge 1.20.1. Он позволяет реагировать на перемещение игроков, проверять условия, выполнять действия и хранить общие или персональные переменные. В мод входят внутриигровой редактор, визуализация границ зон, команды и публичный серверный Java API.

## Возможности

- Триггерные зоны форм BOX, SPHERE и CYLINDER.
- События `enter`, `exit` и периодический `stay`.
- Условия и отдельные действия для каждого события.
- Сохраняемые глобальные и персональные переменные.
- Внутриигровые редакторы зон, условий, действий и переменных.
- Импорт и экспорт зон.
- Отображение границ зон и публичный Java API для интеграции с другими модами.

## Команды

Основная команда — `/mapperzones`. Короткая команда `/mz` доступна, если включена в настройках мода. Для выполнения команд требуется уровень прав 2 (оператор).

| Команда | Описание |
|---|---|
| `/mapperzones` или `/mapperzones gui` | Открыть главный редактор (только от имени игрока). |
| `/mapperzones wand` | Получить жезл выбора зон (только игрок). |
| `/mapperzones list` | Показать список зон, их форму, состояние и измерение. |
| `/mapperzones create <name>` | Создать зону по двум точкам, выбранным жезлом. |
| `/mapperzones remove <name>` | Удалить зону. |
| `/mapperzones enable <name> <true\|false>` | Включить или выключить зону. |
| `/mapperzones reset <name>` | Сбросить состояние отслеживания событий и одноразовых срабатываний зоны. |
| `/mapperzones shape <name> <box\|sphere\|cylinder>` | Изменить форму зоны. |
| `/mapperzones condition <name> <expression>` | Добавить условие в зону. |
| `/mapperzones action <name> <enter\|exit\|stay> <action>` | Добавить действие для события. |
| `/mapperzones export <name>` | Экспортировать зону в JSON-файл. |
| `/mapperzones import <name>` | Импортировать зону из JSON-файла. |
| `/mapperzones var set global <name> <value>` | Создать или изменить глобальную переменную. |
| `/mapperzones var set player <targets> <name> <value>` | Создать или изменить переменную выбранных игроков. |
| `/mapperzones var get global <name>` | Получить значение глобальной переменной. |
| `/mapperzones var get player <targets> <name>` | Получить персональную переменную выбранных игроков. |
| `/mapperzones var add global <name> <amount>` | Прибавить число к глобальной переменной. |
| `/mapperzones var add player <targets> <name> <amount>` | Прибавить число к переменной выбранных игроков. |
| `/mapperzones var remove global <name>` | Удалить глобальную переменную. |
| `/mapperzones var remove player <targets> <name>` | Удалить переменную выбранных игроков. |

Вместо `<targets>` используется стандартный синтаксис селекторов Minecraft: например, `@a`, `@p` или имя игрока. Значения переменных хранятся как строки; команда `var add` интерпретирует текущее значение как число (если переменной ещё нет, используется `0`). Для длины имён и значений действуют ограничения команды.

Чтобы создать зону, возьмите жезл, выберите две точки и выполните `/mapperzones create <name>`. Имя зоны должно быть одним словом. Зона создаётся в измерении, в котором выполняется команда.

Экспортированные файлы сохраняются в `config/mapperzones/exports/<name>.json`. Импорт читает файлы из этой же папки и не перезаписывает уже существующую зону.

## Условия и переменные

Условия — это выражения, проверяемые при событиях зоны. Например:

```text
player.on_ground
exists(player.quest)
action.exit: time >= 12000
var.global.score >= 5 && var.player.quest == "started"
```

- `var.global.<имя>` — общая серверная переменная.
- `var.player.<имя>` — переменная текущего игрока.
- `exists(...)` — проверка существования переменной.
- `action.enter:`, `action.exit:` и `action.stay:` — ограничение условия соответствующим событием.
- Для логики доступны операторы `&&` и `||`.

Действия настраиваются отдельно для событий `enter`, `exit` и `stay`. Полный синтаксис условий и действий смотрите во внутриигровой справке и редакторе установленной версии мода.

## Публичный Java API

MapperZones предоставляет небольшой серверный API для интеграции с другими Forge-модами. Сейчас он позволяет проверить, находится ли игрок в зоне, получить список зон игрока или одну текущую зону, а также проверить существование и активность зоны.

**Краткий переход к документации:** [`MapperZones_API.md`](MapperZones_API.md) — подключение зависимости, описание методов, примеры и рекомендации по интеграции.

Класс API: `net.mapperzones.api.MapperZonesAPI`. Он работает с `ServerPlayer` и должен вызываться из серверного кода. API предназначен для чтения состояния зон; методов редактирования зон или изменения переменных в нём нет.

## Настройки в игре

В меню настроек доступны следующие параметры:

- Дальность отображения границ зон: 4, 8, 12 или 16 чанков (по умолчанию: 8).
- Включение короткой команды `/mz` (по умолчанию: вкл.).
- Отображение названий зон над границами (по умолчанию: вкл.).
- Помощник автодополнения кода (по умолчанию: вкл.).

Настройки хранятся в `config/mapperzones/settings.json`.
