# EPUB プレビュー機能 実装計画

作成日: 2026-08-08 / 改訂: 2026-08-08 (要件追加) / 対象バージョン: v1.5.0-jdk21 (予定)

## 背景・目的

narou.rs / narou.rb や本アプリで生成した EPUB が「実際どう見えるか」を確認するために、
毎回 Kindle 実機へ転送するのは往復コストが大きい。生成直後にその場でレイアウトを
確認できる手段を用意する。

確認したい主な観点:

- 縦書きの行折り位置
- ルビ (`<ruby>`) の衝突・はみ出し
- 挿絵の収まり
- 濁点合成フォント (`dakutenType=2`, `gaiji/dakuten/` の TTF 222 本) の見え方

## 要件一覧

| ID | 要件 | 出所 |
|---|---|---|
| R0 | 生成 EPUB をその場でプレビュー。GUI に入り口、CLI からも起動 | 初回要望 |
| R1 | 近代的なフォントを選択できる | 追加要望 |
| R2 | 章 / セクションへのジャンプ | 追加要望 |
| R3 | 特定フォルダから EPUB をインデックス生成し、一覧から選択 (本棚) | 追加要望 |
| R4 | ダークモード | 追加要望 |
| R5 | Kindle / Kobo / iPhone のレイアウト枠でのチェック | 初回要望 |
| R6 | 縦書き / 横書きなど CSS・メタ情報を確認できる (インスペクタ) | 追加要望 |

---

## レンダリング方式の決定

**採用: EPUB を一時展開し、JDK 内蔵 `com.sun.net.httpserver.HttpServer` で
127.0.0.1 限定配信 → OS 既定ブラウザ (`java.awt.Desktop.browse()`) で開く。**

### 比較検討

| 方式 | 縦書き `vertical-rl` | ルビ | 埋め込み `@font-face` | 依存増 | 判定 |
|---|---|---|---|---|---|
| **HTTP + 既定ブラウザ** | 確実に◎ (Blink / WebKit) | ◎ | ◎ | **ゼロ** | **採用** |
| JavaFX WebView | 不確実 (古い WebKit fork、実機検証が必要) | 不確実 | 要検証 | openjfx を OS 別に数十MB | 却下 |
| Swing `JEditorPane` | 不可 (HTML 3.2 相当) | 不可 | 不可 | ゼロ | 却下 |
| JCEF (埋め込み Chromium) | ◎ | ◎ | ◎ | 100MB 超を OS 別に | 却下 |
| 外部ビューアー呼び出し (calibre 等) | ビューアー依存 | 同左 | 同左 | ゼロ | 補助手段としてのみ検討 |

### 採用根拠 (調査で裏取り済み)

- `template/OPS/css/vertical_text.vm:12-14` は **標準の `writing-mode: vertical-rl`**
  を `-webkit-` / `-epub-` prefix と併せて出力している。モダンブラウザでそのまま
  縦書きレンダリングされる。
- `module-info.java` は存在せず classpath 運用のため、`com.sun.net.httpserver`
  (jdk.httpserver) が **追加依存ゼロ**で利用できる。fat JAR のサイズは増えない。
- `java.awt.Desktop` は Swing 利用のため既に `java.desktop` に依存済みで、
  Windows / macOS / Linux の 3 OS で動作する。

### `file://` 直開きを採らない理由

`application/xhtml+xml` の扱いと `@font-face` の読み込みが
ブラウザ・OS ごとに不安定なため。HTTP 配信であることが本質。

---

## 調査で判明した重要事実 (設計に直結)

### F1. 生成 EPUB の本文フォント指定は環境依存で、実機とは一致しない

`template/OPS/css/vertical_font.css:5` は

```css
font-family: "@ＭＳ 明朝", "@MS Mincho", "ヒラギノ明朝 ProN W3", "HiraMinProN-W3", serif, sans-serif;
```

を指定している。先頭の `@` プレフィックスは **Windows の縦書き用回転フォント**を
指す旧来の EPUB リーダー向けの命名規約。

**実測 (2026-08-08 / Windows 11 + Chrome、本ビューアーの文字幅比較による推定)**:

| ファミリ | 判定 |
|---|---|
| `@ＭＳ 明朝` | 解決される |
| `@MS Mincho` | 解決される |
| `ヒラギノ明朝 ProN W3` | 解決されない |
| `HiraMinProN-W3` | 解決されない |

macOS 専用フォントが正しく「解決されない」と出ているため判定手法自体は機能しており、
**Windows の Chrome は `@` 付きファミリ名を解決している**と考えられる。
当初「ブラウザには存在しないファミリ名として無視される」と想定していたが、
これは実測と合わないため撤回する。

> 要検証 (未確認のまま断定しないこと):
> - 解決先が `ＭＳ 明朝` と同一の字形か、`@` の 90 度回転が適用されるか
> - macOS / Linux のブラウザでどう解決されるか (該当フォントが無いため挙動が変わるはず)

**確実に言えること**: 表示されるフォントは閲覧環境にインストールされたフォント次第で、
Kindle / Kobo / Apple Books の実機既定フォントとは**一致しない**。
したがって **R1 のフォント選択機能は "おまけ" ではなく、
プレビューで見た目を実機に近づけるための中核機能**である。
一方、UI で「ブラウザでは無視される」と断定してはならない。
空の選択肢は「EPUB の指定のまま」と表記する。

同ファイルは `!important` 付きの `font-family` も持つ (`:10`, `:38`, `:57`, `:75`)。
上書き用に注入する CSS は `!important` と十分な specificity を確保する必要がある。

### F2. 目次の階層情報は toc.ncx にしかない

（2026-11-01 追記: 計画時点の話。今は nav.xhtml も入れ子にできる。解決の順は `TocParser` のコメントを見る）

- `template/OPS/toc.ncx.vm` は `navPoint` を `chapter.NavClose` で閉じる構造を持ち、
  **入れ子 (階層) の目次を出力できる**。
- `template/OPS/xhtml/xhtml_nav.vm` の toc nav は `<ol>` 直下に `li.chapter` を
  並べる **フラット構造**。

**帰結**: 目次パースは **toc.ncx 優先 → nav.xhtml フォールバック → spine のみ** の順とする。
(Fable の初期案は nav 優先だったが、本プロジェクトの出力では逆が正しい)

### F3. 目次リンクはフラグメント付き

`xhtml_nav.vm` / `toc.ncx.vm` はいずれも
`<a href="${chapter.SectionId}.xhtml#${chapter.ChapterId}">` の形でフラグメントを出力する。
**R2 のセクションジャンプは `#id` 対応が必須**。単なる spine 単位のページ送りでは要件を満たさない。

### F4. landmarks nav と kindle モードの nav

- `xhtml_nav.vm` は `epub:type="landmarks"` の nav も出力する (`hidden` / `display:none`)。
  目次抽出時に拾ってはならない。
- kindle モードでは toc nav が `<nav id="toc">` となり **`epub:type="toc"` が付かない**。
  抽出条件は `epub:type="toc"` **または** `id="toc"` とする。

### F5. dakuten 合成フォントとフォント上書きの相互作用

`dakutenType=2` では `.dakuten*` クラスに `@font-face` の合成 TTF が当たる。
本文フォントを上書きしても `@font-face` 側が勝つため**壊れはしない**が、
合成グリフの字形は生成元フォント固定なので、本文を別フォントにすると
**その文字だけ字形が浮く**。UI の注記対象とする。

---

## 「実機再現」は謳わない

Kindle は KFX 独自エンジン (しかも `presets/kindle_pw.ini` は `Ext=.mobi` で、
実機に渡るのは EPUB ですらない)、Kobo も独自エンジン、iPhone は Apple Books = WebKit。
**実機の描画を完全再現することは原理的に不可能。**

したがって:

- 機能名は「デバイスプレビュー」ではなく **「レイアウトプレビュー (画面サイズ近似)」**
- UI に「画面サイズ・フォントの近似表示です。実機の描画とは異なります」と明記する
- 実機とのページ番号一致は謳わない
- F1 を踏まえ、フォントについても「実機の既定フォントとは異なる」と明記する

再現できるのは行折り・ルビ衝突・挿絵の収まり・濁点フォントの傾向確認であり、
「実機転送の往復を減らす」という本来の目的はこれで満たせる。

---

## 個別要件の設計

### R1. フォント選択

**供給源: OS にインストール済みのフォントを Java 側で列挙する。**
`java.awt.GraphicsEnvironment.getAvailableFontFamilyNames(Locale.JAPANESE)` で
実在するファミリ名を取得し、ビューアーへ JSON で渡す。

- ブラウザ側の `queryLocalFonts()` は Chrome 限定かつ権限ダイアログが必要なため採らない。
- **Web フォントの同梱は行わない** (Noto Serif JP はサブセットなしで 5〜10MB あり、
  fat JAR を太らせない方針と衝突する)。

UI は「推奨リスト (実在するものだけ表示)」+「インストール済み全ファミリ」の 2 段構成。
推奨リスト (縦書きメトリクス対応を確認できたもの / できないものは要検証と明記):

| 分類 | 候補 | 備考 |
|---|---|---|
| 明朝 | 游明朝 (Yu Mincho) / BIZ UDP明朝 / ヒラギノ明朝 ProN / Noto Serif JP / 源ノ明朝 | Windows 11 標準は游明朝・BIZ UD |
| ゴシック | 游ゴシック / BIZ UDPゴシック / ヒラギノ角ゴ ProN / Noto Sans JP / Meiryo | |
| 教科書体・その他 | UD デジタル教科書体 / Klee One / Zen Old Mincho | インストールされていれば表示 |

**既定値は UD デジタル教科書体**（`FontCatalog.DEFAULT_BODY_PREFERENCE` の先頭）。
縦書きの日本語を読むのに素直な字形で、Windows 10 以降に標準搭載されている。
無い環境では 游明朝 → BIZ UDP明朝 → ヒラギノ明朝 ProN → Noto Serif JP の順に落ち、
どれも無ければ「EPUB の指定のまま」になる。

設定値の `fontFamily` は 3 状態を区別する:

| 値 | 意味 |
|---|---|
| `null` | 未設定。サーバが薦める既定 (`defaultBody`) を適用する |
| `""` | ユーザーが「EPUB の指定のまま」を明示的に選んだ。上書きしない |
| フォント名 | ユーザーが選んだフォント |

併せて調整できるもの: フォントサイズ倍率、行間 (`line-height`)、**本文の上下 / 左右余白**。
いずれも iframe 内へ注入する `<style>` で実現する。

余白について: 生成 EPUB は `html { margin: 0; padding: 0 }` 相当で出力されるため、
ブラウザで開くと本文が画面端まで詰まって読みづらい。
`html { box-sizing: border-box; padding: <上下>em <左右>em }` を注入して調整する。
縦書きでは上下余白が行長を、左右余白が読み始め / 読み終わりの余白を決める。
既定値は上下 1.5em / 左右 1.5em。

> 要検証: 各フォントの縦書き用字形置換 (GSUB `vert` / `vrt2`) がブラウザで
> 正しく効くか。特に括弧・長音記号の回転。実装後に実物で確認する。

### R2. 章 / セクションジャンプ

- **目次サイドパネル**をビューアーに持つ (開閉可、既定は開)。
- 階層目次を toc.ncx から構築 (F2)。フォールバックは nav.xhtml → spine。
- 各項目は `{spine index, fragment}` を持ち、クリックで
  該当 XHTML をロード → `#id` 要素へ `scrollIntoView()` (F3)。
- 縦書きでも `scrollIntoView()` は機能するが、`block`/`inline` の対応が
  writing-mode により入れ替わる点に注意する。
- キーボード: 章送り (`[` / `]`)、ページ送り (後述)、目次トグル (`t`)。

### ページ送りの操作 (マウス / キーボード)

読み進む向きは書字方向で変わるため、`readingAxis()` の符号から判断する
(縦書き `vertical-rl` は左が「次へ」、横書きと `vertical-lr` は逆)。

| 操作 | 内容 |
|---|---|
| 本文の**左右端 30% をクリック** | ページ送り。中央 40% はリンク操作と文字選択のために空ける |
| **ホイール** | ページ送り。1 ノッチで飛びすぎないよう 180ms 間引く。Ctrl+ホイールはブラウザのズームなので触らない |
| 左右端の**オーバーレイボタン** | ホバーで現れる。操作の存在に気づけるようにするため |
| ← / → / Space / PageUp / PageDown | 同上 |
| `[` / `]` | セクション送り |

クリックでページ送りする際は、`<a>` を踏んだ場合と文字選択中は何もしない。

### R3. 本棚 (フォルダインデックス)

指定フォルダ配下を再帰スキャンし `.epub` / `.kepub.epub` を収集、
書誌メタデータと表紙サムネイル付きの一覧を出す。

- メタデータは各 EPUB の OPF から `dc:title` / `dc:creator` / 更新日時を取得。
  **全体を展開せず ZIP のエントリを直接読む** (`java.util.zip.ZipFile`)。
  解釈が展開経路とずれないよう、OPF の読み取りは `OpfParser.parse(Document, String)` を共用する
  (`XmlUtils.parse(byte[], String)` と併せて Phase 2 で追加した入口)。
- 表紙は OPF の `properties="cover-image"` (EPUB3) または
  `<meta name="cover" content="...">` (EPUB2) から特定し、
  縮小した PNG/JPEG をメモリ or キャッシュに保持。
  - EPUB2 の `meta[name=cover]` が**表紙ページ (XHTML) を指している** EPUB が実在するため、
    media-type が `image/` であることを確かめる
  - どちらの宣言も無い EPUB 向けに「id か href に `cover` を含む画像」の推測を最後に置く。
    外しても「表紙なし」になるだけなので許容する
  - **manifest にあっても ZIP に実在しない**表紙があるため、スキャン時に存在を確認して落とす
    (持たせたままだとサムネイル要求のたびに 404 になる)
- **インデックスキャッシュ**: `path / size / mtime / title / creator / coverEntry / source` を保存し、
  `size` + `mtime` 一致で再パースを省く。`source` は `dc:source`（Web から取った本の掲載元の URL。http・https だけ）で、
  2026-10-09 に足した（世代 2。世代 1 のファイルは読み捨てて 1 回だけ走査し直す）。

  > **形式は JSON ではなく行指向のテキスト** (`~/.aozoraepub3/preview-library.tsv`) に変更した。
  > このプロジェクトには **JSON パーサが無い**。`Json` は「追加依存ゼロ」方針のもとで書かれた
  > **出力専用**のヘルパで、読む側を持っていない。読み書き両方が要るキャッシュのために
  > JSON ライブラリを足すのは方針と衝突し、自前パーサを書けば「壊れた入力の誤解釈」を
  > 新たに抱える。キャッシュは再生成できるので、曖昧さの無い形式を優先した。
  > 1 行 1 冊のタブ区切りで、値に含まれうるタブ・改行・バックスラッシュのみエスケープし、
  > null は `\0` で表して空文字と区別する。列数が合わない行は 1 行だけ捨て、
  > 先頭行の世代が違うファイルは丸ごと読み捨てる。
- **上限** (全 6 種)

  | 定数 | 値 | 対象 | 超過時 |
  |---|---|---|---|
  | `LibraryScanner.DEFAULT_MAX_DEPTH` | 8 | 走査の深さ | 静かに打ち切り |
  | `LibraryScanner.MAX_BOOKS` | 2000 | 一覧に載せる冊数 | `warn` |
  | `MAX_BOOKS * CANDIDATE_MULTIPLIER` | 20000 | 走査中に覚える候補パス | `warn` |
  | `LibraryScanner.MAX_FIELD_CHARS` | 512 | 書名・著者の保持長 | 切り捨て |
  | `LibraryIndexCache.MAX_ENTRIES` | 5000 | キャッシュ件数 | 古い方から破棄 |
  | `LibraryIndexCache.MAX_FILE_BYTES` | 8MB | キャッシュファイル | 読: 丸ごと破棄 / 書: 古い方から破棄 |

  - **冊数の上限は「候補」ではなく「読めた本」で数える。** 候補で数えると、
    壊れた `.epub` が先に並んでいるだけで後ろの正常な本が丸ごと落ちる
  - キャッシュの上限は**メモリ上のマップからも溢れさせる**。書き出す分だけ切り詰めると、
    GUI を起動したまま本棚を渡り歩いたときにマップが際限なく育つ
  - **件数とファイルサイズの両方を書き込み時に効かせる。** 件数だけだと
    `MAX_ENTRIES` × `MAX_FIELD_CHARS` × 3 フィールドで 8MB を超え、
    **書いた直後の自分のファイルを次回 `load` で読み捨てる**
  - **書名・著者は切り捨てるが、表紙パスは切り捨てない。** 途中で切ると
    実在するパスが実在しないパスに化ける。長すぎるものは「表紙なし」にする
  - キャッシュから復元した値は**スキャン経路と同じ制約を通し直す**
    (`truncate` / `sanitizeCoverEntry`)。キャッシュはホーム配下の平文で手で書き換えられ、
    通さないと 512 文字上限も「表紙はルート相対で `..` を含まない」性質も
    キャッシュ経由だけすり抜ける
- **スレッド安全性**: `PreviewServer` は 4 スレッドのプールで動くため、
  `LibraryIndexCache` のメソッドはすべて `synchronized`。
- `LibraryScanner.scan()` は**キャッシュを読むだけで更新しない**。
  呼び出し側が結果を `LibraryIndexCache.update()` に渡すこと
  (忘れると以後も毎回全冊を再パースし続ける)。
- **シンボリックリンク**: ディレクトリのリンクは辿らない (ループと本棚の外への脱出を避ける)。
  一方、**ファイルへのリンクは受け入れる**。リンクを辿らない走査では
  ファイルへのリンクが属性上「通常ファイル」にならず、
  Linux / macOS でリンクを張って本を集める運用だと本が消えるため。
  なお Windows の junction は JDK 上シンボリックリンク扱いにならないので、
  歯止めは深さ上限だけになる。
- 壊れた EPUB・EPUB でない `.epub` が 1 つあっても**その 1 冊を飛ばして走査を続ける**。
  権限不足で読めないディレクトリも同様。
  - `SimpleFileVisitor.postVisitDirectory` の**既定実装は、ディレクトリの列挙が
    I/O エラーで中断した場合その例外を再スローする**。オーバーライドして握り潰さないと、
    ネットワークドライブや走査中に消えたフォルダで本棚全体が落ちる
- 一覧からの選択時に **初めてその EPUB を展開する (遅延展開)**。
  全冊を先に展開しない。
- 既定のスキャン対象は **GUI の出力先フォルダ**。

> **この一般化は Phase 1 で実装済み。** URL は `/p/{token}/book/{bookId}/...` で、
> `PreviewSession` が `bookId` の採番・遅延展開・同一パスの重複排除まで持っている。
> Phase 2 は `LibraryScanner` / `LibraryIndexCache` と本棚 UI を載せるだけでよい。

### R4. ダークモード

3 状態トグル: **システム追従 / ライト / ダーク**。設定は `localStorage` に保持。

- ビューアーシェル (ヘッダ・目次パネル) は CSS カスタムプロパティで切り替え。
- **本文 (iframe 内)** はダーク用 CSS を注入して上書きする:
  `html, body { background: #1a1a1a !important; color: #d8d4cc !important; }`
  ルビ・傍点・見出しの色指定も併せて上書きする。
- `filter: invert(1)` 方式は挿絵まで反転するため**採らない**
  (挿絵の見え方確認というプレビュー本来の目的を損なう)。
- 挿絵は反転しないため、白背景の挿絵はダーク時に浮く。これは実機でも同様であり
  仕様とする (注記する)。
- Phase 2 以降でセピアを追加検討。

### R5. デバイスレイアウト枠

- iframe を実寸 px の枠に固定して表示。枠外は台紙色。
- プロファイルは変換設定と混ざらないよう **`preview/devices/*.ini` を新設**する。
  `presets/*.ini` は変換パラメータであり、画面 px 以外の情報 (物理 DPI・既定フォント・
  グレースケール有無) を持たず、また **iPhone 相当のプリセットが存在しない**ため。
  初期値としては `presets/kindle_pw.ini` の `DispW=629 / DispH=984` 等を流用する。
- E-ink グレースケールは `filter: grayscale(1)` で表現 (階調数や残像は再現しない)。

#### 仮想ページとページ送り (R5 に含める / Phase 1 では実装しない)

「1 画面 = 1 ページ」として通しページ番号を出し、ページ単位で送る機能。
**デバイス枠と同時に実装する**。理由:

- ページ送りはビューポート幅が固定されて初めて意味を持つ。
  可変幅のままページ番号を出しても、ウィンドウを変えるたびに総ページ数が変わる。
- 縦書きでは行が横に積まれ、1 行の送り幅 = `line-height` (px)。
  ビューポート幅がその整数倍でないと、**ページ境界で行が縦半分に切れる**。
  デバイス枠があれば iframe の幅を
  `floor(枠幅 / 行送り) * 行送り` に丸めて枠内で中央寄せできるため、
  この問題が構造的に解消する。可変幅のままでは解けない。

実装内容 (Phase 3):
- 行送り (`line-height` の px 値) を実測し、iframe 幅をその整数倍に丸める
- `pageCount = ceil(scrollWidth / clientWidth)`、位置 = `page * clientWidth`
- vertical-rl の `scrollLeft` は符号が処理系依存なため、
  一度だけ実測して符号を決める (仕様の想定を決め打ちしない)
- ページスライダ・ページ番号表示・左右タップでのページ送り
- セクションを跨いで戻るときは前セクションの最終ページに着地させる

Phase 1 のページ送りは「1 画面ぶんスクロールし、端に達したら隣のセクションへ移る」
挙動に留める (ページ番号は出さない)。

### R6. インスペクタ (メタ情報 / CSS 確認)

ビューアーに「情報」パネルを持ち、EPUB の中身を読まずに素性が分かるようにする。
narou.rs / narou.rb の出力が意図どおりか (縦書きになっているか、
package version は何か、フォントが埋まっているか) をその場で確認するのが狙い。

**宣言値と実効値を必ず分けて表示する。** EPUB の CSS に何と書いてあるか (宣言値) と、
ブラウザが実際にどう解釈したか (実効値) は F1 のように食い違うため、
片方だけでは誤診する。

| タブ | 内容 | 取得元 |
|---|---|---|
| 書誌 | `dc:title` / `dc:creator` / `dc:language` / `dc:identifier` / `dc:publisher` / `dcterms:modified` | OPF (Java) |
| 構成 | `<package version>` / `page-progression-direction` / `rendition:layout` / spine 件数 / 章数 | OPF (Java) |
| 内訳 | manifest を media-type 別に集計 (XHTML / CSS / 画像 / フォント) と各サイズ・合計 | OPF + ZIP エントリ (Java) |
| 実効スタイル | 表示中セクションの `writing-mode` / `direction` / `font-family` / `font-size` / `line-height` を `getComputedStyle` で取得 (**実効値**) | iframe (JS) |
| CSS | 適用中の CSS ファイル一覧と全文表示。`writing-mode` / `font-family` の該当行をハイライト (**宣言値**) | 展開済みファイル (JS fetch) |
| フォント | `@font-face` で埋め込まれたフォント一覧 (dakuten 合成 TTF の本数を含む) | manifest (Java) |

- 縦書き / 横書きの判定は **`getComputedStyle(doc.documentElement).writingMode` を正**とし、
  併せて OPF の `page-progression-direction` (縦書きなら通常 `rtl`) を並べて表示する。
  両者が矛盾する場合は警告バッジを出す。
- 「実効フォント」は指定されたファミリ名ではなく、**実際に採用されたフォント**を知りたい。
  ブラウザ標準 API では取得できないため、
  Canvas で候補ファミリごとに文字幅を測り fallback と一致するかで推定する
  (完全ではないため「推定」と明示する)。
  > 要検証: この推定手法の精度。困難なら「宣言値のみ + F1 の注記」に留める。
- CSS 全文表示は `<pre>` へのプレーンテキスト出力とし、
  シンタックスハイライトのためのライブラリは導入しない (依存ゼロ方針)。

---

## アーキテクチャ

新規パッケージ `com.github.hmdev.preview`。
`AozoraEpub3Applet.java` は既に 5271 行あるため、**GUI 側の追加は facade 呼び出しのみ**に
留め、ロジックは全て preview パッケージに置く。

| クラス | 責務 | Phase |
|---|---|---|
| `EpubExtractor` | EPUB (ZIP) を一時ディレクトリへ展開。Zip Slip / zip bomb 対策 | 1 |
| `SpineItem` | spine 1 項目 (EPUB 内相対パス) の record | 1 |
| `TocEntry` | 目次 1 項目 (ラベル・spine index・fragment・子要素) の record | 1 |
| `OpfParser` | `container.xml` → OPF → spine 順 / manifest / メタデータ | 1 |
| `TocParser` | toc.ncx → nav.xhtml → spine の順で階層目次を構築 | 1 |
| `EpubInspection` | 書誌・構成・manifest 内訳・埋め込みフォント一覧の集計 (R6 の Java 側) | 1 |
| `FontCatalog` | インストール済みフォント列挙 + 推奨リストの実在フィルタ | 1 |
| `PreviewServer` | `HttpServer` 配信。loopback / ランダムポート / トークン / パストラバーサル防止 | 1 |
| `PreviewSession` | 1 セッションの寿命 (展開先・サーバ・URL・マウント済み book) | 1 |
| `PreviewLauncher` | 展開 → サーバ起動 → `Desktop.browse()` の facade。**GUI と CLI の唯一の入口** | 1 |
| `LibraryEntry` | 本棚 1 冊の書誌 (パス・サイズ・更新時刻・書名・著者・表紙エントリ) の record | 2 |
| `LibraryScanner` | フォルダ再帰スキャン + ZIP 直読みの OPF メタデータ + 表紙位置の特定 | 2 |
| `LibraryIndexCache` | インデックスの永続化 (size + mtime で無効化) | 2 |
| `LibraryCovers` | 表紙サムネイルの生成とセッション内キャッシュ | 2 |
| `DeviceProfile` / `DeviceProfileLoader` | `preview/devices/*.ini` の読み込み | 3 |
| `assets/viewer.html` / `viewer.css` / `viewer-*.js` (7 分割) | ビューアーシェル (JAR 同梱リソース) | 1 |

`sourceSets.main.resources.srcDir = 'src'` のため、`src/com/github/hmdev/preview/assets/`
配下はそのままクラスパスリソースとして JAR に入る。

### EPUB を「読む」コードは新規

既存 `src/` には EPUB を書く側 (`Epub3Writer`) しか無く、読む側のコードは存在しない。
`OpfParser` / `TocParser` がこの機能の新規性の核となる。

- `container.xml` / OPF / toc.ncx は JDK 内蔵 DOM (`DocumentBuilderFactory`) でパースする。
  XXE 対策として `FEATURE_SECURE_PROCESSING` / `disallow-doctype-decl` /
  外部エンティティ無効化を設定する。
- 名前空間差異を吸収するため `getElementsByTagNameNS("*", ...)` を用いる。
- nav.xhtml は DOCTYPE を持つため DOM ではなく **jsoup (既存依存) でパース**する。
- `spine` の `linear="no"` を除外する (表紙ページ等が章順に混ざるのを防ぐ)。

### HTTP エンドポイント

| パス | 内容 |
|---|---|
| `GET /p/{token}/` | ビューアーシェル (viewer.html) |
| `GET /p/{token}/asset/*` | viewer.css / viewer-*.js (クラスパスリソース。`ALLOWED_ASSETS` の白リスト) |
| `GET /p/{token}/api/session` | フォント一覧・テーマ既定値などの初期情報 (JSON) |
| `GET /p/{token}/api/book/{bookId}` | spine + 階層目次 (JSON)。初回アクセスで遅延展開 |
| `GET /p/{token}/api/book/{bookId}/inspect` | 書誌・構成・manifest 内訳・埋め込みフォント (JSON) |
| `GET /p/{token}/book/{bookId}/*` | 展開済み EPUB 内のファイル |
| `GET /p/{token}/api/settings` | 保存済みの表示設定 (JSON) |
| `POST /p/{token}/api/settings` | 表示設定を保存 |
| `POST /p/{token}/api/heartbeat?tab={id}` | タブが生きていることの通知 (204) |
| `POST /p/{token}/api/bye?tab={id}` | タブを閉じた通知 (204、`sendBeacon`) |
| `GET /p/{token}/api/library` | 本棚一覧 (JSON)。絶対パスは載せない。Web から取った本は `source`（掲載元の URL）を持つ |
| `GET /p/{token}/api/library/cover/{bookId}` | 表紙サムネイル (JPEG)。`no-cache` + ETag で 304 を返す |

`/p/{token}` (末尾スラッシュ無し) は `308` でクエリごと `/p/{token}/` へ送る。

> **エンドポイントを足すときの不変条件: 状態を変える操作は必ず POST にする。**
> 発信元検査 (後述の Origin 検査) は「GET / HEAD 以外」を条件に掛かっているため、
> 状態を変える操作を GET で足すと**無検査で通る**。
> 既に `api/book/{bookId}` / `.../inspect` / `book/**` の GET は
> `PreviewSession.ensureExtracted` (ZIP 展開) を誘発する前例があるので、
> 「GET は副作用ゼロ」という前提には寄りかからないこと。
> Phase 2 で本棚の再スキャンや削除を足す場合は POST にする。

### セキュリティ設計

ローカル HTTP サーバであるため以下を必須とする。

1. `InetAddress.getLoopbackAddress()` に bind (LAN へ露出させない)
2. ポートは `0` を指定して OS 任せのランダム割り当て
3. URL パスに起動ごとの UUID トークンを含める (`/p/{uuid}/...`)。不一致は 404
4. パストラバーサル防止: リクエストパスを URL デコード後 `normalize()` し、
   展開 root の `startsWith` 検査を通す
5. `bookId` は内部で採番した不透明 ID とし、ユーザー入力パスをそのまま使わない
6. `.xhtml` は `application/xhtml+xml`、`.ttf` は `font/ttf` 等 Content-Type を明示
7. 一時ディレクトリは JVM 終了時に shutdown hook で再帰削除。
   Windows でブラウザがフォントを掴んで削除に失敗する場合に備え、
   **起動時に前回の残骸も掃除する**。
   ただし GUI と CLI の同時起動などプレビューは並行しうるため、
   各セッションは展開先に `.lock` を作って `FileLock` を保持し、
   **掃除はロックを取得できたディレクトリだけ**に限定する
   (実行中の他セッションの展開先を消さないため)
8. **EPUB 内のスクリプトを実行させない**。本文 XHTML はビューアーと同一オリジンで
   配信されるため、対策が無いと信頼できない EPUB が `window.parent` や
   `api/session` に到達できてしまう。二重に防ぐ:
   - ビューアーの iframe に `sandbox="allow-same-origin"` を付ける
     (`allow-scripts` は与えない。`allow-same-origin` は親からの CSS 注入と
     `getComputedStyle` に必要なので残す)
   - `/book/**` のレスポンスに
     `Content-Security-Policy: script-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'`
9. `api/session` に **EPUB の絶対パスを含めない** (ビューアーは使わないため)
10. リクエストパスのデコードに `URLDecoder` を使わない。
    あれはフォーム用で `+` を空白に変換するため、
    ファイル名に `+` を含む EPUB が 404 になる。独自の `decodePath` で
    パーセントエスケープのみを解き、壊れていれば 400 を返す
11. ハンドラは `Exception` を捕捉する。`InvalidPathException` などの非検査例外で
    接続が切れると原因が追えなくなるため、必ず応答を返す
12. **状態を変える POST は発信元を検査する** (CSRF)。`Origin` / `Sec-Fetch-Site` を
    ルーティングで一括して見て、他所を指していれば 403。詳細は後述の
    「POST エンドポイントの Origin 検査」

### 表示設定の永続化

ブラウザの localStorage は **スキーム + ホスト + ポート**で分離される。
プレビューサーバは毎回ランダムポートで起動するため、
localStorage だけに保存すると設定は起動のたびに必ず失われる。

そのため `PreviewSettingsStore` がサーバ側のファイルを正とする。

- 保存先: `~/.aozoraepub3/preview-settings.json`
  (アプリの配置先が読み取り専用でも書けるようにするため)
- API: `GET /api/settings` で取得、`POST /api/settings` で保存
- 上限 64KB、JSON オブジェクトの形をしていないものは拒否
- localStorage は起動直後の表示用キャッシュとして併用する

### GUI からの起動はワーカースレッドで行う

`FontCatalog.detect()` (`GraphicsEnvironment.getAvailableFontFamilyNames()`) は
Windows の初回呼び出しで数秒かかることがあり、
一時ディレクトリの再帰削除と `Desktop.browse()` も待ちが発生する。
EDT で実行すると GUI が固まるため、`AozoraEpub3Applet.openPreview()` は
デーモンスレッドで起動し、ログ出力とエラーダイアログのみ `invokeLater` で EDT に戻す。

### 展開のライフサイクル

「変換 → プレビュー → 設定を変えて再変換 → プレビュー」はこの機能の中心的な使い方であり、
出力パスは通常同じになる。ここを取り違えると古いレイアウトを見続けることになるため、
以下を守る。

- `addBook` は同じ絶対パスなら既存の bookId を返す
  (同じ本を開くたびに展開先が増えないようにするため。
  dakuten の TTF 222 本が押した回数だけ複製されるのを避ける)
- `ensureExtracted` は展開時の **サイズ + 更新時刻 (`FileTime`)** を覚えておき、
  変化していたら展開し直す
- **展開は必ず新しいディレクトリ (`{bookId}-v{n}`) に対して行い、
  成功してから切り替えて古い方を消す。**
  先に消すと、変換で書き込み途中の `.epub` を掴んだときに
  直前まで正常だった展開結果まで失われて表示できなくなる
- 展開済みの本は、**元 EPUB が消えていても配り続ける**。
  `serveBookFile` はファイル要求のたびに `ensureExtracted` を通るため、
  元ファイルの存在を必須にすると kindlegen が `.epub` を消した瞬間に
  表示中のプレビューが丸ごと 500 になる
- 更新判定に失敗した場合 (stat できない等) は「変化なし」に倒す

### URL の正規化

`/p/{token}` のように末尾スラッシュが無いと、ページ内の相対 URL が
`/p/api/...` に解決されて壊れる。**308** で `/p/{token}/` へ送る
(メソッドを変えないため 301 ではなく 308)。
`?book=...` を落とすと既定の本が開いてしまうのでクエリは引き継ぐ。

### GUI 入り口

`AozoraEpub3Applet` のファイル選択ボタン (`jButtonFile`, 1078 行付近) の隣に
「プレビュー」ボタンを追加する。変換完了後に最後に出力された `.epub` を保持し、
ボタンを有効化する。Phase 2 以降は同ボタンの副メニューに「本棚を開く」を追加する。

### CLI

`--preview` を追加する。既存の 14 オプション
(`-h -i -t -tf -c -ext -of -d -enc -hor -device -url -interval -cache -narou`) と衝突しない。

対象は位置引数から決める。引数付きオプションにすると `-preview input.txt` のように
後続の入力ファイルを吸ってしまい曖昧になるため、**引数なしのフラグ**とする。

- 位置引数が全て `.epub`: 変換せずそのままプレビューする
  (`-url` が併用されている場合は変換対象があるので通常フローへ)
- それ以外: 通常どおり変換し、最後に出力された EPUB を開く
- **ブラウザが閉じられるか Ctrl-C まで待機**する。
  即終了するとサーバが落ちてブラウザが読めなくなる

#### ブラウザを閉じたら CLI も終わる (heartbeat)

即終了できない一方、待ち続けると「タブを閉じたのに java プロセスが裏に残る」ことになる。
ブラウザの終了を直接検知する API は無いため、**ビューアーからの heartbeat**で判断する。

- ビューアーは**タブごとに ID を生成**し、15 秒ごとに
  `POST /p/{token}/api/heartbeat?tab={id}` を送る
- タブを閉じるときは `pagehide` で `POST /p/{token}/api/bye?tab={id}` を `sendBeacon` する
- サーバはタブ ID ごとに最終確認時刻を持つ
- 終了条件は `PreviewServer.isViewerGone()` が持つ (CLI は 2 秒間隔で見に行くだけ):
  1. 生きているタブが 1 つでもあれば終了しない
     (最終確認から 5 分経過したタブは閉じられたものとみなす)
  2. 全て居なくなったら、**閉じた通知によるものなら 20 秒** (`CLOSE_GRACE_MILLIS`)、
     **単に通信が途絶えただけなら 5 分** (`IDLE_TIMEOUT_MILLIS`) で終了
- GUI から起動した場合はアプリの寿命に合わせるため、この監視は行わない

**なぜタブ単位で持つ必要があるか**: サーバ全体で 1 つのフラグにすると、
タブを 2 つ開いて前面を閉じたときに、残ったバックグラウンドタブにも
短い猶予 (20 秒) が適用される。バックグラウンドタブの heartbeat は
約 60 秒間隔まで間引かれるため、**生きているタブがあるのにサーバが終了する**。
5 分の猶予を設けた意味が閉じた通知の経路で失われてしまう。

**なぜ無通信の猶予が 5 分と長いか**: バックグラウンドタブでは `setInterval` が
ブラウザに抑制される (Chrome は hidden タブのタイマーを概ね 1 分に 1 回まで間引き、
条件によっては freeze する)。送信間隔 15 秒に対して猶予を 1 分程度にすると、
**タブを開いたまま別のアプリを見ていただけでサーバが終了する**。
補助として `visibilitychange` / `pageshow` / `focus` でも即座に heartbeat を送り、
抑制されていた分の穴を埋める。

**なぜ閉じた通知だけ 20 秒と短いか**: タブを閉じたことが分かっているなら待つ必要がない。
ただしタブを複数開いている場合、閉じたのは 1 つだけかもしれないので、
heartbeat 間隔 (15 秒) より長く待ち、その間に別タブから heartbeat が届いたら
通知を取り消して継続する。

ブラウザが起動しなかった場合は 5 分で終了する。
URL はログに出力しているので、手動で開けば heartbeat が始まり継続する。

時間の計測には `System.nanoTime()` を使う。壁時計だと PC のスリープ復帰や
時刻補正で 5 分以上跳んだときに、見ている最中でも終了してしまう。

```bash
java -jar AozoraEpub3.jar --preview foo.epub          # 変換せず表示
java -jar AozoraEpub3.jar -of -d out --preview in.txt # 変換してから表示
```

Phase 2 でディレクトリ指定 (本棚) を受ける場合は、
位置引数がディレクトリのときの分岐として追加する。

---

## 段階リリース計画

### Phase 1 — プレビュー本体 (R0 + R1 + R2 + R4 + R6)

ビューアーシェル内で完結する要件をまとめて実装する。
Java 側の追加は `FontCatalog` (インストール済みフォント列挙) と
`EpubInspection` (OPF 集計) のみで、いずれも既に必要な `OpfParser` の上に
数十行を載せるだけで済む。フォント選択・目次ジャンプ・ダークモード・
インスペクタは HTML/JS/CSS の作業が中心となるため、
分割するより 1 本にまとめたほうが総コストが低い。

- EPUB 一時展開 / OPF・spine 解決 / 階層目次 (toc.ncx 優先)
- ローカル HTTP サーバ (セキュリティ設計込み)
- ビューアーシェル: 目次サイドパネル・章/セクションジャンプ・
  フォント選択 (サイズ・行間含む)・ダークモード 3 状態・キーボードページ送り・
  インスペクタパネル (書誌 / 構成 / 内訳 / 実効スタイル / CSS / フォント)
- Swing GUI のプレビューボタン / CLI `--preview` フラグ
- ユニットテスト

規模感 (見積 → **実績**): Java 1,200〜1,600 行 → 同程度、
HTML/JS/CSS 900〜1,100 行 → **約 1,870 行**、テスト 350 行 → **105 件**。
`AozoraEpub3Applet` 差分は 30 行以内 → **約 83 行**
(半分はコメントと、変換完了時の `running` フラグ順序修正)。

JS が見積の倍近くなったのは、ページ送りの書字方向対応・heartbeat・インスペクタが
当初の想定より厚くなったため。Phase 2 / 3 の見積もりも同様に膨らむ前提で考えること。

### Phase 2 着手前に片付けたい構造的な課題

- ~~**`viewer.js` が 1 ファイル 1,300 行超**~~ → **対応済み (2026-08-08)**。
  既存のセクション区切りに沿って 7 ファイルへ分割した。

  | ファイル | 行数 | 担当 |
  |---|---|---|
  | `viewer-core.js` | 152 | 設計メモ・定数・`state`/`el`・起動・heartbeat |
  | `viewer-util.js` | 68 | `kvTable` / `formatBytes` / `getJson` 等 |
  | `viewer-settings.js` | 176 | 設定の読み書き・フォント選択 |
  | `viewer-toc.js` | 115 | セクション / 目次 |
  | `viewer-frame.js` | 249 | iframe への介入・ページ送り |
  | `viewer-events.js` | 260 | イベント・テーマ適用 |
  | `viewer-inspector.js` | 313 | インスペクタ |

  ES モジュール化はしていない。`state` / `el` を含む相互参照が多く、
  JS 側にユニットテストが無い状態では import/export の張り替えを検証しきれないため、
  **古典スクリプトのまま行単位でコピーしてセマンティクスを変えない**方針を採った。
  そのため次の 2 点に注意すること。

  - **各ファイルの先頭に `'use strict';` が要る**。古典スクリプトでは
    strict モードがスクリプト単位で効くため、書き忘れたファイルだけ sloppy mode になる
  - **`viewer-core.js` を最初に読み込む**。定数・`state`・`el` の `const` 宣言があり、
    後続ファイルの top-level から参照すると TDZ に当たる
    (関数定義しか持たないファイル同士は順序非依存)

  Phase 2 で本棚を足す場合は `viewer-library.js` を新設する。
  ファイルを増やしたら `PreviewServer.ALLOWED_ASSETS` と `viewer.html` の
  script タグを両方更新すること。更新漏れは
  `PreviewServerTest.everyAssetReferencedByTheShellIsServable` が
  `viewer.html` の参照を走査して検出する。

  分割後の運用ルール:

  - **新モジュールは自分のイベントを自分で bind する**。
    `viewer-events.js` の `bindEvents()` は既に 105 行あり、
    ここへ足し続けると分割の意味が消える
  - **同名の top-level 関数を別ファイルで定義しない**。古典スクリプトでは
    後から読み込んだ側が無警告で上書きする (モジュールと違いエラーにならない)
  - **`state` のフィールドは `viewer-core.js` のリテラルに全て宣言する**。
    動的に生やすと、分割後は「どこで生まれたか」を grep しないと追えない
  - ES モジュール化のトリガーは **JS ユニットテスト基盤の導入時**、
    または Phase 3 着手時。それまでは古典スクリプトのままとする (債務として認識)
- **static 状態が 2 つ増えている** (`PreviewLauncher.current` /
  `AozoraEpub3.lastOutputFile`)。CLAUDE.md の「グローバル状態を増やさない」に照らすと
  借金であり、Phase 2 で棚の入口 (`--library <フォルダ>`) を足す際に肥大させないこと

### Phase 2 — 本棚 (R3)

規模が大きいので 4 つの PR に分ける。スタック PR は 2026-08-08 に事故を起こしている
(`docs/ci-followups.md` §2) ため、**いずれも master から切って順に進める**。

| 段 | 内容 | 状態 |
|---|---|---|
| C1 | `LibraryEntry` / `LibraryScanner` / `LibraryIndexCache` + テスト | 実装済 (2026-08-09) |
| C2 | 表紙サムネイル生成 + `api/library` / `api/library/cover/{bookId}` + セッション連携 | 実装済 (2026-08-09) |
| C3 | 本棚 UI (`viewer-library.js` + CSS + `viewer.html`)。グリッド表示・書名/著者/更新日のソート・絞り込み | 実装済 (2026-08-09) |
| C4-1 | 本棚の複数フォルダ対応 + CLI `--library <フォルダ>` | 実装済 (2026-08-09) |
| C4-2a | GUI: 「プレビュー」タブ新設 + 棚フォルダ設定 + 「本棚を開く」 | 実装済 (2026-08-09) |
| C4-2b | GUI: 変換完了後にプレビューを自動で開く (既定 OFF。下記 (a)) | 実装済 (2026-08-09) |

規模感: Java 500〜700 行 + JS/CSS 250 行 + テスト 150 行
(Phase 1 の実績どおり、見積の 1.5〜2 倍に膨らむ前提で見ること)。

#### C2 で決めたこと

- **本棚の bookId は通常の本と同じ空間**を使う (`PreviewSession.addBook`)。
  遅延展開・同一パスの重複排除・`reveal` がそのまま乗る。
  ただし登録時に**既定の本にはしない** (`addBook(path, false)`)。
  C1 のレビューで指摘されたとおり、本棚を先に読み込むと
  「棚の 1 冊目」が既定になり、変換した本を開いたつもりが別の本になる
- `api/library` は**ホスト上の絶対パスを載せない** (`api/session` と同方針)。
  棚はフォルダ名だけ、本は棚からの相対フォルダ (`subFolder`) だけを出す
- 一覧に `hasCover` を持たせる。表紙が無い本にサムネイルを取りに行かせると
  全冊ぶんの 404 になる
- **サムネイルだけは ETag による再検証を許す。** 本棚は数百枚を一度に並べるため
  スクロールのたびに作り直すと重い。一方でプレビューは「変換し直したら
  新しい方を見たい」機能なので、期限付きキャッシュ (`max-age`) ではなく
  `no-cache` + ETag で毎回問い合わせて 304 を返す。
  ETag は EPUB のサイズと更新時刻から作るので再変換すれば必ず変わる
- 表紙のデコードは**バイト数と画素数の両方**で縛る (`MAX_SOURCE_BYTES` 16MB /
  `MAX_PIXELS` 1600 万)。`ImageIO.read` は寸法を見る前に全部展開してしまうため、
  `ImageReader` に先に幅と高さを問い合わせる。縮小して使うだけなので
  間引き読み込み (subsampling) も併用する
- **ImageIO の入力・出力とも一時ファイルを経由させない。**
  `createImageInputStream` / `ImageIO.write(…, OutputStream)` はいずれも既定で
  `FileCache*` (一時ファイル) を作る。元データも出力先もメモリ上にあるので
  `MemoryCacheImageInputStream` / `MemoryCacheImageOutputStream` を明示する。
  ストリームは必ず閉じる (`code-audit-followups` #4 と同根)
- JPEG は透過を持てないので、縮小先を白で敷いてから描く
  (透過 PNG の表紙が黒く潰れる)
- **「変換 → プレビュー → 再変換 → プレビュー」で古い情報を出さない。**
  本棚のスキャンは起動時の 1 回しか走らないため、記録は放っておくと古くなる。
  鮮度を保つ面が 3 つあり、どれか 1 つでも欠けると症状が出る。

  | 面 | 欠けたときの症状 |
  |---|---|
  | ETag / キャッシュキー | 304 を返し続けて古い表紙が出る |
  | 表紙エントリ名 (`refreshLibraryEntry`) | 再変換で href が変わると「表紙なし」に固定される |
  | 一覧 (`libraryJson`) | `hasCover:false` のままでビューアーがサムネイルを取りに来ない |

  `PreviewSession.refreshLibraryEntry(bookId)` に集約し、
  表紙エンドポイントと一覧生成の両方から通す。判定は stat だけなので安く、
  ZIP を開き直すのは実際に変わった本だけ。
- **ロックの中で I/O を抱えない。** `PreviewSession` のモニタは `ensureExtracted`
  (EPUB 全体の展開。dakuten フォント 222 本なら数秒) も握る。
  `refreshLibraryEntry` の ZIP 読み直しをロック内で行うと、
  本棚の一覧を出すだけで本文の配信まで止まる。
  stat と読み直しはロックの外、書き戻しだけロック内で行う。
  `LibraryCovers` も同様に、キャッシュの参照・格納だけを排他にする
  (サーバのスレッドプールは 4 本しかない)
- 表紙生成の**失敗も覚える**。覚えないと、壊れた表紙の本がグリッドにある限り
  表示のたびに ZIP を開き直してデコードを試み続ける

#### C3 で決めたこと

- **本棚は別ページにせず、`.body` と入れ替えて出す** (重ねない)。重ねると裏に残った
  iframe が本文を読み込み続ける。`#libraryView` はヘッダとフッタの間に入る flex の兄弟
- **本棚ボタンを出すかどうかは `api/session` で決める。** そのために
  `libraryFolder` (フォルダ名) と `libraryCount` を足した。一覧まで載せると、
  本文を読むだけのセッション情報に最大 2000 件が付いて回る。
  一覧は本棚を開いた時と ⟳ を押した時にだけ `api/library` へ取りに行く (ポーリングしない)。
  `libraryCount` は 📚 ボタンの tooltip (「本棚 (l) — N 冊」) に出し、
  `api/library` を取り直すたびに更新する
- **本を切り替えている間は次の切り替えを受け付けない** (`libraryOpening`)。
  `state` は 1 冊ぶんしか無いため、連打すると 2 つの読み込みが同じ `state` を書き合い、
  遅い方が後に終わると `state.bookId` と表示中の本が食い違う。
  同じ理由で、インスペクタは**要求時の bookId を控えて、戻ってきたときに変わっていたら結果を捨てる**
- **本文が無い本 (spine 0 件) は `loadBook` でエラーにする。** 黙って受け入れると
  書名だけ新しくなって iframe には前の本が映ったまま残る
- **`l` キーは iframe の document にも登録する。** iframe 内の keydown は親へ伝播せず、
  本文をクリックするとページ送りのためにフォーカスが iframe へ移るため、
  登録しないと「読書中だけ `l` が効かない」ことになる
- **既定の本が無くても起動できる。** 棚だけを読み込んだ場合 (CLI の `--library <フォルダ>`)
  は本棚を開いた状態で始まり、本に対する操作 (目次・セクション送り・📂・ⓘ) は
  `setBookControlsEnabled(false)` で押せなくする。本棚の ✕ も戻る先が無いので出さない
- **本の切り替えはページを読み込み直さずに行う。** 読み込み直すと `pagehide` で
  `api/bye` が飛び、サーバが「ビューアーが閉じた」と判断しうる (猶予 20 秒はあるが、
  わざわざ危ない方を通らない)。代わりに書籍に紐づく `state` を明示的に戻す。
  **`el.frame` の `data-path` を消すのを忘れないこと** — 別の本でも 1 番目のセクションが
  `OPS/xhtml/title.xhtml` になることは多く、消さないと `gotoSection` が
  「同じセクション」と判断して前の本を映したままになる (実機で再現を確認済み)。
  開けなかったときは元の本の状態へ戻す (消された本を選ぶと 404 になる)
- **表紙 URL にキャッシュ避けを付けない。** C2 が `no-cache` + ETag にしてあるので、
  ブラウザは毎回問い合わせて 304 を受け取る。パラメータを足すと毎回作り直しになる
- **本を開いたら URL を `?book=<id>` に書き換える** (`history.replaceState`、履歴は増やさない)。
  再読み込みしても同じ本が開く。パスは今の URL のまま使うこと —
  `index.html` などに変えると相対 URL の解決が変わり、`api/` 配下へ届かなくなる
- **打ち切りは黙って行わない。** 一度に描くのは 200 枚まで (`LIBRARY_PAGE_SIZE`) とし、
  残りは「さらに表示 (残り N 冊)」と冊数を出したボタンで足す。
  絞り込み中は「一致した冊数」と「棚全体の冊数」を混ぜずに出す
- 並び順は更新日 (新しい順 / 古い順)・書名・著者の 4 通り。日本語の照合は
  `Intl.Collator('ja')`。絞り込みは書名・著者・ファイル名・サブフォルダを対象にする
- 同じ書名の本を見分けられるよう、棚の下のフォルダをカードに `📁 sub` として出す
  (棚直下の本には出さない)
- キーボードは `l` で開閉、`Escape` で閉じる。本棚を見ている間は
  `viewer-events.js` の `onKeyDown` を素通りさせる (隠れた iframe をページ送りしない)

**C3 の手動確認** (CLI の入口は C4 なので、棚を読み込んでサーバだけ起動する
使い捨てのハーネスを scratchpad に書いて確認した。**リポジトリには入れていない** —
C4-1 で入った `--library <フォルダ>` で同じことができるため、以後は不要):
本棚表示・絞り込み・4 通りのソート・本を開く・本の切り替え (同一 spine パス)・
インスペクタの追随・`l` / `Escape` / ✕・ライト / ダークの両テーマ・
再変換後の ⟳ で書名と表紙が更新されること (C2 の鮮度の面 3 つ) を実機で確認済み。

#### 本が多い棚の見せ方 (2026-12-25、利用者の要望)

`viewer-library-view.js` に、表示の形・分類・絞り込み・並べ替えを分けた。デザインは agy (Antigravity CLI) に画面を見せて相談した。

- **表示の形は「表紙」と「一覧」の 2 つ。** 選んでいなければ 100 冊 (`LIBRARY_LIST_FROM`) から一覧。
  試作した「小さい表紙」は長い書名が切れて見分けられず、「更新した月」の分類は並び順と役割が重なるので、どちらも入れなかった
- **表示の形・分類・並び順は表示設定に覚え、絞り込みは覚えない。** 次に開いたとき、隠れている本に気づけないため
- **分類は区画 (`.book-section`) ごとに分ける。** 1 つの grid に見出しを混ぜると、`position: sticky` が見出しの 1 行の枠に縛られて効かない
- **進み具合の行は、文があるときだけ場所を取る。** 前は 2 行ぶんを先に取っていたが、本が多いと段ごとの空きが目立つ
- 「さらに表示」は一覧の末尾に置く。下までスクロールすれば自動で続きを描く (`LIBRARY_PAGE_SIZE` は 200 のまま)

**未着手**: 複数の本を選んでまとめて操作する (続きを取る・本棚から消す)。

**分かっていて残したこと** (2026-12-25、3 ゲートのレビュー): 更新や新着の確認がサーバで終わってから画面が気づくまで (最大約 2 秒) に
同じ本の名前を変えると、「n 話新着」や失敗の表示が消え、「新着・要確認」にも出ない。結果が元の ID に書かれるため。
本とファイルは無事で、確かめ直せば出る。直すなら、結果を書く先を ID でなく「いまその本を指す ID」にする。

#### C3 以降への申し送り

- **状態を変えるエンドポイントは必ず POST にする** (前掲の不変条件)。
  本棚の再スキャンや削除を GET で足すと発信元検査を通らない
- ~~本棚 UI を足したら `viewer-library.js` を新設する~~ → **C3 で対応済**。
  以後もアセットを増やしたら `PreviewServer.ALLOWED_ASSETS` と `viewer.html` の
  script タグを**両方**更新すること (漏れは
  `PreviewServerTest.everyAssetReferencedByTheShellIsServable` が検出する)
- **📚 ボタンの有無は起動時の `api/session` 一回で決まる。** 起動後に棚が付く経路
  (稼働中のセッションに GUI から棚を足す・変換後の自動プレビューで棚を足す) では
  ボタンが出ない。→ **「棚は起動時に確定」で通すことに決定** (下の「C4 の設計判断」参照)
- スキャンの起動は `PreviewLauncher.loadLibrary(folder)` に集約してある
  (キャッシュの読み込みと更新まで含む)。C4 の入口はこれを呼ぶだけでよい。
  ただし `LibraryIndexCache` をローカル変数で捨てているので、
  C4 で「棚を切り替える / 再スキャンする」API を足すなら launcher に保持させること
- **`api/session` の `books` に本棚の本は載らない。** 棚にある本を開くと
  `defaultBookId` がその本を指す一方 `books` は空になりうる。
  現在のビューアーは `defaultBookId` を直接使うので問題ないが、
  C3 が `books` から「開いている本」の一覧を作るなら、
  `defaultBookId` を別途拾う必要がある
- **`api/library` は要求のたびに全冊 stat する。** UI からポーリングしないこと
  (2000 冊で数十 ms。表示・操作の契機でだけ呼ぶ)
- **棚の再スキャン (フォルダに増えた本を拾う) はまだ無い。** C3 の ⟳ は
  既知の本を読み直すだけで、新しく増えたファイルは拾わない (ボタンの title に明記)。
  C4 で足すなら **POST** の `api/library/rescan` にし、`PreviewLauncher` に
  `LibraryIndexCache` を保持させる (現在はローカル変数で捨てている)

#### C4 の設計判断 (2026-08-09 確定。実装者 + Fable の見解一致)

**(1) 📚 ボタンの可視性は「棚は起動時に確定」で通す。**
C4 の 3 入口はいずれも最後に `PreviewLauncher.openInBrowser(url)` を呼び、
**セッションを再利用する場合でも新しいタブを開く**。新しいタブは必ず
`api/session` を取り直すので、実運用で困るのは「放置された古いタブに 📚 が出ない」
だけになる。古いタブを本当に生かすには棚の鮮度 (再スキャン / 監視) まで要り、
それは常駐設計と不可分なので、C4 で通知だけ先行させると
「ボタンは出るが棚は再スキャンされない」中途半端な状態を作ってしまう。

**将来 (Phase 3+) に「起動後に棚が付く」を成立させるときの設計** —
`PreviewSession` に単調増加の `revision` を持たせ (`setLibrary` / `addBook` /
更新で +1。書籍単位の `version` が既にあるので流儀は揃う)、heartbeat の応答を
204 から `{"revision":n}` の 200 に変える。ビューアーは起動時の値と比べ、
変わったときだけ `api/session` を 1 回取り直す (インメモリで stat 無し)。
`api/library` は本棚を開く操作でしか呼ばないままなので、
「全冊 stat をポーリングしない」制約を守れる。新しいポーリングも要らない。

**(2) GUI の「プレビュー」タブは C4 で新設する。**
C4 には「本棚を開く」ボタンと棚フォルダの選択という置き場所の要る UI が既にあるため、
初日から空のタブにならない。既存タブ 1 枚の構築コードは 50〜330 行
(Web タブ 50 行 / 文字タブ 120 行)、i18n はキー 1 個 × ja/en なのでタブ自体は安い。
既存の設定画面へ一時的に置くと Phase 3+ で引っ越すことになり、
ユーザーの操作記憶を壊す手戻りが確定する。
**未実装の設定欄 (常駐・固定ポート) は、グレーアウトで置かず、そもそも置かない。**

規模が気になる場合は「タブ新設だけの先行 PR (C4-0)」に切り出してよい
(C1〜C3 と同じ、小さく積む進め方)。

#### C4-1 の実装結果 (2026-08-09、PR #67)

計画どおり複数棚と CLI の入口が入った。**設計から変えた点が 1 つある**。

- **CLI のオプションは `--preview <フォルダ>` ではなく `--library <フォルダ>`** (複数指定可)。
  既存の `-preview` は引数を取らないフラグで、省略可能引数を持たせると
  `-preview book.epub` の EPUB を引数として食べてしまうため、別オプションにした。
  `--library` は `-preview` と同様、ブラウザを閉じるか Ctrl-C まで待機する
  (棚だけ読み込んで何も表示しないのでは意味がないため。ヘルプに明記)
- 棚は**ブラウザを開く前に**読み込む。ビューアーは起動時の `api/session` 一回で
  本棚ボタンを出すか決めるため、開いた後に足しても出ない
  (`PreviewLauncher.loadLibraryInto`)
- `loadLibraryInto` / `setLibrary` は棚を**足すのではなく差し替える**。
  棚を足していく運用が要るようになったら、まず session 側の契約を決めること

**レビューで見つかった、繰り返しやすい間違い** (C4-2 以降でも注意):

- 「棚を読み込んだか」を `errorCount` のような別の値で代用しない。
  1 冊目が見つからないだけで棚が一度も読み込まれず、本棚ボタンが永久に出なかった
- 早期 `return` で終了コードを捨てない。変換に失敗しても棚が開けたら 0 を返していた
- 「今このセッションを作ったか」は**処理の前に**決める。後から判定すると、
  既に開いている別のセッションを失敗時に巻き添えで落とす
- 上限は入れ子を畳み終わってから掛ける。途中で打ち切ると、
  後ろに来た親で畳めるはずの子が残ったまま数だけ埋まる

#### 本棚の複数フォルダ対応 (2026-08-09 ユーザー要望)

**実装状況**: 複数棚・重複排除・合計上限・INI キーの連番は C4-1 / C4-2a で入った。
この節のうち**未実装なのは次の 2 つ**で、着手ステージは未定 (常駐と同時期が自然):

- `POST /api/library/rescan` による明示の再スキャン (§「状態を変える口は POST」も参照)
- 初回スキャンの非同期化 (`PreviewLauncher.loadLibrary` は今も呼び出しスレッドで同期実行。
  GUI は C4-2a で専用スレッドから呼ぶことで UI の固まりを回避しているだけ)

棚を複数登録できるようにする。**C4 で API の形を決めるのが一番安い**
(まだリリースしていないため。`api/library` は現在 `folderName` 単数で、
本の位置は棚からの相対 `subFolder`)。

- **上限は「棚ごと」ではなく「合計」に掛ける。** `LibraryScanner.MAX_BOOKS = 2000` を
  棚ごとに適用すると 8 棚で 16000 冊になり、`api/library` を出すたびに
  16000 回 stat することになる (一覧は要求のたびに全冊 stat する設計)。
  効くコストは合計側なので上限も合計に掛ける。棚の数自体の上限は 8 程度でよい
- **絶対パスで重複排除する。** 「出力先フォルダ」と「その親」を両方登録するのは
  普通に起きる。入れ子の棚は同じ本を二重に数える
- **スキャンの時機**

  | 契機 | やること |
  |---|---|
  | 起動時 | 今と同じ 1 回。`LibraryIndexCache` が効けば ZIP を開かず stat だけ |
  | ユーザー操作 | 明示の再スキャン (`POST /api/library/rescan`、棚単位で指定可) |
  | 変換完了時 | スキャンし直さず、その 1 冊を `addBook` で足すだけ |
  | ファイル監視 | 常駐が入るまで見送り。短命プロセスでは割に合わない |

- **初回スキャンは非同期にする。** 初回だけ 1 冊ずつ ZIP を開いて OPF を読むので
  冊数に比例して重い (2 回目以降はキャッシュ命中で stat のみ)。
  現在の `PreviewLauncher.loadLibrary` は呼び出しスレッドで同期実行なので、
  棚を増やすならここを非同期にして UI を待たせないこと
- **INI キーは連番にする** (`PreviewLibraryDir.1` / `.2` …)。既存の `DstPathList` は
  カンマ区切りだが、Windows のフォルダ名にカンマを入れられるため、
  その弱点を新機能に持ち込まない
- **`api/library` の形**: `books[]` に所属棚を足し、トップに `shelves:[{name,count}]` を出す。
  ホスト上の絶対パスを載せない方針は維持する (棚は表示名だけ)。
  UI 側は棚での絞り込みを足す

#### Phase 2 で入れる小機能 (2026-08-08 ユーザー提案)

#### C4-2a の実装結果 (2026-08-09)

**着手前の未決事項はユーザーが決めた** (2026-08-09)。

- **棚フォルダの設定 UI は「リスト + 追加 / 削除ボタン」**。既存の `DstPathList` のような
  カンマ区切りのコンボボックスにはしない (フォルダ名にカンマを入れられるため)
- **C4-2 は 2 本の PR に分ける。** C4-2a = タブ新設 + 棚設定 + 「本棚を開く」、
  C4-2b = 変換後の自動プレビュー

実装で決めたこと・分かったこと:

- **棚の設定は全体設定 (`AozoraEpub3.ini`) に置き、`PreviewLibraryPrefs` に閉じ込めた。**
  `AozoraEpub3Applet` の `loadProperties` / `setProperties` は `profiles/*.ini` にも
  使われるため、そこへ混ぜるとプロファイルを切り替えるたびに棚が入れ替わる。
  読み書きを Swing から切り離したので、連番キーの挙動をユニットテストで押さえられる
  (`PreviewLibraryPrefsTest`、12 件)
- **書き戻す前に既存の連番キーを全部消す。** 上書きだけで済ませると、
  3 個から 2 個へ減らしたときに `PreviewLibraryDir.3` が残り、次の起動で棚が復活する
- **番号の抜けは詰めて読む** (手で編集した ini を黙って切り捨てない)。
  重複は正規化した絶対パスで畳むが、**大文字小文字は畳まない** —
  Windows では同じでも Linux では別のフォルダで、どちらに寄せても片方で間違えるため
- **終了時に設定が保存されていなかった** (master 由来の既存バグ)。
  26057a0 (JDK21 対応) で `finalize()` を `saveProperties()` にリネームした際、
  `windowClosing` の呼び出しが `applet.finalize()` (= `Object.finalize()`、何もしない)
  のまま残っていた。棚の永続化がこれに乗るため C4-2a で直した。
  副作用として**ウィンドウ位置・サイズ・出力先履歴なども再び保存されるようになる**
- 初回スキャンは重い (冊数に比例して ZIP を開く) ので、`PreviewLauncher.previewLibrary`
  は EDT から直接呼ばず専用スレッドに載せた (既存の `openPreview` と同じ形)。
  2 回目以降は `LibraryIndexCache` が効いて stat だけになる
- タブ内には**未実装の設定欄 (常駐・固定ポート) を置かない** (計画どおり)
- **`.NET` ポートへの移植は不要** (`D:\git\aozoraepub3-dotnet`)。C4-2a は Swing GUI の入口だけで、
  変換結果にも `com.github.hmdev.preview` のサーバ側にも影響しない。
  ただし**同時に直した既存バグ 3 件は移植対象**:
  終了時に設定が保存されない / 数値欄の桁区切りで設定が失われる /
  GUI と CLI でキー名が食い違う (`ChapterNumParenTitle` のタイポ・`MaxChapterNameLength`)

レビュー (Codex) で見つかった、繰り返しやすい間違い:

- **「処理中は押させない」をボタン 1 個の `setEnabled(false)` で表現しない。**
  一覧を選び直しただけで `updateLibraryButtons()` が走り、ボタンが戻って
  スキャンを二重に走らせられた。状態 (`libraryOpening`) を持ち、
  有効判定を 1 か所に集める (`isRunning()` と同じ扱い)
- **パスを `trim()` しない。** Unix 系ではフォルダ名の末尾に空白を置けるため、
  保存し直すたびに別のフォルダを指すようになる。空判定だけ `isBlank()` で行い、
  空でない値は 1 文字も削らない

`saveProperties()` を実際に呼ぶようにしたことで表面化した点 (レビュー: Opus):

- **同梱の `AozoraEpub3.ini` は手書きの 17 キー + コメント付きファイルだが、
  今後は GUI を閉じるたびに全キー (約 120) で丸ごと書き直され、コメントは消える。**
  設定値そのものは往復することを確認済み (読み口が `loadProperties` ではなく `init()` の
  キーもある — `ChkConfirm` / `ReplaceCover` — が、いずれも読まれてはいる)。
  `docs/narou-setup.md` / `docs/en/narou-setup.md` に注記した。リリースノートにも書くこと
- **数値欄の桁区切りで設定が消えていた。** `NumberVerifier` はフォーカスを外した時に
  欄を整形し直すため、1000 以上を入れると `"2,000"` になる。これがそのまま ini へ書かれ、
  次回は `Float.parseFloat` も `Double.parseDouble` も失敗して既定値に戻る
  (`WebModifiedExpire` で表面化。カンマ区切りで複数値を持つ `jTextPageMargins` では
  区切りごと壊れる)。本 PR で `plainNumberFormat()` に統一し、
  読み口には `NumberFormat.parse` のフォールバックを足して既存 ini を救済した
- **数値の書式は `Locale.ROOT` で固定する。** 既定ロケールに任せると、
  小数点がカンマの環境 (de/fr) で `0.5` が `"0,5"` になり、
  カンマ区切りの `PageMargin` が要素数ごと壊れて配列の外に書きに行く (AIOOBE)。
  ini の値も同じ書式で書かれるため、環境をまたぐと読めなくなる。
  読み込み側にも欄数の上限ガードを入れた (ユーザー判断で本 PR に含めた)
- **同じ穴が `BodyMargin` にも空いていた** (ゲート C で発見)。しかも `jTextBodyMargins` には
  検証が無く、欄に `1,2` と打つだけで 5 要素の `BodyMargin` が書かれる。
  読み口は `init()` から try 無しで呼ばれるため、次の起動で GUI ごと落ちる。
  上限ガードと `NumberVerifier` を入れた
- **GUI が書いたキーを CLI が読めていなかった** (ゲート C で発見)。
  `AozoraEpub3.java` の `hapterNumParenTitle` (先頭の C 欠落) と、
  GUI が `MaxChapterNameLength` を書くのに CLI が `ChapterNameLength` を読む不一致。
  設定が保存されるようになって初めて実害が出るため、本 PR で直した

**この PR で直さず残した既知の穴** (別ステージで対応):

- `setConvertEnabled(true)` は変換 worker の `doInBackground` の finally からも呼ばれ、
  **EDT 外で Swing コンポーネントを触っている** (既存の穴)。
  `updateLibraryButtons()` は自分で EDT へ移して身を守っているが、根治はしていない
- `openPreview()` には `libraryOpening` に相当するフラグが無く、起動中に変換が終わると
  `updatePreviewButton()` でボタンが戻って二重起動できる。**C4-2b で揃える**

**(a) 変換完了後にプレビューを自動で開く (既定 OFF)**

- **既定は OFF**。今までどおり変換して終わる動作を変えない (下位互換)
- 設定の置き場所は `AozoraEpub3.ini` (`AozoraEpub3Applet.props`)。
  既存キーの命名 (`LastDir` / `UILang`) に合わせて `AutoPreview` とする
- **INI キーだけでは足りない。Swing 側にチェックボックスと保存処理が要る**
  (C4-2a で新設した**プレビュータブ**に置く + `props` への書き戻しは
  `saveProperties()` 側で行う — 棚と同じく全体設定であり、プロファイルには混ぜない)。
  UI 文言は ja/en 両方
- 発火点は `AozoraEpub3Applet.java` の「プレビュー対象を更新」箇所
  (`setPreviewTarget(outFile)`。行番号は動くのでメソッド名で探すこと)。
  **kindlegen 経路ではリネーム後に上書きされる**ため、自動オープンはリネーム完了後に行う
- CLI は明示の `--preview` があるので対象外とする (フラグ優先)

**C4-2b の実装結果 (2026-08-09)**

- **発火点は `setPreviewTarget()` ではなく `ConvertWorker.done()` にした。**
  変換は複数ファイルをまとめて処理するため、`setPreviewTarget()` から直接開くと
  ファイルの数だけタブが開く。`done()` は EDT で呼ばれ、kindlegen のリネームも
  済んでいるので、計画の「リネーム完了後に行う」も自然に満たす
- **開く対象は `previewTargetFile` ではなく専用の `autoPreviewTarget`。**
  前者は前回の変換結果が残っているだけの状態でも非 null になるため、
  「変換に失敗した / 対象が 0 件だった」回でも自動で開いてしまう。
  `autoPreviewTarget` は `doInBackground` の入口で捨て、**変換中の**
  `setPreviewTarget()` だけが更新し、`done()` で使って捨てる
- 中止された変換 (`convertCanceled`) の結果は開かない。
  複数ファイルの途中で中止した場合は、それ以前に成功した本も開かない (安全側)
- **`openPreview()` に `previewOpening` を入れて本棚と揃えた** (計画の「C4-2b で揃える」)。
  併せて `updatePreviewButton()` を `updateLibraryButtons()` と同じく
  EDT へ移すようにした (`setConvertEnabled(true)` が worker スレッドから呼ぶため)
- **ja / en の文言の取り違えをテストで塞いだ** (`I18nMessagesParityTest`)。
  キー集合の一致に加えて `{0}` などの引数の一致も見る。
  片方の言語にだけ足す事故は今後ビルドで落ちる
- `.NET` ポートへの移植は C4-2a と同じく不要 (Swing GUI の入口のみ)

レビューで見つかった、繰り返しやすい間違い (ゲート A=Codex / B=Opus / C=Fable):

- **kindlegen 経路の「出力ファイル」は一時ファイルである** (ゲート A・B)。
  `outFileOrg != null` のとき `outFile` は `kindle*.epub` で、変換直後の
  `setPreviewTarget(outFile)` はこれを指す。kindlegen が実行ファイル名の検証で
  `return` したり例外で抜けるとリネームまで届かず、`kindle12345.epub` を
  自動で開いてしまう。`setPreviewTarget(file, confirmed)` の第 2 引数で
  自動プレビューの対象から外し、リネーム後の呼び出しで確定させる
  (**手動のプレビューボタンは従来どおり一時ファイルを対象にする** —
  中身は変換済みの本そのものなので、見せない理由がない)
- **中止フラグは変換 1 回ぶんを表していない** (ゲート C)。
  `convertCanceled` は `convertFiles()` の先頭で false に戻る。
  URL を複数変換すると `convertWeb()` が URL ごとに `convertFiles()` を呼ぶため、
  1 件目で中止しても最後には false に戻っており、「中止した回は開かない」が破れる
  (ループが中止で break しないのは既存挙動)。消える前に
  `convertCanceledInWorker` へ写し、`done()` はこちらも見る
- **worker が書き EDT が読むフィールドは volatile にする** (ゲート B)。
  `done()` の呼び出し順から happens-before は成立しているが、
  既存の `running` に揃えて意図を示す
- **中止フラグは変換が終わってもクリアされない** (2 巡目、3 ゲートとも同じ指摘)。
  上の `convertCanceledInWorker` を足しただけでは、中止した回のあと `convertCanceled` が
  true のまま残り、次の回の `convertFiles()` 冒頭の写しが**前回の中止**を拾って
  成功した変換を中止扱いにしてしまう (`convertFiles()` を一度も通らない回では
  `autoOpenPreview()` が残留値を直接見る)。`ConvertWorker.doInBackground` の入口で
  `convertCanceled` も false に戻す。
  **フラグを 1 つ足すと、その初期化漏れという穴も 1 つ増える**という例
- **次に「変換 1 回ぶんの状態」が要るときは applet のフィールドに足さない** (ゲート C の設計意見)。
  初期化漏れが 2 巡続いた根因は、回ごとの状態を applet の可変フィールドに置いていること。
  `ConvertWorker` のインスタンスフィールド (生成時に必ず初期化される) へ寄せる。
  `convertCanceled` 本体は旧来コードが広く触るため現状維持でよい
- **本 PR の範囲外の既存バグを 1 件見つけた** (ゲート B): 起動引数のファイルを
  1 個ずつ別 worker で変換しており、複数指定するとタブが冊数ぶん開く。
  `docs/code-audit-followups.md` の項目 18 に記録した

**リリース前 todo** (ゲート C の指摘。Phase 2 完了後のリリース作業で行う):

- `README.md` / ユーザー向け docs に**プレビュータブそのものが未記載**
  (C4-2a の棚設定・「本棚を開く」も含む)。`AutoPreview` の既定 OFF もあわせて書く
- ja / en の両方を更新すること (`feedback_docs_sync`)

**(b) プレビュー画面から EPUB のフォルダを開く**

**実装済み (2026-08-08)。** `POST /p/{token}/api/book/{bookId}/reveal` +
`FileRevealer` + ビューアーの 📂 ボタン。

- **パスをリクエストから受け取らず、bookId から解決した EPUB のみを対象にする**
  (任意パスを開かせない)。`PathUtils` と同じ思想
- **Windows で `explorer /select,<path>` は使えない。**当初これで実装したが、
  実機で**ユーザーのマイドキュメントが開いた**。`ProcessBuilder` は空白を含む引数を
  丸ごと引用符で囲むため、Explorer が `"/select,D:\...\[テスト] 目次.epub"` という
  1 個の解釈不能な引数を受け取るため。Java からは引用の仕方を選べない。
  **親フォルダを `java.awt.Desktop.open(File)` で開く** (パスを API として渡すので
  空白や日本語で壊れない)。フォールバックは `explorer` / `xdg-open` にフォルダを渡す。
  macOS だけは `open -R` でファイルを選択状態にできる (argv が素直に渡るため)
- **存在しないパスでファイラを起動しない。**kindlegen 経路では EPUB を消してから
  展開済みのものを配信し続けることがあり、そのまま起動すると Windows は
  やはりマイドキュメントを開き、macOS の `open -R` は無言で何も開かない。
  サーバ側でフォルダの存在を確認して 404 を返し、`FileRevealer` でも二重に塞ぐ
- `.NET` ポートへ移植する際も上記 2 点をそのまま踏襲すること

参考にした先行実装 (2026-08-08 にソースを確認):

| | narou.rb | narou.rs |
|---|---|---|
| 実体 | `Helper.open_directory` がサーバ側で OS のファイラを起動 (Windows は `explorer "file:///<path>"`、mac は `open`、Linux は `xdg-open` 相当。`/select` は使わない) | `src/commands/folder.rs` が `narou_rs::compat::open_directory` を呼ぶ |
| 入口 | Web UI の `post "/api/folder"`。`select_valid_novel_ids` で **ID を検証しサーバ側でパス解決**。生パスは受け取らない | `resolve_target_to_id(target)` → `novel_dir_for_record` で **同じくサーバ側解決** |
| 保護 | 既定で LAN の私有 IP にバインド。Digest 認証は**任意設定** | 未確認 |

どちらも「ID を受けてサーバ側でパスを解決する」設計で、上記 (b) の方針と一致する。
本アプリは 127.0.0.1 固定 + トークン必須なので、保護は narou.rb より厳しい。

### Phase 3 — デバイスレイアウト枠 + 仮想ページ (R5)

- `preview/devices/*.ini` (Kindle PW / Kobo Glo / Kobo Clara / iPhone) の新設
- 実寸枠表示・グレースケール
- **仮想ページとページ送り** (上記のとおりデバイス枠とセットでないと成立しない)
- i18n 追加

規模感: Java 200 行 + JS/CSS 600 行。

### Phase 3+ 候補 — 常駐サーバと「プレビュー」タブ (2026-08-09 ユーザー提案)

C3 で本棚が入り、「変換結果の確認」から「PC 用ビューアー」へ用途が寄ってきたため、
**サーバを常駐させたい**という要望が出た。ただし常駐は寿命・セキュリティ・
設定の 3 面で設計が別物になるので、**先に効く 2 つを済ませてから**着手する。

**先に入れると常駐しなくても実用になるもの (推奨順)**

1. **読書位置の保存** (Phase 4 の「しおり / 読書位置の保持」と同じ項目)。
   タブを開き直せば続きから読めるなら、常駐の必要性はかなり下がる
2. **安定 URL** — 固定ポート + トークンの永続化。現状はポートもトークンも
   起動のたびに変わるので**ブックマークできない**。常用するならここが本丸

**常駐そのものに付いてくるもの**

| 項目 | 中身 |
|---|---|
| 設定 | **アプリで常駐する / しないを設定できること** (ユーザー要望)。既定は OFF |
| 起動導線 | トレイ常駐 (Swing `SystemTray`) と多重起動防止。ポートの奪い合いを避ける |
| 棚の鮮度 | 監視 (`WatchService`) か定期再スキャン。「起動時 1 回スキャン」の前提が崩れる |
| 展開キャッシュ | 生き続けるなら LRU と容量上限が要る (今はセッション終了で消える一時ディレクトリ) |
| セキュリティ | トークンを永続化すると URL がブラウザ履歴・同期に残る。漏れれば棚全体の閲覧権になる。<br>今は「毎回使い捨て」が効いているので、永続化するなら失効・再生成の口が要る |

**「プレビュー」タブへ足す設定** (タブ自体は C4-2a で新設済み)

タブは 9 枚目として既にある (`ui.tab.preview`、棚のフォルダと「本棚を開く」を収めた)。
**ここで新設を計画し直さないこと。**常駐が入るときに足すのは次の設定だけ:

- 常駐する / しない・固定ポート・再スキャンの間隔・展開キャッシュの上限
- 変換後の自動プレビュー (`AutoPreview`) は C4-2b で同じタブに入る
- 文言は `ui.tab.*` と同様 **ja / en の両方**に足す
  (`src/i18n/messages_ja.properties` / `messages_en.properties`。`feedback_docs_sync` と同様、
  片方だけ足さない)
- 設定の保存先は既存に合わせて `AozoraEpub3.ini` (`AozoraEpub3Applet.props`)。
  棚と同じく**全体設定に置く** (プロファイルには混ぜない)

### Phase 4 以降 (未着手・要検討)

- セピアテーマ
- `.kepub.epub` の挙動確認
- しおり / 読書位置の保持 (上記のとおり、常駐より先に入れる価値がある)
- アプリ内ウィンドウ表示の要否判断 (要ユーザー確認)

---

## テスト方針

`test/com/github/hmdev/preview/` に配置し、ネットワーク・ブラウザ起動に依存しない
決定論的ユニットテストとする。

- `EpubExtractorTest` — 正常展開、Zip Slip (`../` エントリ) の拒否
- `OpfParserTest` — container.xml → OPF → spine 順、`linear="no"` 除外、メタデータ取得
- `TocParserTest` — toc.ncx の階層構築、フラグメント保持、nav.xhtml フォールバック、
  landmarks nav を拾わないこと、kindle モードの `<nav id="toc">` を拾うこと
- `FontCatalogTest` — 推奨リストの実在フィルタ (環境非依存になるよう注入可能に設計)
- `EpubInspectionTest` — `<package version>` / `page-progression-direction` の抽出、
  manifest の media-type 別集計、埋め込みフォント本数のカウント
- `PreviewServerTest` — loopback bind、トークン不一致で 404、
  パストラバーサルで 404、Content-Type の付与、
  iframe の sandbox に `allow-scripts` が無いこと、`script-src 'none'` の付与、
  `api/session` が絶対パスを漏らさないこと、
  ファイル名の `+` が空白に化けないこと、壊れたエスケープで 400 を返すこと、
  設定 API の往復、
  他オリジンからの POST を 403 にすること (`Origin` / `Sec-Fetch-Site` / `Origin: null` /
  ポート違い)、両ヘッダとも無い POST は従来どおり通ること
- `PreviewSessionTest` — 遅延展開、二重展開しないこと、
  **実行中セッションの展開先を掃除で消さないこと**、持ち主の居ない残骸は消すこと
- `PreviewSettingsStoreTest` — 保存と読み込み、オブジェクト以外の拒否、サイズ上限
- `LibraryScannerTest` — 再帰スキャンと書誌の取得、**ディスクに何も展開しないこと**、
  `.epub` 以外を拾わないこと、壊れた 1 冊でスキャン全体を落とさないこと、
  表紙の 3 経路 (EPUB3 property / EPUB2 meta / 名前からの推測)、
  EPUB2 の meta が XHTML を指す場合に画像として使わないこと、
  ZIP に実在しない表紙を落とすこと、深さ上限、キャッシュの再利用と無効化
- `LibraryCoversTest` — グリッドに収まる大きさになること、縦横比の保持、
  元が小さい表紙を拡大しないこと、表紙なし / 壊れた画像 / 未対応形式で落ちないこと、
  画素数とバイト数の上限、キャッシュの再利用と ETag による無効化
- `PreviewServerTest` (本棚) — 一覧 JSON の内容、**絶対パスを漏らさないこと**、
  空の本棚、**本棚の登録が既定の本を奪わないこと**、サムネイルの Content-Type、
  ETag による 304、表紙なし / 未登録での 404、**一覧を出しただけでは展開しないこと**
- `LibraryIndexCacheTest` — 往復、null と空文字の区別、値に含まれるタブ・改行で
  列がずれないこと、壊れた行だけを捨てること、世代違いを丸ごと捨てること、
  他フォルダの記録が消えないこと、上限で古いものから溢れること

`Desktop.browse()` はヘッドレス CI で失敗するため、`PreviewLauncher` は
「サーバ起動まで」と「ブラウザ起動」を分離し、テストは前者のみを対象とする。

---

## 既知の制約

### 本文中のルート相対 URL は解決できない

本文 XHTML が `<img src="/images/a.jpg">` のように**先頭スラッシュ**で参照している場合、
ブラウザはサーバのオリジン直下 (`/images/a.jpg`) を要求する。
プレビューは `/p/{token}/book/{bookId}/...` 配下で配信しているため、
この要求はトークンにも書籍にも一致せず 404 になる。

**修正しない判断**とその理由:

- EPUB 3 は Content Document 内の参照を**相対 URL とすることを求めており**、
  絶対パス参照は仕様に適合しない。本アプリの出力も相対 URL のみ
- 解決するには (a) 配信時に本文を書き換える、(b) Referer から書籍を推定して
  オリジン直下でも配信する、のいずれかになる。
  (a) は本文改変で「実際の見え方を確認する」という目的と衝突し、
  (b) はトークンによる保護を Referer で迂回できることになり退行になる
- OPF の manifest href については、先頭スラッシュを
  EPUB ルート基準として解決する (`OpfPackage.resolve`)。
  こちらはサーバ側で完結するため対応済み

将来対応する場合は Phase 3 以降で、(a) を「表示専用の書き換え」として
明示的にオン/オフできる形にするのが妥当。

### プラットフォーム差 (Windows / macOS / Linux)

2026-08-08 の 3 ゲートレビューで洗い出した OS 依存の残差。
**「展開先ルートの外へ出さない」という安全性の保証は `PathUtils` が文字列段階で全 OS 同一に行う**
(`..` とドライブ修飾)。OS のパス解決に判定を委ねていた実装は CI で Linux だけ落ちたため修正済み。

一方、**ファイル名を表現できるかは OS 依存で、意図的に揃えていない**。
W3C EPUB 3.3 OCF はファイル名に `" * : < > ? \ |`・末尾ドット・制御文字を使ってはならない
(MUST NOT) と定めているが、Linux / macOS は実際には受け付けるため、
仕様違反の EPUB でも Linux では表示できている。
これを全 OS で一律に拒否すると「今まで読めていた本が読めなくなる」ので、次の扱いとする。

| 事象 | 挙動 | 実装 |
|---|---|---|
| その OS で表現できない名前 (`a?b.jpg` を Windows で) | 該当エントリのみ欠落 + `warn` ログ | `PathUtils.resolveInside` が null、`EpubExtractor` が skip |
| Windows 予約デバイス名 (`OPS/NUL`) | 書き込みが成功したように見えて実体が残らない → `warn` ログ | `EpubExtractor` の展開後 `Files.exists` チェック |
| 予約名ディレクトリ配下 (`OPS/NUL/x.jpg`) | 当該エントリのみ skip (以前は展開全体が失敗) | `createDirectories` は例外を投げずに何も作らないため、`isDirectory` で作成を確認 |
| 大文字小文字を区別しない FS での衝突 (`Text.xhtml` / `text.xhtml`) | 先勝ちで後を skip + `warn` (以前は無警告で後勝ち上書き) | `EpubExtractor` の畳み込みキー照合 |
| Unicode 正規化 (NFC/NFD) の揺れ | 吸収しない。href と ZIP エントリ名で正規化形が異なる EPUB は Linux で 404 になりうる | 未対応 |

### POST エンドポイントの Origin 検査 (CSRF) — 対応済み (2026-08-09)

2026-08-08 のレビューで指摘。当時サーバ内に `Origin` / `Host` / `Sec-Fetch-Site` の
検査は 1 件も無く、防御はパスに載せたトークン単独だった。単純 POST はプリフライトを
伴わないため、**トークンを知る第三者のページからクロスオリジンで POST を打てる**。
`reveal` の追加で影響が「ローカル閲覧」から**「プロセス (ファイラ) の起動」へ昇格**し、
加えて `bookId` は `b1` 連番 (`PreviewSession`) で推測が容易だった。

**対応**: `PreviewServer.handle` のルーティングで、POST と判定した直後に
`isAllowedPostSource()` を 1 回だけ通す。個々のハンドラに置くとエンドポイントを
足したときに漏れるため、経路を 1 箇所に絞っている。これで
`api/heartbeat` / `api/bye` / `api/settings` / `api/book/{id}/reveal` が一律に守られる。
不一致は **403** を返す。

判定は 2 つのヘッダを**独立に**見て、どちらか一方でも他所を指していたら拒否する。
いずれも Forbidden header name なのでページの JavaScript からは詐称できない。

| ヘッダ | 受け付ける値 |
|---|---|
| `Sec-Fetch-Site` | `same-origin` / `none` (`cross-site` / `same-site` は拒否) |
| `Origin` | `loopbackOrigins()` が列挙する自分自身のオリジンのみ |

**両方とも無い場合は許可する。** ブラウザは GET / HEAD 以外では常に `Origin` を付ける
(Fetch 仕様) ため、無いということはブラウザ発ではない。CSRF は被害者のブラウザを
踏み台にする攻撃なので、ブラウザ以外からの POST はこの脅威の対象外であり、
弾いても防御にはならない (ローカルでコードを実行できる相手には元より意味がない)。
一方で弾くと curl / `java.net.http` からの利用が壊れる。

**Origin はホスト名を解決せず表記を列挙して比較する** (`loopbackOrigins`)。
`InetAddress.getByName(origin のホスト)` で判定すると、攻撃者が指定した文字列で
名前解決が走ることになる。ブラウザに渡すのは `urlHost()` 由来の 1 つだけだが、
URL はログにも出るためユーザーが `localhost` で開き直すことがある。そこで
`urlHost` 由来 / `localhost` / `127.0.0.1` / `[::1]` の 4 表記 (実ポート付き) を許可する。
`Set.of` は重複を許さず、bind 先が IPv4 のとき `urlHost` が `127.0.0.1` と衝突して
落ちるため `Set.copyOf(List.of(...))` を使っている。

ビューアー側 (`viewer-*.js`) の変更は不要。`fetch` も `sendBeacon` も同一オリジンなので
ブラウザが `Origin` と `Sec-Fetch-Site: same-origin` を自動で付ける。

**DNS リバインディングは対象外とした**。攻撃者が自ドメインを 127.0.0.1 に再解決させても、
`/p/{token}/` の UUID トークンとランダムポートの両方を知らなければ何も読めない。
`Host` ヘッダ検査を足しても、この構成では得られる防御が無い。

### 残件: 推奨フォントリストが Windows 実測のみ

`FontCatalog` の推奨フォント判定は `installed.contains()` の完全一致で、
Windows 11 の実測フォント名に基づいている。macOS の `ヒラギノ明朝 ProN W3` 等では
1 件も一致せず `getDefaultBody()` / `getDefaultMincho()` が null になり、
推奨欄が空になる可能性がある (mac / Linux 実機未検証)。
実機で確認し、OS ごとの候補名を持たせるか、部分一致に緩めるかを決めること。

## 落とし穴 (実装時に踏まないこと)

- **`file://` で直接開かない** — フォントと XHTML MIME で破綻する
- **Kindle プレビューの意味** — プレビューできるのは変換元 EPUB であり
  kindlegen 後の mobi/KFX ではない。UI 注記が必要
- **`linear="no"`** を除外しないと章順がズレる
- **landmarks nav を目次として拾わない** (F4)
- **`@ＭＳ 明朝` の扱いを断定しない** (F1) — Windows の Chrome は解決するという実測がある。
  「ブラウザでは無視される」とも「実機と同じ」とも書かない。言えるのは
  「閲覧環境のフォント次第で、実機の既定フォントとは一致しない」まで
- **vertical-rl の `scrollLeft` 符号** — CSSOM 仕様では vertical-rl / RTL の
  スクロール原点は右端にあり `scrollLeft` は 0 〜 負値を取る。符号を直接計算せず
  `scrollBy()` に相対値を渡し、スクロール量が変化したかで端を検出する
- **ダークモードで `filter: invert()` を使わない** — 挿絵確認が壊れる
- **インスペクタで宣言値と実効値を混ぜない** (R6) — F1 のとおり両者は食い違う。
  「CSS にこう書いてある」と「ブラウザがこう解釈した」を別欄にする
- **`<package version>` は "3.0" 固定が正しい** — EPUB 3.3 でも `version="3.0"`。
  インスペクタで "3.3" でないことを異常として表示しない
  (`memory/feedback_epub_package_version.md` 参照)
- **本棚で全冊を先に展開しない** — ディスクと時間を浪費する。遅延展開必須
- **`AozoraEpub3Applet.java` の再肥大** — preview パッケージ側にロジックを置く規律を守る
- **一時ディレクトリの削除失敗** — Windows でファイルハンドルが残る場合があるため、
  削除失敗を致命エラーにせず起動時掃除で回収する

---

## 決定事項 (2026-08-08 ユーザー確認済み)

1. **レンダリング方式は「既定ブラウザで開く」** — アプリ内ウィンドウ表示は Phase 4 以降の検討事項
2. **Phase 1 の範囲は R0 + R1 + R2 + R4 + R6** — ビューアーシェル内で完結する要件をまとめる
3. **Phase 2 = 本棚 (R3)、Phase 3 = デバイス枠 (R5)** — 日常の使い勝手を優先
4. **フォントは OS インストール済みのみを列挙する** — 配布サイズを増やさない。
   推奨フォントが 1 つも無い環境ではブラウザ既定にフォールバックし、その旨を UI に表示する

### 実装者判断で確定させた細部 (再確認不要)

- ダークモードは 3 状態 (システム追従 / ライト / ダーク)、`localStorage` に保持
- 本文のダーク化は CSS 上書きで行う (`filter: invert()` は挿絵が壊れるため不採用)
- CSS 表示にシンタックスハイライトライブラリは導入しない (依存ゼロ方針)
- CLI `--preview` は heartbeat が途絶えるか Ctrl-C まで待機する
  (当初は Ctrl-C のみとしていたが、ブラウザを閉じた後もプロセスが裏に残るため変更)
- 本棚のスキャン既定は GUI 出力先フォルダ、サブフォルダ再帰は ON (深さ上限を設ける)
- デバイスプロファイルは `preview/devices/*.ini` を新設 (`presets/*.ini` は流用しない)

---

## 起票: CLI 変換でも ini の AutoPreview を尊重する (2026-08-11、v1.5.1 対象) — ✅ 実装済み

**実装 (2026-08-11、案 A)**: `AozoraEpub3.java` のバッチ変換後、`-preview` 指定が
無い場合に `SettingDefaults.getBoolean(props, "AutoPreview")` を見て、有効なら
`buildAutoPreviewCommand()` で自分自身を `-cp java.class.path` + `-preview <EPUB>` の
別プロセスとして起動し、待機せず終了する (`spawnDetachedPreview()`)。
`AutoPreview` は `SettingDefaults` の boolean 表に追加し、GUI 側の読み出しも表経由に統一。
narou.rb は jar と同じフォルダの `AozoraEpub3.ini` を使う (docs/narou-setup.md §7 補足) ため、
ini 解決順序の懸念は無かった。子プロセスは既存の `-preview` 経路に入るため再帰しない
(`-preview` + .epub 入力は ini 読み込み前に previewFiles で return する)。
実機確認: 変換親プロセスは 1 秒で exit 0、子プロセスが
`java -cp <classpath> AozoraEpub3 -preview <epub>` で起動。
テスト: `test/AozoraEpub3AutoPreviewTest.java`。以下は起票時の記録。

**要望** (ユーザー 2026-08-11): GUI の「エンコード後にプレビュー」チェック
(全体設定 `AozoraEpub3.ini` の `AutoPreview` キー) を入れておけば、CLI 変換でも
`-preview` フラグなしでプレビューが開いてほしい。narou.rb / narou.rs が
`-preview` フラグを付けて呼んでくれることは期待できないため、
**呼び出し側の変更なしに ini だけで有効化できる**ことが要件。

**現状**:
- CLI の `-preview` は実装済み (v1.5.0)。入力が .epub のみなら変換なしで表示も可能
- ただしプレビュー判定は `-preview` / `-library` フラグのみ (`AozoraEpub3.java:146`)
  で、ini の `AutoPreview` は GUI 専用 (`AozoraEpub3Applet.java:2525, 4706`)

**設計上の論点 — ブロッキング**:
- 現行 CLI プレビューは「heartbeat 途絶 (ブラウザタブを閉じる) か Ctrl-C まで待機」する。
  この挙動のまま `AutoPreview` を CLI に配線すると、narou.rb のバッチ変換
  (複数作品の連続変換) が 1 冊ごとにブラウザを閉じるまで停止する
- よって **ini 起動時は非ブロックが必須**。候補:
  - **案 A (推奨)**: 自分自身を `-preview <生成EPUB>` 引数で別プロセスとして spawn し、
    親 (変換プロセス) は即終了する。プレビューサーバーは子プロセスが持つため
    heartbeat 設計をそのまま流用できる。多重起動時のポート衝突は
    PreviewServer の既存のポート割り当てロジックに従う
  - 案 B: 変換プロセス内で開いて待機しない (サーバーごと即死するため表示が壊れる。不採用)
  - 案 C: narou.rb 側の変換後 hook に任せる (呼び出し側変更が必要になり要件に反する)
**設計上の論点 — バッチ変換時のサーバー/ポートの扱い (2026-08-11 調査)**:
- 現行実装に**プロセスをまたぐ引き継ぎ機構はない**。ポートは
  `PreviewServer.java:136` の `new InetSocketAddress(loopback, 0)` で毎回 OS 任せ
  (衝突しない代わりに毎回変わる)。`PreviewLauncher.preview()` の
  「既存サーバーへ本を追加」(`current` static) は**同一 JVM 内限定**
- よって案 A × narou.rb バッチ N 冊 = 子プロセス N 個・サーバー N 個・タブ N 枚。
  プロセスとポートは heartbeat (タブを閉じたら自滅) で自動回収されるため実害は
  タブ枚数のみ
- バックグラウンドタブの heartbeat 間引き対策 (タブ単位の生存管理 + 5 分猶予 +
  `visibilitychange`/`pageshow`/`focus` での即時送信、本書 §終了条件参照) は
  PreviewServer 側の実装なので、**spawn した子プロセスにも追加実装なしで乗る**。
  タブが背面に積まれても誤検知で子プロセスが死ぬことはない
- **v1.5.1 は「毎回新規」で割り切る (2026-08-11 方針)**。既存サーバーへの
  引き継ぎ型は (1) ポート + 認証トークンを書いた発見ファイル、(2) 外部から
  `session.addBook` を呼ぶ HTTP API、(3) localhost の他プロセス/悪意ページ対策の
  トークン必須化、が必要でパッチの粒度を超える。発見ファイル不在時は新規起動に
  フォールバックできるため、後付けしても互換性は壊れない — **v1.6 改良候補**

**実装箇所の見込み**:
- `AozoraEpub3.java:146` の preview 判定に `"1".equals(props.getProperty("AutoPreview"))` を追加
  (プロパティ読み込み後に判定を移す必要あり)
- 非ブロック spawn の実装 (`ProcessBuilder` で `java -jar <自jar> -preview <epub>`)
- GUI との二重起動 (GUI が既にプレビューサーバーを持っている場合) の挙動確認
- ドキュメント: `docs/narou-setup.md` + `docs/en/narou-setup.md` をペア更新
  (feedback_docs_sync)
