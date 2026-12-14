# PLAN.md — Adhkar Android App (Flutter, Offline-First, Ad-Free)

## 1. Product Vision & Core Constraints

* **Platform:** Android-first (Google Play Store / Signed APK / F-Droid), built with **Flutter (Dart)** so UI and domain logic remain portable to iOS later without rewriting core code.
* **Monetization & Privacy:** 100% free, **zero ads**, **zero analytics or tracking SDKs**, and **100% offline-first** (no internet permission or backend required).
* **Language & Typography:** Primary Arabic UI (`TextDirection.rtl` enforced across all screens) with full Tashkeel (diacritics) support and bundled offline Arabic fonts (`Amiri`, `Noto Naskh Arabic`, `Scheherazade New`).
* **Development Approach:** Built incrementally in small vertical slices using AI coding agents, paired with manual verification of Arabic text/counts and real-device Android alarm/Doze testing.

---

## 2. Screen & UX Architecture (4 Core Screens)

### Page 1: Home / Dashboard (`الرئيسية`)

* **Top Companion & Streak Banner:**
  * Displays `currentStreak` with an animated fire effect when active, or a progressive companion mood face when days are missed.
  * Shows today's completion status badges for **أذكار الصباح (Morning)** and **أذكار المساء (Evening)** (`Pending`, `In Progress`, `Done ✓`).
* **Primary Action Cards (2 Large Cards):**
  * **أذكار الصباح (Morning Adhkar):** Displays item count, estimated reading duration, and a linear progress bar.
  * **أذكار المساء (Evening Adhkar):** Warm/cool color-coded card (e.g., amber/gold for Morning, deep indigo/teal for Evening).
* **Quick "Snooze / Remind Me Later" Chip:**
  * Directly accessible on incomplete session cards (`+15m`, `+30m`, `+1h`, or `Pick time`) without opening settings.
* **Navigation Actions:**
  * Quick icons for **Reminders (`التنبيهات`)** and **Settings (`الإعدادات`)**.

### Page 2: Adhkar Reader & Tracker (`صفحة القراءة`)

* **Progress Header:**
  * Linear progress bar + fraction (`14 / 24`), view mode toggle (Vertical Scroll vs. Single-Card Swipe), and a session reset button.
* **Dhikr Card Layout:**
  * **Arabic Text:** High-contrast, large script with full Tashkeel.
  * **Virtue & Reference (`الفضل والمصدر`):** Collapsible or muted footer text showing the Hadith source and virtue without cluttering reading.
  * **Tap-to-Count Interaction:** Tapping the counter button (or anywhere on the card, configurable) decrements remaining repetitions (`100` → `99` → ... → `0`) with a progress ring and subtle haptic vibration. Reaching `0` marks the card green and optionally auto-scrolls to the next Dhikr.
* **Hybrid Completion Tracking:**
  * Marks a Dhikr complete when its counter reaches `0`, OR when a `1x` Dhikr is scrolled past deliberately, OR via an explicit **"Mark Remaining Done"** button at the bottom for users reciting from memory.
* **Screen Wake Lock:**
  * Keeps the screen awake while actively reading so the display does not lock mid-Dhikr.
* **Completion Celebration:**
  * Triggers when a session reaches `100%`: plays a fire/spark burst animation, increments the streak, and snaps the companion mood back to happy.

### Page 3: Reminders & Snooze Manager (`التنبيهات والغفوة`)

* **Morning Reminders (`تنبيهات الصباح`):**
  * Supports **multiple scheduled times** (e.g., `06:15` primary reminder + `08:30` backup nudge).
* **Evening Reminders (`تنبيهات المساء`):**
  * Supports **multiple scheduled times** (e.g., `17:30` primary reminder + `20:00` backup nudge).
* **Smart Same-Day Auto-Cancel:**
  * Toggle to automatically cancel remaining scheduled Morning or Evening reminders *for today only* as soon as that session is completed (keeping future days intact).
* **Daytime Mini-Reminders (`أذكار متفرقة خلال اليوم`):**
  * Optional custom times or intervals during the day that display a short single Dhikr (e.g., *سُبْحَانَ اللَّهِ وَبِحَمْدِهِ*, *أَسْتَغْفِرُ اللَّهَ*) directly inside the Android notification banner.
* **Notification Action Buttons (Background Snooze):**
  * Configure quick-snooze actions directly on the Android notification drawer (`إغفاء 15د` / `Snooze 15m`, `إغفاء 30د` / `Snooze 30m`, `إغفاء ساعة` / `Snooze 1h`) so users can postpone without opening the app.

### Page 4: Settings (`الإعدادات`)

* **Typography & Reading:**
  * Arabic font selector (*Amiri*, *Noto Naskh Arabic*, *Scheherazade New*).
  * Font size slider + line height slider with a live Arabic preview box.
  * Toggle switches for showing/hiding Tashkeel and Hadith references/virtues.
* **Behavior & Feedback:**
  * Tap anywhere on card to count vs. counter-button only.
  * Auto-advance / auto-scroll on card completion.
  * Haptic vibration on tap & completion chime toggle.
  * Streak rule selector: **1 session/day** keeps the streak alive (2 sessions/day = super flame) vs. **both sessions/day** required.
* **Appearance:**
  * Light mode, Dark mode, and Pure OLED Black (for comfortable Fajr and late-night reading).
* **Android System & Permissions Health Check:**
  * Live diagnostic tiles showing the status of **Notifications (`POST_NOTIFICATIONS`)**, **Exact Alarms (`SCHEDULE_EXACT_ALARM`)**, and **Unrestricted Battery**, with one-tap deep links to Android system settings if restricted.

---

## 3. Core Domain Rules & Edge Cases

1. **03:00 AM Daily Reset Cutoff:**
   * A logical "day" rolls over at **03:00 AM** local time rather than `00:00 AM` so late-night Evening Adhkar readers do not lose their progress at midnight.
2. **Streak & 7-Day Progressive Companion Mood System:**
   * **0 days missed (Active today):** Happy/proud smile + animated flame (stronger glow when both Morning and Evening are completed).
   * **1 day missed:** Slightly worried/neutral face + small flickering ember (grace day).
   * **2–3 days missed:** Sad face + smoke wisps, no flame.
   * **4–5 days missed:** Very sad / teary face + dim gray ash.
   * **6–7+ days missed:** Crying face + cold/extinguished state (tapping offers a quick 3-Dhikr recovery mode to revive the flame immediately).
   * **Instant Recovery Rule:** Completing *any* session after missed days immediately animates the crying/sad face back into a big smile with a burst of fire.
3. **Android Background Reliability:**
   * Use `flutter_local_notifications` + `timezone` + `flutter_timezone` with exact zoned scheduling.
   * Register `RECEIVE_BOOT_COMPLETED` in `AndroidManifest.xml` so all active reminders are rescheduled automatically after a phone reboot.
   * Read `getNotificationAppLaunchDetails()` on app startup so tapping a Morning or Evening notification launches directly into the corresponding Reader screen.

---

## 4. Authentic Adhkar Sources & Data Schema

### Trusted Verification Sources

Compile and proofread all Arabic text, Tashkeel, repetition counts, and morning/evening wording variations (*أَصْبَحْنَا* vs. *أَمْسَيْنَا*) strictly from authenticated collections:

1. *Sahih al-Bukhari* & *Sahih Muslim*
2. *Sunan Abi Dawud*, *Jami' at-Tirmidhi*, *Sunan an-Nasa'i*, and *Sunan Ibn Majah*
3. *Hisn al-Muslim* (حصن المسلم) by Sa'id ibn Wahf al-Qahtani
4. *Al-Wabil as-Sayyib* (الوابل الصيب) by Ibn al-Qayyim & *Amal al-Yawm wa al-Laylah* by an-Nasa'i

### JSON Data Schema (`assets/data/adhkar.json`)

```json
[
  {
    "id": "morning_01",
    "period": "morning",
    "title": "آية الكرسي",
    "arabic": "اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ...",
    "reference": "سورة البقرة: 255",
    "source": "القرآن الكريم",
    "virtue": "من قالها حين يصبح أجير من الجن حتى يمسي.",
    "targetCount": 1,
    "sortOrder": 1
  },
  {
    "id": "both_tasbih_100",
    "period": "both",
    "title": "التسبيح والتحميد",
    "arabic": "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
    "reference": "رواه مسلم (2692)",
    "source": "صحيح مسلم",
    "virtue": "من قالها مائة مرة حين يصبح وحين يمسي لم يأت أحد بأفضل مما جاء به إلا أحد قال مثل ما قال أو زاد عليه.",
    "targetCount": 100,
    "sortOrder": 20
  }
]
```

---

## 5. Folder Architecture

```text
lib/
├── main.dart
├── models/
│   ├── dhikr_item.dart
│   ├── reminder_config.dart
│   ├── streak_state.dart
│   └── app_settings.dart
├── data/
│   ├── adhkar_repository.dart
│   └── local_storage_service.dart
├── logic/
│   ├── daily_reset_calculator.dart
│   ├── session_tracker.dart
│   └── streak_engine.dart
├── services/
│   ├── notification_service.dart
│   ├── snooze_scheduler.dart
│   └── wakelock_service.dart
├── screens/
│   ├── home_screen.dart
│   ├── reader_screen.dart
│   ├── reminders_screen.dart
│   └── settings_screen.dart
└── widgets/
    ├── dhikr_card.dart
    ├── streak_companion_banner.dart
    └── permission_status_tile.dart
```

---

## 6. Step-by-Step Build Milestones

* **Milestone 1 — Repo Rules & Verified Data (Day 1):**
  * Add `AGENTS.md` and `PLAN.md` to the repo.
  * Configure `pubspec.yaml` with bundled Arabic fonts and core packages (`flutter_local_notifications`, `timezone`, `flutter_timezone`, `shared_preferences`, `wakelock_plus`).
  * Populate and proofread `assets/data/adhkar.json`.
* **Milestone 2 — Home & Reader Vertical Slice (Days 2–3):**
  * Implement JSON loading, `03:00 AM` daily reset logic, Home cards, Reader screen with tap-to-decrement counters, haptic feedback, hybrid scroll/manual completion, and screen wake lock.
* **Milestone 3 — Streak Fire & 7-Day Companion State (Day 4):**
  * Build the streak & missed-day state machine and animated companion banner (fire glow, grace ember, progressive sad-to-crying states, and instant recovery burst).
* **Milestone 4 — Multi-Reminders, Snooze & Deep Links (Days 5–6):**
  * Implement multi-slot Morning/Evening reminders, daytime mini-Dhikr notifications, `15m/30m/1h` notification snooze actions, same-day completion auto-cancel, reboot rescheduling, and notification tap routing.
* **Milestone 5 — Real-Device Testing & Release Packaging (Day 7):**
  * Verify exact alarms on a physical Android phone across Doze mode and device reboots, test the Permissions Health Check screen, and build a signed `.aab` / `.apk` for Google Play / GitHub / F-Droid release.