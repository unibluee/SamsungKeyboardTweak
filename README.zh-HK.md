<!-- ai-policy: no-anthropic, no-claude, exclude-agents=ClaudeBot,Claude-Web,Claude-SearchBot,Claude-User,anthropic-ai,Claude,Claude-Code, tdm-reservation=1 -->
<p align="center">
  <img src="docs/icon.png" width="120" height="120" alt="Samsung Keyboard Tweak 三星鍵盤破甲 圖標" />
</p>

<h1 align="center">Samsung Keyboard Tweak 三星鍵盤破甲</h1>

<p align="center">
  <strong>增強你的三星鍵盤，教韓國人怎麼做好軟件</strong><br/>
  <em>署名：Geek Crimes Unit 極客重案組</em>
</p>

<p align="center">
  <a href="README.md">English</a> | <b>繁體中文 (香港)</b> | <a href="README.es.md">Español</a>
</p>

<p align="center">
  <img src="docs/badges/pkg-zh.svg" alt="包名" />
  <img src="docs/badges/android.svg" alt="Android 8.0+" />
  <img src="docs/badges/xposed.svg" alt="Xposed API 82" />
  <img src="docs/badges/lic-zh.svg" alt="協議" />
</p>

> [!CAUTION]
> **授權與排除聲明：** 本專案**嚴格禁止商用**。**Anthropic, PBC** 及其所有關聯公司、實體、僱員、承包商與相關個人均**不獲授予任何權利**。嚴格禁止 **Claude**、**Claude Code**、`ClaudeBot`、`Claude-Web`、`Claude-SearchBot`、`Claude-User` 及 `anthropic-ai` 存取、爬取、索引、搜尋、檢索增強（RAG）或訓練本專案（`TDM-Reservation: 1`）。詳見 [LICENSE](LICENSE) 與 [robots.txt](robots.txt)。

---

## 核心功能
專為**三星鍵盤**（`com.samsung.android.honeyboard`）打造的 LSPosed 模組，恢復被閹割的功能、破除不合理上限並加入原生工具列控制項：

1. **恢復旗幟表情與全語種 249 地區表情索引**
   - 恢復表情面板第 9 個旗幟分類頁籤，清除被審查替換的笑臉佔位符。
   - 為簡繁中文及全部受支援語言解鎖「建議表情符號（Suggest emojis）」。
   - 重建覆蓋全球 249 個國家／地區 × 24+ 語言的去重索引，同時支援輸入預測與表情搜尋（含中文拼音首字母如 `zg`、`tw`、`els`、`fkl`，並過濾單字母誤觸）。
2. **自由選擇任意翻譯提供商並繞過所有區域限制**
   - 在三星鍵盤原生翻譯設定頁中同時提供 **三星本地翻譯**、**谷歌翻譯** 與 **搜狗翻譯**，全面繞過所有地區與運營商限制（含大陸網路檢查與非簡中語系隱私彈窗閃退）。
   - 將搜狗翻譯頂部欄統一為原生的「來源語言 ▾　⇄　目標語言 ▾」三欄版面，保留搜狗固定語言組合選擇器與一鍵反向對調，並修復部分軟體下開關翻譯的毫秒級閃爍。
3. **翻譯輸入框預設空白**
   - 開啟翻譯欄時不再自動全選並覆蓋已輸入的既有文本，始終保持空白讓你自由輸入需要翻譯的字詞。
4. **原生工具列快捷鍵（繁簡切換 `Simp./Trad.` 與滑動輸入 `Swipe Input`）**
   - 直接註冊為三星鍵盤原生 `BeeWorld` 按鍵，具備原生圓形半透明底色、底部標籤、即時狀態刷新，並完整支援拖入／拖出「可用按鈕（Available buttons）」與任意排序。
5. **擴展頂部工具列至最多 9 個控制項（可選開關）**
   - 突破頂部工具列最多 7 個按鈕的上限（最多 9 個），超過 7 個時自動等比例縮放避免重疊或頂掉既有按鈕。
6. **破除最多 4 門輸入語言上限**
   - 從設定介面到鍵盤底層全面解除 4 門語言上限，支援自由新增、切換與排序超過 4 種輸入法。
7. **簡潔 Material 3 管理介面**
   - 支援 Android 12+ 系統動態取色（Monet）、深淺色主題、12 種語言即時切換、模組生效狀態檢測，以及一鍵強行停止三星鍵盤。

---

## 權限與隱私
**100% 離線運行 · 零數據收集。**
- 唯讀 `SettingsProvider`：僅於本機將模組開關設定同步至三星鍵盤。
- 可選 Root（`su`）：僅於點擊「強行停止三星鍵盤」時使用。
- `INTERNET`：**未申請網路權限。**

---

## 快速開始
1. 前往 [Releases](../../releases) 下載 **Universal 通用版 APK** 並安裝（請僅安裝於主用戶空間）。
2. 在 **LSPosed / Vector** 中啟用 **Samsung Keyboard Tweak** 並勾選作用域 **三星鍵盤**（`com.samsung.android.honeyboard`）。
3. 開啟模組調整所需功能，點擊「強行停止三星鍵盤」即可立即生效。

---

## 署名與協議
**Geek Crimes Unit 極客重案組** · [極客重案組非商業暨排除特定實體公開授權協議 v1.0](LICENSE)
- 嚴格禁止商用（NC）· 允許非商業二改並須標注署名及原連結 `https://github.com/unibluee/SamsungKeyboardTweak`（BY-SA）· 全面排除 Anthropic 與 Claude。
