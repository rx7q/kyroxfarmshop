# kyroxFarmshop

A configurable farm shop plugin for Paper SMP servers: players buy a farm from a GUI, receive a single-use deployment tool, preview and rotate the placement, and watch a protected, paced, rollback-safe build complete.

Author: Kyrox (rx7q), 2026.

## Features

### Shop and GUI
- Configurable shop menu, opened with `/shopfarms` by default. The command name is registered dynamically from `commands.shop.name`; its permission node and default access are set in `config.yml` or live with `/farmadmin`.
- Purchase confirmation dialog to prevent accidental clicks.
- Farm cards with placeholders for output, size, block count, build time, speed, requirements, material cost, estimated income, price, and source.
- Per-farm icon (any item material), name, description, slot, and price editable in YAML. Hold an item and run `/farmadmin seticon <farm>` to set an icon in game.

### Preview and deployment
- Ghost-block placement preview with 90-degree rotation and live placement validation.
- Particle preview fallback for Bedrock players joining through Geyser/Floodgate.
- Single-use deployment tools tracked by a ledger, with atomic drop-to-transfer ownership.
- Hoppers, non-player pickup, crafting, anvil, grindstone, durability, malformed stacks, death copies, and creative cloning paths are guarded.

### Safe, paced construction
- Structural blocks are paced over each farm's `buildTimeSeconds`.
- Per-farm `maxBlocksPerTick` (capped by `performance.hard-max-blocks-per-tick`) plus a `performance.max-millis-per-tick` budget.
- Reference-counted chunk tickets keep active builds running while GUIs are open or players move.
- Redstone and automation blocks receive a bounded physics refresh once the structure completes; water and lava are placed last with physics enabled, so normal fluid ticks start without a player replacing the source.
- Players inside the footprint are pushed away instead of being trapped; containers inside a reserved footprint cannot be opened during construction.
- Rollback snapshots are bounded by `limits.max-active-builds` and `limits.max-active-build-blocks`, with rollback on disable.
- Progress feedback through boss bar, action bar, completion title, and sounds.

### Economy (optional)
- Free mode when `economy.enabled: false` (every farm is free regardless of YAML price).
- Paid mode charges each farm's YAML `price` through Vault and the installed economy provider.
- The currency label is display-only and configured independently with `economy.currency-display`.

### Integrations (optional, reflective soft-depend)
- Vault, WorldEdit/FastAsyncWorldEdit (optional Sponge schematic reader), WorldGuard, GriefPrevention, Towny, Lands, Geyser-Spigot, Floodgate.
- Plain Paper without any of these still runs the bundled farms.

### Bundled farms and administration
- `kelp_farm`, `bonemeal_farm`, `sea_pickle_farm`, `sugar_cane_farm` as real Sponge v2 schematics; block states such as facing, fluid level, and redstone state are preserved.
- `/farmadmin` for live edits: time, speed, icon, name, description, output, requirements, price, slot, schematic, dimensions, enable/disable, GUI title/rows/filler/accent, command name, permission node, and a persistent UUID allowlist (`grant` / `revoke`).
- `/farmgive`, `/farmcancel`, `/farmlist`, `/farmreload`, `/farmdebug`.

## Tech Stack

| Part | Choice |
| --- | --- |
| Language | Java 21 (`options.release = 21`) |
| Build | Gradle 9.x, plain `java` plugin |
| Server API | Paper API `1.21-R0.1-SNAPSHOT` (`compileOnly`), public Bukkit/Paper API only, no NMS or version lock |
| Optional APIs | Vault API 1.7.1, WorldEdit 7.3.17 (`compileOnly`) |
| Tests | JUnit Jupiter 6.0.1 |
| Release build | ProGuard 7.7.0 (shrink, rename, repackage, strip debug metadata) |
| Schematics | Sponge Schematic v2; generator and verifier in `tools/` |

Compatibility:
- Paper 1.21.x on Java 21.
- Paper 26.1+ on Java 25; same jar, compiled against the first 1.21 API.
- Fabric does not load Bukkit/Paper plugins. Bedrock players connect through Geyser/Floodgate on the Paper server and get the particle preview fallback.

## Setup and Build

Requirements: JDK 21 and Gradle 9.x.

```bash
gradle build      # tests + schematic verification + ProGuard release jar
gradle test       # unit tests only
```

Release jar: `build/libs/kyroxFarmshop-1.0.0.jar`. Copy-paste command reference for building, git, and in-game administration: [SHORTCUTS.md](SHORTCUTS.md).

Optional tasks: `gradle generateSchematics` rebuilds the bundled `.schem` files from `tools/` (add `-PforceSchematics` to overwrite), and `gradle verifySchematics` checks them.

Release-build note: ProGuard shrinks, renames, repackages, and removes debug metadata while keeping member names safe for Paper's legacy remapper. No Java jar can be made impossible to reverse-engineer, because any embedded decryption key would ship with the jar.

Install:
1. Drop the release jar into the server's `plugins/` folder.
2. Start the server once to generate `plugins/kyroxFarmshop/config.yml`, `messages.yml`, and `farms/`.
3. For paid mode, install Vault and an economy provider, then set `economy.enabled: true`.

Commands and permissions:

| Command | Permission | Purpose |
| --- | --- | --- |
| `/shopfarms` | `farmdeployer.shop` | Open the farm shop (name configurable) |
| `/farmadmin` | `farmdeployer.admin` | Configure farms, GUI, command, and permissions |
| `/farmgive <player> <farmId>` | `farmdeployer.give` | Give a player a farm deployment tool |
| `/farmcancel [player]` | `farmdeployer.admin` | Cancel and safely roll back a build or preview |
| `/farmlist` | `farmdeployer.admin` | List configured farms |
| `/farmreload` | `farmdeployer.reload` | Reload farm definitions and configuration |
| `/farmdebug` | `farmdeployer.admin` | Show kyroxFarmshop diagnostics |

`farmdeployer.admin` inherits `farmdeployer.shop`, `farmdeployer.use`, `farmdeployer.reload`, `farmdeployer.give`, and `farmdeployer.bypass`.

## Credits

- Farm designs: public [donut.build](https://www.donut.build/) schematics; see each file in `src/main/resources/farms/` for its `sourceUrl`. Container contents and sign text are intentionally not imported, so inventories start empty.
- Income fields are configurable estimates and depend on the server economy, sale prices, and farm uptime.

## Contributors

- **Kyrox (rx7q)** — author: concept, design, and original implementation (September 2026).
- **Codex (OpenAI)** — AI pair programmer that worked on the plugin alongside the author.

## Timeline and Prior Work

**Summary.** kyroxFarmshop was built as an independent prototype between September 16 and September 26, 2026. To the best of the author's knowledge, it is the first documented implementation of the farm-shop concept for Paper SMP servers: buy a farm from a GUI, receive a single-use deployment tool, preview and rotate the placement, confirm, and have the farm built under protection with paced timing. It predates every public reference to a similar system that we are aware of: the SharkSMP `/builds` Shorts showing instant farm/build pasting (from December 7, 2026) and the December 22, 2026 Short in which Jangy (SharkSMP) describes DrDonut floating a similar farm/build buying idea on stream. The prototype was complete roughly two and a half months before those public references.

### Timeline

| Date (local) | Milestone | Source |
| --- | --- | --- |
| 2026-09-16, 13:47-18:10 | Core of kyroxFarmshop created: project scripts, model, GUI holders, preview manager, Bedrock detector, economy service, exact build timing with unit test, schematic generator and verifier, all four farm schematics | file creation timestamps |
| 2026-09-16, 18:08 | Farm definitions created: `kelp_farm`, `bonemeal_farm`, `sugar_cane_farm`, `sea_pickle_farm` | file creation timestamps |
| 2026-09-25 | Shop command, admin command, GUI service, README, and smoke test added or edited | file timestamps |
| 2026-09-26, 17:31-17:32 | Final source edits (`BuildManager`, `GuiService`, `SchematicService`) and release build `kyroxFarmshop-1.0.0.jar` (94,153 bytes) | file timestamps |
| 2026-12-07 | SharkSMP `/builds` public Short showing instant farm/build pasting | public |
| 2026-12-22 | Jangy (SharkSMP) public Short stating DrDonut floated a similar farm/build buying idea on stream | public |

### Prior work statement

> This project is an independent implementation of the farm-shop concept. To the best of the author's knowledge, kyroxFarmshop is the first documented implementation of that concept, with the initial prototype completed September 16-26, 2026, before SharkSMP's public instant-paste demos (December 2026) and before DrDonut's stream idea as described publicly on December 22, 2026.

Scope:

- The claim covers the plugin system: shop GUI, purchase flow, single-use deployment tools, placement preview and rotation, protected paced construction, and rollback.
- The bundled farm designs are public donut.build schematics. Each farm's YAML keeps its source credit in `sourceUrl`; container contents and sign text are not imported.
- General game mechanics are not exclusive to one author, and this note makes no claim about anyone's code and no accusation against any person or project. No code or assets from SharkSMP or any other server project are used here. This note records the documented timeline of this implementation.

### Evidence: file timestamps

All 48 files of the September 2026 prototype (source, resources, build scripts, tools; generated `build/` and `.gradle/` caches excluded) carry creation and modification timestamps between **2026-09-16 13:47** and **2026-09-26 17:31**, as captured from the author's local workspace before publication. The compiled release jar `build/libs/kyroxFarmshop-1.0.0.jar` (94,153 bytes) is timestamped **2026-09-26 17:32**. No prototype file has a timestamp after September 26, 2026.

Note: file timestamps are local metadata and are supporting evidence on their own; they are strongest when paired with archived copies of the original files and any earlier clips or uploads.

<details>
<summary>Full file timestamp table (48 files, sorted by creation time)</summary>

| File | Created (local) | Last modified (local) |
| --- | --- | --- |
| `.codex-plugin/plugin.json` | 2026-09-16 13:47 | 2026-09-25 14:27 |
| `settings.gradle` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `gradle.properties` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `build.gradle` | 2026-09-16 13:51 | 2026-09-26 17:26 |
| `proguard-rules.pro` | 2026-09-16 13:51 | 2026-09-16 15:28 |
| `src/main/java/com/kyrox/farmshop/model/BlockPlacement.java` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `src/main/java/com/kyrox/farmshop/model/FarmDefinition.java` | 2026-09-16 13:51 | 2026-09-25 13:29 |
| `src/main/java/com/kyrox/farmshop/model/ToolData.java` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `src/main/java/com/kyrox/farmshop/model/Rotation.java` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `src/main/java/com/kyrox/farmshop/model/PlacementResult.java` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `src/main/java/com/kyrox/farmshop/model/BuildArea.java` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `src/main/java/com/kyrox/farmshop/model/PreviewSession.java` | 2026-09-16 13:51 | 2026-09-16 13:51 |
| `src/main/java/com/kyrox/farmshop/service/MessageService.java` | 2026-09-16 13:53 | 2026-09-25 13:41 |
| `src/main/java/com/kyrox/farmshop/service/EconomyService.java` | 2026-09-16 13:53 | 2026-09-16 18:05 |
| `src/main/java/com/kyrox/farmshop/service/ToolLedger.java` | 2026-09-16 13:53 | 2026-09-25 14:21 |
| `src/main/java/com/kyrox/farmshop/service/ItemFactory.java` | 2026-09-16 13:53 | 2026-09-25 13:41 |
| `src/main/java/com/kyrox/farmshop/service/ProtectionService.java` | 2026-09-16 13:53 | 2026-09-26 17:27 |
| `src/main/java/com/kyrox/farmshop/service/FarmRegistry.java` | 2026-09-16 13:53 | 2026-09-25 14:21 |
| `src/main/java/com/kyrox/farmshop/gui/ShopHolder.java` | 2026-09-16 13:54 | 2026-09-16 13:54 |
| `src/main/java/com/kyrox/farmshop/gui/ControlHolder.java` | 2026-09-16 13:54 | 2026-09-16 13:54 |
| `src/main/java/com/kyrox/farmshop/service/BuildManager.java` | 2026-09-16 13:55 | 2026-09-26 17:31 |
| `src/main/java/com/kyrox/farmshop/service/PreviewManager.java` | 2026-09-16 13:56 | 2026-09-16 14:29 |
| `src/main/java/com/kyrox/farmshop/KyroxFarmshopPlugin.java` | 2026-09-16 13:57 | 2026-09-25 14:01 |
| `src/main/java/com/kyrox/farmshop/listener/GameplayListener.java` | 2026-09-16 13:57 | 2026-09-26 17:28 |
| `src/main/resources/config.yml` | 2026-09-16 14:00 | 2026-09-26 17:30 |
| `src/main/resources/plugin.yml` | 2026-09-16 14:00 | 2026-09-26 17:30 |
| `src/main/resources/messages.yml` | 2026-09-16 14:00 | 2026-09-25 14:21 |
| `src/main/java/com/kyrox/farmshop/service/BedrockDetector.java` | 2026-09-16 14:13 | 2026-09-16 14:13 |
| `tools/com/kyrox/farmshop/tools/SchematicGenerator.java` | 2026-09-16 14:20 | 2026-09-16 14:21 |
| `src/main/resources/farms/bonemeal_farm.schem` | 2026-09-16 14:20 | 2026-09-16 16:52 |
| `src/main/resources/farms/kelp_farm.schem` | 2026-09-16 14:20 | 2026-09-16 16:52 |
| `src/main/resources/farms/sugar_cane_farm.schem` | 2026-09-16 14:20 | 2026-09-16 18:10 |
| `tools/com/kyrox/farmshop/tools/SchematicVerifier.java` | 2026-09-16 14:23 | 2026-09-25 14:22 |
| `src/main/java/com/kyrox/farmshop/service/ExactBuildTiming.java` | 2026-09-16 14:24 | 2026-09-16 14:24 |
| `src/test/java/com/kyrox/farmshop/service/ExactBuildTimingTest.java` | 2026-09-16 14:24 | 2026-09-16 18:09 |
| `src/main/java/com/kyrox/farmshop/service/SchematicService.java` | 2026-09-16 15:31 | 2026-09-26 17:31 |
| `src/main/resources/farms/sea_pickle_farm.schem` | 2026-09-16 18:04 | 2026-09-16 18:10 |
| `src/main/resources/farms/kelp_farm.yml` | 2026-09-16 18:08 | 2026-09-25 13:38 |
| `src/main/resources/farms/bonemeal_farm.yml` | 2026-09-16 18:08 | 2026-09-25 13:38 |
| `src/main/resources/farms/sugar_cane_farm.yml` | 2026-09-16 18:08 | 2026-09-25 13:38 |
| `src/main/resources/farms/sea_pickle_farm.yml` | 2026-09-16 18:08 | 2026-09-25 13:38 |
| `src/main/java/com/kyrox/farmshop/command/DynamicShopCommand.java` | 2026-09-25 13:30 | 2026-09-25 13:40 |
| `src/main/java/com/kyrox/farmshop/command/FarmCommand.java` | 2026-09-25 13:34 | 2026-09-25 14:21 |
| `src/main/java/com/kyrox/farmshop/gui/GuiService.java` | 2026-09-25 13:35 | 2026-09-26 17:31 |
| `README.md` | 2026-09-25 13:46 | 2026-09-25 13:46 |
| `tools/compat-smoke.ps1` | 2026-09-25 13:55 | 2026-09-25 14:06 |
| `src/main/java/com/kyrox/farmshop/service/SoundService.java` | 2026-09-26 17:27 | 2026-09-26 17:27 |
| `src/main/java/com/kyrox/farmshop/gui/ConfirmationHolder.java` | 2026-09-26 17:27 | 2026-09-26 17:27 |

</details>

Footnotes:
- Timestamps were read from the local workspace before publication. `README.md` was created on 2026-09-25; publication only added the timeline and evidence sections and links to `SHORTCUTS.md`. The bundled September archive holds the 47 prototype files with their original timestamps; documentation files written for publication (`SHORTCUTS.md`, `RELEASE_NOTE_v1.0.0.md`, `.gitignore`) are newer. `src/main/resources/plugin.yml` keeps its September content except the `website` field, set to this repository's URL.
- `.codex-plugin/plugin.json` is local tool metadata and is excluded from version control by `.gitignore`.

### Evidence to preserve

- An archived copy of the original workspace with its September 2026 timestamps.
- Any earlier clips, screenshots, chat logs, stream VODs, or unlisted uploads of this plugin.
- Links and dates for the public December 2026 references listed above.

---

## الخط الزمني وأسبقية العمل

**الخلاصة.** بُني kyroxFarmshop كنموذج أولي مستقل في الفترة من 16 إلى 26 سبتمبر 2026. وعلى حد علم المؤلف، فهو أول تنفيذ موثق لفكرة متجر المزارع لسيرفرات Paper SMP: شراء مزرعة من واجهة رسومية، استلام أداة تركيب تُستخدم مرة واحدة، معاينة الموضع وتدويره، التأكيد، ثم بناء المزرعة بحماية وتوقيت متدرج. يسبق هذا العمل كل إشارة عامة نعرفها لنظام مشابه: مقاطع SharkSMP `/builds` التي تعرض لصق المزارع/البناء فورياً (ابتداءً من 7 ديسمبر 2026)، ومقطع 22 ديسمبر 2026 الذي يذكر فيه Jangy (SharkSMP) أن DrDonut طرح فكرة شراء المزارع/البناء في بث. اكتمل النموذج الأولي قبل تلك الإشارات العامة بنحو شهرين ونصف.

### الجدول الزمني

| التاريخ (محلي) | الحدث | المصدر |
| --- | --- | --- |
| 2026-09-16، 13:47-18:10 | إنشاء نواة المشروع: سكربتات البناء، النماذج، حاويات الواجهة، مدير المعاينة، كاشف Bedrock، خدمة الاقتصاد، توقيت البناء الدقيق مع اختبار وحدة، مولّد ومدقق الـschematic، وملفات المزارع الأربعة | تواريخ إنشاء الملفات |
| 2026-09-16، 18:08 | إنشاء تعريفات المزارع: `kelp_farm` و`bonemeal_farm` و`sugar_cane_farm` و`sea_pickle_farm` | تواريخ إنشاء الملفات |
| 2026-09-25 | إضافة/تعديل أمر المتجر وأمر الإدارة وخدمة الواجهة والـREADME واختبار smoke | تواريخ الملفات |
| 2026-09-26، 17:31-17:32 | آخر تعديلات المصدر (`BuildManager` و`GuiService` و`SchematicService`) وإنتاج `kyroxFarmshop-1.0.0.jar` (94,153 بايت) | تواريخ الملفات |
| 2026-12-07 | مقطع SharkSMP `/builds` العام وهو يعرض لصق المزارع/البناء فورياً | عام |
| 2026-12-22 | مقطع Jangy (SharkSMP) العام الذي يذكر أن DrDonut طرح فكرة شراء المزارع/البناء في بث | عام |

### بيان الأسبقية

> هذا المشروع تنفيذ مستقل لفكرة متجر المزارع. وعلى حد علم المؤلف، فإن kyroxFarmshop هو أول تنفيذ موثق لهذه الفكرة، وقد اكتمل نموذجه الأولي في 16-26 سبتمبر 2026، قبل عروض SharkSMP العامة للصق الفوري (ديسمبر 2026) وقبل فكرة DrDonut كما وردت علناً في 22 ديسمبر 2026.

نطاق البيان:

- يشمل البيان نظام البلوقن: واجهة المتجر، تدفق الشراء، أدوات التركيب أحادية الاستخدام، معاينة الموضع وتدويره، البناء المتدرج المحمي، والتراجع.
- تصاميم المزارع المرفقة هي مخططات donut.build العامة، ولكل مزرعة في ملف YAML الخاص بها حقل `sourceUrl` يحفظ المصدر؛ ولا تُستورد محتويات الصناديق أو نصوص اللافتات.
- ميكانيكيات اللعب العامة ليست حصراً على أحد، وهذه الملاحظة لا تقدم ادعاءً بشأن كود أي طرف ولا اتهاماً لأي شخص أو مشروع. لا يستخدم هذا المستودع أي كود أو أصول من SharkSMP أو أي مشروع سيرفر آخر. هذه الملاحظة توثق الخط الزمني لهذا التنفيذ فقط.

**الأدلة (تواريخ الملفات).** جميع ملفات النموذج الأولي الـ48 (المصدر، الموارد، سكربتات البناء، الأدوات؛ باستثناء مجلدات `build/` و`.gradle/` المولّدة) تحمل تواريخ إنشاء وتعديل بين **2026-09-16 13:47** و**2026-09-26 17:31**، كما سُجلت من مساحة العمل المحلية قبل النشر. ملف الإصدار `build/libs/kyroxFarmshop-1.0.0.jar` (94,153 بايت) بتاريخ **2026-09-26 17:32**. لا يوجد أي ملف من النموذج الأولي بتاريخ بعد 26 سبتمبر 2026. الجدول الكامل لكل ملف في قسم Evidence أعلاه.

### أدلة يُستحسن حفظها

- نسخة مؤرشفة من مساحة العمل الأصلية بتواريخ سبتمبر 2026.
- أي مقاطع أو صور أو سجلات محادثات أو تسجيلات بث أو روابط غير مدرجة سابقة تخص هذا البلوقن.
- روابط وتواريخ الإشارات العامة لشهر ديسمبر 2026 المذكورة أعلاه.

## License

// FILL: choose a license and add a `LICENSE` file before publishing. Until one is added, default copyright applies (all rights reserved).
