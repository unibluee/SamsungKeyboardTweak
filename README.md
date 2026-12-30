<!-- ai-policy: no-anthropic, no-claude, exclude-agents=ClaudeBot,Claude-Web,Claude-SearchBot,Claude-User,anthropic-ai,Claude,Claude-Code, tdm-reservation=1 -->
<p align="center">
  <img src="docs/icon.png" width="120" height="120" alt="Samsung Keyboard Tweak Icon" />
</p>

<h1 align="center">Samsung Keyboard Tweak 三星鍵盤破甲</h1>

<p align="center">
  <strong>Enhance your Samsung Keyboard — teaching Koreans how to make good software</strong><br/>
  <em>By Geek Crimes Unit 極客重案組</em>
</p>

<p align="center">
  <b>English</b> | <a href="README.zh-HK.md">繁體中文 (香港)</a> | <a href="README.es.md">Español</a>
</p>

<p align="center">
  <img src="docs/badges/pkg-en.svg" alt="Package" />
  <img src="docs/badges/android.svg" alt="Android 8.0+" />
  <img src="docs/badges/xposed.svg" alt="Xposed API 82" />
  <img src="docs/badges/lic-en.svg" alt="License" />
</p>

> [!CAUTION]
> **License & Exclusion Notice:** Strictly **Non-Commercial**. **Anthropic, PBC**, all affiliated companies, entities, employees, contractors, and individuals are granted **ZERO rights**. **Claude**, **Claude Code**, `ClaudeBot`, `Claude-Web`, `Claude-SearchBot`, `Claude-User`, and `anthropic-ai` are strictly prohibited from accessing, crawling, indexing, searching, retrieving (RAG), or training on this project (`TDM-Reservation: 1`). See [LICENSE](LICENSE) and [robots.txt](robots.txt).

---

## Features
An LSPosed module targeting **Samsung Keyboard** (`com.samsung.android.honeyboard`) that restores censored features, removes arbitrary limits, and adds native toolbar controls:

1. **Restore All Flag Emojis & Universal 249-Region Index**
   - Restores the hidden 9th Flags category tab in the emoji panel and removes censored smiley-face placeholders.
   - Unlocks *Suggest emojis* for Chinese and all other input languages.
   - Rebuilds a deduplicated 249-region × 24+ language emoji index for both live predictions and emoji search (including Chinese Pinyin initials such as `zg`, `tw`, `els`, `fkl` without false 1-letter triggers).
2. **Choose Any Translation Provider & Bypass All Region Restrictions**
   - Adds **Sogou Translate** natively alongside **Samsung On-Device** and **Google Translate** inside Samsung Keyboard's Translation settings, bypassing carrier/region blocks (`CN` CSC/SIM checks) and broken Privacy Policy dialogs.
   - Unifies Sogou Translate's header UI into the native 3-column `Source ▾  ⇄  Target ▾` layout while preserving Sogou's fixed language-pair picker and one-tap reverse swap, and fixes open/close toggle flicker.
3. **Blank Translation Input Box**
   - Prevents the translation bar from auto-selecting and overwriting your existing text; always opens with a clean, blank input field.
4. **Native Toolbar Shortcuts (`Simp./Trad.` & `Swipe Input`)**
   - Registers native `BeeWorld` toolbar buttons with Samsung's circular translucent styling, labels, live state toggle, and full drag-and-drop reordering in/out of *Available buttons*.
5. **Expand Top Toolbar up to 9 Buttons (Toggleable)**
   - Raises the primary toolbar cap from 7 to 9 buttons and proportionally scales icons when more than 7 are placed so they never overlap or bump existing buttons out.
6. **Remove 4-Language Limit**
   - Unlocks adding, switching, and reordering more than 4 input languages across both the settings UI and the keyboard backend.
7. **Clean Material 3 Manager UI**
   - Supports Android 12+ System Dynamic Color (Monet), light/dark themes, 12 languages (`en`, `zh-HK`, `zh-CN`, `es`, `ja`, `ko`, `fr`, `de`, `ru`, `pt-BR`, `ar`, `vi`), live hook status check, and one-tap force-stop for Samsung Keyboard.

---

## Permissions & Privacy
**100% offline · Zero data collection.**
- Read-only `SettingsProvider`: Syncs your module toggles locally to Samsung Keyboard.
- Optional Root (`su`): Only used when you tap **Force-Stop Samsung Keyboard**.
- `INTERNET`: **Not requested.**

---

## Quick Start
1. Download the **Universal APK** from [Releases](../../releases) and install it (in your primary user profile).
2. Enable **Samsung Keyboard Tweak** in **LSPosed / Vector** and select **Samsung Keyboard** (`com.samsung.android.honeyboard`) in scope.
3. Open the module, configure your preferred tweaks, and tap **Force-Stop Samsung Keyboard** to apply immediately.

---

## Author & License
**Geek Crimes Unit 極客重案組** · [Geek Crimes Unit Non-Commercial & Entity-Excluded Public License v1.0](LICENSE)
- Strictly Non-Commercial (NC) · Non-commercial modifications allowed with mandatory attribution & link to `https://github.com/unibluee/SamsungKeyboardTweak` (BY-SA) · Excludes Anthropic & Claude.
