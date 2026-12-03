# SitDown

A Paper plugin for sitting, laying down and crawling. Right-click a stair or slab to sit on it, or use `/sit`, `/lay` and `/crawl` anywhere. Custom blocks and furniture (item displays, armor stands, item frames, interaction entities) can be made sittable through the config.

Laying uses a mannequin in the sleeping pose with your skin and armor, so it works on any block and doesn't need a real bed.

## Requirements

- Paper 1.21.11 or 26.x
- Java 25 on the server
- Internet access on the first start. SitDown downloads Kotlin and its two config/command libraries into the server's `libraries/` folder instead of bundling them, so the jar stays small.

## Installing

Grab `SitDown-<version>.jar` from the releases page, drop it into `plugins/` and restart. The config is written to `plugins/SitDown/config.conf` on first start.

## Commands and permissions

| Command | Permission | Default |
| --- | --- | --- |
| `/sit` | `sitdown.sit` | everyone |
| `/lay` | `sitdown.lay` | everyone |
| `/crawl` | `sitdown.crawl` | everyone |
| `/sitdown reload` | `sitdown.reload` | op |
| right-click to sit | `sitdown.sit.click` | everyone |

`sitdown.*` gives all of them.

Running a pose command again stands you back up. Sneaking does the same. You also get up when you die, log out, or when the block or furniture you're sitting on is broken or removed. Taking damage ends sitting and laying, but not crawling.

`/sit` sits on the seat block under you if there is one, otherwise on the ground where you're standing.

## Config

Everything lives in `config.conf`, and each option has a comment explaining it. A few things worth knowing:

- Click-to-sit only works with an empty main hand by default (`require-empty-hand`), so you can still build on stairs and slabs. It also needs air above the seat (`require-headroom`).
- `disabled-worlds` turns off the commands and click-to-sit in those worlds. Other plugins can still use the API there.
- Block rules match a block id, a tag or `*`, optionally with block states. The first rule that matches wins, so put restrictions (`allow = false`) above the general rules:

  ```hocon
  blocks = [
      { block = "minecraft:oak_stairs[waterlogged=true]", allow = false }
      { block = "#minecraft:stairs[half=bottom]", height = 0.5, offset { z = -0.123 } }
      { block = "#minecraft:slabs" }
  ]
  ```

  Leave out `height` and the seat goes on top of the block's hitbox. On stairs, `offset` is rotated with the stair (`z` is forward, `x` is right). On other blocks it uses world axes.

- Furniture rules match on the entity type and the item's material, `custom_model_data` or `item_model`. Any key you set has to match:

  ```hocon
  furniture {
      hitbox-blocks = ["minecraft:barrier"]
      rules = [
          { item-model = "myserver:oak_chair", height = 0.4 }
          { material = "minecraft:paper", custom-model-data = 1001, height = 0.4, yaw = 180 }
      ]
  }
  ```

  If your furniture plugin puts barrier blocks around the model as a hitbox, list that block in `hitbox-blocks`. Clicking the barrier then sits you on the item display inside it.

- All messages are MiniMessage. Set one to `""` to turn it off.

`/sitdown reload` reloads the file. If the new config doesn't parse, the old one stays active and the error is shown in chat.

## API

The `sitdown-api` module has the interface, the `SitPose` enum and two events. It isn't on a Maven repository yet. Until it is, build it locally:

```
./gradlew :sitdown-api:publishToMavenLocal
```

```kotlin
repositories { mavenLocal() }
dependencies { compileOnly("lol.simeon:sitdown-api:1.0.0") }
```

Add SitDown as a dependency of your plugin, then:

```java
SitDownApi sitdown = SitDownApi.get();

sitdown.sit(player, block);          // seat on a block (your providers first, then the config rules)
sitdown.sit(player, location);       // seat anywhere; the location's yaw is where they face
sitdown.lay(player);
sitdown.crawl(player);
sitdown.standUp(player);
SitPose pose = sitdown.getPose(player); // null when standing
```

Call these on the main thread. API calls skip SitDown's permission and disabled-world checks, but they still fire the events.

`PlayerPoseEnterEvent` fires before someone sits, lays or crawls. Cancel it to block that, or use `setSeat` to move the seat. `PlayerPoseExitEvent` fires before they get up, with a `Reason`. Cancelling it keeps them in the pose. `SEAT_REMOVED`, `DEATH`, `QUIT` and `SHUTDOWN` are forced exits, and cancelling those does nothing.

To make your own blocks sittable without touching the config, register a `SeatProvider`. Return the seat location for blocks you handle and `null` for everything else:

```java
sitdown.registerSeatProvider((player, block) ->
    block.getType() == Material.CAULDRON ? block.getLocation().add(0.5, 0.3, 0.5) : null);
```

## Building

```
./gradlew build
```

The plugin jar ends up at `build/libs/SitDown-<version>.jar`. `./gradlew runServer` starts a Paper 1.21.11 test server with the plugin installed. Add `-PmcVersion=26.3` to try another version. It runs in its own `run-26.3/` folder, so a newer server never upgrades the world in `run/`.

The tests start a real Paper server and connect bots to it using [Testify](https://github.com/DerSimeon/testify). They're slow and need a Paper download, so they only run when asked:

```
./gradlew test -PrealTests
```

## License

MIT, see [LICENSE](LICENSE).
