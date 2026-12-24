# kyroxFarmshop v1.0.0

First public release. Runs on Paper 1.21.x (Java 21) and Paper 26.1+ (Java 25).

## Highlights
- Configurable farm shop GUI with purchase confirmation and per-farm cards
- Ghost preview with rotation, placement validation, and Geyser/Floodgate particle fallback
- Single-use deployment tools with ledger-backed ownership
- Paced, rollback-safe construction with chunk tickets, push-out, and progress display
- Optional Vault economy; optional WorldGuard, GriefPrevention, Towny, Lands, and WorldEdit integrations
- Four bundled Sponge v2 farms: kelp, bonemeal, sea pickle, sugar cane

## Prior work / أسبقية العمل

The initial prototype of kyroxFarmshop was built as an independent project on September 16-26, 2026. To the best of the author's knowledge, it is the first documented implementation of the farm-shop concept for Paper SMP servers, predating the public SharkSMP `/builds` instant farm-paste Shorts (December 7, 2026) and the December 22, 2026 Short describing DrDonut's stream idea for farm/build buying. All 48 prototype files carry timestamps from September 16-26, 2026, and the release jar is timestamped September 26, 2026; the full per-file table is in the README under "Timeline and Prior Work". No third-party code or assets are used; bundled farm designs are public donut.build schematics, credited in each farm YAML.

بُني النموذج الأولي لـkyroxFarmshop كمشروع مستقل في 16-26 سبتمبر 2026. وعلى حد علم المؤلف، فهو أول تنفيذ موثق لفكرة متجر المزارع لسيرفرات Paper SMP، ويسبق مقاطع SharkSMP `/builds` العامة للصق الفوري (7 ديسمبر 2026)، ومقطع 22 ديسمبر 2026 الذي يذكر فكرة DrDonut عن شراء المزارع/البناء في بث. جميع ملفات النموذج الأولي الـ48 تحمل تواريخ 16-26 سبتمبر 2026، وملف الإصدار بتاريخ 26 سبتمبر 2026؛ والجدول الكامل لكل ملف في README تحت "Timeline and Prior Work". لا يُستخدم أي كود أو أصول من طرف ثالث؛ تصاميم المزارع المرفقة مخططات donut.build العامة وموثقة في ملف YAML لكل مزرعة.

## Install
Drop `kyroxFarmshop-1.0.0.jar` into `plugins/` on Paper 1.21.x (Java 21) or Paper 26.1+ (Java 25). See the README for commands, permissions, and configuration.
