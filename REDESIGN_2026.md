# ROKHOU CINEMA (ALIN8K) — « Perle du Nil » (2026-12)

## الهوية البصرية
- **المفهوم:** لؤلؤة النيل في ليلة قمرية — حبر نيلي `#06131A`/`#0B2A30`، نيلي `#14616A`، تركوازي `#2FB3A8`/`#5FE3D4`، نعناعي `#8FE3C8`، لؤلؤي `#F2EBDD`/`#FCF8F0`، مرجاني `#F2705B`/`#FF9D86`، رملي `#F4C7A1`.
- **الشعار الأصلي «Lotus-Pearl 8K»:** زهرة لوتس بثماني بتلات خارجية (مرجاني/نيلي) وثماني بتلات لؤلؤية داخلية، قلب لؤلؤة متدرّج بإطار ذهبي، مع شارة «8K» ومياه النيل المتموّجة وقصب البردي في الخلفية. أصول: `design/alin8k/{logo.svg,logo-round.svg,logo-foreground.svg,logo.png,logo.webp,splash.svg,splash.webp,banner.svg,banner.webp,preview.png}`.
- **أصول التطبيق الجديدة (WebP/PNG):**
  - `res/drawable-nodpi/ic_launcher_foreground.png` (1024×1024، شفاف) — يستبدل `drawable/ic_launcher_foreground.xml`.
  - `res/drawable-nodpi/nile_splash.webp` (1080×1920) — قمر لؤلؤي فوق النيل مع ظل لوتس عملاق، أهرامات، معابد، مياه متموّجة وقصب.
  - `res/drawable-nodpi/nile_backdrop.webp` (1600×900) — لوحة خلفية ليلية.
  - `res/drawable-nodpi/tv_banner.png` (1280×720) — بانر Android TV يستبدل `drawable/tv_banner.xml` بنفس الاسم؛ يتضمّن الشعار + «ROKHOU — PERLE DU NIL · 8K STREAMING» + «لؤلؤة النيل • سينما فاخرة».
  - 4 مشاهد محيطة `nile_scene_01…04.webp` (1376×768): النيل، السينما، اللوتس، المكتبة.
- **أيقونات النظام:** `mipmap-mdpi → xxxhdpi` (legacy + round) جديدة، `mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml` بخلفية `#0B2A30` + مقدمة PNG، إزالة `mipmap-anydpi/ic_launcher.xml` القديم، `values/colors.xml` (`alin8k_launcher_background=#0B2A30`)، `values/styles.xml` (`colorAccent=#2FB3A8`، أشرطة `#06131A`).

## ما تم تغييره
- `SplashActivity.kt`: شاشة انطلاق جديدة (خلفية `nile_splash` مع طبقة تعتيم متدرّجة، شعار `ic_launcher_foreground` داخل حركة دوران/نبض، «ROKHOU» لؤلؤي، «PERLE DU NIL» تركوازي، «CINEMA • 8K STREAMING»، «لؤلؤة النيل • سينما فاخرة») مع الإبقاء الكامل على `installStartupCrashDiagnostics`، `saveStartupError`، `showPreviousCrash`، `showStartupError`، مهلة 7000ms، وبديل احتياطي عند فشل العرض.
- `MainActivity.kt`:
  - الثوابت الأساسية: `Background=#06131A`، `Panel=#0B2A30`، `Blue=#5FE3D4`، `Purple=#FF9D86`، `Pink=#F2705B`، `Muted=#9FB8BC`.
  - `ROKHOUSplash`: شاشة انطلاق Compose جديدة بخلفية `nile_splash`، هالة دائرية للشعار، «ROKHOU» لؤلؤي بخطوط تركوازية، «PERLE DU NIL»، «CINEMA • 8K STREAMING» و«لؤلؤة النيل • سينما فاخرة» بنفس حركات الظهور/الدوران/البريق.
  - إعادة تعريف الألوان الستة للثيمات (`GOLDEN CINEMA`, `OCEAN BLUE`, `ROYAL PURPLE`, `EMERALD`, `RUBY RED`, `PLATINUM`) ضمن عائلة Perle du Nil مع إبقاء أسمائها ومفاتيحها المحفوظة، وإعادة تلوين `sectionAccent` لكل قسم (تركوازي/نعناعي/مرجاني/رملي/لؤلؤي).
  - إعادة تعيين ~380 قيمة لونية حرفية في `MainActivity.kt` + 19 في `PlaybackActivity.kt` + 14 في `SportsRepository.kt` من الذهبي/الكحلي/الأرجواني القديم إلى عائلة Perle du Nil مع الحفاظ على ألوان منصات البث الرسمية (`platformAccent`/`platformLogoUrl`) دون تغيير.
- `AndroidManifest.xml`: `android:roundIcon="@mipmap/ic_launcher_round"` والإبقاء على `android:banner="@drawable/tv_banner"`، `LAUNCHER`+`LEANBACK_LAUNCHER`+`HOME`، والحزمة `com.alin8k.tv` والتسمية «ROKHOU CINEMA».
- `.github/workflows/android-apk.yml`: إضافة الفرع `redesign/premium-2026-12` إلى قائمة `push.branches` وشرط مهمة `build` (لاختبار البناء الموقّع والاختبارات قبل الدمج)، مع تقييد خطوة نشر الإصدار (`softprops/action-gh-release`) على `main` فقط حتى لا يُنشر إصدار تجريبي من الفرع.

## الوظائف المحفوظة
- لا تغيير في منطق IPTV/الاشتراكات/التحديث الذاتي/التشخيص/البحث/catalog، ولا في `PlaybackActivity` سوى الألوان، ولا في مفاتيح التخزين أو `CatalogSearchTest` أو `applicationId` أو التوقيع.

## التحقق
- فحص محلي لتوازن الأقواس في `MainActivity.kt` و`SplashActivity.kt` و`PlaybackActivity.kt` و`SportsRepository.kt` + مراجعة لوحة الهوية `design/alin8k/preview.png`.
- **بناء Android (lintRelease + unit tests + APK موقّع):** عبر GitHub Actions `.github/workflows/android-apk.yml` على `redesign/premium-2026-12` ثم `main`؛ النتيجة النهائية في التقرير الموحّد.
- **جهاز/تلفاز حقيقي:** لم يُختبر بصرياً على جهاز فعلي بعد؛ لوحة الهوية في `redesign-2026/screenshots/ALIN8K/` (لا تتوفر لقطة شاشة أصلية قبل التعديل محلياً دون محاكي).
