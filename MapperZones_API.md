# MapperZones API

This document describes the public API included in MapperZones 1.2.1 for Minecraft Forge 1.20.1.

- Mod ID: `mapperzones`
- API package: `net.mapperzones.api`
- API class: `net.mapperzones.api.MapperZonesAPI`
- Runtime side: logical server only

## 1. What the API provides

`MapperZonesAPI` is a read-only integration point for other mods. It lets server-side code query the trigger zones associated with a player:

- check whether the player is currently inside a named, enabled zone;
- retrieve all enabled zones containing the player;
- retrieve one zone containing the player;
- check whether a named zone exists;
- check whether a named zone is enabled.

The current API does **not** provide methods to create, edit, remove, enable/disable, or reset zones. It also does not expose the variable storage API. Use MapperZones commands or the in-game editor for those operations.

## 2. Adding MapperZones to a development workspace

MapperZones is a separate runtime mod. The target game instance/server must have MapperZones installed for calls to succeed.

For local development, one straightforward approach is:

1. Build or obtain the MapperZones 1.2.1 development JAR compatible with your Minecraft/Forge workspace.
2. Put it in your integration mod's `libs/` directory.
3. Add it as a development compile dependency so the compiler can resolve `MapperZonesAPI`.

Example Gradle dependency (ForgeGradle project):

```gradle
dependencies {
    // Local MapperZones JAR, used to compile against its public API.
    compileOnly fg.deobf(files("libs/MapperZones-1.2.1.jar"))
}
```

Keep MapperZones installed as a separate mod at runtime; do not shade or bundle its classes into your own JAR. If your integration requires MapperZones, declare it as a required mod dependency in your `mods.toml`. If it is an optional integration, do not make it a required dependency and ensure your code does not eagerly load MapperZones classes when the mod is absent (see [Optional integration](#5-optional-integration)).

The exact local JAR name/path may differ. Use a JAR built for the same Minecraft and Forge environment as the integration project. For a multi-project Gradle workspace, a project dependency on the MapperZones source project can be used instead of a local JAR.

## 3. API methods

All methods are static. Pass a non-null `ServerPlayer` from server-side code.

### `isPlayerInside(ServerPlayer player, String zoneName)`

```java
public static boolean isPlayerInside(ServerPlayer player, String zoneName)
```

Returns `true` when all of the following are true:

- the named zone exists;
- the zone is enabled;
- the player is in the same dimension as the zone;
- the player's current position is inside the zone's configured shape.

Returns `false` for a null player, null/blank name, missing zone, disabled zone, another dimension, or a position outside the zone.

### `getPlayerZones(ServerPlayer player)`

```java
public static List<String> getPlayerZones(ServerPlayer player)
```

Returns the names of all enabled zones that currently contain the player. Zones in other dimensions and disabled zones are excluded. The returned list is an immutable copy. A null player produces an empty list.

### `getZoneAt(ServerPlayer player)`

```java
public static String getZoneAt(ServerPlayer player)
```

Returns the name of one enabled zone containing the player, or an empty string when no zone contains them. If zones overlap, do not treat this method as a priority-selection mechanism; use `getPlayerZones` when all matches matter.

### `isZoneEnabled(ServerPlayer player, String zoneName)`

```java
public static boolean isZoneEnabled(ServerPlayer player, String zoneName)
```

Returns `true` when the named zone exists and is enabled. This checks the zone's enabled flag; it does **not** mean the player is currently inside it. The player argument supplies access to the server's MapperZones data.

### `zoneExists(ServerPlayer player, String zoneName)`

```java
public static boolean zoneExists(ServerPlayer player, String zoneName)
```

Returns `true` when a zone with that name exists, whether enabled or disabled.

### Name matching

Zone names are looked up case-insensitively. Null players and null/blank names are handled safely and return `false` or an empty list/string as appropriate.

## 4. Basic usage

Call the API from server-side event handlers or other server-side logic. For example, check a player after a server tick or in an event that already provides a `ServerPlayer`:

```java
import net.mapperzones.api.MapperZonesAPI;
import net.minecraft.server.level.ServerPlayer;

public void checkPlayerZone(ServerPlayer player) {
    if (MapperZonesAPI.isPlayerInside(player, "village")) {
        // The player is currently inside the enabled "village" zone.
    }

    for (String zoneName : MapperZonesAPI.getPlayerZones(player)) {
        // Handle each enabled zone containing this player.
    }

    String currentZone = MapperZonesAPI.getZoneAt(player);
    if (!currentZone.isEmpty()) {
        // At least one enabled zone contains the player.
    }
}
```

Check existence and enabled state separately when needed:

```java
if (MapperZonesAPI.zoneExists(player, "village")
        && MapperZonesAPI.isZoneEnabled(player, "village")) {
    // The zone exists and is enabled, regardless of the player's position.
}
```

These examples show API calls only. Put gameplay changes, messages, and synchronization in the appropriate server-side context for your mod.

## 5. Optional integration

If MapperZones is optional, avoid direct references to `MapperZonesAPI` from classes that may be loaded when MapperZones is absent. A common approach is to check whether the mod is loaded and isolate integration code behind that check. For integrations that must remain safe across class-loading boundaries, reflection can be used to resolve the API class and its static methods only after confirming that MapperZones is present.

Conceptually:

```java
if (net.minecraftforge.fml.ModList.get().isLoaded("mapperzones")) {
    // Initialize the MapperZones integration here.
    // Resolve/call MapperZonesAPI only inside this optional path.
}
```

Do not assume the API is available on the client. The methods accept `ServerPlayer` and access server-owned saved data, so invoke them on the logical server.

## 6. Runtime behavior and limitations

- Zone data is stored by MapperZones in server saved data associated with the overworld, so the API can access the same zone set when passed a player from another dimension.
- `isPlayerInside` and `getPlayerZones` filter by the player's current dimension and by the zone's enabled state.
- `isZoneEnabled` and `zoneExists` query the named zone without checking the player's position or dimension.
- Zone geometry is evaluated using the zone's configured shape and the player's current position.
- The API is synchronous and read-only; it does not send packets or open the MapperZones editor.
- Call from the logical server, not client-only code.

---

# Русская версия

Эта документация описывает публичный API MapperZones 1.2.1 для Minecraft Forge 1.20.1.

- Mod ID: `mapperzones`
- Пакет API: `net.mapperzones.api`
- Класс: `net.mapperzones.api.MapperZonesAPI`
- Сторона выполнения: только логический сервер

## 1. Возможности API

`MapperZonesAPI` — интерфейс только для чтения состояния триггерных зон. С его помощью другой мод может:

- проверить, находится ли игрок внутри указанной активной зоны;
- получить список всех активных зон, в которых находится игрок;
- получить одну зону, содержащую игрока;
- проверить существование зоны;
- проверить, включена ли зона.

Текущая версия API **не** предоставляет методов создания, редактирования, удаления, включения/выключения или сброса зон. API также не открывает хранилище переменных. Для таких операций используйте команды MapperZones или внутриигровой редактор.

## 2. Подключение MapperZones в проект

MapperZones остаётся отдельным модом. В целевой игре или на сервере он должен быть установлен отдельно, чтобы вызовы API работали.

Для локальной разработки можно сделать следующее:

1. Собрать или получить JAR MapperZones 1.2.1, совместимый с версией Minecraft/Forge вашего проекта.
2. Поместить его в папку `libs/` проекта интеграционного мода.
3. Добавить JAR как compile-зависимость, чтобы компилятор видел `MapperZonesAPI`.

Пример для проекта на ForgeGradle:

```gradle
dependencies {
    // Локальный JAR MapperZones нужен для компиляции интеграции.
    compileOnly fg.deobf(files("libs/MapperZones-1.2.1.jar"))
}
```

Сам MapperZones при этом должен оставаться отдельным модом в runtime-сборке. Не встраивайте его классы в JAR своего мода. Если интеграция обязательна, объявите зависимость в `mods.toml` как обязательную. Если интеграция опциональная, не делайте зависимость обязательной и не допускайте загрузки классов MapperZones до проверки наличия мода (см. раздел [Опциональная интеграция](#5-опциональная-интеграция)).

Имя и путь локального JAR могут отличаться. Используйте сборку для той же версии Minecraft и Forge, что и интеграционный проект. В общей Gradle-сборке вместо локального JAR можно использовать зависимость от проекта с исходниками MapperZones.

## 3. Методы API

Все методы статические. Передавайте действительный `ServerPlayer` из серверного кода.

### `isPlayerInside(ServerPlayer player, String zoneName)`

Возвращает `true`, только если зона существует, включена, находится в измерении игрока и текущая позиция игрока попадает внутрь её геометрии. В остальных случаях возвращает `false`.

### `getPlayerZones(ServerPlayer player)`

Возвращает имена всех включённых зон, которые содержат игрока в текущем измерении. Выключенные зоны и зоны из других измерений не учитываются. Результат — неизменяемая копия списка. Для `null` возвращается пустой список.

### `getZoneAt(ServerPlayer player)`

Возвращает имя одной включённой зоны, содержащей игрока, либо пустую строку, если таких зон нет. При пересечении зон не используйте этот метод как механизм приоритетов — если важны все совпадения, используйте `getPlayerZones`.

### `isZoneEnabled(ServerPlayer player, String zoneName)`

Проверяет, существует ли зона и включена ли она. Метод **не** проверяет, находится ли игрок внутри зоны. Объект игрока нужен для доступа к серверному хранилищу MapperZones.

### `zoneExists(ServerPlayer player, String zoneName)`

Проверяет существование зоны независимо от того, включена она или выключена.

### Сравнение имён

Поиск имени зоны не зависит от регистра. При `null`-игроке или пустом имени методы безопасно возвращают `false`, пустой список или пустую строку — в зависимости от типа результата.

## 4. Пример использования

Вызывайте API из серверных обработчиков событий или другого серверного кода, где доступен `ServerPlayer`:

```java
import net.mapperzones.api.MapperZonesAPI;
import net.minecraft.server.level.ServerPlayer;

public void checkPlayerZone(ServerPlayer player) {
    if (MapperZonesAPI.isPlayerInside(player, "village")) {
        // Игрок находится внутри включённой зоны "village".
    }

    for (String zoneName : MapperZonesAPI.getPlayerZones(player)) {
        // Обработать каждую включённую зону, содержащую игрока.
    }

    String currentZone = MapperZonesAPI.getZoneAt(player);
    if (!currentZone.isEmpty()) {
        // Игрок находится хотя бы в одной включённой зоне.
    }
}
```

Отдельная проверка существования и активности:

```java
if (MapperZonesAPI.zoneExists(player, "village")
        && MapperZonesAPI.isZoneEnabled(player, "village")) {
    // Зона существует и включена; положение игрока не проверяется.
}
```

Примеры показывают только вызовы API. Игровые действия, сообщения и синхронизацию выполняйте в подходящем серверном контексте своего мода.

## 5. Опциональная интеграция

Если MapperZones является необязательной зависимостью, не размещайте прямые ссылки на `MapperZonesAPI` в классах, которые могут загружаться при отсутствии MapperZones. Сначала проверьте наличие мода и изолируйте интеграционный код за этой проверкой. Чтобы надёжнее избежать проблем на границах загрузки классов, можно использовать reflection: находить класс API и его статические методы только после подтверждения, что MapperZones загружен.

Принцип проверки:

```java
if (net.minecraftforge.fml.ModList.get().isLoaded("mapperzones")) {
    // Инициализировать интеграцию с MapperZones здесь.
    // Разрешать/вызывать MapperZonesAPI только внутри этой опциональной ветки.
}
```

Не рассчитывайте на доступность API на клиенте. Методы принимают `ServerPlayer` и обращаются к серверным сохранённым данным, поэтому вызывайте их на логическом сервере.

## 6. Поведение и ограничения

- Данные зон хранятся MapperZones в сохранённых данных сервера, привязанных к измерению Overworld. Поэтому API может получить тот же набор зон, если передать игрока из другого измерения.
- `isPlayerInside` и `getPlayerZones` учитывают текущее измерение игрока и состояние активности зоны.
- `isZoneEnabled` и `zoneExists` проверяют указанную зону без проверки положения игрока или его измерения.
- Геометрия проверяется по форме зоны и текущей позиции игрока.
- API синхронный и доступен только для чтения; он не отправляет пакеты и не открывает редактор MapperZones.
- Вызывайте методы на логическом сервере, а не из клиентского кода.
