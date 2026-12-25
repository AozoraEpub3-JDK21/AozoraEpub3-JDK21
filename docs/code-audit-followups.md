# コード監査 follow-ups (2026-07-23)

`src/` 全体を対象としたコード監査（リソースリーク / パストラバーサル / 例外処理 / ネットワーク処理 / 文字コード / 状態リセット）で検出した残件の追跡ドキュメント。

親計画: [`modernization-plan.md`](modernization-plan.md) — 本ドキュメントの項目はステージ 0B 系（防御的コーディング）の追加分として扱う。

監査範囲・除外条件:

- 0B-4c (PR #30〜#35) で `/* 意図的: <理由> */` コメントを付与済みの空 catch は対象外
- ビルド・テストは実行せず、コード読解のみで判定（各項目の「状態」欄で実装後に更新する）

## 対応状況サマリ

| # | 深刻度 | 概要 | 状態 | PR |
|---|--------|------|------|-----|
| 1 | 🔴 高 | Web ページ由来 href / img src によるパストラバーサル | ✅ 対応済 | #38 |
| 2 | 🔴 高 | `Epub3Writer.write()` の例外握り潰しで失敗が成功扱い | ✅ 対応済 | #39 |
| 3 | 🟡 中 | 失敗・キャンセル時に入力 `src` が未クローズ | ✅ 対応済 | #39 |
| 4 | 🟡 中 | `ImageInputStream` / `ImageOutputStream` 未クローズ | ✅ 対応済 | #40 |
| 5 | 🟡 中 | レガシー `URL.openStream()` 3 箇所にタイムアウトなし | ✅ 対応済 | #40 |
| 6 | 🟡 中 | URL サニタイズ regex が文字クラス欠落で実質無効 | ✅ 対応済 | #40 |
| 7 | 🟢 低 | 0B-4c 監査漏れの空 catch 2 件 | ❌ 誤検出（対応不要） | #41 |
| 8 | 🟢 低 | `new FileReader` のデフォルトエンコーディング依存 | ✅ 対応済 | #41 |
| 9 | 🟡 中 | パスなし URL 入力で `StringIndexOutOfBoundsException` | ✅ 対応済 | #41 |
| 10 | 🟢 低 | `getTextInputStream` の null 戻りで NPE | ✅ 対応済 | #41 |
| 11 | 🟢 低 | ソース内コメントの文字化け（ログ文字列を含む） | ✅ 対応済 | #41 |
| 12 | 🟢 低 | Windows 予約デバイス名でキャッシュが毎回無効化される | ✅ 対応済 | #42 |
| 13 | 🟡 中 | 制御文字・末尾空白のパスセグメントで `InvalidPathException`（変換全体が中断） | ✅ 対応済 | #44 |
| 14 | 🟢 低 | 青空 zip 直接 DL 経路の `replaceInvalidFileChars` が `:` と制御文字を除去しない | ✅ 対応済 | #45 |
| 15 | 🟡 中 | 出典 URL の `<a href>` に縦中横注記が混入しリンクが機能しない | ✅ 対応済（Java 側） | #47 |
| 16 | 🟡 中 | CLI `-url` に zip / txtz / rar の URL を渡すと変換できない | ✅ 対応済 | #51 |
| 17 | 🟡 中 | タイトルページの外字画像が `<img src="null"/>` になる | ✅ 対応済 | #49 |
| 18 | 🟢 低 | 起動引数のファイルを 1 個ずつ別 worker で変換してしまう（並走） | ❌ 未対応 | — |
| 19 | 🟢 低 | エピソード URL の組み立てが 4 か所に重複している | ❌ 未対応 | — |
| 20 | 🟢 低 | 章タイトルページの「柱」注記が未対応で、作品名が本文と目次に漏れる | ✅ 対応済（2026-10-11、narou.rb と同じ柱にし、目次の名前に使わない） | #146 |
| 21 | 🟡 中 | カクヨムの TOC キャッシュ衝突で新着話を取り逃す | ✅ 対応済 | — |
| 22 | 🔴 高 | CLI で変換すると章見出しが目次に入らない（GUI 既定値との乖離） | ✅ 対応済 | — |
| 23 | 🟢 低 | `ChapterPattern=1` で `ChapterPatternText` が無いと章パターンが null になる | ✅ 対応済 | — |
| 24 | 🟡 中 | 目次以外にも GUI / CLI の既定値ドリフトが残る（`TocVertical` / `PageBreak` / `FitImage` ほか） | ✅ 対応済 | — |
| 25 | 🟡 中 | `GothicUseBold` のキー名タイポ / `BodyMarginUnit` の連結不正 / CLI 未配線の GUI 設定 | 🔶 一部対応（タイポ + `AutoMarginPadding` 上書き + margin 単位連結を修正） | #80 |
| 26 | 🟡 中 | CLI の ini 探索がカレントのみで、配布フォルダ外から実行すると同梱 ini が無視される | ✅ 対応済 | — |
| 27 | 🟢 低 | jar パス導出がクラスパス区切り・パス区切りとも固定文字で環境非対応 | ❌ 未対応（記録のみ） | — |
| 28 | 🟡 中 | 青空文庫 HTML URL 変換で表題が二重になる（SERIES と TITLE が同一マッチ） | ✅ 対応済 | #80 |
| 29 | 🔴 高 | i18n 一括置換の事故で GUI 生成コードが破損（表題ページ横書きが保存されない / 余白パネル合体 / `margin: em`） | ✅ 対応済 | — |
| 30 | 🟢 低 | 表紙コンボの選択が ini に保存されない / 多言語ラベルのまま保存（言語切替で復元できない） | ✅ 対応済 | — |
| 31 | 🟢 低 | `PreviewServerTest` が win の台で時々 2 件ハング/失敗（起きる条件は未特定。版だけでは決まらない）。HTTP_2 の HttpClient が GET の後の POST の本文を送らないのが原因（`readNBytes` ではない） | ✅ 対応済（試験の client を HTTP_1_1 に固定）。サーバ側の読み込みの時間上限は未対応（任意） | — |
| 32 | 🔴 高 | ※ と 《》 の外字注記が混在すると `isEscapedChar` のパリティ判定が誤り、行末までの本文が消失（`-t 3` で見出しが表題になると変換全体が異常終了）— upstream issue #34 | ✅ 対応済（2026-10-11、内部エスケープを ※ から \u0001 に分けた） | — |
| 33 | 🟡 中 | 同じ長さのルビで 4バイト文字（サロゲートペア）が 2 つの `<ruby>` に分断され、単独サロゲートが残る | ✅ 対応済（2026-10-11、親文字を字で数え、4バイト文字の対と異体字セレクタを基底字ごと 1 字にする） | — |
| 34 | 🟡 中 | 縦書きの「左右中央」ページ（章の中扉・表題ページ）が Thorium Reader・Apple Books で右端に寄る。表の `width:100%` が効かず細い列に縮むのが原因 | 🔶 一部対応（1 列・1 ページに収まる中扉だけ横書きの親＋縦書きのブロック。長い節・ページ左・表題ページは従来の表） | — |
| 35 | 🟡 中 | `-t 0`（表題→著者名）で表題・著者の後に空行が無く本文が 4 行以下だと `IllegalStateException: No current entry` で変換全体が異常終了し、EPUB が残らない | 🔶 一部対応（異常終了は #109 で解消。本文の先頭が表題に飲まれたら、直し方つきで警告する。読み方は変えない） | #109 |
| 36 | 🟡 中 | 外字の `［` `］` はエスケープされず、`※［＃U+FF3B］` などが裸の括弧になって注記を開閉する | ✅ 対応済（2026-10-11、外字の［］を非文字 U+FDD0/FDD1 に置き換え、出力で戻す） | — |
| 37 | 🔴 高 | 前方参照注記の対象がエスケープ済みの `》` で終わると `getTargetStart` が -1 を返し、`StringIndexOutOfBoundsException` で変換全体が異常終了する | ✅ 対応済 | — |
| 38 | 🔴 高 | 前方参照注記の直後のルビが閉じていないと `replaceChukiSufTag` の `indexOf("》")` が -1 になり、変換全体が異常終了する | ✅ 対応済 | — |
| 42 | 🟡 中 | GUI の設定が Windows のサインアウト・シャットダウンで保存されない / ini を書く途中で殺されると壊れる | 🔶 一部対応（窓が手前から外れたときにも保存。窓が手前のまま終わる道もこれで保存されると実測）。書きかけの ini、GUI と CLI の上書きは未対応 | — |
| 43 | 🟡 中 | EPUB の改行がテンプレートの置き場・git の設定・ビルドした台で変わり、1 冊の中でも CRLF と LF が混ざる | ✅ 対応済（出力を LF にそろえる）。.NET ポートは後追い | — |
| 44 | 🔴 高 | 画像だけの本（画像の zip など）を変換すると、テンプレートが見つからずに失敗する（v1.6.1 の CLI で確認。GUI も同じ経路） | ✅ 対応済（`Epub3ImageWriter` も `mergeTemplate` を通す） | — |
| 45 | 🟡 中 | サイト定義を「ホスト名:ポート」のフォルダで探すため、Windows ではポート付きのサイトを定義できず、Web 変換の結合テスト 59 件が走らない | ✅ 対応済（ホスト名で探す）。.NET ポートは後追い | — |
| 46 | 🟡 中 | Web 変換がサイトの文字（作品名・章題・本文）の「［＃」を逃がさず、注記の始まりとして読まれる（柱が閉じない・字が消える） | ✅ 対応済（題名の「［＃」は全部逃がす。本文は narou.rb と同じく逃がさない）。.NET ポートは後追い | internal #38 |
| 47 | 🟡 中 | Web 変換の話の題・章の題の数字が narou.rb と違い、「1,000」が「１,」と縦中横の「000」に割れる | ✅ 対応済（narou.rb の決まりに合わせた）。.NET ポートは後追い | internal #43 |
| 48 | 🟢 低 | プレビューを始めるたびの残骸の掃除が、一時フォルダの全部を OS に問い合わせていて、物の多い台で遅い（win で 2.4 秒。PreviewServerTest 105 件が 260 秒） | ✅ 対応済（名前で先に絞る。掃除の途中のエラーでプレビューの開始が失敗するのも直した） | internal #29 |
| 49 | 🟢 低 | PreviewServerTest が win の JDK 21 で 10 回に 1 回ほど 1 件落ちる（POST の本文が要求の行の頭に付く。JDK 25 では 30 回とも起きない） | 🔶 原因未確定（送る側の JDK 21 の HttpClient が濃い。サーバの読み残しは試験で否定し、`PreviewServerKeepAliveTest` で固定。利用者には当たらない） | internal #29 |
| 50 | 🟡 中 | 出力の拡張子が Kindle（.mobi）のとき、本棚の ＋・⟳・ランキングの「落とす」が「kindle（.mobi）の出力は本棚からは作れません」で止まり、何をすれば落とせるのかが書いていない | ✅ 対応済（文言に原因と直し方を書いた。押す前に知らせるのは置く） | — |
| 51 | 🔴 高 | カクヨムの章扉・目次の章題が、次の章の最初の話の題になる（作品による。章外のプロローグが最後の章に入ることもある） | ✅ 対応済（章題を `Chapter:ID` の項目から読み、章の項目の `{…}` の中だけを見る）。.NET ポートは章を作らないので該当なし | — |

---

## 🔴 高

### 1. Web 小説ページ由来 href / img src によるパストラバーサル（任意ファイル書き込み）

**場所**

- `src/com/github/hmdev/util/CharUtils.java:196` — `escapeUrlToFile`（監査時の `:178` から PR #42 で移動）
- `src/com/github/hmdev/web/WebAozoraConverter.java:897` / `:998` — 章キャッシュファイル生成
- `src/com/github/hmdev/web/WebAozoraConverter.java:1621` — 挿絵ファイル生成
- `src/com/github/hmdev/web/WebAozoraConverter.java:430` — 既存の `safeDstFile`（本文 txt にのみ適用）

**何が起きるか**

`escapeUrlToFile` は `?` `&` を `/` に、`: * | < > " \` を `_` に置換するだけで、**`..` セグメントと `/` を除去しない**。
章リンクは `href.attr("href")` の生値を連結して生成される（`WebAozoraConverter.java:825-835`）ため、取得先サイトが改ざんされている / 悪意あるサイトの場合に
`href="../../../../Users/x/AppData/..."` や `<img src="http://host/../../evil">` を返すと、
`cacheFile()`（`:2740-`、`mkdirs` + レスポンス本体書き込み）が **cachePath / dstPath 外の任意パスにファイルを作成・上書き**する。

PR #22/#23 で導入した `safeDstFile()` は本文 txt にしか適用されておらず、章キャッシュ・画像の 2 経路は未防御。

**修正方針**

- `chapterCacheFile` / `imageFile` の生成を `safeDstFile` 相当の normalize + `startsWith(base)` 検証に通す
  （`safeDstFile` は `dstPath` 固定なので、base を引数に取る形へ一般化する）
- `escapeUrlToFile` で `..` セグメントを `_` 化する多層防御も併用
- 回帰テスト: `..` を含む href / img src を持つ HTML フィクスチャで、base 外に書き込まれないことを検証

### 2. `Epub3Writer.write()` が全例外を握り潰し、失敗しても「変換完了」と報告される

**場所**

- `src/com/github/hmdev/writer/Epub3Writer.java:1130-1131` — `catch (Exception e) { logger.error(...) }` のみで再スローなし
- `src/AozoraEpub3.java:545-548` — 直後に「変換完了」をログ出力

**何が起きるか**

ディスクフル・テンプレートエラー・画像破損などで EPUB 出力が途中失敗しても `write()` は正常リターンし、
呼び出し側 `convertFile` は成功として扱う。結果として **壊れた .epub が成功として残り**、CLI 終了コードも 0 のまま。
narou.rb 連携では破損 EPUB が成功扱いで取り込まれる。

**修正方針**

- catch で再スロー（または失敗を boolean / 例外で伝播）
- 失敗時は出力途中の epubFile を削除
- CLI は非 0 終了コードを返す
- GUI 経路（`AozoraEpub3Applet`）でエラーダイアログ / LogAppender に確実に出ることを確認する

**注意**: 終了コードの変更は narou.rb 連携の外部インタフェース変更にあたる。
narou.rb 側は AozoraEpub3 の終了コードを見て成否を判定するため、
「今まで成功扱いだった失敗ケースが失敗になる」という**意図した振る舞い変更**である点をリリースノートに明記すること。

**リリースノート記載事項**（PR #39 で確定。**PR #43 で `RELEASE_NOTES.md` の「未リリース（v1.3.7-jdk21 予定）」節に転記済み** — リリース時はその節をバージョン節へ書き換えるだけでよい）:

- **CLI の終了コードが変わります。** 変換に失敗した場合、これまで常に `0` を返していたのが `1` を返すようになります。
  narou.rb は終了コードで成否を判定するため、**これまで「成功」として取り込まれていた破損 EPUB が失敗として扱われる**ようになります。
  これは意図した変更です。誤検知（従来どおり成功すべき変換が失敗扱いになること）が起きないことは、
  画像デコード失敗・表紙取得失敗・不審アーカイブエントリなどが従来どおり局所的に握り潰されることを確認して担保しています。
- **変換に失敗した場合、出力途中の壊れた `.epub` は削除されます**（従来は残っていました）。変換をキャンセルした場合も同様です。
- `-h` / `--help` は終了コード `0`、`-i` の ini 不在・`-d` の出力先不在・入力ファイル不在は `1` を返します。

**訂正（PR #43、実測）**: 当初「引数なしは `1`」としていたが誤り。JAR の `Main-Class` は `AozoraEpub3Applet`（GUI）であり、
`java -jar AozoraEpub3.jar` を引数なしで実行すると **GUI が起動する**（終了コードは CLI の成否と無関係）。
`1` を返すのは `AozoraEpub3` クラスを直接起動した場合（`java -cp AozoraEpub3.jar AozoraEpub3`、narou.rb の呼び出し形式）。
なお `java -jar` 経由でも引数を渡した CLI 実行では終了コードは正しく伝播する（成功 `0` / 入力不在・ini 不在・出力先不在 `1` を実測確認）。

**narou.rb 側の実装確認（PR #43、narou 3.9.1 の実ソースで確認）**:

`lib/novelconverter.rb:177-200` が `java ... -cp AozoraEpub3.jar AozoraEpub3 ...` を実行し、`res[2].success?`（終了コード 0）で成否を判定する。
同 `:193-194` に「AozoraEpub3はエラーだとしてもexitコードは0なので、失敗した場合はjavaが実行できない場合と確定できる」というコメントがあり、
**非 0 をすべて「Java が動かなかった」と解釈**して `JavaがインストールされていないかAozoraEpub3実行時にエラーが発生しました` を表示する。

- **成功パスは不変**: 実測で終了コード `0` + stdout に `変換完了` を 1 回出力（narou.rb が見る両方の signal を維持）
- **失敗時も破壊的ではない**: narou.rb は非 0 を正しくハンドルして `:error` を返す。直前に `stream_io.puts res` で AozoraEpub3 の出力をそのまま表示するため真因は見える
- **旧実装の穴**: narou.rb には stdout をスキャンする二次的な安全網（`:214` の `error_list` と `:233` の `変換完了` 判定）もあるが、**stdout しか見ない**。
  旧実装の握り潰しは `logger.error` 経由で slf4j-simple の既定出力先である **stderr** に出ていたため、この安全網では捕まえられなかった（`LogAppender` は stdout）。今回塞いだのはこの穴
- **誤検知リスクは実質ゼロ**: `convertFile` が false を返すのは (a) zip 内に txt がない、(b) `epubWriter.write()` が例外、(c) キャンセル、の 3 つのみ。
  narou.rb は .txt を渡し CLI はキャンセルしないため、(b) の真の出力失敗しか該当しない
- **残る実害はメッセージの分かりにくさのみ**（narou.rb 側の問題でこちらからは直せない）。README / `docs/usage.md` / `docs/narou-setup.md` / `docs/index.md`（各 ja/en）に FAQ として記載済み

**#2 の記述の訂正（PR #43、実装確認）**: 上の「何が起きるか」で失敗要因として挙げた
「ディスクフル・テンプレートエラー・**画像破損**」のうち、**画像破損は失敗要因ではない**。
`src/com/github/hmdev/image/ImageUtils.java:392-395` が `writeImage()` 全体を `catch (Exception)` で包み、
`LogAppender.println("画像読み込みエラー: ...")` を出すだけで再スローしないため、
画像が壊れていても `Epub3Writer.write()` は失敗せず終了コードは `0` のまま（これは「誤検知が起きない」ことの担保そのものでもある）。
ユーザー向けドキュメントでは失敗要因を「ディスクの空き容量不足 / 出力先の書き込み権限」に限定した。

**`narou convert -v` は失敗時に効かない（PR #43、実ソース確認）**: narou.rb は終了コードが 0 以外だと
`novelconverter.rb:195-200` で `return :error` するため、verbose 出力ブロック（`:218-223`）に到達しない。
ただし `:197` の `stream_io.puts res` が `[stdout, stderr, Process::Status]`（`lib/helper.rb:393`）を全文表示するため、
**`-v` なしで真因を確認できる**。

---

## 🟡 中

### 3. EPUB 出力失敗・キャンセル時に入力 Reader が閉じられない（Windows でファイルロック残留）

**場所**

- `src/com/github/hmdev/writer/Epub3Writer.java:961` — `src.close()` は成功経路のみ
- `src/com/github/hmdev/writer/Epub3Writer.java:625` / `:686` — `canceled` による早期 return
- `src/com/github/hmdev/writer/Epub3Writer.java:1132-1143` — finally 節は `zos` しか閉じない

**何が起きるか**

変換キャンセルや途中例外で `src`（txt の場合 `Files.newInputStream` 直結）が未クローズのまま残る。
Windows では入力 txt がロックされ、削除・再変換に失敗し得る。

**修正方針**

finally 節で `src` もクローズする。#2 と同一ファイル・同一 try/finally を触るため、**#2 と同じ PR にまとめるのが自然**。

### 4. `ImageInputStream` / `ImageOutputStream` 未クローズ（ImageIO ディスクキャッシュの一時ファイル滞留）

**場所**

- `src/com/github/hmdev/info/ImageInfo.java` — `getImageInfo` の `createImageInputStream`
- `src/com/github/hmdev/image/ImageUtils.java` — `writeImage` の `createImageOutputStream`（png / jpeg の 2 箇所）

**何が起きるか**

`ImageIO.createImageInputStream(is)` の戻り値 `iis` を `close()` していない。
ImageIO はデフォルトで `FileCacheImageInputStream`（temp ファイル）を作ることがあり、
大量画像を含む書籍の変換で一時ファイル / FD が GC 任せで滞留する。

**修正方針**

`try (ImageInputStream iis = ...)` にする。`iis.close()` は引数の `is` を閉じないため、呼び出し側のストリーム所有権に影響しない。

**追記（PR #40）**: 同根でより高頻度な漏れが `src/com/github/hmdev/image/ImageUtils.java:413` / `:417` にあった。
`imageWriter.setOutput(ImageIO.createImageOutputStream(zos))` も未クローズで、**画像 1 枚ごとに**
`FileCacheImageOutputStream` の temp ファイルが滞留していた。`FileCacheImageOutputStream.close()` も
引数の `zos` は閉じない仕様のため、同じく try-with-resources 化して対応した。

### 5. レガシー `URL.openStream()` にタイムアウトなし（無限ハング）

**場所**

- `src/com/github/hmdev/writer/Epub3Writer.java:701` — 表紙 URL 取得
- `src/AozoraEpub3Applet.java:4189` — 青空文庫 zip ダウンロード
- `src/com/github/hmdev/image/ImageUtils.java:89`

**何が起きるか**

HttpClient 移行済みの経路（`WebAozoraConverter` / `NarouApiClient` は connect 10s / request 30s 設定済み）と異なり、
この 3 箇所は `URLConnection` デフォルト（タイムアウト無制限）。応答しないサーバで**変換スレッドが永久にブロック**する。

**修正方針**

共有 `HttpClient` 経由に統一するか、`URLConnection` に connect / read タイムアウトを設定する。
定数はマジックナンバーにせず、既存の HttpClient 設定と同じ値（10s / 30s）を共有定数化する。

### 6. URL サニタイズ regex が文字クラスになっておらず実質無効

**場所**: `src/AozoraEpub3Applet.java:4180`

**何が起きるか**

```java
urlString.substring(...).replaceAll("\\?\\*\\&\\|\\<\\>\"\\\\", "_")
```

`[ ]` が無いため、リテラル連続文字列 `?*&|<>"\` にしかマッチしない。個々の禁止文字は置換されず、
`?` 等を含む URL で Windows のファイル作成が例外になる。
直後に `new File(urlPath).getName()` を使うためトラバーサルには直結しないが、サニタイズ意図が機能していない。

**修正方針**: `replaceAll("[?*&|<>\"\\\\]", "_")` に修正。

---

## 🔴 高（追加分）

### 22. CLI で変換すると章見出しが目次に入らない — ✅ 修正済み

**発見**: 2026-08-09、青空文庫の実変換 dogfood 中。**GUI では正常、CLI だけの問題**。

**再現**（宮沢賢治『銀河鉄道の夜』。底本に `［＃「一、午后の授業」は中見出し］` 形式の中見出しが 9 個ある）:

```bash
java -jar AozoraEpub3.jar -of -d out -url https://www.aozora.gr.jp/cards/000081/files/456_ruby_145.zip
```

- 目次項目は **1 件（表題のみ）**。本文 XHTML には `<div class="chap2">` が 9 個あるのに目次に載らない
- 同じ ini に `ChapterName=1` / `ChapterH=1` / `ChapterH1=1` / `ChapterH2=1` / `ChapterH3=1` を足すと **10 件（表題 + 9 章）** になり正常

**原因**: `src/AozoraEpub3.java` の目次設定はすべて ini から読む。

```java
boolean chapterH  = "1".equals(props.getProperty("ChapterH"));   // キーが無ければ false
boolean chapterName = "1".equals(props.getProperty("ChapterName"));
```

同梱の `AozoraEpub3.ini` は手書きの 17 キーだけで、**Chapter\* キーが 1 つも入っていない**
（`TocPage` / `CoverPage` / `TitlePage` / `TitleToc` は入っている）。GUI は Swing 側に独自の既定値
（すべて ON）を持つため影響を受けない。

**設計判断（ゲート C / Fable、2026-08-09）**: **B を本質的修正とし、A を補助として併用（＝ C）**。

- **A: 同梱 ini に Chapter\* キーを追記** — データのみの変更で安全だが、`-i` で自前 ini を渡すユーザーや
  narou.rb 環境は直らない。既定値の明文化としては有効
- **B: CLI 側の既定値を GUI に合わせる** — `!props.containsKey(...)||"1".equals(...)` の形にする。
  **同じブロックの `ChapterSection` は既にこの形**であり、「キー不在＝GUI 既定」はこのコードの設計方針。
  他の Chapter\* だけ取り残されているのがバグ、という読みが妥当。
  なお同ブロックには GUI/CLI 既定値の不一致を直した痕跡が既に 2 件ある
  （`MaxChapterNameLength` の別名読み、`ChapterNumParenTitle` のタイポ修正）
- **D（実装形として推奨）: GUI と CLI が共有する既定値テーブルを 1 か所に置く**。
  `containsKey` を各所に散らさない。CLAUDE.md の「仕組みで対応する」に合致し、
  キー追加時のドリフト再発を防げる。あわせて `ChapterUseNextLine` / `SameLineChapter` /
  `ChapterNum*` も GUI 既定値と突き合わせて同時に監査する

**実装（2026-08-10）**: 設計判断どおり **D の形で B + A を実施**。

- 新規 `src/com/github/hmdev/config/SettingDefaults.java` — 目次設定 18 キー（boolean）+
  `MaxChapterNameLength`（int）の既定値テーブル。既定値は **GUI のチェックボックス初期状態が正**
  という原則をコードに固定した
  - `isSelected(key)` — GUI のウィジェット生成用
  - `getBoolean(props, key)` / `getInt(props, key)` — CLI 用。`props.containsKey` なら ini 優先、
    無ければ GUI と同じ既定値（GUI の `setPropsSelected` と同じ意味論）
  - **表に無いキーは `IllegalArgumentException`**。かつての `hapterNumParenTitle`（先頭の C 欠落）の
    ようなタイポが黙って false になる事故を型ではなく実行時契約で塞ぐ
- `AozoraEpub3.java`（CLI）/ `AozoraEpub3Applet.java`（GUI）/ `WriterConfigurator.java`（NavNest・NcxNest）が
  すべてこの表を参照する。`"1".equals(props.getProperty(...))` を各所に散らさない
- 同梱 `AozoraEpub3.ini` に `ChapterExclude` / `ChapterSection` / `ChapterH` / `ChapterH1` / `ChapterH2` /
  `ChapterH3` / `ChapterName` / `MaxChapterNameLength` を明示追記（A。既定値の明文化）
- テスト `test/com/github/hmdev/config/SettingDefaultsTest.java`（5 件）

**CLI 既定値の変化**（GUI 既定値に合わせた結果）:

| キー | 変更前 | 変更後 |
|---|---|---|
| `ChapterH` / `ChapterH1` / `ChapterH2` / `ChapterH3` | false | **true** |
| `ChapterName` | false | **true** |
| `ChapterExclude` | false | **true** |
| `TitleToc` | false | **true** |
| その他（`ChapterUseNextLine` / `SameLineChapter` / `ChapterNum*` / `ChapterPattern` / `CoverPageToc` / `NavNest` / `NcxNest` / `ChapterSection` / `MaxChapterNameLength`） | 変更なし | 変更なし |

**着手前チェックの結果（すべて実測、2026-08-10）**:

1. `.NET` ポートの比較テスト `JavaComparisonTests` は **ini 経路をまったく通らない**
   （`GenerateEpubWithDotNet` は `ApplyIniSettings` / `SetChapterLevel` を呼ばず、
   Core 側のフィールド既定値＝全 ON をそのまま使う）。よって影響なし。
   なお `src/AozoraEpub3.Cli/Program.cs` の `GetBool(ini, "ChapterH2")` 等は Java の旧実装と同じ形なので、
   **.NET CLI 側には同じバグが残っている**（ポートバック対象。下記）
2. 修正前後の jar で比較テスト 5 ケースを **ini なし**で変換 → `dcterms:modified` 以外は完全一致。
   navPoint 数も 1 / 98 / 46 / 32 / 50 で不変。
   これらは narou.rb 形式テキストで `［＃改ページ］` 境界が既に `ChapterSection` に拾われており、
   中見出しが追加のエントリを生まないため
3. narou.rb 側の ini（`D:\MyNovel\AozoraEpub3_\AozoraEpub3.ini`）は GUI が保存した全 123 キー版で、
   `ChapterH=` / `ChapterName=` / `ChapterSection=` / `ChapterH1..3=1` / `ChapterExclude=1` / `TitleToc=1` を
   **すべて明示的に持つ**。実際に n9623lp を before/after 変換しても `dcterms:modified` 以外は完全一致（51 navPoint）
4. 再現ケース（`456_ruby_145.zip` 銀河鉄道の夜）: **1 件 → 10 件**（表題 + 9 章）。
   同梱 ini なしでも 9 件（表題ページ自体が出ないため）

**残件**:

- `.NET` ポート（`src/AozoraEpub3.Cli/Program.cs`）へ同じ既定値テーブルをポートバックする
  （`java-port-back-guide.md`）。`.NET` CLI も ini に Chapter\* キーが無いと章見出しを目次に入れない。
  比較テストは ini 経路を通らないため、ポートバックしても既存テストは壊れない
- **キー名のコンパイル時安全化**: `SettingDefaults` は文字列キーで引くため、呼び出し側のタイポは
  実行時例外（GUI なら構築時クラッシュ）になる。旧実装の「黙って false」よりは大幅に良いが、
  enum か `public static final String` 定数に寄せればコンパイル時に落とせる。
  ini の読み書き（`props.setProperty` 側）も同時に定数化しないと中途半端になるため、別 PR で扱う

**リリースノートに書くこと**: `-i` で目次キーを持たない自作 ini を使っている CLI 利用者は、
章見出しと表題が目次に入るように**出力が変わる**（意図した修正）。従来の目次に戻したい場合は
ini に `ChapterH=` / `ChapterH1=` / `ChapterH2=` / `ChapterH3=` / `ChapterName=` / `TitleToc=` を明示する。

## 🟢 低

### 23. `ChapterPattern=1` で `ChapterPatternText` が無いと章パターンが null になる — ✅ 修正済み

**場所**: `src/AozoraEpub3.java:245`

```java
String chapterPattern = ""; if (SettingDefaults.getBoolean(props, "ChapterPattern")) chapterPattern = props.getProperty("ChapterPatternText");
```

`ChapterPattern=1` だけを書いた手書き ini では `chapterPattern` が null のまま
`setChapterLevel` に渡る。項目 22 の修正時に発見した既存バグ（本修正の前後で挙動は同じ）。
GUI は必ず両方を書くため GUI 経路では起きない。

**修正方針**: null / 空文字なら空文字にフォールバックする。あわせて
`MaxChapterNameLength` が不正値のときに旧名 `ChapterNameLength` へフォールバックしない件
（同 226-229 行）も、意図した挙動か整理する。


### 24. 目次以外にも GUI / CLI の既定値ドリフトが残る（`TocVertical` ほか） — ✅ 修正済み

**発見**: 2026-08-10、項目 22 のゲート C（Fable）。項目 22 で目次まわりの 19 キーは
`SettingDefaults` に集約したが、**同じ形のドリフトが表の外に残っている**。

| キー | GUI 既定 | CLI（キー不在時） | 同梱 `AozoraEpub3.ini` | 実害 |
|---|---|---|---|---|
| `TocVertical` | 縦書き（`AozoraEpub3Applet.java:955` の `jRadioTocV` が `true`） | `false`（横書き） | **無い** | **同梱 ini のままの CLI 変換は目次ページが横書き、GUI は縦書き**。現に食い違っている |
| `CoverPage` | ON（同 917） | `false` | `CoverPage=1` あり | 同梱 ini では出ない。`-i` の自作 ini のみ |
| `TitlePageWrite` | ON（同 921） | `false` | `TitlePageWrite=1` あり | 同上 |

いずれも `src/AozoraEpub3.java:194-195` 等で `"1".equals(props.getProperty(...))` を直読みしている。

**修正方針**: `SettingDefaults` の表にこれらを足し、CLI 側を `getBoolean` に置き換える。
項目 22 と同じ形なので実装は小さいが、**`TocVertical` は出力（目次ページの writing-mode）が変わる**ため
リリースをまたぐ変更として単独 PR で扱う。あわせて GUI ウィジェット初期値の直書きを
`SettingDefaults.isSelected` に寄せ、表に無いキーが残っていないかを全キー棚卸しする。

**予防策の候補（nice-to-have）**: `src/` を grep して `props.getProperty("Chapter…` 等の
直読みを禁止する簡易テストを置く。キー名の定数化 PR（項目 22 の残件）で同時に扱うのが自然。

#### 全キー棚卸しの結果（2026-08-10、実測）

GUI をまっさらな状態で起動 → 終了させて**初期状態の ini を実物として生成**し（126 キー）、
同梱 `AozoraEpub3.ini`（23 キー）および CLI のキー不在時の実効値と 3 者比較した。

**判明した重要事実**:

- **GUI は終了時に全 126 キーを必ず書き出す**（OFF は `Key=` の空値として明示）。つまり
  「キー不在」は GUI 経由では起こり得ず、**手書き ini と同梱 ini でしか起きない**。
  narou.rb 連携先の ini（`D:\MyNovel\AozoraEpub3_\AozoraEpub3.ini`）は 123 キーを持ち、
  同梱 ini はその**完全な部分集合**（同梱にしか無いキーは 0 件）。
  よって **CLI 既定値を変えても narou.rb 連携の出力は原理的に変わらない**
- 同梱 ini は「GUI 初期値」ではなく**意図的に異なる値**を持つ:
  `TocPage=1`（GUI は OFF）/ `TitlePage=2`（GUI は 1）/ `NavNest=NcxNest=1`（GUI は OFF）/
  `AutoYokoNum1=AutoYokoNum3=1`（GUI は OFF）/ `SpaceHyphenation=1`（GUI は 0）/
  `DakutenType=2`（GUI は 1）。全キー版にする際もこれらは維持する

**同梱 ini に追記すると CLI の出力が変わるキー（8 件）**:

| キー | GUI 初期値 | CLI（キー不在時） | 影響 |
|---|---|---|---|
| `PageBreak` | `1` | false | **自動改ページが全滅**。`PageBreakSize` 等が ini にあってもこのフラグで gate されている |
| `TocVertical` | `1` | false | 目次ページが横書きになる |
| `FitImage` | `1` | false | 画像が画面サイズに合わされない |
| `ImageSizeType` | `3`（アスペクト） | `2`（高さ） | 画像のみ EPUB で幅 fit にならない |
| `SinglePageSizeW` / `H` | `400` / `600` | `480` / `640` | 単ページ画像判定の閾値がずれる |
| `JpegQuality` | `85` | `80` | 再エンコード品質とバイト列が変わる |
| `MaxCoverLine` | `10` | 実質無制限 | 先頭画像を表紙にする指定で、本文後方の画像まで表紙候補になる |

**同梱 ini に追記してはいけないキー**: `BodyMargin` / `BodyMarginUnit`。
`WriterConfigurator.java:83,90` が単位を `"0"` / `"1"` のまま連結するため `"00"` になる
（GUI 側は `AozoraEpub3Applet.java:3679,3684` で `"em"` / `"%"` に変換してから渡す）。
値が 0 なら CSS 上は無害だが、非 0 だと 10 倍の margin になる。**下記 25 で扱う**。
なお `PageMargin=",,,"` は `split` の結果が長さ 0 になるため追加しても無害。

**CLI がまったく読まないキー（43 件）**: ウィンドウ位置・履歴などの実行時状態（`PosX` / `PosY` /
`SizeW` / `SizeH` / `DividerLocation` / `LastDir` / `DstPath` / `DstPathList` / `ProfileFileName` /
`ProfileList` / `CoverHistory` / `ChkConfirm` / `SamePath` / `AutoPreview` / `ReplaceCover` /
`OverWrite`）は**同梱 ini に入れない**。CLI オプションで代替されるもの（`EncType` / `Ext` /
`Cover` / `UseFileName` / `AutoFileName` / `Vertical` / `CachePath` / `WebInterval` / `TitleType`）と、
CLI に配線されていない機能設定（`ChukiRuby` / `ForceIndent` / `ImageFloat` / `ImageFloatBlock` /
`ImageFloatPage` / `PubFirst` / `AuthorCommentStyle` / `ImageScaleChecked`）、
Web 変換系（`UseNarouApi` / `ApiFallback` / `WebBeforeChapter*` / `WebConvertUpdated` /
`WebModified*` / `WebSkipImages`）も同様。

※上記の「同梱 ini に入れない」は棚卸し時点の分類案で、下記の決定（全キー版）により
上書きされた。最終的な同梱 ini が除外するのは、実行時状態（`PosX` / `PosY` / `SizeW` /
`SizeH` / `DividerLocation` / `LastDir` / `DstPath(List)` / `Profile*` — GUI 初期値
フィクスチャの段階で除外済み）と、項目 25 の `BodyMargin` / `BodyMarginUnit` /
`PageMargin`、GUI 内部フラグ `ImageScaleChecked` のみ。

**決定した方針（2026-08-10、ユーザー判断）**: 項目 22 と同じ **A+B**。
同梱 ini を全キー版にし（実行時状態は除外、既存 23 キーの意図的な値は維持）、あわせて
`SettingDefaults` を拡張して**古い ini を持ち込む利用者**のドリフトも解消する。

#### 実装と実測（2026-08-10）— ✅ 対応済

`SettingDefaults` に boolean 17 キー・int 16 キーを追加し、`AozoraEpub3.java` /
`WriterConfigurator.java` / `AozoraEpub3Applet.java` を表経由に統一した。

**実測（修正前後の jar で同一入力を変換）**:

| 条件 | before | after |
|---|---|---|
| ini なし・1.8MB の見出し無しテキスト | 本文 XHTML **1 枚**、表題ページ**なし** | 本文 XHTML **5 枚**（400KB で自動改ページ）、表題ページ**あり** |
| narou.rb 連携先の実 ini（123 キー）・同じ入力 | \_ | **`dcterms:modified` 以外の差分ゼロ** |
| narou.rb 連携先の実 ini・`test_chapter.txt` | \_ | **`dcterms:modified` 以外の差分ゼロ** |

ini なしの CLI 実行が GUI と同じ挙動（自動改ページ ON・表題ページ出力）に揃い、
キーを持つ ini を使う経路（GUI 保存 ini / narou.rb）は不変であることを実測で確認した。

**回帰防止**: `test/com/github/hmdev/config/SettingDefaultsGuiParityTest.java` を追加。
GUI をまっさらな状態で起動・終了させて得た実測 ini を `test_data/gui_default_settings.ini` に
フィクスチャとして置き、**表の全キーが GUI 初期値と一致すること**を機械的に検証する。
GUI 側の初期値を変えたらフィクスチャを取り直すこと。

**測定時の落とし穴**: CLI が読む ini は**カレントディレクトリ相対**なので、
リポジトリルートで `java -jar <別の場所>/AozoraEpub3.jar` を実行すると
リポジトリの `AozoraEpub3.ini` が読まれてしまい、「ini なし」の比較にならない。下記 26 を参照。

**残件（2026-08-11、ゲート B・C の指摘）**:

- **int 系ウィジェット初期値の単一ソース化が未完**: applet は boolean 系 25 か所で
  `SettingDefaults.isSelected` を使うが、`getInt` の利用は 1 か所のみ。`jRadioTitleMiddle` /
  DakutenType / MaxCoverLine / JpegQuality / SinglePageSizeW,H などの初期値はハードコードのまま。
  `SettingDefaultsGuiParityTest` は静的フィクスチャとの照合なので、**GUI 側だけ変えても
  テストは赤くならない**（フィクスチャ再取得までドリフトが復活しうる）。キー名定数化 PR
  （項目 22 の残件）で `getInt` へ寄せる
- **.NET ポートへの移植タスク**: `SettingDefaults` 拡張（項目 24）と ini 探索順（項目 26）は
  `aozoraepub3-dotnet` 側に未移植。参照 EPUB 比較（全キー ini 使用）は影響を受けないが、
  キー不在時の挙動が Java 側と食い違うため、port-back の項目として残す

### 26. CLI の ini 探索がカレントのみで、配布フォルダ外からの実行で同梱 ini が無視される — ✅ 修正済み

**発見**: 2026-08-10、項目 24 の before/after 実測中。両方の jar が同じ出力を返す不可解な結果を
追いかけて判明した。

| 経路 | ini の探索先 | 該当箇所 |
|---|---|---|
| CLI | **カレントディレクトリ**（`propFileName` は `"AozoraEpub3.ini"` の相対パス） | `src/AozoraEpub3.java:174` |
| GUI | **起動時のカレントディレクトリ**（`jarPath` は `""` 固定のため相対。`.exe` / ダブルクリック起動ではカレント = 配布フォルダ。当初「jar と同じフォルダ」と記録していたが誤り — 2026-08-10 の docs ブランチのゲート C で発覚） | `src/AozoraEpub3Applet.java:542,552,769` |

CLI 側は `template/` や `web/` は `jarPath` 基準で解決しているのに、**ini だけカレント基準**という
CLI 内部の非対称になっている（GUI は ini も template もすべてカレント基準で、`.exe` 起動なら
配布フォルダに一致するため一貫している）。

**影響**: 配布フォルダの外から `java -jar /path/to/AozoraEpub3.jar input.txt` を実行すると、
**同梱 `AozoraEpub3.ini` が読まれず**、（通常の `.exe` / ダブルクリック起動の）GUI で設定した
内容も反映されない（`SettingDefaults` の既定値で動く）。エラーも警告も出ないため気づけない。
逆に、たまたまカレントに別の `AozoraEpub3.ini` があるとそれを拾う。

**なぜ今まで表面化しなかったか**: narou.rb は AozoraEpub3 のフォルダをカレントにして起動し、
GUI からの利用も配布フォルダ内で完結するため。

**修正内容（2026-08-10、ゲート C の設計判断で確定）**: 探索順は
**`-i` 明示 → カレント → jar と同じ場所**。当初案の jar 優先は却下した — カレントに ini を
置くのは利用者の能動的な意思表示であり、jar 優先だとそれが常に無言で潰されるうえ、
従来 CLI（カレントのみ）からの後方互換もカレント優先の方が厳密に優位なため
（既存の全ケースが不変で「カレントに無いときだけ」挙動が増える純増）。
実装は `AozoraEpub3.resolveDefaultIniFile`。両方に存在するときは
「jar と同じ場所の ini は使用しません」、どちらにも無い（または読めない）ときは
「設定ファイルが無いか読めないため既定値で起動します」を info で 1 行出す（元バグの本質は沈黙）。
探索順のユーザー向け説明（README / docs/usage.md / docs/en/usage.md）は、同じ箇所を
書き換える CLI ドキュメント整備ブランチ（docs/preview-cli-and-en-options）側に入れる。

### 27. jar パス導出がクラスパス区切り・パス区切りともに固定文字で環境非対応 — 未対応（実害小）

**発見**: 2026-08-10、項目 26 のゲート C + 実機確認。`src/AozoraEpub3.java:63-67` が
`System.getProperty("java.class.path")` を `";"`（Windows の区切り）固定で分割しており、
Unix 系の `:` を考慮していない。さらにディレクトリの切り出しが
`lastIndexOf(File.separator)` 固定のため、**Windows で
`java -jar D:/path/to/AozoraEpub3.jar` とスラッシュ区切りで起動すると `jarPath` が
空になり**、jar 隣の ini（項目 26）・`template/`・`web/`・`.cache` がすべてカレント基準に
落ちる（実機確認済み。`D:\path\to\...` と入力すれば正常）。narou.rb は
バックスラッシュで起動するため無影響。

**影響**: `java -jar` 起動ではクラスパスが jar 1 本になるため無害。Unix で
`-cp /opt/a.jar:/opt/b.jar` のようなクラスパス起動をした場合、末尾要素が `.jar` だと
`lastIndexOf(File.separator)` までの切り出しで `/opt/a.jar:/opt/` のような**壊れたパス**になり、
ini 探索（項目 26）だけでなく `template/` / `web/` / `.cache` の解決も同じ `jarPath` を
使うため崩れる。ただしこの起動形態は README でも案内しておらず、従来からの既存問題。
マルチプラットフォーム方針上の記録として残す。直すなら `File.pathSeparator` で分割し、
ディレクトリの切り出しは `lastIndexOf(File.separator)` ではなく
`new File(...).getParent()`（両区切りを解釈する）にする。template/web/cache と ini で
挙動が揃うよう、直すときは全経路まとめて。

### 28. 青空文庫 HTML URL 変換で表題が二重になる（SERIES と TITLE が同一マッチ） — ✅ 修正済み

**対応（2026-08-11、v1.5.1 向け）**: `WebAozoraConverter` の series / title 出力を
`printSeriesAndTitle()` に抽出し、`series != null && !series.equals(title)` のときのみ
series を出力するガードを追加。テストは `test/WebAozoraConverterSeriesTitleTest.java`
（同一マッチ / 異なる場合 / null 各系 4 ケース）。`.NET` ポートも同時修正。
なお TITLE 欠落 + SERIES ありのフォールバック経路（`title = series` 代入、
`WebAozoraConverter.java:636-639`）も従来は同一行が二重出力されていたのが
1 行になる（改善方向の挙動変化、`.NET` と一致）。

**発見**: 2026-08-11、v1.5.0-jdk21 リリース後の実サイト dogfood（GUI 経由）。
`https://www.aozora.gr.jp/cards/000035/files/1567_14913.html`（走れメロス）を変換すると
表題が「走れメロス 走れメロス」になり、出力ファイル名・タイトルページ・プレビューの
書名すべてに二重表題が出る。

**原因**: `web/www.aozora.gr.jp/extract.txt` の `SERIES`（`h1.site-title:0,.title:0,#title:0`）と
`TITLE`（`.title:0,h1:0,#title:0`）が、青空文庫の単話ページでは**同じ `<h1 class="title">` に
マッチ**する。`WebAozoraConverter.java:692-698` は series → title を無条件に連続出力するため、
中間テキストの先頭が「走れメロス／走れメロス／太宰治」の 3 行になり、本文内表題の
「表題＋副題」解釈で 1〜2 行目が連結される。

**範囲**:
- 影響するのは **HTML ページ URL の変換経路のみ**。zip URL（監査 #16 の
  `ArchiveUrlUtils` 経路）とローカル zip/txt 入力は SERIES を使わないため正常
  （「[太宰治] 走れメロス.epub」）
- `.NET` ポート `WebAozoraConverter.cs:239-240` にも同一挙動あり（移植時は同時修正）
- git 履歴（`git log -S`）・RELEASE_NOTES に過去の修正記録は見つからず、
  v1.3.6 の青空文庫復旧（extract.txt 新設）以来の既存挙動と推定。
  過去のリリース前 E2E では表題ページ文言の目視が漏れていた

**修正方針**: `WebAozoraConverter` の series 出力を
`if (series != null && !series.equals(title))` にガードする（1 行）。
なろう等シリーズ名が表題と異なるサイトの出力は不変のため narou.rb 互換への影響なし。
extract.txt 側で `SERIES` をコメントアウトする案もあるが、コード側ガードは全サイト共通の
防御になるためコード側を推奨。修正後は `.NET` ポートの `JavaComparisonTests` と
（HTML 経路のフィクスチャがあれば）出力比較の確認を行う。

### 25. GUI 専用の設定が CLI に届かない / 単位の連結が壊れている — 🔶 一部対応（タイポのみ修正）

**発見**: 2026-08-10、項目 24 の全キー棚卸し。項目 22 と**同じ型のキー名タイポ**が 1 件残っていた。

- **`GothicUseBold` が恒久的に無効**: `src/com/github/hmdev/pipeline/WriterConfigurator.java:97` が
  `props.getProperty("gothicUseBold")` と**先頭小文字**で読んでいる。GUI が書くキーは
  `GothicUseBold` なので、ini に何を書いても常に false。
  項目 22 で直した `hapterNumParenTitle`（先頭 C 欠落）と同種
- ~~**`BodyMarginUnit` / `PageMarginUnit` の連結が壊れている**~~（**✅ 2026-08-23 修正済み**）:
  `WriterConfigurator` の単位連結。GUI は `"em"` / `"%"` に変換してから渡すのに、
  CLI は ini の生値（`"0"` / `"1"`）を連結するため `"0.50"` のような不正な CSS 値になっていた。
  `PageMargin` 側も同じ壊れ方で、**`presets/kobo_glo.ini` / `kobo_touch.ini` は
  `PageMargin=0,0.5,0,0` + `PageMarginUnit=0` を同梱しているため `-i` で渡すと実際に発現していた**。
  `WriterConfigurator.cssMarginUnit()` を追加して `"1"` → `%`、それ以外 → `em` に変換する
  （テスト: `WriterConfiguratorTest` の margin 4 ケース）。
  同梱 `AozoraEpub3.ini` が `PageMargin` / `BodyMargin` を意図的に省いていた回避策は不要になった
- **`ImageFloatType` が 1 ずれる**: GUI はコンボの index（0/1）で保存し、内部で `+1` して使う
  （`AozoraEpub3Applet.java:3682` 付近）。CLI は `+1` しないため、float を有効にした ini で
  GUI と CLI の挙動が食い違う。ただし `ImageFloat` チェックボックス自体を CLI が読まないため、
  現状では到達しない
- **`AutoMarginWhiteLevel` のフォールバック既定値が GUI とずれている**（2026-08-11、
  ゲート B 最終レビューで発見）: `WriterConfigurator.java:53` は `80`、GUI
  （`AozoraEpub3Applet.java:3652`）は `0` を初期値にしている。同梱 ini にキーが
  あるため実害は parse 失敗時のみ。項目 24 のキー名定数化と合わせて解消する
- **CLI に配線されていない GUI 設定**: `ChukiRuby` / `ForceIndent` / `ImageFloat` /
  `PubFirst` / `AuthorCommentStyle`。CLI は `setChukiRuby` / `setForceIndent` / `setImageFloat` を
  呼んでいない。既定値がすべて false のため初期状態では差が出ないが、**ini に書いても効かない**
- ~~**`AutoMarginPadding` が `AutoMarginNombreSize` で上書きされる**~~（2026-08-11、項目 24/26 の
  ゲート B・C で発見 → **✅ 2026-08-11 修正済み、v1.5.1 向け**）: `WriterConfigurator.java:61-63` で
  `AutoMarginPadding` を読んだ直後に `AutoMarginNombreSize` を**同じ変数へ再代入**しており、
  `nobreSize` は `0.03f` 固定で ini から読まれなかった。GUI と同じく
  `nobreSize = 値 * 0.01f` に修正。回帰テストは
  `test/com/github/hmdev/pipeline/WriterConfiguratorTest.java`

**修正方針**: `GothicUseBold` のタイポは単独で直せる（1 行）。単位連結と `ImageFloatType` は
GUI 側の変換を `WriterConfigurator` に寄せて両者が同じ関数を通る形にする。
CLI 未配線の設定は「CLI で対応する」か「ドキュメントに CLI 非対応と明記する」かの判断が要る。

### 20. 章タイトルページの「柱」注記が未対応で、作品名が本文と目次に漏れる — ✅ 対応済

**発見**: 2026-08-09、ハーメルンの章あり作品を実変換して確認。**本 PR の範囲外**（全サイト共通の既存挙動）。

`WebAozoraConverter` は章の切り替わりで narou.rb 互換の章タイトルページを出力する
（`NarouFormatSettings#isChapterUseHashira` / `isChapterUseCenterPage`）。

```
［＃改ページ］
［＃ページの左右中央］
［＃ここから柱］作品タイトル［＃ここで柱終わり］
［＃３字下げ］［＃大見出し］章名［＃大見出し終わり］
```

ところが **`［＃ここから柱］` は変換器が未対応**で、変換ログに
`[INFO] 注記未変換 (18) : ［＃ここから柱］` が出る。注記が落ちるだけなら無害だが、
**囲まれていた作品タイトルが素のテキストとして本文に残る**ため:

- 章の先頭ページの冒頭に作品名の段落が出る
- **目次（nav / ncx）のラベルが章名ではなく作品名になる**（ページ先頭のテキストを拾うため）

実測（ハーメルン 420855、章 2 つ）:

```
目次: 九番ピッチャー　そこのおまえ   ← 本来は「日本編」
      開幕一軍
      …
      九番ピッチャー　そこのおまえ   ← 本来は「アメリカ編」
      メジャー契約
```

**対応案**: (a) 柱注記を変換器で対応する（EPUB には対応する概念が無いので単に捨てる）、
(b) `isChapterUseHashira` の既定を見直す、(c) 目次ラベルの拾い方を見出し優先にする。
narou.rb 互換の出力を変えることになるので、`.NET` ポートの byte-identical 比較テストへの
影響を確認してから決めること。

**対応（2026-10-11）**: (a) と (c) の組み合わせ。
- 柱は青空文庫の注記ではなく narou.rb の独自の注記で、作るのは narou.rb・narou.rs・`WebAozoraConverter`・.NET 版の 4 つ。どれも 1 行で閉じた形で作品名だけを書く
- 既定の `chuki_tag.txt` に narou.rb の `preset/custom_chuki_tag.txt` と同じ 2 行を足した（`<div class="running_head yoko">`）。縦書きはページの隅に小さく作品名（`vertical_font.css` の `.running_head`）、横書きは普通の 1 行。narou.rb・narou.rs の `init` が同じ行を足しても中身は同じ
- 柱は「本文には見えるが、名前にはしない文字」として扱う。名前を作る所だけで柱を中身ごと外す（`CharUtils.removeHashira`）。章の名前・表題を作る `CharUtils.getChapterName` と、自動の章の判定（`ChapterNumTitle` など）。柱だけの行は名前が空になるので、今の「節の最初の文字のある行」の規則で飛ばされる。narou.rb の対応表を入れた環境でも残っていた目次の漏れも、これで直る
- 行の形の判定（空行・挿絵だけのページ・左右中央の数え）は、前と同じく柱を普通の文字として見る。前走査で柱を「無いもの」にすると、出力は柱を書くので両者が食い違う（挿絵だけのページの判定・見出しの前の空行・横書きの左右中央の数え）。そのため、縦書きで 20 字を超える作品名の柱は、前と同じく左右中央を表にする（項目 34 の 2026-10-08 訂正のとおり）。なお、柱を前走査から隠す形と今の形で出力が違う入力は、試した範囲（挿絵だけのページ・左右中央・表題より前の柱など）では見つからなかった。これは出力で固定する決め事ではなく、両者が同じ行を見る作りの選択
- 柱の印は 1 行の中でだけ対にする（`CharUtils.balanceHashira`）。対にならない開始・閉じの印（複数行にまたがる柱・閉じない柱・開いていない閉じ）は印だけ外し、中の文字は本文に残す（警告を出す）。外字の変換の後で見る（前走査と同じ順）。作る側はどれも 1 行で閉じて書くので、行をまたぐ状態は持たない。残すと注記の表の `div` の開閉が崩れる

- 扉ページの表題・著者にも柱を出さない（`convertTitleLineToEpub3`。OPF の表題と合わせる）。
- 作る側が書かない形で、残っているもの（PR #146 のレビューで見つけ、直していない）: 見出しのブロックの最初の行が柱だけだと、その見出しが目次から落ちる（名前の空の行で次の行を見るのをやめる、master からの穴。飛ばす直しは章の情報が柱の行の番号のまま残り、目次に 2 回出たので取り下げた）。表題と著者の間に柱だけの行があると、著者を取れない。表題を本文に出す設定では、表題の行の柱が本文の表題の中に出る。対にならない印を外した行は、ForceIndent で字下げが付く（前は行頭の ［ で付かなかった）。柱と章の名前が同じ行にあると、章の目印（id）が柱の div に付く。作品名に「［＃」が入ると柱が閉じない（internal #38）。柱の中の文字を指す前方参照の注記（`［＃「作品名」に傍点］`）が柱をまたぐと、span と div が交差して XHTML が崩れる（master に narou.rb の対応表を入れても同じ）

（最初は前走査で柱の行を出力しない行にする形で直したが、レビューと検証を回すたびに複数行・閉じない形の新しい境目が出た。作られない形のために、前走査と出力の段の 2 か所に状態を持たせていたのが根。前走査に柱を見せない形も、行の形の判定で出力と食い違った。PR #146）

### 21. カクヨムの TOC キャッシュ書き込みが AccessDeniedException になる — ✅ 修正済み

**発見**: 2026-08-09、4 サイト（なろう / カクヨム / ハーメルン / 青空文庫）の実変換 dogfood 中。

カクヨムを変換すると、TOC の取得直後に次が出る:

```
一覧ページの取得に失敗しました。
エラー詳細: java.nio.file.AccessDeniedException - D:\...\.cache\kakuyomu.jp\works\822139840468926025
キャッシュファイルを利用します。
```

**原因**: カクヨムは URL 末尾に `/` が無いため、TOC のキャッシュ先が
`.cache/kakuyomu.jp/works/<workId>` という**ファイル**になる。一方で各話のキャッシュは
`.cache/kakuyomu.jp/works/<workId>/<episodeId>` という**ディレクトリ**を要求する。
先にディレクトリができていると、同名のファイルを開けず `AccessDeniedException` になる。

実際にキャッシュを見ると両方の形が混在している:

```
16817330649941556887        ← ファイル (TOC)
16817330653873249224/       ← ディレクトリ (各話)
822139840468926025/         ← ディレクトリ (各話) → TOC が書けない
```

v1.3.2 で「ファイル→ディレクトリ変換時に `index.html` にリネームする」対策が入っているが、
**先にディレクトリが存在する場合**は救えていない。

**影響**: 例外は握って古いキャッシュにフォールバックするので変換自体は成功するが、
**TOC を更新できない** = 新着話が拾えない状態が続く。ユーザーには「キャッシュファイルを
利用します」としか見えない。

**あるべき形**: TOC の保存先を決める時点で、同名ディレクトリがあれば
`<workId>/index.html` に寄せる（読み出し側は既にこのフォールバックを持っている）。

**実装（2026-08-10）**: 上記の方針どおり。

- `WebAozoraConverter.resolveHtmlCacheFile(File)` を追加。同名ディレクトリが既にある場合だけ
  `<dir>/index.html` を返す
- 適用先は **HTML の 3 経路のみ**: 一覧（`convertToAozoraText` の `cacheFile`）と
  各話キャッシュ 2 か所（`chapterCacheFile`）。ページネーションの TOC は
  `Files.createTempFile` なので衝突しない
- **画像には適用しない**。参照されない場所に書いても表示は直らないため、従来どおり
  loud に失敗させる方が良い（無音で壊れるより検知できる）
- テスト `test/com/github/hmdev/web/WebAozoraConverterHtmlCacheFileTest.java`（4 件）。
  「同名ディレクトリあり → index.html に寄せる」「寄せた先に実際に書ける」
  「既存ファイル / 何も無いパスはそのまま」。ミューテーション確認済み
  （`resolveHtmlCacheFile` を素通しに戻すと前 2 件が赤くなる）

**残件**: 実サイトでの確認。既に壊れたキャッシュ（`<workId>/` ディレクトリが先にある状態）を
持っているカクヨム作品で、TOC が更新され新着話が拾えるようになることを dogfood で確かめる。

### 19. エピソード URL の組み立てが 4 か所に重複している — 未対応

**発見**: 2026-08-09、ハーメルン目次刷新の対応中（設計判断はゲート C / Fable）。

`src/com/github/hmdev/web/WebAozoraConverter.java` で、一覧の相対 href をフル URL にする
「`http` 始まりならそのまま / `/` 始まりなら `baseUri` + href / それ以外は `listBaseUrl` + href」
という規則が **4 か所**に書かれている。

- 「一覧のhrefをすべて取得」ループ
- ページネーション処理
- `createNoUpdateUrls`
- `toFullUrl`（章マッピング。2026-08-09 に追加）

**なぜ危ないか**: できた文字列同士の一致が暗黙の契約になっている。
章の引き当て（`nextDataEpisodeChapterMap.get(chapterHref)`）も更新スキップ判定
（`noUpdateUrls.contains(chapterHref)`）も**文字列一致でしか照合しない**。
4 か所のうち 1 か所だけ規則を変えると、「章が付かない」「毎回全話を取り直す
（サイトへの負荷・レート制限的に有害）」が**無音で**起きる。

**あるべき形**: 4 か所を 1 つのヘルパーに寄せる。寄せたうえでなら、
ハーメルンの `href="./N.html"` に対する先頭 `./` 剥がしも安全に足せる
（現状は連結したままで `.../402358/./1.html` になる。実サイトは 200 を返すので実害はない）。

**やらないこと**: `java.net.URI#resolve` での解決。スクレイピングした href には
生の日本語や空白が来るため `URISyntaxException` で落ちる方が実害が大きい。
`../` は `CharUtils.escapeUrlToFile` が既に無害化している。

### 18. 起動引数のファイルを 1 個ずつ別 worker で変換してしまう（並走） — 未対応

**発見**: 2026-08-09、EPUB プレビュー C4-2b のゲート B（Opus）。本 PR の範囲外のため未修正。

`src/AozoraEpub3Applet.java` の `main` 末尾、「引数にファイルが指定されていたら変換実行」のループが、
引数ごとに `startConvertWorker(...)` を呼んでいる。`isRunning()` を見ておらず前の worker の完了も待たないため、
**ファイルを複数指定して起動すると `ConvertWorker` が並走する**。

影響:

- 変換中フラグ（`running` / `convertCanceled` / `autoPreviewTarget` 等）を互いに上書きし合う
- C4-2b の「変換完了後の自動プレビュー」を ON にしていると、**冊数ぶんブラウザのタブが開く**
  （自動プレビューは worker 1 本につき 1 回開く設計のため）
- 既存の挙動であり、C4-2b で悪化させたわけではない（自動プレビュー ON のときに目立つようになるだけ）

**あるべき形**: ループで `vecFiles` を組み立ててから `startConvertWorker` を **1 回だけ**呼ぶ
（ドラッグ＆ドロップ経路は既にそうなっている）。現在のループは 1 引数ぶんの `vecFiles` を毎回作り直しており、
`files` 配列を組み立てながら使っていない dead code も残っている。

### 7. 0B-4c 監査漏れの空 catch（`意図的:` コメントなし）2 件 → ❌ 誤検出（対応不要）

- `src/AozoraEpub3Applet.java` — `catch (Exception e) {}`（D&D の transferData 取得）
- `src/com/github/hmdev/swing/JConfirmDialog.java` — `catch (MalformedURLException e1) {}`（アイコン読込）

**結論: 2 件とも誤検出。対応不要。**

いずれも**ブロックコメント内の dead code** で、grep ベースの監査がコメント内をヒットさせたもの。

- Applet 側は `/*class DropListener implements DropTargetListener ... }*/`（3110 行目付近から始まる）の内側
- JConfirmDialog 側は `/*jButtonFit = ... panel.add(jButtonFit);*/` の内側

実際に `/* 意図的: ... */` コメントを追記しようとすると、**内側の `*/` が外側のブロックコメントを途中で終端させてコンパイルエラーになる**（PR #41 で確認）。
0B-4c の規約漏れではないため、`grep 「意図的:」` での追跡対象からも外してよい。

**教訓**: 空 catch の監査を grep で行う場合、ブロックコメント内の dead code を除外すること。

### 8. `new FileReader(file)` のデフォルトエンコーディング依存

**場所**: `src/AozoraEpub3Applet.java:3391` — `readInternetShortCut`

Java 18+ ではデフォルトが UTF-8 固定になるが、Windows の `.url` ファイルは ANSI (MS932) の場合がある。
`URL=` 行が ASCII なら実害なしだが、非 ASCII を含む URL で文字化けの可能性。charset を明示する。

**対応（PR #41）**: `new FileReader(file, StandardCharsets.UTF_8)` で **UTF-8 を明示**した。
Java 18+ の既定と同じためバイト単位で挙動不変（回帰ゼロ）だが、
**MS932 で書かれた `.url` の非 ASCII を読む問題は解消していない**。
OS が生成する InternetShortcut の `URL=` 値は percent-encoding された ASCII のため実害はほぼないが、
手編集された MS932 ファイルへの対応が必要になったら別課題として扱う。

### 9. パスなし URL 入力で `StringIndexOutOfBoundsException`

**場所**: `src/com/github/hmdev/web/WebAozoraConverter.java` の 2 箇所
（`createWebAozoraConverter` と `convertToAozoraText`。監査時の `:481` からは移動している）

`urlString.indexOf('/', ...)` が -1 のまま `substring` に渡る。

**訂正（PR #41）**: 当初「末尾スラッシュ補正が失敗した場合のみ」「要確認」としていたが、**無条件に再現する**。
呼び出し順は `createWebAozoraConverter`（`AozoraEpub3.java` / `AozoraEpub3Applet.java` から）→ `convertToAozoraText` であり、
**末尾スラッシュ補正は後者の中にある**。したがって `https://example.com`（パスなし）入力は
ネットワーク状態と無関係に `createWebAozoraConverter` で即例外になり、
ユーザーには `エラーが発生しました : begin 0, end -1, length 19` という意味不明なメッセージが出る。
深刻度も 🟢 低 → 🟡 中 に訂正。

該当は 2 箇所（`createWebAozoraConverter` と `convertToAozoraText`）。前者は -1 チェック、
後者は補正できなかった場合にルート扱い（`/` 付与）にして、補正成功時と同じ結果に収束させる。

### 10. `getTextInputStream` の null 戻りで NPE

**場所**

- `src/AozoraEpub3.java:541` — `new InputStreamReader(null, encType)`
- `src/com/github/hmdev/io/ArchiveTextExtractor.java:61,72` — zip 内に txt がない場合等に null を返す

txt を含まない zip の変換で、ユーザー向けエラーが NPE メッセージになる（外側 catch があるためクラッシュはしない）。
null チェックして明示メッセージで return する。

**訂正（PR #41）**: 監査が挙げた `InputStreamReader(null, ...)` は**真因ではなかった**。
png 1 枚だけの zip / cbz を CLI 変換すると、実際には**その手前**で落ちる:

```
java.lang.NullPointerException: Cannot read field "insertTitleToc" because "bookInfo" is null
	at AozoraEpub3.run(AozoraEpub3.java:401)
```

`imageOnly` 時は `bookInfo` が null のままで `if (!bookInfo.insertTitleToc && ...)` に到達する。
また `getBookInfo` が null を返した場合も同じ経路で NPE になる。
PR #41 では以下の 3 点をまとめて対応した:

- `getTextInputStream` の null チェック（監査が挙げた箇所）
- `getBookInfo` が null を返した場合に明示メッセージ + `errorCount++` で次のファイルへ
- `imageOnly` 時に `bookInfo` が null のまま参照される箇所に null ガード

GUI 経路は先に BookInfo を生成するため元から影響なし。

### 11. ソース内コメントの文字化け (mojibake)

**場所**: `src/com/github/hmdev/web/WebAozoraConverter.java:847` / `:850`

`__NEXT_DATA__ 繝輔か繝ｼ繝ｫ繝舌ャ繧ｯ...` のように mojibake 化している。
同ファイルは編集時に注意が必要（Edit ツールが失敗する場合はバイトレベル編集）。

**訂正（PR #41）**: 「動作影響なし」ではなかった。2 行のうち片方は**ユーザー可視のログ文字列**で、
カクヨム等で `__NEXT_DATA__` フォールバックが発動すると GUI / CLI のログに文字化けが表示されていた。
復元内容は CP932 の round-trip decode で機械的に検証済み。`src/` 全体を再スキャンして残存 mojibake はゼロ。

### 12. Windows 予約デバイス名でキャッシュが毎回無効化される

**場所**: `src/com/github/hmdev/web/WebAozoraConverter.java:1056` 付近（章キャッシュの存在チェック。監査時の `:1024` からは PR #37〜#41 の一連の変更で移動している）

URL 由来のパスセグメントが Windows の予約デバイス名（`CON` / `NUL` / `PRN` / `AUX` / `COM1`〜`COM9` / `LPT1`〜`LPT9`）になると、
`Files.write(Path.of("dir/host.example.com/NUL"), ...)` は成功するのに `Files.exists` は false を返す。
その結果、当該話は毎回「キャッシュなし、再ダウンロードを試みます」を繰り返し、最終的に章が欠落する。

パストラバーサルではなく既存の不具合（#1 の PR スコープ外）。
`CharUtils.escapeUrlToFile` で予約デバイス名のセグメントをリネームする（末尾に `_` を付ける等）のが対処案。
ただし**既存キャッシュのファイル名が変わる**ため、影響範囲を評価してから実施すること。

**実測結果（PR #42、Windows 11 26200 + JDK NIO）**: 監査の記述は正しかったが、症状の出る範囲は想定より狭い。

| セグメント名 | `Files.write` | `Files.exists` | 実ファイル生成 |
|---|---|---|---|
| `NUL` | 成功 | **false** | されない（`Files.size` も `FileSystemException`） |
| `NUL.` / `NUL...` | 成功 | **false** | されない |
| `CON` / `PRN` / `AUX` / `COM0` / `COM1` / `COM¹` / `LPT1` / `CON.` / `COM1.` | 成功 | true | **される**（size 一致） |
| `NUL.txt` / `NUL.txt.` / `COM9.html` / `con.example.com` | 成功 | true | される |

つまりこの環境で #12 の症状（毎回再ダウンロード → 章欠落）を再現するのは **`NUL`（末尾ドット付きを含む）のみ**。
Windows は名前末尾の `.` と ` ` を無視するため、`NUL.` は `NUL` と同一視される。
ただし予約デバイス名の解決は Windows のバージョン・API 経路に依存し、古い Windows では `CON` 等が
デバイスに解決され得る（その場合キャッシュ読み込みの `Jsoup.parse` がコンソール入力待ちでハングし得るため、`NUL` より悪い）。
そのため防御的に予約デバイス名の全集合を対象にした。

**対応（PR #42）**: `CharUtils.escapeUrlToFile` に予約デバイス名セグメントの無害化を追加した。

- 対象: `CON` / `PRN` / `AUX` / `NUL` / `COM0`〜`COM9` / `LPT0`〜`LPT9` と上付き数字の別名（`COM¹` `COM²` `COM³` / `LPT¹` `LPT²` `LPT³`）。大文字小文字は区別しない（`Locale.ROOT` で正規化）。
  Microsoft の「Naming Files, Paths, and Namespaces」が列挙するのは `CON` / `PRN` / `AUX` / `NUL` / `COM1`〜`COM9` / `LPT1`〜`LPT9` と上付き数字別名で、
  **`COM0` / `LPT0` は列挙に含まれない**が、同ドキュメントの NT Namespaces 節に「`COM0` と `COM1` は `Serial0` / `Serial1` への symlink」とあるため防御的に含めた。
  `CONIN$` / `CONOUT$` / `CLOCK$` は列挙外（コンソール API / レガシー DOS 由来）のため対象外。
  Windows 11 実機ではこの 3 つも `COM0` / `LPT0` も実ファイルとして作成できることを確認済み（つまり `COM0` / `LPT0` は過剰リネームだが、該当する実 URL は存在しない）
- **末尾の `.` と ` ` を除いてから比較する**。Windows がこれらを無視するため `NUL.` も `NUL` と同じ症状になる（上表で実測）
- 無害化: セグメント末尾に `_` を付ける（既存の `..` → `__` が同長置換なのに対し、こちらは 1 文字付加）。
  `NUL._` / `NUL_` / `COM1 _` はいずれも実ファイルとして作成できることを実測確認済み
- **予約名そのもの（末尾 `.` / ` ` を除く）のみを対象とし、`NUL.txt` / `con.example.com` のような「予約名 + 拡張子」「予約名で始まるホスト名」は変更しない**。
  上表のとおりこれらは Windows 11 で実ファイルとして正常に作れるため、リネームすると**動作しているキャッシュを無効化するだけ**になる。
  特にホスト名は先頭セグメント（`escapeUrlToFile` の入力の第 1 セグメント）なので、変更するとサイト単位でキャッシュツリーごと移動してしまう。
  なお `CON` 等は Windows 11 では実ファイルを作れるがリネーム対象に含めている（古い Windows への防御）。
  「実測で壊れるもの + 古い Windows で壊れ得る予約名そのもの」は対象、「Windows 11 実測で拡張子付きファイルとして扱われるもの」は対象外、という基準。
  **残存リスク**: Microsoft のドキュメントは "Also avoid these names followed immediately by an extension; for example, NUL.txt and NUL.tar.gz are both equivalent to NUL." と明記しており、
  仕様上は「予約名 + 拡張子」も予約扱いである。Windows 11 実機ではそうならないことを確認した上で、
  上記のキャッシュ無効化リスクを避けるためにあえて対象外にしている。
  古い Windows や別の API 経路では `nul.html` のようなセグメントで #12 が再発し得る（そのような実 URL は現時点で存在しない）
- **影響範囲**: `escapeUrlToFile` の出力はローカルキャッシュパスだけでなく、
  `WebAozoraConverter.java:1659-1670` で組み立てた `imagePath` が同 `:1703` で `［＃挿絵（images/...）入る］` として青空注記に埋め込まれ、
  **生成 EPUB 内の画像ファイル名にもなる**。したがってリネームは EPUB 出力（→ `.NET` ポートの byte-identical 比較テスト）にも波及し得る。
  ただし対象は予約デバイス名と一致するセグメントのみで、対応 12 サイトの実 URL 形にも比較テストの 5 ケースにも該当がないため、実出力は不変
- **既存キャッシュへの影響**: リネーム対象になるのは、そもそも Windows で正しくキャッシュできていなかった名前だけなので、
  Windows では実質的な破棄は発生しない。非 Windows では該当セグメントを含む URL のキャッシュが 1 回だけ再取得になるが、
  プラットフォーム間でキャッシュパスを一致させるため OS 判定は入れずに無条件適用とした
- **本 PR のスコープ外（未対応）**: 姉妹関数 `CharUtils.replaceInvalidFileChars` は無害化していない。
  同関数の唯一の呼び出し元 `src/AozoraEpub3Applet.java:4190` は青空文庫 zip の直接ダウンロード経路で、
  (a) URL 末尾が `.zip` / `.txtz` / `.rar` の場合しか通らず、(b) 結果を `new File(urlPath).getName()` で最終セグメントだけ使うため、
  ファイル名は必ず拡張子付き（`NUL.zip` 等）になる。実測でこれは実ファイルとして作成でき、
  さらにこの経路には `exists()` によるキャッシュ判定が無いため #12 の症状（毎回再ダウンロード → 章欠落）は起きない。
  古い Windows で `NUL.zip` がデバイスに解決される場合はダウンロード内容が捨てられるが、その場合は後続の変換が明示的に失敗する
- テスト: `test/com/github/hmdev/util/CharUtilsReservedDeviceNameTest.java`。
  無害化の網羅に加え、**実 URL 相当の入力で出力が 1 文字も変わらないこと**、
  空文字列 / 連続スラッシュ / 先頭スラッシュで入力が壊れないこと、
  無害化後パスが実ファイルとして `write` → `exists` できること（Windows では無害化前の `NUL` / `NUL.` がここで落ちる）を検証

### 13. 制御文字・末尾空白のパスセグメントで `InvalidPathException`

**場所**: `src/com/github/hmdev/util/CharUtils.java` の `escapeUrlToFile` と、
`src/com/github/hmdev/web/WebAozoraConverter.java` の `safeResolve` 呼び出し全 6 箇所（#12 と同じ経路）

#12 の実測中に発見した別件。Windows の `Path` はセグメント末尾の空白を許さない。

```
Path.of("dir").resolve("bar ")  → java.nio.file.InvalidPathException: Trailing char < > at index 3: bar
```

`InvalidPathException` は `RuntimeException` なので、`safeResolve` の `catch (IOException)` では捕まらず上位に伝播する。
URL 由来のパスセグメントが空白で終わる場合（href に生の空白が含まれるサイト）に、章スキップではなく変換全体が中断し得る。

なお**末尾がドット**のセグメント（`foo.`）は Windows が黙って `foo` に切り詰めるため例外にはならないが、
`foo.` と `foo` が同じキャッシュファイルに衝突する。実害は小さい。
（予約名 + 末尾ドット `NUL.` は #12 と同じ症状になるが、こちらは PR #42 で対応済み。）

**実測結果（PR #44、Windows 11 26200 + JDK NIO）**: 例外になる条件は当初の想定より広く、また狭かった。

| セグメントの内容 | `Path.resolve` |
|---|---|
| **制御文字 (0x00-0x1F、TAB 含む) を含む** — 位置を問わない | **`InvalidPathException`** |
| **末尾が半角スペース** | **`InvalidPathException`** |
| 先頭・中間の半角スペース（`" foo"` / `"fo o"`） | OK（実ファイルも作成できる） |
| 末尾がドット（`"foo."`） | OK（Windows が `foo` に切り詰め） |
| 末尾が全角スペース（`"foo　"`） | OK |
| 末尾が「スペース + ドット」（`"foo ."`） | OK（最終文字がドットのため） |

つまり **(a) 制御文字はどこにあってもアウト、(b) 半角スペースは末尾だけアウト**。
「末尾空白」だけを見ていた当初の想定では制御文字を取りこぼす一方、
中間・先頭のスペースまで潰すと不要な変更になっていた。深刻度も 🟢 低 → 🟡 中 に訂正
（章 1 件のスキップで済むはずが**変換全体が中断**するため）。

**対応（PR #44）**: 2 層で修正した。

1. **`CharUtils.escapeUrlToFile` でサニタイズ（根本対処）**
   - 制御文字 (0x00-0x1F) を位置を問わず `_` に置換
   - セグメント末尾の半角スペースを `_` に置換（`" (?= *(?:/|$))"`）。連続空白はすべて置換され、空白のみのセグメントは `_` の並びになる
   - **予約デバイス名の判定（#12）より後**に実行する。`"COM1 "` は先に予約名として `"COM1 _"` になり、その時点で末尾スペースではなくなるため二重処理にならない
   - 末尾ドットは例外にならないため**対象外**とした（#12 の `NUL.txt` と同じ判断基準。変更すると動作しているキャッシュを無効化するだけになる）
2. **`WebAozoraConverter.safeResolve` で `InvalidPathException` → `IOException` に変換（多層防御）**
   - 呼び出し元は 6 箇所あり、扱いは 2 通りに分かれる。変換を `safeResolve` 側に 1 箇所入れるだけで、どちらも既存の扱いに載る

     | 呼び出し元 | `IOException` 時の扱い |
     |---|---|
     | `:946` / `:1058`（章キャッシュ）、`:1693`（挿絵） | **その 1 件だけスキップ**して次へ進む |
     | `:548` / `:552`（本文キャッシュと `dstPath` 検証）、`:639`（`safeDstFile` 経由の出力 txt） | 上位へ伝播し変換を終了（本文が作れない以上これが正しい） |

   - 1 で取りこぼす未知の不正パス（OS 依存の制約など）でも、`RuntimeException` のまま突き抜けて変換全体が中断することを防げる
   - なお `:477` / `:1692` の `Path.of(this.dstPath)` は `try` の外で評価されるため、`dstPath` 自体が不正な場合はこの変換の対象外。
     ただし `dstPath` は URL 由来ではなく `:548` の検証を先に通るため、実際には到達しにくい

**既存キャッシュへの影響**: サニタイズ対象になるのは、そもそも Windows では例外で書き込めていなかった名前だけなので、
Windows では実質的な破棄は発生しない。非 Windows では該当セグメントを含む URL のキャッシュが 1 回だけ再取得になるが、
プラットフォーム間でキャッシュパスを一致させるため OS 判定は入れずに無条件適用とした（#12 と同じ方針）。

**テスト**: `test/com/github/hmdev/util/CharUtilsInvalidPathCharsTest.java`（17 件）と
`test/com/github/hmdev/web/WebAozoraConverterSafeResolveTest.java` に 1 件追加。
上表の「OK」側が従来出力のまま変わらないことと、無害化後パスが実際に解決・書き込みできることを検証。
`safeResolve` のテストは非 Windows では `Assume` でスキップする。

**将来のリファクタ候補（今回は見送り）**: `escapeUrlToFile` には現在 4 種類のルールが積み上がっている
（`..` 無害化 = #1 / 予約デバイス名 = #12 / 制御文字・末尾スペース = #13）。
実装は「全文字列に対する regex 3 パス + セグメント split（`escapeReservedDeviceNames`）」の混成で、
**順序依存がコメント頼み**になっている。4 ルールとも本質はセグメント単位の処理なので、
「split → 各セグメントにルールを順に適用 → join」のパイプラインに寄せると順序依存が局所化し、将来のルール追加に強くなる。

ただし現状の順序の健全性は検証済みで、**後段ルールが前段ルールの入力を再生成するケースはない**ため今すぐの必要はない:

- `"NUL "` → 予約名判定で `"NUL _"` になり、末尾が `_` なので末尾スペース regex に不一致
- 制御文字 → `_` 置換は `..` や予約デバイス名を新たに生成しない
- `isWindowsReservedName` は末尾の `.` と ` ` しか strip しないため `_` 付きは再判定されない

### 14. 青空 zip 直接ダウンロード経路の `replaceInvalidFileChars` が `:` と制御文字を除去しない

**場所**: `src/com/github/hmdev/util/CharUtils.java` の `replaceInvalidFileChars` と、
唯一の呼び出し元 `src/AozoraEpub3Applet.java:4190-4203`

`replaceInvalidFileChars` は `[?*&|<>"\\]` を `_` にするだけで、制御文字 (0x00-0x1F) を除去しない。
Windows では制御文字を含む名前をファイル API が受け付けないため、**サニタイズできたはずの名前でダウンロードが失敗する**。

**訂正（PR #45、実測）**: 当初 #13 と同一クラス（`InvalidPathException` が `catch (IOException)` を
すり抜ける）と書いていたが**誤り**。Windows 11 + JDK 21 で実測した実際の経路は次のとおり。

| 呼び出し | 実測結果 |
|---|---|
| `:4194` `srcFile.getCanonicalPath()` | **`IOException`（チェック例外）** ← ここで先に落ちる |
| `:4195` `srcFile.getParentFile().toPath()` | OK（親は `dstPath` で URL 由来文字を含まない） |
| `:4203` `srcFile.toPath()` | `InvalidPathException` になるが**到達しない** |

さらに唯一の生きた呼び出し元 `AozoraEpub3Applet.java:4469` は `:4471` の `catch (Exception e)` 配下なので、
仮に `RuntimeException` が飛んでも外へは抜けない。
（`:3199` にも `convertWeb` の呼び出しがあるが、`:3110` から始まる `/*class DropListener ... }*/` の
**ブロックコメント内の死コード**。監査 #7 と同じ「ブロックコメント内が grep にヒットする」パターンなので注意。）

したがって **#13 のような「未チェック例外のすり抜け」は起きない**。実際の症状は
「不正な名前のダウンロードが `IOException` で失敗し、ユーザーには `エラーが発生しました` としか出ない」というもの。
本項は堅牢性・一貫性の改善（監査 #6 でこの関数に持たせたサニタイズ意図の完遂）に位置づけられる。深刻度 🟢 低のまま。

**適用範囲が #13 より狭い理由**:

- この経路は URL 末尾が `.zip` / `.txtz` / `.rar` の場合しか通らない。`:4187` の `ext` 判定は最後の `.` 以降を
  全部取るため、`foo.zip ` は `"zip "`、`foo.zip?x=1` は `"zip?x=1"` となり不一致になる。
  よって **URL は必ず拡張子で終わり、末尾スペースは構造上あり得ない**
- `new File(urlPath).getName()` で最終セグメントのみを使うため、途中セグメントの不正文字・`..`・予約デバイス名は影響しない
- 残るのは「最終セグメントに `:` または制御文字が含まれる URL」（例 `http://host/a:b.zip` / `http://host/foo<0x01>bar.zip`）

**対応（PR #45）**: `replaceInvalidFileChars` に制御文字 (0x00-0x1F) と **`:`** の置換を追加した。

`:` はレビュー（ゲート C）で発見した積み残し。`escapeUrlToFile` は `:` を `_` にしていたのに
この関数だけ素通りさせており、**2 つの関数で対策範囲が乖離**していた。
`:` は RFC 3986 上パスセグメント内で percent-encoding 不要の合法文字なので
`http://host/a:b.zip` は正規のリンクとして到達し、`a:b.zip` が制御文字と同じく
`getCanonicalPath()` で `IOException` になることを実測で確認した
（制御文字は URL 中では通常 `%01` 形式で到達し本経路はデコードしないため、**実際の遭遇確率は `:` の方が高い**）。

再発防止として、制御文字の正規表現を `CharUtils.CONTROL_CHARS` に共有定数化し、
`escapeUrlToFile` と `replaceInvalidFileChars` の双方から参照するようにした。
#13 と違い**末尾スペースの考慮は不要**（上記のとおり URL 末尾が拡張子で終わるため構造上発生しない）。

- 上記の「適用範囲が #13 より狭い理由」は `replaceInvalidFileChars` の javadoc にも書き、
  新しい呼び出し元が生まれたときに前提が崩れないようにした
- 0x20（半角スペース）と 0x7F（DEL）は Windows のパスとして有効なので置換しない。境界をテストで固定した
- テスト: `test/com/github/hmdev/util/CharUtilsReplaceInvalidFileCharsTest.java` に 4 件追加（既存 5 件 + 新規 4 件 = 9 件）
- ミューテーション確認: 制御文字置換を外すと 1 件、`:` を外すと 1 件が赤化

---

## 監査で問題なしを確認した領域

以下は今回の監査で確認し、対応不要と判断した領域。再監査時の重複を避けるために記録する。

- **XXE**: `DocumentBuilderFactory` / SAX / StAX の使用ゼロ。HTML パースは jsoup のみで XXE 経路なし
- **HttpClient**: `WebAozoraConverter`（connect 10s / request 30s）、`NarouApiClient` ともタイムアウト設定済み。リトライは再ダウンロード 1 回のみで無限ループなし
- **ZIP/RAR 読み込み**: `ArchiveScanner` / `Epub3Writer` の zip 画像展開はファイルシステムに展開せず EPUB 内エントリ名のみ使用。zip 経路は `sanitizeArchiveEntryName`（`Epub3Writer.java:1112`）で防御済み。`ArchiveTextExtractor` のキャッシュは `AozoraEpub3.java:552` で `clearCache` 呼び出し済み
- **`Files.list()`**: 全 6 箇所（`AozoraEpub3Applet` 688/2654/4523、`AozoraEpub3Converter` 460、`GlyphConverter` 36、`Epub3Writer` 972）とも try-with-resources 済み
- **状態リセット**: `WebAozoraConverter` の FQDN キャッシュ再利用時のフィールドリセット（`:445-451`）、`englishSentences` / `kanjiNumbers` のクリア（`:1327-1329`）、`Epub3Writer.write` 冒頭の全コレクション clear（`:535-542`）を確認
- **設定ファイル読み書き**: `chuki_*.txt` / `extract.txt` / `update.txt` 系の Reader/Writer は try-finally または try-with-resources で全てクローズ済み、UTF-8 明示
- **`convertNarouTags` の `while(true)`** 2 箇所は終了条件あり（無限ループなし）

### 15. 出典 URL の `<a href>` に縦中横注記が混入しリンクが機能しない

**発見**: 2026-07-25、v1.3.7 リリース前 E2E（`docs/release-procedure.md` §2.1.1）で実際に生成した EPUB を見て発見。
**v1.3.6 でも同じ壊れ方をするため既存バグ**（今回の変更による回帰ではない）。

**症状**: URL から変換した EPUB の末尾にある出典リンクの `href` に、青空文庫の注記記法が混入する。

```html
<a href="https://www.aozora.gr.jp/cards/［＃縦中横］000035［＃縦中横終わり］/files/［＃縦中横］1567［＃縦中横終わり］_［＃縦中横］14913［＃縦中横終わり］.html">https://www.aozora.gr.jp/cards/<span class="tcy"><span>000035</span></span>/...</a>
```

**表示テキスト側は正しく `<span class="tcy">` に変換されている**のに `href` 属性だけが壊れており、**クリックしても飛べない**。

**真因**（コードを読んで確認済み）: `src/com/github/hmdev/web/AozoraTextFinalizer.java`

1. `enchantMidashi()`（`:640-`）が `［＃改ページ］` 直後の底本行を `［＃中見出し］` で包む
2. `convertNumToKanji()`（`:363-386`）で、**見出し分岐（`:369`）が URL ガード（`:379` の `line.contains("://")`）より先に評価される**ため、
   底本行は URL ガードに到達しない。URL 保護が設計されているのに素通りする
3. `convertNumToZenkakuLine()` は `［＃...］` 注記区間をスキップするが **`<...>` タグを考慮していない**ため、
   `convertNumsToZenkakuInSegment()`（`:448-466`）が href 内の 2 桁以上の数字を `［＃縦中横］` で包む

`src/com/github/hmdev/web/WebAozoraConverter.java:1182-1189` が生の `<a href="URL">` を書き出すのが引き金だが、
**壊しているのはファイナライザ**。後段の `AozoraEpub3Converter` は `checkTcyPrev` / `checkTcyNext` で
タグを読み飛ばしており**無実**（当初は converter の自動縦中横を疑ったが誤りだった）。

**修正方針**: `AozoraTextFinalizer` の 3 つのセグメント走査
（`convertNumToZenkakuLine` / `convertNumToKanjiLine` / `alphabetToZenkakuLine`）に、
**既存の `［＃...］` スキップと対称な形で `<...>` タグスキップを追加**する共通ヘルパを入れる。

- `［＃縦中横］` で囲む案は不成立（注記自体がスキップされるだけで、間のテキストは変換される）
- converter 側で抑止する案は的外れ（混入はその前段で発生済み）
- `<a>` は converter が公式サポートする記法なので、生 HTML の埋め込み自体をやめる案は過剰

**他の自動変換の状況**（調査済み）: `alphabetToZenkaku` は `://` スキップあり、
`spaceHyphenation` は全角スペースのみ対象、濁点フォントはかな限定で、いずれも実害なし。
`replace.txt` はユーザー定義の全文置換なので href も対象になるが仕様として容認。

**`.NET` ポートへの影響**: 修正すると EPUB 出力が変わるため `JavaComparisonTests` 5 件のうち複数が落ちる
（なろうの ncode は数字を含む）。**Java と .NET へ同一修正を同時に入れる必要がある**。

**対応（PR #47、Java 側）**: `AozoraTextFinalizer` に共通ヘルパ
`convertOutsideChukiAndTags(String, UnaryOperator<String>)` を追加し、
構造が同一だった 3 メソッドを置き換えた。`［＃...］` と `<...>` のうち先に現れた方を境界に読み飛ばす。

**タグ判定は `</?[a-zA-Z][^>]*>` に限定**している（レビューで 2 度修正した箇所）:

- 当初 `<` から次の `>` までを無条件にタグ扱いしていたが、**顔文字 `(>_<)` などが対で誤検出**され、
  間のテキストが変換されなくなる退行があった（Opus ゲートが検出）
- また「閉じ `>` が無い場合は残りを変換継続」としていたため、**裸の `<` の後ろにある注記の中身まで変換**されていた
  （Codex ゲートが検出）。例: `A<B ［＃ここから1字下げ］` の `1` が変換される
- 「`<` の直後が英字」かつ「閉じ `>` がある」ものだけをタグとみなすことで、両方が同時に解消した。
  中間テキストに現れるタグは `<a href="...">` と `</a>` のみなので実用上の取りこぼしもない

**真因（`:369` の見出し分岐が `:379` の URL ガードより先）は意図的に残している**。
順序を入れ替えると底本行が丸ごと変換対象外になり、**表示テキストの縦中横まで失われて見た目が変わる**ため。
タグ区間だけを保護する本修正なら、href は正常化しつつ表示は従来どおりになる（実測で確認済み）。

**検証**:

| 項目 | 修正前 | 修正後 |
|---|---|---|
| 生成 EPUB の `href` 内の注記 | 1 件 | **0 件** |
| 表示テキストの `class="tcy"` | 3 個 | **3 個（維持）** |

`test/AozoraTextFinalizerTest.java` に 7 件追加（`gradlew test` 全 273 件 PASS）。
`testHrefNotBrokenByTcy` が修正前に RED であること、
タグ判定から英字条件を外すミューテーションで `testEmoticonIsNotTreatedAsTag` が RED になることを確認済み。

> **テスト作成時の注意**: 通常行のテストで href に絶対 URL を使うと、
> `convertNumToKanji` の行レベル URL ガード（`line.contains("://")`）で行ごとスキップされ、
> **タグスキップを一切通らないトートロジーになる**。相対パス（`/a/12345/b.html`）を使うこと。

**本修正でカバーできない同種問題（`[jump:]` 由来アンカー）**: レビュー（ゲート C）で判明。

`WebAozoraConverter.java:2372` が `[jump:URL]` 記法から生成する `<a href="URL">URL</a>` は、
**同じ `printText` の中で**タグ非対応の変換を通過するため、ファイナライザに届く前に壊れる。

- `:2486` `convertNumbersToKanji`（`arabicToKanji` は PH 領域しかスキップしない）
- `:2493` `insertSeparateSpace`（半角 `?` の直後に全角アキを挿入するため、**クエリ付き URL を破壊**する）
- `:2494` `convertTatechuyoko` ほか

`enableNarouTag` 有効時のみ発現する。本修正は finalize 段の対策なので防げない。
底本行（`:1182-1189` で生成 → finalize 段で処理）とは経路が違う点に注意。
**別途 `printText` 側にも同様のタグ保護が必要**。

**`.NET` ポートへの移植（完了）**: `D:\git\aozoraepub3-dotnet` の
`src/AozoraEpub3.Core/Web/AozoraTextFinalizer.cs` に同等の修正を入れた（全 472 件 PASS）。

移植時に判明した事実:

- **`JavaComparisonTests` は落ちなかった**。同テストは `input.txt`（**青空テキスト**）を入力にしており、
  `AozoraTextFinalizer` は URL → txt の段で動くため**比較経路に含まれない**。
  フィクスチャの `input.txt` に `<a href>` 底本行が存在しないことも確認済み。
  「修正すると比較テストが落ちる」という当初の想定は誤りだった
- `.NET` には既に `TransformOutsideAnnotations(line, transform)` ヘルパがあったため、
  正規表現を `［＃[^］]*］|</?[a-zA-Z][^>]*>` に拡張するだけでタグ除外が入った。
  Java のような手書きループの移植は不要だった
- あわせて `DecimalPointRegex` の適用を transform の内側へ移した。
  従来は行全体に適用しており、`/v1.5/` のような URL を含む href を壊し得たため

### `.NET` ポートとの既存乖離（本修正で判明、未対応）

**1. `ConvertNumToKanji` の判定順** — 本修正で解消済み。

`.NET` は `ShouldSkipConversion`（`://` チェック）が見出し分岐より**先**にあり、
底本行を丸ごとスキップしていた。Java は見出し分岐が先。
順序を Java に合わせた（`AozoraTextFinalizer.cs` の該当箇所にコメントあり）。

**2. 見出し行の数字変換ルール — 未対応の乖離**

| 桁数 | Java | `.NET` |
|---|---|---|
| 1 桁 | 全角 | 全角 |
| 2 桁 | 縦中横 | 縦中横 |
| **3 桁以上** | **縦中横** | **全角** |

Java の `convertNumsToZenkakuInSegment` は `digits.length() >= 2` で縦中横、
`.NET` の該当箇所は `digits.Length == 2` のみ縦中横。
**どちらが narou.rb 準拠として正しいか未確認**。比較テストがこの経路を通らないため検出されていなかった。
別途どちらかに寄せる必要がある。

### `[jump:]` 経路の残作業

上記の同種問題（`printText` 内でタグ非対応の変換が走る）は Java / `.NET` とも未対応。

### 要確認（未追跡）

- ~~`src/com/github/hmdev/web/WebAozoraConverter.java:2295` — `[jump:URL]` の `<a href>` 生成で URL が非エスケープ。後段の変換でのエスケープ有無を追跡していない~~
  → **後段で壊れることを E2E で実証した**。監査 #15 として起票済み（下記）

---

## 16. CLI `-url` に zip / txtz / rar の URL を渡すと変換できない（GUI 経路との乖離） — ✅ 修正済み

**発見**: v1.3.7 リリース前 E2E（2026-07-25、2 回目）。**既存仕様であり本リリースの回帰ではない**。

**症状**:

```
$ java -jar AozoraEpub3.jar -url "https://www.aozora.gr.jp/cards/000035/files/1567_ruby_4948.zip" -d out
https://www.aozora.gr.jp/.../1567_ruby_4948.zip を読み込みます
HTTP Response Code: 200
 : List Loaded.
SERIES/TITLE : タイトルがありません
https://www.aozora.gr.jp/.../1567_ruby_4948.zip は変換できませんでした   ← exit 1
```

**原因**: 拡張子が `.zip` / `.txtz` / `.rar` の URL を「アーカイブを直接ダウンロードして変換する」経路に
振り分ける分岐が **GUI 側にしかない**。

- GUI（DnD / URL 入力）: `AozoraEpub3Applet.java:3188` と `:4186` の 2 箇所に分岐がある
- CLI: `AozoraEpub3.java:265-334` の `-url` 処理は**無条件に `WebAozoraConverter`** に渡すため、
  zip をスクレイピング対象の HTML として扱おうとして失敗する

**影響**: 青空文庫のテキスト zip（`NNNN_ruby_NNNN.zip`）を CLI から直接指定できない。
回避策は zip を手元にダウンロードして入力ファイルとして渡すこと（この経路は正常に動作する）。

**対応**: 拡張子判定とダウンロード処理を `com.github.hmdev.util.ArchiveUrlUtils` に切り出し、
GUI（`AozoraEpub3Applet.convertWeb`）と CLI（`AozoraEpub3.run` の `-url` ループ）の両方から呼ぶようにした。

- `ArchiveUrlUtils.isArchiveUrl(url)` — GUI にあった判定（`lastIndexOf('.')` 以降を小文字化して
  `zip` / `txtz` / `rar` と比較）をそのまま移設。クエリ文字列付き URL の扱いを変えると
  GUI の既存挙動が変わるため意図的に据え置いている
- `ArchiveUrlUtils.downloadArchive(url, dstPath)` — 出力先へのダウンロード。
  ファイル名は `CharUtils.replaceInvalidFileChars`（監査 #14）でサニタイズし、
  取得は `NetUtils.openStream`（監査 #5 のタイムアウト付き）で行う。
  失敗時は途中まで書かれたファイルを削除する。同名ファイルは上書き（GUI と同じ挙動）
- CLI はダウンロードしたファイルを変換対象リストに積み、**ローカルの zip / rar 入力と
  まったく同じ変換経路**（`targetFileNames` のループ）で処理する。
  ダウンロード失敗は `errorCount` に加算され exit 1、成功時は従来どおり exit 0 と
  stdout の「変換完了」（narou.rb 互換シグナル）を維持する
- `-d` 未指定時のダウンロード先はカレントディレクトリ

実測（修正後）:

```
$ java -jar AozoraEpub3.jar -url "https://www.aozora.gr.jp/cards/000035/files/1567_ruby_4948.zip" -d out
出力先にダウンロードします : ...\out\1567_ruby_4948.zip
変換開始 : out\1567_ruby_4948.zip
変換完了[0.1s] : ...\out\[太宰治] 走れメロス.epub    ← exit 0
```

テスト: `test/com/github/hmdev/util/ArchiveUrlUtilsTest.java`（拡張子判定・保存先ファイル名・
`file:` URL でのダウンロード／上書き／失敗時のクリーンアップ）と
`test/AozoraEpub3ArchiveUrlTest.java`（CLI 経路の振り分け。ネットワークを使う E2E は
`-DarchiveUrlE2E=true` で opt-in）。

> **既知の制限**: 保存先ファイル名は URL の末尾要素だけで決まるため、
> 別サイト・別ディレクトリの同名アーカイブ（`.../000035/files/1567.zip` と `.../000148/files/1567.zip` など）を
> 1 回の実行でまとめて指定すると後勝ちで上書きされる。GUI から引き継いだ命名規則をそのまま使っている。

> **GUI 側の既知の挙動（本修正では変更なし）**: GUI の zip URL 経路はダウンロードのみを行い、
> 変換までは実行しない（ダウンロード後に `continue` している）。共通化にあたってもこの挙動は維持した。
> 変換まで行うべきかは別途判断が必要。
> **→ 2026-10-12 に変換まで進めるようにした**（利用者の判断。internal の ADR 0001。青空文庫の作品の URL を図書カードの zip に読み替えるのと同時に、CLI と揃えた）。

> **注**: `docs/release-procedure.md` §2.1.1 の「青空文庫 URL 1 件（`_ruby_` を含む zip パターンを推奨）」は
> **card ページ URL または HTML 単話ページ**を指す。zip URL の直接指定は v1.4.0 以降 CLI でも利用できる。

---

## 17. タイトルページの外字画像が `<img src="null"/>` になり epubcheck が ERROR になる — ✅ 修正済み

**発見**: v1.3.7 リリース前の `generateLocalSamples` + epubcheck（2026-07-25）。
**v1.3.6 の配布 JAR でも同じ EPUB が生成されることを実測済み。既存バグであり本リリースの回帰ではない。**

**症状**: `test_data/test_title.txt` から生成した EPUB で

```
ERROR(RSC-007): OPS/xhtml/title.xhtml(59,95):
  参照されているリソース "OPS/xhtml/null" がEPUB内に見つかりません.
```

該当箇所（`title.xhtml`）:

```html
<div class="orgtitle">…タイトル<span class="gaiji"><img src="null"/></span>&amp;&lt;&gt;…</div>
```

**再現条件**: **表題行に画像外字注記があり、かつ参照先の画像ファイルが存在しない**とき。
`test_title.txt` は `fig46187_03.png` を参照しているが `test_data/` に実体がなく、変換時に
`[WARN] 画像ファイルなし (6) : fig46187_03.png` が出る。本文側は画像なしとして処理されるが、
**タイトルページ側は `chuki_tag.txt:713` の `外字画像 <span class="gaiji"><img src="%s"/></span>` に
`null` が埋め込まれたまま出力される**。

**真因**: `AozoraEpub3Converter.convertTitleLineToEpub3`（タイトル行用の変換）に
`writer.getImageFilePath()` の **null チェックが無かった**。
本文側 `convertTextLineToEpub3`（同ファイル :2150-2155）には `if (imgFileName != null)` があり、
画像が解決できないときは何も出力しない。タイトル側だけがガードを持たず、`String.format` に
`null` が渡って文字列 `"null"` が `src` に埋まっていた。

**CI が緑だった理由**（実測で確認。当初「`build/libs/` に ini が無いため」と書いたが誤り）:

1. CI の最初の生成（`ci.yml:162`）はリポジトリ直下の `AozoraEpub3.ini`（`TitlePage=2`）を使うため、
   **タイトルページ入りの `build/epub_out/test_title.epub` を正しく生成していた**
   （CI ログにも title ページ変換由来の `[WARN] 画像ファイルなし (0)` が出ている）
2. しかし後段の「INI マップ確認」ステップ（`ci.yml:190`）が
   `-i build/epub_out/sample.ini -of -d build/epub_out test_data/test_title.txt` を実行し、
   **同名ファイルを上書き**する。`sample.ini` は CSS 検証用の 6 キーしか持たずタイトルページが出ない
3. その結果、epubcheck が検証していたのは**タイトルページの無い方の EPUB** だった

epubcheck 5.2.0（CI 版）でも 5.3.0（ローカル）でも、タイトルページ入りの EPUB は
同じ `RSC-007` を報告することを実測済み。**バージョン差ではなく検証対象の取り違え**。

**影響度**: 🟢 低〜🟡 中。入力側に「表題行の画像外字 + 画像ファイル欠落」が揃った場合のみ。
ただし成果物は epubcheck ERROR になり、EPUB 3.3 非準拠。

**修正内容**（v1.3.7）:

1. `convertTitleLineToEpub3` に本文側と同じ null ガードを追加し、画像が解決できない外字は
   `<img>` を出力しないようにした
2. ユニットテスト 2 件を追加（`AozoraEpub3ConverterTest`）— 画像なしで `<img>` が出ないこと、
   画像ありでは従来どおり出力されること
3. CI に「local samples に対する epubcheck」ステップを追加。`generateLocalSamples` は
   リポジトリ直下の `AozoraEpub3.ini` を使うためタイトルページ経路を通る（上書き問題の影響も受けない）

---

## 依存ライブラリ更新の判断（2026-07-25）

### Velocity の次の版で既定が変わる設定 — 未対応（2026-12-25）

Velocity 2.5 は、`runtime.strict_math` が false のままだと「次の版で変わる」と警告する。変換のたびに利用者の画面に出るので、
`Epub3Writer.initVelocity()` で `runtime.deprecation.warn=false` にして止めた。**止めたので、もう知らせは来ない。**
Velocity の次の大きい版に上げるときは、先に `runtime.strict_math=true` と `runtime.deprecation.warn=true` でテスト一式と新旧の出力比較を回し、
テンプレート（`template/`）の計算に null や数でない値が入っていないか確かめる。

### junrar 7.5.10 → 8.0.0 — ✅ 8.1.2 へ更新（2026-12-25）。以下は見送ったときの判断

**対応**: 再検討の条件（8.0.1 以降の公開・公開から 1〜2 か月）を満たしたので 8.1.2（2026-10-09 公開）へ上げた。
WinRAR の既定形式の RAR5 が読めるようになった。先に `ArchiveScannerRarTest`（無圧縮の RAR4・RAR5 を試験の中で
組み立てる）を足し、7.6.1 で RAR4 が通り RAR5 だけが落ちることを確かめてから上げた。

**API 面の移行コストはゼロ**と確認済み。8.0.0 の破壊的変更は 3 点だけで、いずれも本プロジェクトは未使用:

- `UnsupportedRarV5Exception` の削除
- `FileHeader#getFileNameString` / `getFileNameW` の削除
- `BaseBlock#getHeaderSize()` の削除

`src/` が使うのは `Archive`（`new Archive(File)` / `getFileHeaders()` / `nextFileHeader()` / `extractFile()`）、
`FileHeader`（`isDirectory()` / `getFileName()`）、`RarException` のみ（import しているのは 6 ファイル）。

**実利も明確**: RAR5 は WinRAR の既定形式で 7.5.10 では読めない。CBR 入力で普通に遭遇する。
`.NET` ポートの byte-identical 比較テスト 5 件は txt / zip / Web 経路のみなので影響なし。

**それでも見送る理由**: 8.0.0 は **2026-07-23 公開**（Maven Central の `maven-metadata.xml` の
`lastUpdated=20260723071908` で確認）で、**RAR5 デコーダの新規実装を含むメジャー版**。
公開直後で実地の実績情報がなく、8.0.1 も出ていない。

**再検討の条件**: 8.0.1 の公開、または公開から 1〜2 か月経って重大な issue が上がっていないこと。

### Gradle wrapper 9.2.1 → 9.6.1 — ✅ 実施済み（2026-08-11、v1.5.1 向け）

**対応**: wrapper 更新 + バージョン文字列更新を実施。`gradlew clean test jar` で
551 テスト成功、9.2.1 / 9.6.1 双方の `gradlew dist` 成果物ファイルリスト diff が
空であることを確認（zip 319 / tar.gz 317 エントリ）。以下は当時の判断メモ。

9.x 系内のマイナー更新で破壊的変更なし。ただし 9.6 の目玉（Configuration Cache のヒット率改善）は
本プロジェクトが config cache 未使用のため**実利がほぼない**。急ぐ理由はないが、
放置すると Gradle 10 移行時の差分が肥大するのでパッチ追従として実施する。

進め方: wrapper 更新 + バージョン文字列 5 箇所（`CLAUDE.md` / `AGENTS.md` / `README.md` /
`docs/release-procedure.md` / `docs/modernization-plan.md`）の更新のみの単独 PR。
検証は (a) CI matrix（JDK 21 / 25 / 26）で `gradlew test`、
(b) **9.2.1 と 9.6.1 それぞれで `gradlew dist` を実行し `unzip -l` / `tar -tzf` のファイルリストを diff**
（過去の include 漏れ事故対策）。**リリース直前には入れない**。

### 先にやるべき準備: RAR 経路のテスト整備 — ✅ `ArchiveScannerRarTest`（2026-12-25）

`test_data/` に **RAR / CBR のフィクスチャが 1 件も無く、RAR 経路は完全に無テスト**（2026-07-25 時点で確認）。
このまま junrar を上げると回帰に気づけない。junrar 更新の前に、
RAR4 フィクスチャ + 抽出テストを追加して現行動作のベースラインを確立すること。
これは junrar のバージョン判断と独立して価値がある。

---

## GUI 状態の永続化まわり（2026-08-23 追加）

### 29. i18n 作業のミスで GUI コンポーネント生成コードが壊れていた — ✅ 修正済み

**発見**: 2026-08-23、ユーザー報告「表題ページで横書きを選んでも ini の `TitlePage` が 1 になる」。

**原因**: `90256ae`（変換タブのラベル多言語化）で一括置換が暴走し、
`src/AozoraEpub3Applet.java` のスタイルタブ余白パネル生成部の行が別の文に上書きされていた。

| 消えた行 | 上書きした行 | 症状 |
|---|---|---|
| `group.add(jRadioPageMarginUnit0);` | `jRadioTitleHorizontal = new JRadioButton(...)` | 画面上の「横書き」ラジオとフィールドが別インスタンスになり、`TitlePage=2` を保存も復元もできない。`PageMarginUnit` の 字/% も排他にならない |
| `panel = new JPanel();` | （`3257c1c` で削除されたまま復元されず） | 「テキスト余白 (html margin)」の 4 欄が「@page margin」パネルに合流 |
| `JTextField jTextField = new JTextField("0.5");` | `new JTextField()` | ini に `PageMargin` が無い配布時状態で欄が空 →`margin: em em em em` という壊れた CSS を出力 |

`jCheckTocPage` / `jRadioTocV` / `jRadioTocH` を巻き込んだ分は `3257c1c` で対応済みだった。

**対応**: 3 点とも復元。あわせて全 `JRadioButton` フィールドについて
「生成 1 回・ButtonGroup 登録 1 回」を、全 Swing フィールドについて
「どこかの `add()` に渡っている」ことを機械的に確認した（他に取りこぼしなし）。

**再発防止のヒント**: 同種の事故は
`grep -oP '^\s*\Kj\w+(?=\s*=\s*new\s)' | sort | uniq -c | awk '$1>1'`
（フィールドの二重代入検出）で機械的に見つかる。i18n / 一括置換の後はこれを回す。

### 30. 表紙コンボの選択が ini に保存されない / 多言語ラベルのまま保存される — ✅ 修正済み

**発見**: 2026-08-23、項目 29 の類似事象調査（後半はサブエージェントレビューの指摘）。

**問題 1（永続化漏れ）**: `AozoraEpub3Applet` の `Cover` 保存は
`index == 0` と `index == 1` しか書いていなかった。上流 1.0.6b19（`5e41829`）で
`[入力ファイル名と同じ画像]` が index 1 に挿入され `[表紙無し]` が index 2 へずれた際に
条件が更新されず、**`[表紙無し]` を選んでも ini に書かれない**（前回値が残る）状態だった。

**問題 2（多言語ラベル依存）**: 保存していた値が **UI 言語のラベル文字列そのもの**
（`[入力ファイル名と同じ画像]` / `[Cover: same as input file]`）だったため、
言語を切り替えて再起動すると `setSelectedItem` がどの項目にも一致せず選択なし（index -1）になり、
変換時は「そのラベル名のファイル」を探しに行っていた。

**対応**: 言語非依存のトークンで書くようにした。

- 保存: index 1 → `#samefile`、index 2 → `#none`、それ以外（先頭の挿絵 / `http://` /
  個別パス）→ 空文字。個別のファイルパス・URL を次回に持ち越さないのは従来どおり
- 読み込み: 空 → index 0、`#samefile` → index 1、`#none` → index 2、
  それ以外は従来どおり `setSelectedItem`（**旧形式のラベル文字列を書いた既存 ini も、
  同じ UI 言語であればここで一致する**）
- 定数は `AozoraEpub3Applet.COVER_SAME_FILE` / `COVER_NONE`

`Cover` は GUI 専用キー（CLI / `SettingDefaults` は読まない）なので影響範囲は GUI に閉じる。

### 31. `PreviewServerTest` がこの台で時々止まる（HTTP_2 の client が POST の本文を送らない） — ✅ 対応済（2026-10-11、試験側）

> **見立ての訂正（2026-10-11、internal #18）**: 下の「原因」節の `readNBytes` 説は誤り。
> 固定長のストリームは残りが 0 になれば `-1` を返し、`readNBytes(65537)` は 13 バイトで戻る（実測）。
> 止まっていたのは**本文がサーバに届いていない**ため。
>
> - **起き方**: JDK の `HttpClient` を既定（`HTTP_2`）で使い、`http://` の同じ接続に GET の後、本文付きの POST を送ると、
>   POST の本文が送られず、サーバは本文を待ち続ける。HTTP_1_1 ならどの版でも起きない
> - **いつ起きるか**: 分かっていない。win の台で 2026-08-23 と 2026-10-11 の朝に起きた（JDK だけの小さなプログラムでも再現した）。
>   10-11 の朝（止まる状態の中）は、インストール済みの 21.0.9+10・21.0.12+8 で起き、zip を `D:\git\temp` に展開した
>   21.0.12.1+1 では起きなかった。分けたのが版か置き場かは分からない。
>   利用者がサインアウトしてサインインし直した後は、同じ 21.0.12+8・同じ木でも、試験も小さなプログラムも一度も止まらない
>   （3 つの点 × 3 回、internal #18）。少なくとも版だけでは決まらず、その時の台の状態が要る（原因は未特定）。CI と mac では出ていない
> - **アプリへの影響**: 無い見込み。PreviewServer に POST するのはブラウザだけで、ブラウザは `http://` で h2c の upgrade をしない。
>   アプリの Java の `HttpClient` は外のサイト（https）としか話さない
> - **直し**: `PreviewServerTest` の client を `HttpClient.Version.HTTP_1_1` に固定した（ブラウザと同じ話し方にそろえる）。
>   アプリ本体には触っていない
> - **残り（任意・優先度低）**: 本文が来ない要求でサーバのスレッドが潰れ続けないよう、読み込みに時間の上限を設ける。
>   また止まる状態になったら、サインアウトせずにその場で `jstack` を取り、小さなプログラム（internal #18 の `GetThenPost.java`）を
>   インストール済みの JDK と zip の JDK の両方で回して、何が分けているかを確かめる
>
> 以下は 2026-08-23 時点の記録（原因の節は上のとおり誤り）。

**発見**: 2026-08-23、項目 29/30 の修正後に `gradlew test` が 50 分以上無反応になったため
スレッドダンプを取得。**clean な HEAD ワークツリー（`5811d02`、差分ゼロ）でも同じ場所で再現**するため、
既存のバグ。

**症状**: `gradlew test` が `PreviewServerTest` で停止して完了しない。同クラスで 2 件が壊れている。

| テスト | 症状 |
|---|---|
| `settingsRoundTripThroughApi` | **ハング**（テストランナーごと停止） |
| `postFromAnotherOriginIsRejected` | `PreviewServerTest.java:850` で `ComparisonFailure`（`GET /api/settings` が `{}` を返さない） |

**スレッドダンプ（要点）**:

```
"Test worker"          → HttpClientImpl.send        (PreviewServerTest.java:764)   ← レスポンス待ち
"aozora-preview-http"  → InputStream.readNBytes     (PreviewServer.java:451)       ← ボディ待ち
                          sun.nio.ch.SocketDispatcher.read0 (RUNNABLE)
```

**原因**: `PreviewServer.java:451`

```java
byte[] body = exchange.getRequestBody().readNBytes(PreviewSettingsStore.MAX_BYTES + 1);
```

`InputStream.readNBytes(n)` は **「n バイト読む」か「EOF」まで戻らない**。
リクエストボディが 16 バイトしか無くても 65537 バイト読もうとして待ち続け、
クライアントはレスポンスを待つ、という相互待ちになる。
サーバ側は `com.sun.net.httpserver` の固定長ストリームなので、本来は残量 0 で `-1` が返るはずだが、
この環境（JDK 21.0.12）では socket read でブロックしたままになっている。

**影響範囲**: プレビュー機能の `POST /api/settings` のみ。実ブラウザでも、
Content-Length どおりにボディが届かなければ HTTP サーバのスレッドプールが 1 本ずつ潰れる
（`aozora-preview-http` のスレッド枯渇 → プレビューが応答しなくなる）。
変換機能そのものには影響しない。

**修正方針（別 PR）**（2026-10-11 注: 原因の見立てが誤っていたので、この方針は採らなかった。上の訂正を見ること）:

- `readNBytes(n)` をやめ、Content-Length を見て**その分だけ**読む。
  上限超過（`> MAX_BYTES`）は読み切らずに 413 で切る
- ヘッダが無い / チャンク送信のケースは `readAllBytes()` + サイズ上限のガードで受ける
- あわせて `HttpServer` 側にボディ読み取りのタイムアウトを持たせるか検討する
- テストは既存の `settingsRoundTripThroughApi` /
  `postFromAnotherOriginIsRejected` がそのまま回帰テストになる。
  加えて「Content-Length より短いボディ」ケースを足すと再発を確実に捕まえられる

**当面の回避**（2026-10-11 注: 解消済み。いまは不要）: `gradlew test` を回すときは `PreviewServerTest` を除外する
（init script で `filter { excludeTestsMatching "com.github.hmdev.preview.PreviewServerTest" }`）。
除外した状態では 497 件すべて PASS することを確認済み。

---

## 外字注記のエスケープ判定（2026-08-24 追加）

### 32. ※ と 《》 の外字注記が混在すると行末までの本文が消失する — ✅ 対応済み（2026-10-11）

**対応（2026-10-11）**: 外字注記などから出た特殊文字（`※《》｜＃`）のエスケープを、`※` の前置から内部の印 `CharUtils.ESCAPE`（`\u0001`）に分けた。
`isEscapedChar` は「直前が印か」だけを見る（`※` の個数を数えない）。印は文字の出力（`convertReplacedChar`）で捨て、
`removeRuby`・`getChapterName`・`getTargetStart`（前方参照注記の位置と対象の長さ）・行頭の字下げも印を前提に直した。本文に印の文字があれば `convertGaijiChuki` の入口で落とす。
kyukyunyorituryo 版も同じ方向（`7a03656`〜`444d66d`）だが、そのままは取り込まず、この fork の `appendGaiji` などに合わせて書いた。

- 2026-10-11 の時点の master では、本文は消えなくなっていた（閉じていないルビを救う処理が後から入ったため）。消えていたのは**目次・表題の名前**:
  `［＃中見出し］破損※※［＃始め二重山括弧］１［＃中見出し終わり］` の目次が `破損※` で切れ、`-t 3` で 1 行目にあると表題（とファイル名）も `破損※` になった。直した後は `破損※《１`。
  `test_data` の `test_chapter.txt`・`test_ruby.txt` の目次でも、エスケープの ※ を外しすぎて ※ が消えていたもの（`あ※《１` → 前は `あ《１`）が直る。
- 直す前と後の jar で `test_data` の全 txt を 2 つの文字コード × `-t 0`/`-t 3` の 84 通り変換して比べた。本文の XHTML はすべてバイト単位で同じで、違ったのは上の目次（`toc.ncx`・`nav.xhtml`）の 4 通りだけ（mac）。
- 回帰試験 `test/com/github/hmdev/converter/AozoraEpub3ConverterBareKomeTest.java`。途中の文字列（外字変換・前方参照注記の結果）を見る既存の試験は、`※` を印に書き換えた。
- **振る舞いの変化**: 本文に手で書いた `※《` `※》` `※｜` `※＃` `※※` は、もうエスケープにならない（`※` はただの文字）。
  前は内部のエスケープが `※` だったので、手で書いた `※` も同じに効いていた（説明書では案内していない。青空文庫の書式では `※［＃始め二重山括弧］` などと書く）。
  例: `記号※｜漢字《かんじ》` は前は `記号｜<ruby>漢字…`、今は `記号※<ruby>漢字…`。`※※` は前は `※` 1 つ、今は 2 つ
- 印は幅の無い 1 文字なので、文字を数える・切る所はどこも印を飛ばす必要がある（左右中央の行の長さ・前方参照・同じ長さのルビ・割り注の幅と改行の位置・行頭の字下げ）。
  新しく数える所を足すときは注意。代わりに、エスケープする文字ごとに私用領域の文字へ 1 対 1 で置き換える形（`WebAozoraConverter` の `PH_KOME` と同じ）なら数え方の例外は要らない（未着手）
- 項目 36（`［］` のエスケープ）は別。印に分けたので、足すときは `isEscapableChar` に入れればよい（未判断）

**出自**: upstream issue [kyukyunyorituryo/AozoraEpub3#34](https://github.com/kyukyunyorituryo/AozoraEpub3/issues/34)（2026-08-16 起票、OPEN）。
本 fork でも同一コードのまま残っていることを 2026-08-24 に実測で確認した。

**場所**

- `src/com/github/hmdev/util/CharUtils.java:305-326` — `isEscapedChar(char[]/StringBuilder, int)`
- `src/com/github/hmdev/converter/AozoraEpub3Converter.java:2509-2515` — `convertRubyText` の『《』でのルビ開始判定
- `src/com/github/hmdev/converter/AozoraEpub3Converter.java:2612-2615` — `convertRubyText` 行末処理の `if (rubyStart != -1)` ガード
- `src/com/github/hmdev/converter/AozoraEpub3Converter.java:1344-1352` — 外字注記 → `※` 前置エスケープの生成側

**原因**

1. 外字注記変換は 1 文字の特殊外字（`※ 《 》 ｜ ＃`）に `※` を前置してエスケープする（`※［＃始め二重山括弧］` → `※《`）。
2. `isEscapedChar` は「直前に連続する `※` の個数」の偶奇でエスケープ済みかを判定する（奇数＝エスケープ済み）。
3. `※［＃米印］`（→ `※※`）などが直前に来ると `《` の前の `※` が**偶数個**になり、エスケープ済みの `《` をルビ開始と誤判定する。
4. 誤って開いたルビはエスケープ済みの `※》` では閉じられず、行末まで `inRuby == true` のまま。
   行末処理は `rubyStart != -1` のときしか出力しないため、`《` 以降が**すべて破棄**される。

**再現（`build/libs/AozoraEpub3.jar` v1.6.0-jdk21 相当で実測）**

| ケース | 入力（見出し／本文） | 結果 |
|---|---|---|
| 正常 | `※［＃始め二重山括弧］`（変換後 `※《`＝※1 個・奇数） | 正常変換 |
| 破損 | `※※［＃始め二重山括弧］`（変換後 `※※《`＝2 個・偶数） | `《` 以降と閉じタグが消失 |
| 破損 | `※※［＃米印］※［＃始め二重山括弧］`（変換後 `※※※※《`＝4 個・偶数） | 同上 |

**本 fork 固有の悪化点（upstream の報告範囲より広い）**

1. **本文行でも発生する** — issue は見出し例のみだが、通常の本文行でも `《` 以降が行末まで消える。
   実測では該当行が丸ごと `<p><br/></p>` になった。
2. **見出しが本文の先頭にあると変換が全滅する** — **2026-09-28 訂正: 原因が 2 つ混ざっていた。**
   `-t 3` で 1 行目の見出しが表題になるときの例外は項目 32 が原因（※《》を含まない見出しなら出ない）。
   `-t 0` の例外は ※ も《》も見出しも関係なく、本文が 4 行以下だと出る別の不具合（項目 35）。以下は当時の記述。
   不正 XHTML どころか
   `java.lang.IllegalStateException: No current entry`（`Epub3Writer.endSection` → `Epub3Writer.java:1368`）で
   例外終了し、`出力途中のファイルを削除しました` となって EPUB が 1 つも残らない。
   セクションが 1 度も開始されないまま `endSection()` に到達している挙動だが、
   内部機構は未確認（要調査）。本文の後ろに見出しがある場合は upstream 同様「不正 XHTML が出る」で止まる。
3. **Web 小説経路で踏みやすい** — **2026-09-28 訂正: コードを読む限り成り立たない。** Web 経路は本文の `※` を
   すべて `※［＃米印、1-2-8］` に置き換えるので裸の `※` を作らず、`※［＃米印、1-2-8］` は `※※` にエスケープされる
   （実測: `※［＃米印、1-2-8］※［＃始め二重山括弧］…` は正しく変換される）。Web 経路を端から端まで通した実測はしていない。以下は当時の記述。
   `src/com/github/hmdev/web/WebAozoraConverter.java:2219-2221` と `:2564-2566` で、
   narou.rb 互換のため `≪`→`※［＃始め二重山括弧］`、`≫`→`※［＃終わり二重山括弧］`、`※`/`※※`→`※［＃米印、1-2-8］`
   を**自動生成**している。ユーザーが青空注記を書かなくても、章題に `≪≫` や連続 `※` があるだけで条件に入り得る
   （なろう／カクヨム／ハーメルン作品）。upstream より遭遇率が高い。

**upstream の現状**

作者は未閉じルビの復旧処理のみ暫定投入済み（[`461f5f9`](https://github.com/kyukyunyorituryo/AozoraEpub3/commit/461f5f9bdcea00020a2967f1517ad6c5e20153bd)）。
`convertRubyText` の行末に以下を足すだけの 4 行パッチで、**本 fork には未取り込み**。

```java
} else if (inRuby && rubyTopStart != -1) {
    // ルビ開始と誤認したまま行末に到達した場合は「《」以降をそのまま出力
    convertTcyText(buf, ch, rubyTopStart, end, noTcy);
}
```

作者自身も「『内部エスケープ文字』を分離が一番良さそうだけど、変更箇所が多いので確認が必要」とコメントしている
（[解説記事](https://99nyorituryo.hatenablog.com/entry/2026/08/18/000155)）。

**修正方針**（2026-08-24 時点。2026-09-28 の判断は下の「原因の整理」節）

- ~~**短期**: upstream `461f5f9` 相当を取り込み、消失を止める。~~ — **2026-09-28 見送り**（同じ行の後ろの 》・｜ と、
  目次・前方参照注記の偶奇の写しを救えない。下の節を参照）。
  ただし本 fork 固有の「変換全体が異常終了」がこれで解消するかは要検証（別途 `Epub3Writer` 側の調査が必要）。
- **本命**: `※` 前置をやめて内部エスケープ文字を分離し、`isEscapedChar` のパリティ方式ごと廃止する。**← 2026-09-28 この方針で進める。**
  `CharUtils.removeRuby` / `CharUtils.getChapterName` / `convertGaijiChuki` / `convertRubyText` と広範囲に波及するため、
  `.NET` ポートの byte-identical 比較テスト 5 件（CLAUDE.md の一覧）を回してからでないと着手できない。
- **テスト**: 上表 3 ケース（奇数＝正常 / 偶数 2 パターン＝破損）を `test/com/github/hmdev/converter/` に回帰テストとして追加する。
  本文行ケースと「見出しが先頭」ケースの両方を含めること。

**原因の整理（2026-09-28）**

偶奇の判定そのものは「※ は次の特殊文字を 1 つエスケープする」という文法では正しい（右から数える `isEscapedChar` と
左から読む `convertReplacedChar` は同じ答えを出す）。壊れるのは**エスケープされていない `※` が入力に混じったとき**で、出どころが 2 つある。

1. **変換器自身のエスケープ漏れ** — `convertGaijiChuki` の「U+ のコードのみの注記」の経路は、特殊文字の前に `※` を付ける処理より前に抜けていた。
   `※［＃U+203B］` は裸の `※` に、`※［＃U+300A］` は裸の `《` になる（後者は**ルビとして扱われる**）。
   異体字セレクタ付き（`※［＃U+300A-FE00］`）や 2 文字の `※［＃U+845B-U+FF5C］` は 2 文字以上になるので、
   名前付きの注記でも「1 文字のときだけ付ける」判定をすり抜けていた。
   → **対応済み**: 外字の出力を `appendGaiji` にまとめて両方の経路で通し、コード・外字表から得た文字は**全部の文字**を見て特殊文字の前に `※` を付ける。
   代替文字（`chuki_alt.txt`）は `［＃縦中横］!!!［＃縦中横終わり］` のように注記やルビを書ける（同梱の 16 件はすべて注記入り）ので、
   従来どおり 1 文字のときだけ見る。
   付ける側と文字出力で外す側（`convertReplacedChar`）は `CharUtils.isEscapableChar` を共有する。
   表題・章の名前を作る `CharUtils.getChapterName` は外す文字を正規表現で別に持っていて `＃` が抜けていた
   （表題に `※［＃井げた］` があると `dc:title`・ncx の表題・扉ページが `※＃` になる。修正前から。
   章の名前は出力時にもう一度文字変換を通るので nav・ncx の章は `＃` のまま。mac の CLI で確認）ので足した。`removeRuby` も `｜《》` を別に持つ。
   回帰テスト `test/com/github/hmdev/converter/AozoraEpub3ConverterGaijiCodeEscapeTest.java`。
2. **本文に直接書かれた `※`**（upstream #34 の例そのもの）— **未対応。**
   行末だけ救う upstream `461f5f9` 相当は試したが、同じ行の後ろに `》`・`｜` があると消え、
   `CharUtils.removeRuby`（目次・見出しの名前）と `getTargetStart`（前方参照注記）にある同じ偶奇の写しは救えなかった
   （ゲート 2 の指摘を実行して確認、枝 `wip/escaped-char-net-and-bare-kome` に記録）。
   `《》｜＃` のエスケープを `※` から内部の印に分けて偶奇をやめる方針。kyukyunyorituryo 版も同じ方向
   （`7a03656`〜`444d66d`、2026-08-21〜30、未リリース・issue は OPEN のまま）。

内部エスケープの分離で一緒に扱う、修正前からの不具合（2026-09-28 ゲート 2 の指摘。コードを読んだもので、実行はしていない）:

- `getTargetStart`（前方参照注記の挿入位置）は `》` `］` のエスケープを 1 つ手前の位置で判定している。
  また長さを数えるときにエスケープの `※` を飛ばすが、対象の長さ（`removeRuby` の結果）は `※` を数える
  → **`》` については項目 37 で対応済み**（2026-09-28）
- `convertReplacedChar` のエスケープの道は、`replaceMap` / `replace2Map` で置換すると `ch[idx]='　'`（※※対策）より前に戻るので、
  次の文字も直前の `※` でエスケープ済みと読まれうる（replace.txt に `※` の置換があるとき）
- `〔…〕` の中を外字変換する再帰は `escape` を渡さず常に `true` で呼ぶので、`escape=false` でも `〔〕` の中だけ `※` が付く

同じく内部エスケープの分離で扱うもの（2026-09-28 ゲート 2 の 3 周目。1・2 はゲート 2 が実行して確認、3 はコードを読んだもの）:

1. 裸の `※` の直後の `※［＃U+300A］` は、この修正で名前付きの注記と同じく `※※《` になり、行末まで消える
   （`注※※［＃U+300A］かんじ※［＃U+300B］の後` → master は `注《かんじ》の後`、修正後は `注※`）。U+ の経路が名前付きの経路と同じ振る舞いになったもの
2. 異体字セレクタ付きの特殊文字（`※［＃U+FF5C-FE00］`）は、ルビの出力でセレクタが次のルビの親文字に入る
3. 字下げの強制は `※` で始まる行を字下げしないので、`※［＃U+FF03］` などで始まる行が字下げされなくなる（名前付きの注記は修正前から同じ）
4. `getChapterName` はエスケープを外す文字を別の正規表現で持つ（`［］〔〕` を含み `〔〕` が 3 回重複）。`isEscapableChar` とは連動しない

CLI で実際に変換した結果（mac、JDK 21、`-enc UTF-8`。pre＝master `5ea1c7a`、post＝この修正）:

| 入力 | 設定 | pre | post |
|---|---|---|---|
| 本文に `漢字※［＃U+300A］かんじ※［＃U+300B］の後` | `-t 5` | `<ruby>漢字<rt>かんじ</rt></ruby>の後` | `漢字《かんじ》の後` |
| 本文の後に `［＃中見出し］破損※※［＃始め二重山括弧］１…［＃中見出し終わり］` | `-t 5` | 見出しが `破損※` で切れ、閉じ `</div>` も消える | 同じ（裸の ※、未対応） |
| 1 行目が ※《》入りの見出し、2 行目が本文 | `-t 3` | 例外で EPUB なし | 同じ（未対応） |
| 同上、※《》を含まない普通の見出し（対照） | `-t 3` | EPUB あり | EPUB あり |

GUI（mac、JDK 21、この修正の jar、プロファイル既定・入力 MS932）: 起動し、変換タブの下の欄への Ctrl+V 貼り付けで
`漢字※［＃U+300A］かんじ※［＃U+300B］の後` を含むファイルを変換して `漢字《かんじ》の後` を確認した（⌘V では貼り付けられない）。

`.NET` ポートとの byte-identical 比較（5 件）: 5 件の入力に `※［＃U+`・裸の ※・閉じない《は 0 件。
win で master と修正版（旧 head `8736da1`、U+ の修正を含む）の jar で 5 件 × 2 設定を変換し、
xhtml・css・ncx・フォントはバイト単位で同一、opf は `dcterms:modified` の 1 行だけが違った（同じ jar の 2 回変換でも同じ行が違う）。

---

### 33. 同じ長さのルビで 4バイト文字がサロゲートペアごと分断される — ✅ 対応済（2026-10-11）

**対応（2026-10-11）**: 1 字ずつ振るかどうかを、親文字の char 数ではなく字の数で決める（`AozoraEpub3Converter.rubyBaseUnits`）。
4バイト文字の対は 1 字、後ろに続く異体字セレクタ（U+FE00～FE0F と U+E0100～ の対）は基底字の字に含める。
親文字が N 字で、読みが同じ字の N 文字の繰り返しなら 1 字に 1 つずつ振り、そうでなければ従来どおり一つのルビにまとめる。
単独のサロゲート・基底字の無いセレクタがあれば 1 字ずつ振らない。内部エスケープの印があれば使わない規則と、NULL（前の字にまとめた濁点）の扱いはそのまま。
1 char の字は従来どおり `convertReplacedChar`、4バイト文字・セレクタ付きの字は `convertTcyText` に字ごと渡すので、外字フォント・〓 への置き換え・IVS の出力設定は一つにまとめた場合と同じになる。
`𠀋《ああ》` は `<ruby>𠀋<rt>ああ</rt></ruby>`、`𠀋𠀋《ああ》` と `漢𠀋《ああ》` は 1 字ずつ（対は割れない）、`葛︀葛《ああ》` はセレクタが前の 葛 と同じ `<rt>` の前に付く。
サロゲートもセレクタも無い親文字では字の数と char の数が等しいので出力は変わらない。回帰試験 `AozoraEpub3ConverterSameLengthRubySurrogateTest`。

以下は当時の記述。

**出自**: PR #86（外字フォールバック）の Codex レビュー P2「Apply fallback in the one-to-one ruby path」を対応する過程で発見した既存バグ。
フォールバック機能とは独立に、既定設定でも再現する。

**場所**

- `src/com/github/hmdev/converter/AozoraEpub3Converter.java` — `convertRubyText` の「同じ長さで同じ文字なら一文字づつルビを振る」分岐
  （`convertReplacedChar(buf, ch, rubyStart+j, noTcy)` のループ）

**現象**

本文とルビの `char` 長が一致し、かつルビが同一文字の繰り返しのとき、本文を `char` 単位で 1 文字ずつルビ付きで出力する。
本文が 4バイト文字（サロゲートペア）だとペアの上位・下位が別々の `<ruby>` 要素に振り分けられ、
出力 XHTML に単独サロゲートが 2 つ残る。単独サロゲートは XML として不正なので epubcheck も通らない。

| 入力 | 期待 | 実際 |
|---|---|---|
| `𠀋《ああ》` | `𠀋` に `ああ` のルビ | `{U+D840}` にルビ `あ` ＋ `{U+DC0B}` にルビ `あ` |

**なぜ PR #86 で直さなかったか**

`convertReplacedChar` は `char` 単位の API で、この分岐もペアを前提にしていない。
直すにはループをコードポイント単位に組み替える必要があり、
ルビの分配規則（何文字ぶんのルビをどの文字に振るか）の変更を伴うため、既存出力の byte-identical 比較に影響する。
PR #86 のフォールバック側は「サロゲートは `convertTcyText` に任せる」ガードを入れて回避してある。

**対応案**

- ループをコードポイント単位（`Character.charCount` 進行）にし、本文側のコードポイント数とルビ側の文字数で長さ一致を判定する。
- `.NET` ポートの byte-identical 比較テスト 5 件（CLAUDE.md の一覧）を回してから着手する。
- 回帰テストは `test/com/github/hmdev/converter/` に、上表のケースで追加する。

---

### 35. `-t 0` で本文が 4 行以下だと変換全体が異常終了する — 🔶 一部対応（2026-10-08）

**出自**: 2026-09-28、項目 32 の調査中に見つけた。

`-t 0`（表題→著者名）で、表題・著者の後に**空行が無く**、本文が 4 行以下だと `java.lang.IllegalStateException: No current entry`
（`Epub3Writer.endSection` ← `Epub3Writer.java:1368`）で終わり、EPUB が残らない。本文 5 行以上なら通る。
表題・著者の後に空行があれば、本文 0 行でも通る
（mac、master `5ea1c7a` の jar、空行なしで本文 0〜5・8・10〜12・15・20 行、空行ありで 0・1・2・4 行を実測）。
見出しの有無・※《》の有無には関係しない。内部機構は未調査。

同じ「空行なし」の入力を GUI で開くと、変換前確認の表題が 1・3 行目、著者が 5 行目になった（本文 5 行、2026-09-28 mac）。
表題の塊の読み方が空行を前提にしているのは同じ根かもしれない（未確認）。

**仕組み（2026-10-08）**: 表題の後に空行が無いと、先頭の数行が表題の塊として読まれ、表題ページ（既定の `TitlePage=2`）に回されて本文から抜ける。
本文が短いと全部そこに飲み込まれ、本文の節が 1 度も開かれないまま、`Epub3Writer#writeSections` の最後の `endSection` が zip の項目の無い所へ書いて落ちていた。
本文 5 行で通るのも、本文として残るのが 5 行目だけだから（表題 = 1 行目＋本文 1 行目、著者 = 本文 3 行目のように読まれ、本文 1〜4 行目は表題の塊に入る）。

**対応済み（PR #109）**: 節が 1 度も開かれていなければ、空の節を開いてから閉じる。空行なしで本文 0〜4 行でも EPUB ができる（終了コード 0）。

**残り（2026-10-11 に知らせるようにした）**: 表題の後に空行が無いと、本文の先頭の数行が表題の塊として飲み込まれる（本文 5 行でも 4 行が消える）。

- **利用者の判断（2026-10-11）**: 読み方（空行までを表題の塊とする）は変えない。副題・訳者などで塊が何行にもなる本があり、変えると既存の本の表題ページが崩れうるため。
  代わりに警告を出し、**利用者が自分で直せる**ようにする
- **警告を出す場合**:
  - 塊の後に空行が無く、まだ文字の行が続く（本文 5〜7 行のように、塊の 6 行を取っても行が残る）。`BookInfo.setMetaInfo` が `titleBlockRunOnLine` に印を付け、
    `Epub3Writer` が変換の直前に `[WARN] 表題・著者の後に空行がありません (7) : 先頭の 6 行（1〜6 行目）を表題・著者として読み、本文に入れませんでした。…` を出す。
    変換の直前に見るのは、表題ページの設定と、確認画面で表題の種類を変えた読み直し（`reloadMetadata`）が済んでいるから。
    表題ページが「通常」（`TITLE_NORMAL`）なら塊は本文に残るので出さない（`BookInfo.titleBlockLeavesBody`、変換が塊を本文から外す条件と同じ）
  - 本文が全部塊に入って空になった（本文 4 行以下）。前からある `Epub3Writer` の「本文がありませんでした」に直し方を足した
  - どちらも直し方（`BookInfo.TITLE_BLOCK_ADVICE`）を書く: 表題・著者の行の後に空行を 1 行入れる。表題と著者が 1 行ずつで表題が先なら、画面の「表題: 本文内」を「表題+著者のみ(2行)」に、CLI では `-t 4` にしてもよい
    （2 行だけを表題・著者として取り、残りは本文に残る。実測）。副題・訳者などで塊が本当に長い本に `-t 4` を勧めないよう、条件を書いた
- 読み方と出力は変えない（ログだけ）。例外は次の「あわせて直した」1 件（確認画面で読み直した場合だけ）。試験 `BookInfoTitleBlockRunOnTest`（印）・`AozoraEpub3TitleBlockWarningTest`（警告を出す・出さない、直し方の文面）
- あわせて直した: `setMetaInfo` が `titleEndLine` を戻していなかった。確認画面で表題の種類を「なし」に読み直しても前の塊の終わりが残り、表題ページが中央・横書きだとその行まで本文から落ちていた（PR #148 の `/code-review`）
- 同じ `setMetaInfo` の既存の不具合（PR #148 の `/code-review` で見つけた。未対応・未実測）:
  - 2 行の塊で「表題＋副題＋空行＋著者」と読む分岐（コメント行が 6 行目以内のとき）が、著者に `metaLines[2+arrIndex]`（空行なので null）を入れる。`creatorLine` は 3 行目を指しているので、`metaLines[3+arrIndex]` の取り違えに見える
  - 3 行の塊で訳者を見分ける条件が `metaLines[1].startsWith("―")` と `arrIndex` を足していない。発行者が先頭（`pubFirst`）だと副題ではなく表題の行を見る
- **知らせられない形**: 塊の後に空行があるが、塊に本文が混じっている（例: `表題／著者／本文一／本文二／空行／本文三`。本文一・二が副題・著者として読まれる）。
  副題・訳者のある正しい本（`表題／副題／著者／空行`）と字面で見分けられないので、警告しない
- 10 行以上空行が無く続くと、表題を読まない（表題はファイル名から取る）。本文は消えないので警告しない

### 36. 外字の `［` `］` はエスケープされず、裸の括弧が注記を開閉する — ✅ 対応済み（2026-10-11）

**対応（2026-10-11）**: 注記の解析は `［＃…］` を正規表現で探すので、項目 32 の印（`\u0001`）を前に置いても `［＃` の並びは崩れない。
そこで外字から出た `［` `］` だけは、Unicode の非文字 `U+FDD0`・`U+FDD1`（`CharUtils.GAIJI_OPEN_BRACKET`/`GAIJI_CLOSE_BRACKET`。永久に文字を割り当てない値）に置き換え、
文字の出力（`convertReplacedChar`）と `CharUtils.removeEscape`（目次・表題の名前・発行者・ログ）で `［］` に戻す。1 字を 1 字に置き換えるので字数の数え方に例外は要らない。
本文にこの 2 字や印があれば `convertGaijiChuki` の入口で落とす（`stripInternalChars`）。
`本文※［＃U+FF3B］＃中見出し］後` は `<p>本文［＃中見出し］後</p>` になる。回帰試験 `AozoraEpub3ConverterGaijiBracketTest`。
`test_data` の 84 通りの変換は直す前とバイト単位で同じ（外字の［］を含む本が無い）。

以下は当時の記述。

**出自**: 2026-09-28、項目 32 の修正のゲート 2 レビュー。修正前からある（名前付きの注記でも同じ）。

`convertGaijiChuki` が前に `※` を付ける特殊文字は `※《》｜＃` だけで、`［` `］` は含まれない
（関数のコメントは `※［＃始め角括弧、1-1-46］` を特殊文字として挙げている）。
`本文※［＃U+FF3B］＃中見出し］後` は外字変換で `本文［＃中見出し］後` になり、`<div class="chap2">後</div>` と見出しとして扱われた
（ゲート 2 が実行して確認）。裸の `］` は外側の `［＃「…」に傍点］` を早く閉じうる（未確認）。
`［］` をエスケープする文字に足すと、注記の解析（`replaceChukiSufTag` ほか）が `※［` をどう読むかに波及するので、項目 32 の内部エスケープ分離と一緒に扱う。

### 37. エスケープ済みの `》` で終わる前方参照注記で変換全体が異常終了する — ✅ 対応済み（2026-09-28）

（同じ前走査で変換全体が止まる別の道が項目 38 にある）

**出自**: 2026-09-28、項目 32 の修正のゲート 2 レビュー（3 周目）。修正の前後どちらでも起きる。

`あ※［＃U+300B］［＃「※［＃U+300B］」に傍点］`（`※［＃終わり二重山括弧］` でも同じ）で `replaceChukiSufTag` が
`StringIndexOutOfBoundsException: Range [-1, 11)` を投げる（ゲート 2 が master と修正版の両方で実行して確認）。
`getTargetStart` は `》` のエスケープを 1 つ手前の位置で判定するので、エスケープ済みの `》` をルビの終わりと読み、
`《` を探して先頭より前まで戻って -1 を返し、`buf.insert(-1, …)` で落ちる。
項目 32 の「修正前からの不具合」に挙げた `getTargetStart` の位置ずれと同じ箇所。

**正しい形の入力でも起きる**（mac、JDK 21、CLI `-t 0 -enc UTF-8` で実測。修正前＝`5ea1c7a` の jar、修正後＝この修正の jar）。前方参照注記は注記の直前の文字列に掛かる:

| 入力 | 修正前 | 修正後 |
|---|---|---|
| `題名は猫※［＃終わり二重山括弧］［＃「猫※［＃終わり二重山括弧］」に傍線］です。` | 例外で EPUB なし | `題名は<span class="underline">猫》</span>です。` |
| `閉じ括弧だけ※［＃終わり二重山括弧］［＃「※［＃終わり二重山括弧］」は太字］です。` | 例外で EPUB なし | `閉じ括弧だけ<span class="b">》</span>です。` |
| `書名は※［＃始め二重山括弧］猫※［＃終わり二重山括弧］［＃「※［＃始め二重山括弧］猫…」に傍点］です。` | 例外は出ないが傍点が `書名は《猫》` に掛かる | 傍点は `《猫》` だけ |

前走査（`getBookInfo` → `replaceChukiSufTag`）で落ちるので、1 行でも当たると作品全体の変換が止まる（GUI・CLI とも）。

**対応**: `getTargetStart` の `》` のエスケープを `》` 自身の位置で判定する。エスケープ済みの `※》` は対象の長さ
（`removeRuby` の結果は ※ も数える）に合わせて 2 文字と数え、`※` も飛ばす。
ルビの `《` を探す走査は、エスケープ済みの文字（`※※` や `※《`）を読みの一部として飛ばし、エスケープされていない `《` でだけ止まる
（修正前は任意のエスケープ済みの文字で止まってルビ扱いにしていたので、ルビの読みに `※［＃米印］` があると前タグが読みの中に入り、
行の前の方に `※［＃米印］` があると傍点がそこから掛かった）。
`《` が見つからないとき（入力の誤り `前文の壊れた》［＃「壊れた》」に傍点］` など）は、その `》` を普通の 1 文字として数えて先へ進む
（行頭まで戻ると -1 になり例外になっていた）。
対応する `［` が無い `］` など、ほかの分岐で行頭より前まで戻った場合も、最後に 0 へ丸めて例外にしない
（`猫］［＃「猫」に傍点］です。` は修正前は例外。掛かる位置は保証しない）。
ルビを付ける前方参照注記（`［＃「…」に「…」のルビ］`）も同じ関数を使うので、エスケープ済みの `》` の件は同じく直る。
回帰テスト `test/com/github/hmdev/converter/AozoraEpub3ConverterForwardRefEscapeTest.java`。

残したもの（2026-09-28 ゲート 2 が実行して確認。内部エスケープの分離で扱う）:

- エスケープされていない `》`（入力の誤り）の前の方に別のルビの `《` があると、そこまで戻って傍点が広がる
  （`漢字《かんじ》と壊れた》［＃「壊れた》」に傍点］` → 傍点が行頭から）。修正前からあるが、この修正で走査が
  エスケープ済みの文字でも注記でも止まらなくなったので、修正前より広がる入力がある
  （`ある漢字《かんじ》と米※［＃米印］壊れた》［＃「壊れた》」に傍点］` は修正前 `字` から、修正後は行頭から）。
  ルビを付ける注記では `｜｜猫《ねこ》と壊》《こわ》` のように入れ子になる。どれも入力の誤りに対する出力で、例外にはしないことだけを保証する
- ルビの前の `｜` がエスケープ済み（`※［＃縦線］漢字《かんじ》［＃「漢字」に傍点］`）でも、前タグを `｜` の前に入れて `※` と `｜` を分ける
  （`※` が残り `｜` が消える）
- `］` の分岐も 1 つ戻してから判定している。`］` はエスケープする文字ではないが、直前の文字がエスケープ済みだと誤る
  （行に生の注記が残っているとき。コードを読んだもの）


### 38. 前方参照注記の直後の閉じていないルビで変換全体が異常終了する — ✅ 対応済み（2026-09-28）

**出自**: 2026-09-28、項目 37 の修正のゲート 2 レビュー（3 周目）。修正前から。

`replaceChukiSufTag` は前方参照注記の直後にルビ（`《…》`）が続くとき、ルビの終わりを `buf.indexOf("》", …)` で探すが、
-1 を確かめずに `substring` するので、`猫［＃「猫」に傍点］《ねこ`（閉じていないルビ）で `StringIndexOutOfBoundsException` になる。
前走査（`getBookInfo`）で起きるので作品全体の変換が止まる。エスケープ済みの `※》` も飛ばさないので、
`猫［＃「猫」に傍点］《ね※［＃終わり二重山括弧］こ》` は `猫《ね［＃傍点］※》［＃傍点終わり］こ》` になる（ゲート 2 が実行して確認）。

**対応**:

- ルビの終わりを、エスケープされていない `》` で探す（`findRubyEnd`）。途中で次のルビの `《` に出会ったら閉じていないとみなし、
  ルビを注記の前へ動かさない（後ろのルビの `》` を拾うと、別のルビや注記ごと動かして生の注記が本文に漏れ、タグの入れ子も壊れていた）。
  読みの中の注記（外字変換で入る `［＃小書き］こ［＃小書き終わり］` など）は特別扱いしない。青空文庫の記法では読みの中に入るのは外字注記だけで、
  それは `》` を含まないので、次の `》` まで進めば正しく閉じる。`［＃` で打ち切ると小書き入りの閉じたルビが動かずに裸で出（ゲート 2 の 2 周目）、
  `［＃…］` を飛ばすとほかの注記を巻き込んで生の注記が漏れた（3 周目）。同じ箇所の試行錯誤が 2 回続いたので利用者に諮り、
  Fable の見立て（記法として読みに別のルビは入らないので `《` での打ち切りは残し、`［＃` の特別扱いだけ捨てる）で決めた。
  探し始めは `《` の直後にする（2 文字後からだと空のルビ `《》` の `》` を飛ばしていた）
- `convertRubyText` は**親文字の無い `《` をルビにせず文字として出す**。修正前はルビとして開き、行末や後ろの `《`・`》`・`｜` で
  `《` 以降を捨てていた。ルビを動かさなくなると、傍点のタグで親文字と切れた `《` がこの形になる。
  「ルビ開始文字無し」の警告は、親文字の無い `《` に出会った時点で出す（修正前は `》` の時点で出していた）

**出力が変わる入力**: 親文字の無いルビは、修正前は「ルビ開始文字無し」の警告を出して `《…》` ごと消えていたが、修正後は書いたまま出る
（警告は同じく出る）。「親文字の無い」は `convertRubyText` の判定で、直前が漢字・ひらがな・カタカナ・英数字でない位置のこと:
句読点や「」の後（`です。《ねこ》`、`「漢字」《かんじ》`）のほか、**インラインのタグの直後**も当たる
（`［＃縦中横］12［＃縦中横終わり］《じゅうに》`、画像や注記表示の外字の直後の `《るび》`。見た目の親文字はあるが、ルビにはならない。修正前も同じく消えていた）。
`｜` で親文字を指定したルビ、漢字・ひらがな・カタカナ・英字の後のルビは変わらない。
.NET 比較の 5 件には該当が無く（修正前のログの「ルビ開始文字無し」が 0 件）、出力は変わらない（win で確認）。

| 入力 | 修正前 | 修正後 |
|---|---|---|
| `猫［＃「猫」に傍点］《ねこ` | 例外で変換全体が止まる | `<span class="sesame">猫</span>《ねこ` |
| `猫［＃「猫」に傍点］《ね※［＃終わり二重山括弧］こ》です。` | 傍点がルビの読みの中 | `<span class="sesame"><ruby>猫<rt>ね》こ</rt></ruby></span>です。` |
| `猫［＃「猫」に傍点］《ねこ　犬［＃「犬」に傍点］《いぬ》です` | `猫《ねこ　<span class="sesame">犬点</span>終わり］です`（生の注記が漏れる） | `<span class="sesame">猫</span>《ねこ　<span class="sesame"><ruby>犬<rt>いぬ</rt></ruby></span>です` |
| `猫［＃「猫」に傍点］《ね［＃縦中横］12［＃縦中横終わり］こ` | 例外 | `<span class="sesame">猫</span>《ね<span class="tcy"><span>12</span></span>こ` |
| `です。《ねこ》` / `「漢字」《かんじ》` | `です。` / `「漢字」` | `です。《ねこ》` / `「漢字」《かんじ》` |
| `猫［＃「猫」に傍点］《ね※［＃小書き平仮名こ］》です。`（対照） | 傍点つきルビ | 変わらず |
| `猫［＃「猫」に傍点］《ねこ》です。`（対照） | 傍点つきルビ | 変わらず |

回帰テスト `test/com/github/hmdev/converter/AozoraEpub3ConverterUnclosedRubyTest.java`。

残したもの（2026-09-28 ゲート 2 の指摘）:

- 前方参照注記の後ろのルビの読みの中に、さらに注記がある入力は、修正前と同じ出力のまま（どれも記法の外）。
  `猫［＃「猫」に傍点］《ねこ　犬［＃「犬」に傍点］です》` は後ろの注記ごと動いて外側の走査がずれ、生の注記が漏れて「です」が消える。
  `《ねこ［＃ここから２字下げ］》` は `<rt>` の中で `<div>` が開く。`《ね［＃「ね」に「ネ」のルビ］こ》` は外側のルビが壊れる。
  「動かす範囲に前方参照注記（`［＃「`）が含まれるなら動かさない」とすれば 1 つ目は防げる（外側の走査は現在の一致より前だけを編集する前提のため）が、
  同じ箇所にまた規則を足すことになるので入れていない

- 目次・表題・章の検出に使う `CharUtils.removeRuby` は、親文字の有無にかかわらず `《` をルビとして扱う。
  本文では親文字の無い `《…》` が出るようになったが、目次・表題からは消え、閉じていない形では `《` 以降の行末までが消える
- 空のルビ `《》` は、注記の前へ動いたうえで中身の無い `<rt></rt>` になる（注記が無い `猫《》` も修正前から同じ）
- `｜漢字》です`（`《` の無い `｜` のルビ）は `漢字》` が消える（修正前から）
- ルビの範囲の決め方が 4 か所（`findRubyEnd`・`getTargetStart`・`removeRuby`・`convertRubyText`）に分かれている。
  内部エスケープの分離（項目 32）と一緒に、1 つの走査にまとめたい

---

## リーダーでの表示（2026-09-27 追加）

### 34. 縦書きの「左右中央」ページ（章の中扉・表題ページ）が Thorium Reader で右端に寄る — 🔶 一部対応（2026-09-28）

**出自**: narou.rs 導入ガイドの補足ページに載せる「見た目の比較」（`docs/narou-rs-setup-details.md#rendering`）を撮影した際に気づいた。

**意図されている配置**

中扉ページが読み込む `template/OPS/css/vertical_middle.css` は、冒頭のコメントが「縦書き用 左右中央」で、
`table.middle { padding-top: 3em }` / `table.middle td { vertical-align: top; padding-top: 2em }` を指定している。
つまり**上下は上寄せ（余白つき）、左右はページ中央**が意図と読める。

**現象**

narou.rs v0.4.4 経由で v1.6.1-jdk21 が出力した章の中扉（`<table class="middle">` + `<div class="chap1">`）を
Thorium Reader 3.5.1（Windows 11、既定の表示設定、ウィンドウ 700×900）で開くと、
柱と章題がページ**右端**に寄り、左右中央にならない（上寄せは意図どおり）。
同じ本文を組み込みエンジン（AozoraEpub3_Lite）で変換した中扉は、ページ上部の中央寄りに出る。
画像は `docs/assets/narou-rs/engine-compare/chapter-java.png` / `chapter-lite.png`（撮影後に幅 480px へ縮小）。

**調査結果（2026-09-27）**

実験はすべて Thorium Reader 3.5.1、ウィンドウ 700×900。EPUB の CSS だけを書き換えた複製を作って比べた
（Thorium が既存の本と同一視しないよう `dc:identifier` も変えた）。

1. **narou.rs は関係ない。** AozoraEpub3 v1.6.1-jdk21 単体で `［＃ページの左右中央］` を含むテキストを
   既定設定で変換しても、同じ `<table class="middle">` + `vertical_middle.css` の組み方になる。
2. **縦書きの表題ページも同じ。** 表題ページを「中央」（`TitlePage=1`、`BookInfo.TITLE_MIDDLE`）にして変換した表題ページも
   `table.middle` を使っており、書名・著者名が右端の細い列に出る。影響は章の中扉に限らない。
   なお「既定」は 2 つある（2026-09-28 追記）: ini が無いときの既定（`SettingDefaults` の `TitlePage=1`）は中央なのでこの形になるが、
   同梱の `AozoraEpub3.ini` は `TitlePage=2`（横書き）なので、配布物の既定のままでは表題ページにこの症状は出ない（章の中扉には出る）。
3. **原因は `vertical-align` ではなく、表の幅。** `table.middle` と `td` に背景色を付けて見ると、
   表は `width:100%` の指定にかかわらず**中身の幅まで縮んだ細い列**になり、ページ右端（縦書きのブロック方向の先頭）に置かれている。
   `td` の `vertical-align` を `top` から、hmdev 版の `middle` に戻しても、右端に出るのは変わらない
   （表そのものが細いので、セル内の揃え方では中央に寄らない）。
   縦書きの文書では表の `width` がブロック方向の長さに当たり、ページ送り型のリーダーではその基準の長さが決まらないため、
   `100%` が効かずに縮んでいると考えられる（仕組みの説明は推定。細い列になっていること自体は実測）。
4. **`vertical-align: top` への変更の経緯。** hmdev 版（2012）は `middle` だった。この fork の `26057a0`（2025-12-16、JDK21 対応の一括コミット）で
   `top` + `padding-top` に変わっている。コミットメッセージは「CSS調整」だけで、理由は残っていない。
   3. のとおり Thorium ではこの変更の前後で見た目の左右位置は変わらないので、右端に寄るのはこの変更で入った退行ではない。
5. **組み込みエンジン（AozoraEpub3_Lite）が中央に寄る理由。** 文書全体を横書きにし、その中に縦書きのブロック
   （`<div class="main vrtl block-align-center">`）を置いて、`margin: 0 auto` で左右中央に寄せている。
   横書きの親の中なら幅が決まっているので、中央寄せが効く。2024 年までの narou.rb 経由の EPUB（`item/` 構成）も同じ組み方だった。

**未確認のこと**

- Kindle・Apple Books・Kobo など、Readium 系以外のリーダーでの表示（この PC では試せない）
- `body.kindle` 向けの別経路（`div.kindle_outer` / `kindle_inner`）の表示

**対応案（方針はユーザー判断）**

- A. 左右中央ページだけ、文書を横書きにして中に縦書きのブロックを置く組み方（Lite・電書連ガイドと同じ）に変える。
  `docs/dpfj-v114-compliance-plan.md` §3.4「ステージ C+」の `<html class="hltr|vrtl">` 付与とも方向が合う
- B. 現行の表組みのまま、表の幅を確定させる CSS を探す（効くリーダーの範囲の確認が必要）
- どちらも出力が変わるので、`.NET` ポートの byte-identical 比較テストへの影響を確認する。
  狙った見え方になるかは、複数のリーダーで確認してから決める

**方針（2026-09-28 利用者の決定）**: 案 A。ただし試作と実測で次のことが分かり、「1 列・1 ページに収まる中扉だけ」に絞った。

- 試作（左右中央とページ左をすべて横書きの親＋縦書きのブロックにした版）を Thorium 3.5.1（win、700×900）と Apple Books（mac）で撮った。
  短い中扉・表題ページは左右中央になった
- **左右中央の後に改ページ無しで本文が続く節**（試験では 60 段落・4,805 字）は、縦書きのブロックがページを超えても分割されない。
  Thorium では最初の画面が末尾の段落で、**章題と第 1〜49 段落にページ送りで届かない**（横スクロールでしか見えない）。
  修正前の表は Thorium で 8 ページに分かれて全部読めた（Books では修正前も文字が重なって読めない）
- **縦書きのブロックの高さをページに揃える指定**（html・body・div の `height:100%`、div の `100vh`・`95%`、上の余白の有無）は、
  Books では新しい組み方のページの後に毎回白紙のページを足し、Thorium では下寄せの文字と列の終わりの文字を下端で切った
- 高さを指定しなくても、**列の終わりまで届く行**（試験では 67 字の章題）は、Books で後ろに白紙のページが入り、Thorium で各列の下 2 字が切れる
- Thorium は body の唯一の子が縦書きだと文書を縦書き扱いにし、縦書き用の余白を `!important` で足す（調べた結果。高さを揃える方法は後で調べる）

実装:

- 事前走査（`getBookInfo`）で左右中央の節ごとに、行数（文字のある行と、その間の空行）と、各行の字数（ルビ・注記を除いた文字、空白、字下げの字数）を数える。
  **10 行を超える・20 字を超える行がある・画像がある・地付き／字上げ／大きな文字／改行の注記／折り返し・字詰めの字下げの注記・タグ（文字のまま出力されるものを含む）がある・
  字数の読めない字下げがある・出力されるコメントがある・節を閉じた改ページの次が画像単ページ（表紙に移すと改ページが省かれる）**のどれかなら `BookInfo` に登録し、
  変換時に `PAGE_MIDDLE_TABLE`（従来の表組み）で改ページする。迷う形は従来の表に倒す
  （20 字は、大見出し 150% で狭い端末の 1 列に収まる長さとして置いた。Thorium 700×900 では大見出しで 1 列 31 字）
- 既知の近似: 見出しの文字の大きさと、親文字より長いルビの幅は数えない。見出しの大きさの行が 10 行近く並ぶ節や、長いルビで列の終わりに届く行は、
  狭い端末で幅のはみ出し・列の終わりの切れが起こりうる
- 残った節（Kindle 向け・横書きの本を除く）だけ `<html class="hltr">` の中に `<div class="vrtl middle">` を置く。高さも上の余白も指定しない。
  判定は `Epub3Writer.startSection` で `SectionInfo.Hltr` に 1 度だけ決め、`xhtml_header.vm` と `xhtml_footer.vm` はそれを見る
- ページ左・表題ページは従来の表のまま（下寄せ＝地付き・著者名を保つ）

スパイク（2026-09-28、master の jar で実物を変換して数えた）:

| 入力 | 左右中央の節 | 長さ |
|---|---|---|
| 青空文庫（無作為 516 作品。対照の「底本」は 516 件すべてで検出） | 5 作品・7 節 | すべて 141 字以下・8 行以下（扉・献辞・登場人物）→ 新しい組み方 |
| カクヨム（章ありの 17 話） | 2 節 | 2,242 字・2,941 字（Web 変換が章の中扉の後に改ページを入れず、章の第 1 話がまるごと入る）→ 従来の表 |
| なろう（章ありの 17 話・章なし 1 作） | 0 | Web 変換で章題が取れていない |
| ハーメルン・暁・novelist.jp・2.novelist.jp・FC2 | 0 | サイト定義に章の規則が無い |
| ノクターン | 計測不能 | Web 変換で本文が取れていない |
| mai-net・dnovels・newvel | 変換不可 | 定義が DEFUNCT／403／ドメイン消滅 |

narou.rs の通常の変換は章題の直後に改ページを入れる（短い節）。ただし中扉に柱（作品名）を入れるので、作品名が 20 字を超えると従来の表になる。
hotentry は左右中央＋題＋地付きの著者＋本文全体を 1 節にする（長い節）。

この実装で組み方が分かれる例（2026-09-28）: 上の青空文庫 5 作品のうち 3 作品（5 節）が新しい組み方、2 作品（1 行 21 字の献詩・58 字の 1 行）が従来の表。

**残り**: Web 変換が章の中扉の後に改ページを入れるようにすれば（narou.rb 互換）、カクヨムの章の中扉も新しい組み方になる（別 PR の候補）。
→ **2026-10-08 訂正**: 改ページは入れた（PR #98）が、中扉の柱に出る作品名が 20 字を超えると従来の表のまま（カクヨム 16818093073762858076 は作品名 62 字で表）。
Web 小説の作品名は長いことが多いので、Web 変換の中扉の多くは表のまま。表の中身は柱と章題だけになったので、本文が詰め込まれて重なることはなくなるはず（Apple Books で未確認）。
縦書きのブロックの高さを両方のリーダーで揃えられれば、1 列に収まらない節と下寄せも扱える（後で調べる）。
→ **2026-11-07**: 1 列に収まらない行のある節は、ブロックに `height: 80vh` を付けて折り返す（`div.vrtl.wrap`、internal #8・PR #217）。Books・Thorium で確認。`max-height` は Thorium で効かない。下寄せは未対応。
Kobo・Kindle の実機（Send to Kindle で送った EPUB を含む）は未確認。

## 出力パスの検証（2026-10-08 追加）

### 39. 実パスと字面のパスを混ぜる比較が残っている — 🔶 一部対応（2026-10-08）

**対応済み**: `AozoraEpub3#getOutFile` は、出力先を `toRealPath()` で解決する一方、まだ無い出力ファイルを `toAbsolutePath()` のまま比べていて、
symlink（macOS の `/tmp` → `/private/tmp`）・junction・8.3 形式の短い名前を通した出力先で、初めて変換する本が「出力パスが許可されたディレクトリ外です」で止まっていた
（narou.rs から 2026-09-23 に報告。mac で `AozoraEpub3ArchiveUrlTest` が落ちていたのも同じ）。
`WebAozoraConverter#safeResolve` の `realPath` を `com.github.hmdev.util.PathUtils` に移し、出力先と出力ファイルの両方をそれで解決して比べる。
返す出力パスは検証した実パス（渡された形を返すと、検証の後でリンクが差し替えられたときに出力先の外へ書けてしまう＝codex の P1）。
プレビューの本棚は実パスで同じ本を見分けるようにした（変換した本と、リンク経由で走査した棚の本が二重に並ばない）。
完了のログに出るパスは実パスになる（リンク・8.3 の短い名前ではなく）。MAX_PATH の切り詰めは渡された形の長さで測るので、実パスが 260 字を超えることはありうる。
Windows 11 の実機で、junction・8.3 の短い名前・親が junction の出力先が通ること、UNC・subst は新旧とも通ることを確かめた（win2）。

**残り**:
- 同じ形（`Files.exists ? toRealPath : toAbsolutePath().normalize()`）の比較が `AozoraTextFinalizer#finalize` に、近い形が `ImageInfoReader#getImageFileSafe` に残る。
  `finalize` は対象の中間テキストがいつも存在するので今回の症状は出ないはず（未確認）。`PathUtils.realPath` に寄せると 1 か所で済む
- `PathUtils.realPath` は `..` を字面で畳んでからリンクを辿る。`-d /a/link/../out`（link → /b/c）は OS の解釈（/b/out）ではなく /a/out として検証し、/a/out に書く（以前は断っていた）
- 出力先の外を指すリンクを断る升（`AozoraEpub3GetOutFileTest#existingOutputLinkPointingOutsideIsRejected`）は、ファイルの symlink を作れない Windows（開発者モード無し）では飛ばされる
- `assumeSymlinkSupported`（symlink が作れなければ junction）が `WebAozoraConverterSafeResolveTest` と `AozoraEpub3GetOutFileTest` に 2 つある

## 濁点・半濁点の合成（2026-10-08 追加）

### 40. 濁音・半濁音・促音に濁点を重ねると別の字に化ける（本家 #17） — 🔶 一部対応（2026-10-08）

**対応済み（PR #104）**: `AozoraEpub3Converter#composedDakuten` が文字の番号に +1/+2 するだけだったので、縦書きで `が゛→き`・`ぱ゜→び`・`っ゛→つ` などに化けていた。
基底字がもう濁音・半濁音（NFD で 2 文字）のときと、`っ`・`ッ` のときは合成しない。出力が変わるのは縦書きの 61 組だけ。

**残り**:
- .NET 比較の 5 件の入力には 61 組が 1 つも無く、master との差は 0（2026-10-08 win2）。**5 件の比較の呼び方では DakutenType=2 と濁点フォントの道は試されない**（ini が読まれず既定値で動く）。DakutenType=2 は `-i` で ini を渡して別に確かめた（`っ゛` は濁点フォント、残りは並べて出る）
- `ヰ゛→ヸ`・`ヱ゛→ヹ` は今も合成しない（Unicode の NFC では合成できる）。`gaiji/dakuten/` にもこの組のフォントは無いので、DakutenType=2 では並べて出る
- 合成しなくなった 61 組は、DakutenType=2 で濁点フォントが無いと、重ね（`<span class="dakuten">`）ではなく並べて出る（`ッ゛` と同じ道）。narou.rb の既定は DakutenType=2
- 目次（`convertTcyText(String)` の経路）は U+3099 を ゛（U+309B）に変えないので、結合文字で書かれた `が\u3099` は、DakutenType=0 で目次だけ結合文字のまま出る
- 範囲と +1/+2 の手書きの表を、NFC の合成（`Normalizer.normalize(base + mark, NFC)` が 1 文字になるか）に置き換えれば、上の ヰ・ヱ も含めて一度で揃う。全仮名 × ゛゜ を NFC と突き合わせる升も足すとよい
- `DakutenComposeTest` の DakutenType=2 の期待は、作業ディレクトリからの相対パス `gaiji/` に頼る（プロジェクトの root 以外から走らせると赤になる）

## 本棚のランキング（2026-10-11 追加）

### 41. ランキングの問い合わせはプレビューの 4 本のスレッドで待つ — 🔶 一部対応（2026-10-11）

**対応済み**（PR #127）: `api/ranking` は、なろう小説 API の応答を受け取り終えるまでを 30 秒の期限 1 つで囲む
（見出しの後で本文が止まっても戻る）。上限を超える長さを名乗る応答は本文を読まずに断る。
ビューアーは選択を 250ms 待ってから最後の選択だけを頼み、タブごとに 1 本ずつにした。同じ問い合わせはサーバが 10 分覚える。

**残り**（2 ゲートの P2。P1 が無いので打ち切った）:
- 問い合わせは `PreviewServer` の共有の 4 本のスレッドで、なろうの返りを待つ（最長 30 秒）。なろうへ同時に出すのは 2 本までにして
  （3 本目は待たずに 503）、2 本はいつも空くようにした。根の直しは `sendAsync` の返りで応答する形か、ランキング専用の小さなスレッド
- 同じ問い合わせが同時に 2 つ来ると、両方がなろうへ行く（覚えるのは取り終えてから）。取りかけの `CompletableFuture` を問い合わせごとに共有すれば 1 本で済む
- 長さを名乗らない応答（chunked）は、期限までは上限を超えても溜める
- 毎回 `HttpClient` を作って捨てる（TLS をつなぎ直す）。`NarouApiClient` と、なろうの API の道が 2 つある（あちらは JSON を手で走査し、本文の期限が無い）
- ジャンル・期間の表が、Java（`NarouRanking.GENRES`/`PERIODS`、`KakuyomuRanking.GENRES`/`PERIODS`）と JS（`RANKING_GENRES`/`RANKING_POINTS`、`KAKUYOMU_GENRES`/`KAKUYOMU_PERIODS`/`RANKING_SITES`）の 2 か所にある（`viewer.html` の期間は 2026-10-11 のカクヨムの PR で JS へ移した）。ずれると 400 になる（黙って違う結果にはならない）
- カクヨムはページの `__NEXT_DATA__` を丸ごと（1 件 350KB ほど）覚えて渡す。32 件まで覚えると 11MB ほど。要る所だけに削るなら JSON の読み手が要る（プレビューは持たない方針）
- 本棚の読み直しが失敗したとき（`state.library` が null）、落とした札は「落とす」に戻る（サーバがもうある作品を断るので二重には落ちない）

### 42. GUI の設定の保存が、終わり方によっては漏れる・途中で切れる — 🔶 一部対応（2026-10-11、internal #28）

**対応したこと**: Windows のサインアウト・シャットダウンでは `windowClosing` を通らずにプロセスが終わり、
`AozoraEpub3.ini` が保存されなかった（実測）。窓が手前から外れたとき（`windowDeactivated`）にも保存するようにした。

**窓が手前のまま終わる道も、これで保存される（2026-10-11 実測、Windows 11・JDK 21）**: 窓を手前に置いたまま
`shutdown /l` を打つと、Windows が終わり際に窓を手前から外し、約 0.33 秒後に `windowDeactivated` が来る。
本物の GUI（master 12c61c4）では、`shutdown /l` の 0.35 秒後に ini が書かれ、動かした位置が残った（ini は全行そろっていた）。
`windowClosing` は来ない。シャットダウンフックは始まるが、0.2 秒もたたずにプロセスが殺されるので、そこで保存はできない。
Windows Update の自動再起動も同じ終わり方と見ているが、測ってはいない。

**残り**:

- **終わり際の保存は、殺されるまでの短い間に収まっているだけ**: 書き終えたのは殺される前だったが、
  余裕がどれだけあるかは分からない。遅い台や ini が大きいときは間に合わないかもしれない（下の「書いている途中」の項と同じ問題）
- **書いている途中で殺されると ini が空・途中までになる**: ini はその場で上書きする（一時ファイルから置き換える形は
  PR #125 で権限・置き場・リンクの後退が出てやめた）。保存の回数が増えた分、この機会も増えた。
  書く前に `.bak` を残す・読むときに壊れていたら `.bak` を使う、などを検討する
- **GUI と CLI が同じ ini を書く**: GUI を開いたまま CLI（`IniWebShelf`）で Web 本棚を決めると、GUI が次に ini を書くときに
  画面の設定で上書きして消える。以前は GUI を終えるときだけだったが、いまは窓が手前から外れるたびに起きる。
  また CLI が GUI の書きかけの ini を読むと、欠けたまま `load` が通り、欠けたまま書き戻しうる（GUI はその場で上書きするため）。
  根の直しは、GUI が書く前に ini を読み直して自分の変えたキーだけを重ねる形
- **変換中は窓が手前から外れても保存しない**: Web 変換が画面の設定（文字コード・表題の形・表紙など）を変換の間だけ書き換えるため
  （PR #130 の codex）。そのため変換中にサインアウトすると、最後に保存したあと（最後に窓が手前から外れたあと）の変更は残らない。
  一時的な値を戻す処理は、変換が例外で抜けても戻るよう `finally` に入れた。
  また × で閉じる道（`saveAndExit`）は変換中でも保存するので、Web 変換の途中で閉じると一時的な値が ini に残る（以前から。未対応）。
  根の直しは、一時的な値を画面に書かず、変換に渡す設定だけを差し替える形
- 最小化中は位置・大きさを書かない（最小化したまま窓が切り替わっても、位置が -32000 にならないことは実測済み）。
  そのため、窓を動かしてすぐ最小化し、そのまま終わると、動かした位置は残らない

## 出力の改行（2026-10-11 追加）

### 43. EPUB の改行がテンプレートの置き場・git の設定・ビルドした台で変わっていた — ✅ 対応済（2026-10-11、internal #29）

**何が起きていたか**: 本文は変換処理が LF で書くが、テンプレート（`template/**/*.vm`）と、そのまま格納する
`container.xml`・固定の CSS は、ファイルの改行のまま EPUB に出ていた。テンプレートは git の中で CRLF 20 本・LF 6 本と混ざっており、
Windows の clone（`core.autocrlf=true`）では全部 CRLF になる。結果、どの台で作っても 1 冊の中に CRLF と LF が混ざり、
しかも混ざり方が台で違った（配布物を作る Windows と、CI の Linux で出力が違う）。
`VerticalMiddleLayoutTest` が Windows でだけ落ちていたのはこのため。

**決めたこと（利用者の判断）**: 出力の改行は LF にそろえる。EPUB 3.3 は改行を決めておらず、XHTML・OPF は XML なので、
読む側は CRLF と CR を LF に読み替える（XML 1.0 §2.11）。表示は変わらない。

**直し**: `Epub3Writer.mergeTemplate` が `LfWriter` を通して書き、`writeFile`（container.xml・固定の CSS）も `toLf` を通す。
画像だけの本（`Epub3ImageWriter`）も、テンプレートを直接読まずに `mergeTemplate` を通すようにした（項目 44 も同時に直る）。
テンプレートの改行や git の設定に左右されない。`chuki_*.txt`・ini はメモ帳で開くので CRLF のまま（出力には入らない）。

**確かめたこと**: master と同じ入力 24 冊（青空文庫 `aozora_1567_14913`（走れメロス、MS932）・カクヨム・なろうの 5 作品をお手本と同じ設定で、
`test_data/*.txt` 19 本を既定の設定で）を変換し、master 側の改行を LF にそろえて全エントリを比べた。改行以外の差は 0
（更新日時・UUID は除く）。master の出力はテキストのエントリ 567 個すべてに CR を含み、直した後は 0 個。

**.NET ポート（後追い）**: .NET は `Epub3Writer.cs:299` で出力を CRLF にそろえている（以前の Java に合わせたもの）。
Java に合わせて LF にする。`java-port-back-guide.md` の A7「Java は既に CRLF（対応不要）」も書き直す。
なお .NET の比較テスト（`JavaComparisonTests.cs` の `NormalizeEpubText`）は CRLF を LF にそろえてから比べるので、
リリース手順の「.NET 5/5 PASS」の確認はこの変更では落ちない

### 44. 画像だけの本（画像の zip など）を変換すると、テンプレートが見つからずに失敗する — ✅ 対応済（2026-10-11）

**発見**: 項目 43 のレビューで。`test_data/test_png.zip` を CLI で変換すると
`unable to find resource 'template/OPS/xhtml/xhtml_header.vm'` → `EPUB 変換に失敗` になる。
配布中の v1.6.1（jar の横に `template/` がある置き方）でも、リポジトリから動かしても同じ。

**原因**: `Epub3ImageWriter` の `startImageSection` / `printSvgImageSection` が `Velocity.getTemplate(templatePath+…)` を直接呼んでいた。
テキストの本が通る `Epub3Writer.mergeTemplate` には、外のフォルダと jar の中のテンプレートを探し分ける道があるが、そこを通っていなかった。

**直し**: 2 か所とも `mergeTemplate` を呼ぶ（`protected` にした）。直した後は、どちらの置き方でも変換でき、改行も LF になる（29 エントリ、テキスト 17 本に CR なし）。
GUI も同じ `Epub3ImageWriter`（`AozoraEpub3Applet.java` の `new Epub3ImageWriter(jarPath+"template/")`）を通るので、同じ不具合と同じ直しの範囲に入るとみている。
GUI での実際の変換は確かめていない

## Windows でのテスト（2026-10-11 追加）

### 45. サイト定義を「ホスト名:ポート」のフォルダで探していたため、Windows では Web 変換の結合テストが走らなかった — ✅ 対応済（2026-10-11、internal #29）

**何が起きていたか**: `WebAozoraConverter` は URL の「ホスト名:ポート」と同じ名前のフォルダ（`web/127.0.0.1:8080/`）でサイト定義を探していた。
Windows はフォルダ名に `:` を使えないので、ポート付きのサイトは Windows では定義を置けない。本物のサイトにポートは無いので利用者は困っていなかったが、
テストの偽サイトが `127.0.0.1:<port>` のため、Web 変換の結合テスト 59 件が Windows では一度も走っていなかった（いちばん利用者の多い OS で）。

**決めたこと（利用者の判断）**: サイト定義は URL のホスト名で探し、ポート番号は見ない（`WebAozoraConverter.siteDirName`）。
以前の「ホスト名:ポート」のフォルダが置いてあればそちらを使う（置ける OS で作った定義を壊さない）。キャッシュの置き場は以前から `:` を `_` に替えていて変わらない。
テストは `web/127.0.0.1/` を作る。直した後、Windows で飛ばされるのは OS の都合（シンボリックリンクの特権・POSIX の権限・末尾空白・`:` の名前）のものだけ。

**あわせて**:
- `WebShelfPrefsTest` の「末尾の空白を残す」は、Windows にその名前が無いので別のテストに分けて Windows では飛ばす（`PreviewServerTest` の同じ趣旨の升と同じ）
- `JavaAozoraVsReferenceTest` は通常のテスト一式から外した（`-DreferenceCompare=true` を付けたときだけ走る）。
  お手本は Java が作った物で、Java の正しさは確かめられない。意味があるのは .NET ポートとの差を見ることだけで、.NET は Java に後追いで合わせる（2026-10-08 利用者判断）。
  いま落ちるのは #96 の CSS がお手本に入っていないため（比べる前に CRLF を LF にそろえるので、改行の違いでは落ちない）

**.NET ポート（後追い）**:
- .NET の `WebAozoraConverter.cs` もサイト定義を「ホスト名:ポート」のフォルダで探している（194 行あたり）。ホスト名で探すように合わせる
- 別件: .NET は HTML キャッシュのフォルダにも「ホスト名:ポート」をそのまま使う（1521 行あたり、`Path.Combine(root, fqdn)`）。
  Java は `escapeUrlToFile` で `:` を `_` に替えているので、Windows でポート付きの URL を取ると .NET だけ失敗する見込み（未確認）

## Web 変換の文字の逃がし（2026-10-12 追加）

### 46. Web 変換がサイトの文字の「［＃」を逃がさず、注記として読まれる — ✅ 対応済（2026-10-12、internal #38）

**出自**: PR #146（柱）の確かめレビュー（mac、2026-10-11）。ソースを読んで見つけた。実在の作品名では未確認。

**何が起きていたか**: `WebAozoraConverter.printText` が逃がすのは `《》※` とタブだけで、`［＃` は逃がさなかった。作品名・章題・本文に「［＃」があると、変換器が注記の始まりとして読む。
作品名が「作［＃品」だと、章の扉ページの柱が `［＃ここから柱］作［＃品［＃ここで柱終わり］` になり、`［＃品［＃ここで柱終わり］` が 1 つの注記として読まれて柱が閉じない（「品」も消える）。

**調べた事実（2026-10-12）**:
- narou.rb 3.8.2 は本文・章題・話の題の「［＃」を逃がさない（作者が本文に書いた注記・返り点は効く）。作品名は柱にそのまま入れる（`novel.txt.erb`）ので、柱が閉じないのは narou.rb も同じ。
  記号の全角化（`symbols_to_zenkaku`）は必ず行い、漢数字化は既定で入るので、本文の `[#1]` は `［＃一］`（返り点の小さな「一」）になる
- AozoraEpub3 の Web 変換の既定は、記号の全角化が切・漢数字化が入。本文の半角の `[#…]` は注記にならず消えない。本文に全角の `［＃…］` がそのまま書かれていると、本物の注記・返り点でなければ消える
- **手元の narou.rb の保存先（`D:\MyNovel`、なろう 71・カクヨム 3 作品）の、サイトから取ったままの HTML（`raw/*.html`）と目次（`toc.yaml`）27,006 ファイルに、`［＃` `[#` `［#` `[＃` は 0 件**。全角の「［」が在るのも 29 ファイルだけ（ただの括弧）
- 返り点 `［＃一］`〜`［＃四］` は漢数字だけの注記（`chuki_tag.txt`、`<span class="sub">`）。数字の形で本文を逃がすと返り点を壊す

途中の版では、本文も番号の形（アラビア数字だけ）を逃がしたが、`/code-review` のたびに別の形（分数・ローマ数字・「１話」など）が見つかり、形の一覧を足し続ける形になった。実例が 0 件なので外した。

**方針（2026-10-12 利用者の決定）**: 題名は全部逃がし、本文は逃がさない（narou.rb と同じ）。本文に「［＃」が書かれた作品が実際に見つかったら、その実例をもとに決め直す。

**対応**: 題名（`printText`。作品名（柱・表題）・シリーズ名・著者名・章題・話の題・日付）と、本文のなろうの `[chapter:…]` の見出しは、`escapeChukiOpenAll` で「［＃」の「［」を
`printText` の**最初**（数字・記号の変換より前）に 1 字の `PH_ESCAPED_BRACKET`（U+E004）に置き換え、最後に `※［＃始め角括弧、1-1-46］` に戻す。変換で「［」の字に戻り、続く「＃」とあわせて「［＃」がそのまま出る。
半角の `[` `#` は、記号を全角にする設定のときだけ「［＃」になるので、そのときだけ逃がす。本文・ルビ・あらすじ（`printBodyText`）は逃がさない。
- 青空文庫の HTML の `<span class="notes">［＃…］</span>`（「［＃「措しい」はママ］」「［＃「…」は底本では「…」］」など。「吾輩は猫である」789_14547 に 7 件）は本文なので、今までどおり注記として読まれ本文に出ない
- `insertSeparateSpace`（！？の後を空ける）は、逃がした「［」の前も「［」と同じく空けない
- 変換の手順が足す注記（英文の退避・記号の外字など）は私用領域の文字（`PH_*`）で書き、後で戻すので逃がされない。構造の注記（柱・見出し・改ページ・太字・区切り線など）は `bw.append` で直に書くので通らない
- 実ページの比べ（master と、取得日時を除いて同じ）: 青空文庫の「吾輩は猫である」（注記 7 件）・「走れメロス」
- 試験 `WebAozoraConverterChukiEscapeTest`（柱・章題・話の題・`[chapter:]` の見出し・題名の `[#1]` を全角にする／しない設定・本文は逃がさないこと（注記・返り点）・！の後の空き・変換が足す注記・青空文庫の span.notes・中間テキストを変換して柱が閉じ、目次の章の名前に残り、返り点が効くこと）

**残り**:
- 本文に全角の `［＃…］` がそのまま書かれていると、本物の注記・返り点でなければ消える（narou.rb と同じ。手元の 74 作品では 0 件）
- `[chapter:第[#1]話]` は見出しが最初の `]` で切れる（以前から）
- 文字に私用領域の U+E000〜E004 があると、`PH_*` と見なされて「［＃］※」などに戻る（以前から。U+E004 は今回から）

**.NET ポート（後追い）**: `WebAozoraConverter.cs` の `printText` 相当（1121 行あたり）も `《》※` だけを逃がす。題名だけ全部逃がす形と、`insertSeparateSpace`・`[chapter:]` の扱いを合わせる

### 47. Web 変換の話の題・章の題の数字が narou.rb と違い、「1,000」が「１,」と縦中横の「000」に割れていた — ✅ 対応済（2026-10-12、internal #43）

**症状**: 話の題の `第1話 1,000円` が `第１話 １,［＃縦中横］000［＃縦中横終わり］円` になった（半角のカンマが残り、後ろの 3 桁だけ縦中横）。

**原因**: `AozoraTextFinalizer.convertNumsToZenkakuInSegment`（v1.3.2、`27404fa`）が「2 桁以上はすべて縦中横、全角の数字も半角にしてから縦中横」としていて、カンマを扱っていなかった。
narou.rb の決まり（`hankaku_num_to_zenkaku_num`、converterbase.rb:583）は違い、実機の narou.rb の出力（`D:\MyNovel\小説データ`）でも確かめた:
半角の 2 桁は縦中横（`第［＃縦中横］54［＃縦中横終わり］話`）、話の題の先頭の半角 3 桁は縦中横（`［＃縦中横］300［＃縦中横終わり］年前の遺跡`）、それ以外は全角（`第１００話`・`４０００`）、もとから全角の数字はそのまま（`１００話`）。

**仕組みのずれ**: narou.rb は話の題・章の題をそれぞれ題として変換する（`convert(text, "subtitle" / "chapter")`）。Java は本文と同じ printText を通し、
仕上げ（AozoraTextFinalizer）が「［＃中見出し］の行か」で後から推し量っていた。そのため: 章の題は printText で本文と同じく漢数字になった（`第10章`→`第一〇章`。narou.rb は `第［＃縦中横］10［＃縦中横終わり］章`）。
漢数字化の設定を切ると話の題の数字が変わらなかった（narou.rb は切ったときも全角・縦中横にする）。
仕上げは見出し化（enchantMidashi）を数字の変換より先にしていたので、改ページの直後の本文の行（話の題の無い話の 1 行目・奥付の「底本：」）にまで話の題の決まりを当てた（narou.rb は数字の変換の後に見出し化。converterbase.rb:1358・1403）。

**対応**: 題の種類（`WebAozoraConverter.Heading`）を printText に渡し、題の数字は printText の中で narou.rb の決まりで変換する（`convertHeadingNumbers`。漢数字化の設定に依らない）。
数字の間のカンマは全角（narou.rb は記号を全角にする段で全角になる。本文のカンマ区切りの数字と同じ `１，０００`）。
仕上げは見出しの行の数字に触らず、数字の変換を見出し化より前にした（narou.rb と同じ順）。
試験: `AozoraTextFinalizerTest` の 2 件（全角 2 桁を縦中横にする・奥付の URL の表示を縦中横にする）と、Web 変換の途中の出力で話の題の数字が半角のままだと見ていた
`WebAozoraConverterChapterHeaderTest`・`WebAozoraConverterChukiEscapeTest` は前の作りを固定していたので、利用者の了承を得て書き換えた。新しい試験は `WebAozoraConverterHeadingNumberTest`。
確かめ: なろうの n9623lp（152 話）で、話の題の数字が narou.rb の txt と 1 か所も違わない（Opus の確かめ。2 桁の縦中横・先頭 3 桁の縦中横とも）。

**影響**: 3 桁以上の数字・全角の数字を含む話の題と、数字を含む章の題は、前の版で作った本と見た目が変わる。

**残り（起票だけ。直していない）**:
- Web 変換には URL の退避が無い（narou.rb は `replace_url` で先に退避して、最後にリンクに戻す）。本文・題の URL は英字の全角化・数字の変換を受ける（`https://` → `ｈｔｔｐｓ://`）
- 仕上げの数字の変換は「［＃」で始まる行を飛ばすので、行頭に二分アキの付いた会話の行（`［＃二分アキ］「1,000円…」`）では、カンマ区切りの数字が半角のまま残る（本文の他の行は `１，０００`）
- 話の題の行頭の 【 に二分アキが付く（narou.rb は本文だけ）。話の題の `31. 迷える` の半角の `.` が残る（narou.rb は `．`）。`1.5` が `１．５`（narou.rb は `１・５`。convert_numbers の小数点の段が無い）。いずれも前から
- 英単語 1 語の中の数字（`Chapter12`・`version2024beta`）: 英文の退避（protectEnglishSentences）が複数語だけなので、題では数字が縦中横・全角になる。漢数字化を切っていても（前は切ると変わらなかった。既定の設定では前も縦中横）
- 本文の `[chapter:第１２話]`（なろうの記法）: 本文として通るので、もとから全角の数字は漢数字にも縦中横にもならない（前は仕上げが縦中横にしていた。narou.rb は本文の漢数字化で `第一二話`）
- 題の数字の間のカンマは、記号を全角にしない設定でも全角になる（本文のカンマ区切りの数字も仕上げで同じく全角になる）
- 「目印（PH_BRACKET）を飛ばして数字を変える」の歩き方と半角→全角の数字が、`convertHeadingNumbers`・`arabicToKanji`・仕上げの `hankakuNumToZenkaku` に分かれている（/code-review high）

**.NET ポート（後追い）**: `AozoraTextFinalizer.cs` の見出しの数字の扱いと順（v1.3.2 の形のはず）、printText 相当の題の扱いを合わせる。

### 48. プレビューを始めるたびの残骸の掃除が、一時フォルダの全部を OS に問い合わせていた — ✅ 対応済（2026-10-12、internal #29）

**症状**: win の台で、PreviewServerTest（105 件）が 1 回 260 秒かかった（1 件 2.5〜3 秒）。プレビューを始めるたびに 2.4 秒余計にかかる（GUI のプレビューも同じ）。
**原因**: `PreviewSession.cleanupOrphans` が `Files.list(java.io.tmpdir)` の全部に `Files::isDirectory` をしてから名前（`aozoraepub3-preview-`）で絞っていた。この台の `%TEMP%` は 22,094 個。
**対応**: 名前で先に絞る（文字の比べだけ）。掃除は 50 ms、PreviewServerTest は 17 秒、全件は 271 秒（前は 10 分ほど）。掃除の中身（消す・消さないの決め方）は変えていない。
掃除の途中のエラー（同時に始めた別のプレビューが同じ残骸を消している最中に `Files.walk` が中へ入る、など）が `UncheckedIOException` で外へ漏れ、プレビューの開始が失敗していたのも、同じ PR で直した（掃除は best-effort なので、知らせて続ける）。

**残り（起票だけ）**: 他のアプリと共有の一時フォルダを、プレビューを始めるたびに丸ごと並べている（名前で絞っても `Files.list` は全部を並べる）。
専用の親フォルダ（`tmpdir/aozoraepub3-preview/<セッション>`）に置くか、掃除を JVM ごとに 1 回にすれば、並べるのは自分の残骸だけになる（/code-review high）。

### 49. PreviewServerTest が win の JDK 21 で時々 1 件落ちる — 🔶 原因未確定（2026-10-12、internal #29）

- win の台の JDK 21.0.12 で、30 回に 3 回、1 件だけ落ちる（`aFailedSaveLeavesNoCreatedFolder`・`aRefusedWebShelfLeavesNoCreatedParents` が 405、`aDownloadRunsAsAJobAndShowsTheShelf` が 404 No context）。どれも POST の要求
- 405 のとき、サーバが受け取ったメソッドを記録すると `C:\…\Fresh\xPOST` だった。**POST の本文が、要求の行の頭に付いている**
- 読み方は 2 つあり、どちらか確かめていない:
  - (a) 送る側（JDK の HttpClient）が本文を先に送った。同じ形の通信だけを小さなプログラムで 3,000 回送っても起きない。試験のクラスの中でだけ起きる
  - (b) 同じ接続で前の要求の本文が読まれずに残り、次の要求の頭に付いた。PreviewServer には本文を読む前に答える POST の道がある（`handle` の 403、`serveWebShelf` の 503 など）。ただ `aFailedSaveLeavesNoCreatedFolder` は要求を 1 つしか送らない
- **JDK 25.0.4（Temurin）では 30 回とも起きなかった**。該当する JDK の不具合番号は見つけられていない。(b) なら JDK 25 でも潜んだまま残る
- win を全件の門にするときは `-PjavaToolchainVersion=25`（JDK 25 で試験を回す）で避けられる。測った物は win の `D:\git\AozoraEpub3\temp\i29-preview-flake\`

**追いの調べ（2026-10-12、mac の依頼）**:
- 配布物は Java を同梱せず、利用者の Java 21 以降で動く（launch4j の `jreMinVersion = '21'`）。ただし本物のアプリでこのサーバに送るのはブラウザで、JDK の HttpClient ではない。(b) なら利用者に当たり、(a) なら当たらない
- (b) を狙って確かめた: 本文を読む前に答える道（Web 本棚の無いときの 503、他オリジンの 403）に、本文を答えの前・後に送り、同じ接続で次の要求を送った。**4 通りとも次の要求は 200 で正しく読まれた**（JDK 21 のサーバは、小さな本文なら読まなかった分を読み捨てる。JDK は 64 KiB（`sun.net.httpserver.drainAmount`）までを読み捨て、
  それより多いか読み切れなければ接続を閉じる。閉じた接続はブラウザが張り直すので、要求が化けることは無い）。落ちた `aFailedSaveLeavesNoCreatedFolder` は要求を 1 つしか送らず、同じ接続の前の要求が無い。
  この読み捨て（利用者に当たる側）は回帰試験 `PreviewServerKeepAliveTest` で固定した（403・503・トークン違いの 404・末尾の / の無い 308、本文を答えの前と後で計 8 通り）
- 利用者に当たらない判断（mac、2026-10-12）: 本物の送り手はブラウザで、(b) は上の試験で否定された。win の全件の門は `-PjavaToolchainVersion=25` で回す。JDK 21 で PreviewServerTest が 1 件だけ、この形（POST に 405・404、本文が要求の行の頭に付く）で落ちたら項目 49。ほかの落ち方は本物として扱う
- 試験とサーバの間に、接続のバイトを記録する中継ぎを挟むと、**40 回とも落ちなかった**（中継ぎが無いと 30 回に 3 回）。書き込みの区切り・時間が変わるだけで消える
- 見立て: (a)（JDK 21 の HttpClient 側、Windows の時間に依る）が濃い。ただし接続に流れたバイトの順をそのまま押さえてはいないので確定ではない
- 次に確かめるなら: 中継ぎを挟まずに送る側の書き込みを見る（`-Djdk.internal.httpclient.debug=true` を JDK 21 で付け、落ちた回の書き込みの順を読む）

**残り（起票だけ。/code-review high）**:
- 読み捨ては JDK の HttpServer の内側（`LeftOverInputStream` の drain）に任せていて、PreviewServer は何もしていない。JDK が変われば変わりうる（試験は JDK の振る舞いを固定している）。
  アプリで持つなら `handle` の終わりで本文を上限つきで読み捨てるか閉じる
- 先に答えた POST の本文が途中で止まると、JDK の読み捨ては時間の上限なしに待つので、サーバのスレッド（4 本）の 1 本が塞がる（ローカルの相手しか来ないので急がない。項目 31 の E と同じ話）

### 50. 出力が Kindle（.mobi）のとき、本棚から落とせない理由と直し方が分からない — ✅ 対応済（2026-10-12 起票・同日に文言を直した）

**症状**: 利用者が v1.7.0-jdk21 の本棚でランキングの「落とす」を押すと「落とせませんでした: kindle（.mobi）の出力は本棚からは作れません」と出て止まり、利用者には意味が分からなかった（2026-10-12、win の台の実際の設定で）。
本棚の ＋（URL から落とす）と ⟳（続きを取る）も同じ理由で止まる。
**原因**: 本棚は、GUI から開いたときは画面の「拡張子」、CLI では `AozoraEpub3.ini` の `Ext=` で本を作る。`.mobi` のときは、本棚に並べられない（EPUB しか読めない）ので取りに行く前に断る（`src/HeadlessWebConversion.java` の `convert` と `convertText`、#116 のゲート 2）。
断ること自体は正しいが、文言が「作れません」だけで、拡張子の設定が原因であることも、`.epub` にすれば落とせることも書いていない。
1.6.1 から ini を引き継いだ利用者（narou.rb・narou.rs 用に Kindle を選んでいた人など）は、本棚の機能を初めて使うときに必ずここで止まる。
**直し方（案）**: 文言に原因と直し方を書く（例:「出力の拡張子が Kindle（.mobi）になっています。本棚に落とすには、拡張子を .epub にしてください（GUI の「拡張子」、CLI は AozoraEpub3.ini の Ext=）」）。
あわせて、ランキングの「落とす」・＋ を押す前に分かるようにする（ボタンを押せなくして理由を出す、など）かを決める。
**対応**: 断りの文言に原因（拡張子の設定）と直し方を書いた（`HeadlessWebConversion.kindleRefusal`）。＋・ランキングの「落とす」では .epub（Kobo なら .kepub.epub）に、⟳ ではその本と同じ拡張子にするよう言う（.epub と言うと、Kobo の本では名前が合わずに別の理由で断る）。ini は「使っている ini（-i で渡したもの。無ければ AozoraEpub3.ini）」と書く。押す前に知らせるのは、実際に要る場面が出るまで置く。

### 51. カクヨムの章扉・目次の章題が、次の章の最初の話の題になる — ✅ 対応済（2026-10-14）

**症状**: カクヨムの作品を URL から変換すると、章扉と目次の章題が、その章ではなく**次の章の最初の話の題**になる作品がある（利用者の報告、2026-10-14。『金属スライムを倒しまくった俺が【黒鋼の王】と呼ばれるまで』で第一章の扉が「第30話　将来の選択」）。最後の章は、どこか別の題になる。
すべての作品で起きるわけではない。2026-10-14 の週間ランキングの 15 作品では 2 作品で起きた。
章に入らない話（プロローグなど）がある作品では、その話が最後の章のものとして扱われていた（1 作品）。
**原因**: `WebAozoraConverter.buildEpisodeChapterMapFromNextData`（v1.2.7 のマルチサイト対応）が `__NEXT_DATA__` の `"TableOfContentsChapter:ID":` から次の同じ項目までを 1 つの章と見て、その中の最初の `"title"` を章題にしていた。
しかし `TableOfContentsChapter` は章題を持たず、`"chapter":{"__ref":"Chapter:ID"}` で別の `Chapter:ID` の項目を指している。項目の並びは作品ごとに違い、直後に `Chapter:ID` が来れば正しく読めるが、次の章の `Episode:ID` が来るとその話の題を拾う。
また、最後の章の範囲が JSON の末尾まで伸びるので、後ろにある `"firstPublicEpisodeUnion":{"__ref":"Episode:…"}` が指す章外の話まで、最後の章に入れていた。
**対応**: 章題は参照先の `Chapter:ID` の項目から読む。話は章の項目の `{…}` の中だけから拾う。章題の末尾の `\t`（実作品にあった）は落とす。
章題のエスケープは 1 回の走査で戻す（`\"` で切れない、`&` などを戻す。Next.js は `&` `<` `>` をこう書く）。
`Chapter:ID` が見つからない章には、別の題を当てない（その章の話は対応表に載らず、変換では直前の章の見出しの下に続く。以前と同じ）。
`__NEXT_DATA__` を持たないなろう・ハーメルンなどはこの経路を通らない。
`WebAozoraConverterKakuyomuChapterTest` で固定した。ランキングの 15 作品で v1.7.2 と比べ、変わったのは誤っていた 3 作品だけだった。
**残り（以前から。レビューで見つかった）**:
- level 2 の章（節）は自分の題だけを使い、親の章の題は付かない
- 話の順番は、JSON の中で `"Episode:ID"` が最初に出た順で決めている（`extractEpisodesFromNextData`）。先頭の `firstPublicEpisodeUnion` などがほかの話を指すと、順番が目次とずれうる。章の項目の `episodeUnions` の順に取るのが筋（未確認。/code-review の指摘）
- `"chapter"` が参照ではなく中身を直接持つ形（Apollo が正規化しない場合）には対応していない。今のカクヨムはその形ではない
**.NET ポート**: `WebAozoraConverter.cs` は `__NEXT_DATA__` を話の URL の補完にしか使わず、章の対応を作らない（カクヨムの章扉が出ない）ので、この不具合は無い。章を出すよう後追いするときは、この節の読み方にする

### 52. 1 つ前の版を残せなかった控えが片付かずに溜まる — ✅ 対応済（2026-10-15、internal #26）

**症状**: 本棚の更新（⟳）で本を置き換えた後に、1 つ前の版の名前へ動かせなかったとき（Windows でその版が開かれているなど）、前の本は作品のフォルダの `.previous.<数字>.tmp` に残る（#121）。この控えは、その後の更新が通っても片付かず、起きるたびに溜まっていた（#121 の win2 の確認で実際に起きた）。

**対応**: 控えの名前に本の印（`previous <印> <本の名前>.epub` と同じ印）を入れ、同じ本の古い控えを消す（`HeadlessWebConversion.dropOlderBackups`）。1 つ前の版を残せたときは全部、残せなかったときは今の控えだけを残す（控えは本ごとに 1 つ）。消したことはログに書く。本の名前を変えたら、控えの印も新しい本の印にする（`moveBackups`）。win2 が Windows の本当のファイルのロックで確かめた。

**残り**:
- v1.7.3 までが残した印の無い控え（`.previous.<数字>.tmp`）は、どの本のものか分からないので消さない（使い方に「手で消してよい」と書いた）
- 同じ本を別のプロセス（GUI と CLI）が同時に更新すると、片方の片付けがもう片方の控えを消しうる（`WEB_LOCK` は同じプロセスの中だけ）。控えを作ってから動かすまでの間は短く、起きても本文は失われない（もう片方が「1 つ前の版は残せませんでした」と言うだけ）。P3

---

## 進め方

優先度順に着手する。各 PR は以下のゲートを通す:

1. 実装（Fable）
2. **ゲート A**: Codex による差分レビュー（`/codex-review`）
3. **ゲート B**: Opus サブエージェントによるフレッシュコンテキスト再レビュー（CLAUDE.md §7）
4. 指摘ゼロになるまで修正 → 再レビューを反復
5. `gradlew test` PASS を確認して PR 作成

PR 分割案:

| PR | 対象 | 理由 |
|----|------|------|
| A | #1 パストラバーサル | セキュリティ修正。単独で cherry-pick 可能にする |
| B | #2 + #3 | 同一 try/finally を触るため分離不可 |
| C | #4 + #5 + #6 | リソース / ネットワーク堅牢化 |
| D | #7〜#11 | 低リスクな整理。まとめて 1 PR |
| E | #12 | キャッシュファイル名が変わるため単独 PR にして影響を切り分ける |
