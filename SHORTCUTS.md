# Shortcuts / اختصارات سريعة

Copy-paste reference for building, publishing, and running kyroxFarmshop.

## Build

| Task | Command |
| --- | --- |
| Full build (tests + schematics check + release jar) | `gradle build` |
| Unit tests only | `gradle test` |
| Regenerate bundled `.schem` files | `gradle generateSchematics` |
| Overwrite existing `.schem` files | `gradle generateSchematics -PforceSchematics` |
| Verify schematics | `gradle verifySchematics` |
| Clean build output | `gradle clean` |

Release jar output: `build/libs/kyroxFarmshop-1.0.0.jar`.

## Git

Repo: `https://github.com/rx7q/kyroxfarmshop`

| Task | Command |
| --- | --- |
| Stage everything | `git add -A` |
| See what will be committed | `git status --short` |
| Commit | `git commit -m "message"` |
| Push `main` | `git push -u origin main` |
| Push later updates | `git push` |
| Tags | `git tag -a v1.0.0 -m "kyroxFarmshop 1.0.0"` then `git push origin v1.0.0` |
| List tags | `git tag -n` |
| Recent commits | `git log --oneline -10` |
| Undo last commit, keep changes | `git reset --soft HEAD~1` |
| Discard unstaged edits in one file | `git checkout -- path/to/file` |

Publish a release after pushing a tag: GitHub -> Releases -> Draft a new release -> pick tag `v1.0.0` -> paste `RELEASE_NOTE_v1.0.0.md` -> attach `build/libs/kyroxFarmshop-1.0.0.jar`.

## In-game commands

| Command | What it does |
| --- | --- |
| `/shopfarms` | Open the farm shop (name from `commands.shop.name`) |
| `/farmadmin help` | Live admin command list |
| `/farmadmin setcommand <name>` | Rename the shop command immediately |
| `/farmadmin setpermission <node>` | Change the shop permission node |
| `/farmadmin setpermissiondefault <TRUE\|FALSE\|OP\|NOT_OP>` | Change default access |
| `/farmadmin grant <player>` / `revoke <player>` | Manage the persistent UUID allowlist |
| `/farmadmin settime <farm> <seconds>` | Change construction duration |
| `/farmadmin setspeed <farm> <blocksPerTick>` | Change per-farm catch-up speed |
| `/farmadmin seticon <farm>` | Set icon from the item in your hand |
| `/farmadmin setname <farm> <name>` | Rename a farm card |
| `/farmadmin setdescription <farm> <text>` | Change a farm description |
| `/farmadmin setoutput <farm> <text>` | Change the output line |
| `/farmadmin setrequirements <farm> <text>` | Change the requirements line |
| `/farmadmin setprice <farm> <amount>` | Change the price |
| `/farmadmin setslot <farm> <slot>` | Change the shop slot |
| `/farmadmin setschematic <farm> <file>` | Change the schematic file |
| `/farmadmin setdimensions <farm> <width> <length> <height>` | Change template dimensions |
| `/farmadmin enable <farm>` / `disable <farm>` | Toggle shop visibility |
| `/farmadmin guititle <title>` / `guirows <rows>` / `guifiller <material>` / `guiaccent <material>` | Quick GUI edits |
| `/farmgive <player> <farmId>` | Give a single-use deployment tool |
| `/farmcancel [player]` | Cancel and safely roll back a build or preview |
| `/farmlist` | List configured farms |
| `/farmreload` | Reload farm definitions and configuration |
| `/farmdebug` | Show plugin diagnostics |

## Permissions

| Node | Default | Grants |
| --- | --- | --- |
| `farmdeployer.shop` | true | Open the shop |
| `farmdeployer.use` | true | Use farm deployment tools |
| `farmdeployer.admin` | op | Admin commands (inherits shop, use, reload, give, bypass) |
| `farmdeployer.reload` | op | `/farmreload` |
| `farmdeployer.give` | op | `/farmgive` |
| `farmdeployer.bypass` | op | Bypass protection checks |

## Config keys worth knowing

| Key | Meaning |
| --- | --- |
| `commands.shop.name` | Shop command without leading slash (default `shopfarms`) |
| `build-time-seconds` | Default construction duration |
| `preview-mode` | Preview style (default `GHOST`) |
| `economy.enabled` | `false` = all farms free; `true` = charge through Vault |
| `economy.currency-display` | Display-only currency label |
| `performance.default-blocks-per-tick` | Default placement speed |
| `performance.hard-max-blocks-per-tick` | Absolute speed ceiling |
| `performance.max-millis-per-tick` | Main-thread time budget |
| `limits.max-active-builds` | Rollback snapshot cap (global) |
| `limits.max-active-build-blocks` | Rollback block cap (global) |
| `enabled-farms` | Farms shown in the shop |
| `preview.fallback-for-geyser` | Particle preview for Bedrock players |

## Install on a server

1. Put `kyroxFarmshop-1.0.0.jar` in `plugins/`.
2. Start Paper once: `plugins/kyroxFarmshop/config.yml`, `messages.yml`, and `farms/` are generated.
3. Optional paid mode: install Vault + economy provider, then set `economy.enabled: true` and `/farmreload`.
