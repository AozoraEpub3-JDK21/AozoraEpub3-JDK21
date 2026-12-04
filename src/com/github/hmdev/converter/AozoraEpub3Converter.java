package com.github.hmdev.converter;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.github.hmdev.image.ImageInfoReader;
import com.github.hmdev.info.BookInfo;
import com.github.hmdev.info.BookInfo.TitleType;
import com.github.hmdev.info.ChapterLineInfo;
import com.github.hmdev.info.ImageInfo;
import com.github.hmdev.util.CharUtils;
import com.github.hmdev.util.JisLevelUtil;
import com.github.hmdev.util.LogAppender;
import com.github.hmdev.writer.Epub3Writer;

/**
 * 青空文庫テキストをePub3形式のXHTMLに変換
 */
public class AozoraEpub3Converter
{
	private static final Logger logger = LoggerFactory.getLogger(AozoraEpub3Converter.class);

	//---------------- Properties ----------------//
	/** UTF-8以外の文字を代替文字に変換 */
	boolean userAlterCharEscape = false;
	
	/** 半角2文字の数字と!?を縦横中に変換 */
	boolean autoYoko = true;
	/** 半角数字1桁を自動縦中横 */
	boolean autoYokoNum1 = true;
	/** 半角数字3桁を自動縦中横 */
	boolean autoYokoNum3 = true;
	/** !か?の1文字(前後は全角)を自動縦中横 */
	boolean autoYokoEQ1 = true;
	/** !か?の3文字連続を自動縦中横 */
	boolean autoYokoEQ3 = true;
	/** 英字2文字縦中横 */
	boolean autoAlpha2 = false;
	/** 英数字2文字縦中横 */
	boolean autoAlphaNum2 = false;
	
	/** ～の注記をルビで表示 */
	boolean chukiRuby = false;
	/** ～の注記を小書きで表示 */
	boolean chukiKogaki = false;
	
	/** 挿絵無し 外字画像は出力する */
	boolean noIllust = false;
	
	/** 画像Float表示 単ページ */
	boolean imageFloatPage = false;
	/** 画像Float表示 通常画像 */
	boolean imageFloatBlock = false;
	
	/** 栞用のidを行頭の<p>につけるならtrue */
	boolean withMarkId = false;
	
	/** コメントブロックを非表示 */
	public boolean commentPrint = false;
	/** コメントブロック内注記変換 */
	public boolean commentConvert = false;
	
	/** 改ページ後を目次に追加 */
	boolean chapterSection = true;
	
	/** 濁点出力 0=そのまま 1=重ねる 2=フォント利用 */
	int dakutenType = 1;
	
	/** 漢字用IVS(U+FE00-FE0F)を出力 */
	boolean printIvsBMP = false;
	/** 漢字用IVS(U+E0100-E01EF)を出力 */
	boolean printIvsSSP = true;

	/** 外字を注記表示にフォールバックする水準 0=しない 3=第3水準以上 4=第4水準以上 9=JIS規格外のみ
	 * <p>端末フォントに無い文字が ? や豆腐になるより、何の字か分かる注記を残す方がよい場合に使う。
	 * docs/gaiji-fallback-plan.md 機能1。</p> */
	int gaijiFallbackLevel = 0;
	/** 注記表示に水準コード(第4水準2-12-11 等)も含める */
	boolean gaijiFallbackCode = false;
	/** 注記表示にフォールバックした件数 変換毎に 0 に戻す */
	int gaijiFallbackCount = 0;
	/** 同梱の濁点フォントの有無キャッシュ 変換中にファイルは増減しない */
	final HashMap<String, Boolean> dakutenFontCache = new HashMap<String, Boolean>();

	/** 奥付を別ページ */
	boolean separateColophon = true;
	
	/** 文中全角スペース(1文字)の禁則処理
	 * 1なら余白付き半角スペース
	 * 2なら追い出しのために前の文字の後ろに余白 */
	int spaceHyphenation = 0;
	
	/** 空行除去 連続した空行の行数を減らす */
	int removeEmptyLine = 0;
	/** 最大空行制限 */
	int maxEmptyLine = Integer.MAX_VALUE;
	
	/** 行頭字下げ */
	boolean forceIndent = false;
	/** 行頭半角スペース除去 */
	boolean removeHeadSpace = false;
	
	/** 強制改ページが有効ならtrue*/
	boolean forcePageBreak = false;
	/** 強制改ページバイト数 */
	int forcePageBreakSize = 0;
	/** 空行でのみ強制改ページ行数 */
	int forcePageBreakEmptyLine = 0;
	/** 空行でのみ強制改ページ バイト数 */
	int forcePageBreakEmptySize = 0;
	/** 見出しでのみ強制改ページ 階層レベル */
	int forcePageBreakChapterLevel = 0;
	/** 見出しでのみ強制改ページ バイト数 */
	int forcePageBreakChapterSize = 0;
	
	/** 強制改行対象の空行後のパターン */
	//Pattern forcePageBreakPattern = null;
	
	//---------------- Chapter Properties ----------------//
	boolean autoChapterName = false;
	boolean autoChapterNumOnly = false;
	boolean autoChapterNumTitle = false;
	boolean autoChapterNumParen = false;
	boolean autoChapterNumParenTitle = false;
	
	boolean excludeSeqencialChapter = true;
	/** 次の行の文字列も繋げて目次の見出しにする */
	boolean useNextLineChapterName = true;
	
	/** 章名の最大文字数 */
	int maxChapterNameLength = 64;
	
	/** 目次抽出パターン */
	Pattern chapterPattern;
	
	boolean canceled = false;
	
	//---------------- Chapter Infos ----------------//
	//TODO パターンはファイルまたは設定から読み込む
	/** 章の数値文字パターン */
	char[] chapterNumChar = {'0','1','2','3','4','5','6','7','8','9',
			'０','１','２','３','４','５','６','７','８','９',
			'〇','一','二','三','四','五','六','七','八','九','十','百',
			'壱','弐','参','肆','伍',
			'Ⅰ','Ⅱ','Ⅲ','Ⅳ','Ⅴ','Ⅵ','Ⅶ','Ⅷ','Ⅸ','Ⅹ','Ⅺ','Ⅻ'};
	/** 章番号の後の証明との間の文字 */
	char[] chapterSeparator = {' ','　','-','－','「','―','『','（'};
	
	/** 章名数字無し */
	String[] chapterName = new String[]{"プロローグ","エピローグ","モノローグ","序","序章","序　章","終章","終　章","間章","間　章","転章","転　章","幕間","幕　間"};
	/** 章名数字前 suffixのみは空文字 */
	String[] chapterNumPrefix = new String[]{"第","その", ""};
	/** 章名数字後 prefixに対応する複数のsuffixを指定 指定なしなら空文字 */
	String[][] chapterNumSuffix = new String[][]{{"話","章","篇","部","節","幕","編"},{""},{"章"}};
	
	String[] chapterNumParenPrefix = new String[]{"（","〈","〔","【"};
	String[] chapterNumParenSuffix = new String[]{"）","〉","〕","】"};
	
	/** 章の注記と目次階層レベル指定 大見出し 中見出し 小見出し 見出し */
	HashMap<String, Integer> chapterChukiMap = null;
	
	//---------------- Flags Variables ----------------//
	/** 字下げ 字下げ開始した行番号を入れておく */
	int inJisage = -1;
	/** 横組み内 */
	boolean inYoko = false;
	
	/** 自動縦中横抑止開始 */
	HashSet<Integer> noTcyStart = new HashSet<Integer>();
	/** 自動縦中横抑止終了 */
	HashSet<Integer> noTcyEnd = new HashSet<Integer>();
	
	//---------------- パターン ----------------//
	/** 注記と、注記として扱うタグ（<img …> </img> <a …> </a> だけ。名前の後は半角空白で、各ループの startsWith("<img ") と同じ）。
	 * ほかの <…> は文字のまま出すので一致させない。<.+?> にしていたときは、文中の裸の <…> の中の注記が飲み込まれていた（internal #86） */
	final static Pattern chukiPattern = Pattern.compile("(［＃.+?］)|(<(?i:(?:img|a) [^>]*|/img|/a)>)");
	/** 外字注記パターン */
	final static Pattern gaijiChukiPattern = Pattern.compile("(※［＃.+?］)|(〔.+?〕)|(／″?＼)");
	/** 前方参照注記パターン ［＃「○○」は～］ 注記内に注記があったら途中までしかマッチしないので外字変換と除外処理をしておく */
	final static Pattern chukiSufPattern = Pattern. compile("［＃「([^］]+)」([^」|^］]+)］");
	/** 前方参照注記パターン2 ［＃「○○」に「××」の注記］ */
	final static Pattern chukiSufPattern2 = Pattern. compile("［＃「([^］]+)」([^」|^］]*「[^」|^］]+」[^」|^］]*)］");
	
	/** 先頭注記内側のパターン */
	final static Pattern chukiLeftPattern = Pattern.compile("^［＃(.+?)］");
	/** ファイル名 [著作者] 表題.txt から抽出するパターン */
	final static Pattern fileNamePattern = Pattern.compile("\\[(.+?)\\]( |　)*(.+?)(\\(|（|\\.)");
	
	//---------------- 変換用テーブル ----------------//
	/** 変換関連が初期化済みならtrue */
	static boolean inited = false;
	
	/** 注記→タグ変換用
	 * key=注記文字列 (［＃］除外)
	 * value= { 置換文字列, 行末追加文字列 } */
	static HashMap<String, String[]> chukiMap = new HashMap<String, String[]>();
	
	/** 注記フラグ 改行なし key = 注記名 */
	static HashSet<String> chukiFlagNoBr = new HashSet<String>();
	/** 注記フラグ 圏点開始 key = 注記名 */
	static HashSet<String> chukiFlagNoRubyStart = new HashSet<String>();
	/** 注記フラグ 圏点終了 key = 注記名 */
	static HashSet<String> chukiFlagNoRubyEnd = new HashSet<String>();
	/** 注記フラグ 改ページ処理 key = 注記名 */
	public static HashSet<String> chukiFlagPageBreak = new HashSet<String>();
	/** 注記フラグ 左右中央 key = 注記名 */
	static HashSet<String> chukiFlagMiddle = new HashSet<String>();
	/** 注記フラグ ページ左 key = 注記名 */
	static HashSet<String> chukiFlagBottom = new HashSet<String>();
	/** 注記フラグ 訓点・返り点 key = 注記名 */
	static HashSet<String> chukiKunten = new HashSet<String>();
	
	/** 注記を返す 画像のみの出力用 */
	public String[] getChukiValue(String key)
	{
		return chukiMap.get(key);
	}
	
	/** 後述注記→タグ変換用
	 * key=注記文字列 (「」内削除)
	 * value= { 前タグ, 後タグ } */
	static HashMap<String, String[]> sufChukiMap = new HashMap<String, String[]>();
	
	static HashMap<String, Pattern> chukiPatternMap = new HashMap<String, Pattern>();
	
	/** 文字置換マップ */
	static HashMap<Character, String> replaceMap = null;
	/** 文字置換マップ 2文字用 */
	static HashMap<String, String> replace2Map = null;
	
	/** U+FFFF以前の文字の外字フォントパス文字列 */
	static HashMap<Integer, String> utf16FontMap = null;
	/** U+20000以降の文字の外字フォントパス文字列 */
	static HashMap<Integer, String> utf32FontMap = null;
	/** IVS付きのU+FFFF以前の文字の外字フォントパス文字列 */
	static HashMap<String, String> ivs16FontMap = null;
	/** IVS付きのU+20000以降の文字の外字フォントパス文字列 */
	static HashMap<String, String> ivs32FontMap = null;
	
	/** 「基本ラテン文字のみによる拡張ラテン文字Aの分解表記」の変換クラス */
	static LatinConverter latinConverter;
	
	/** 外字注記タグをUTF-8・グリフタグ・代替文字に変換するクラス */
	static AozoraGaijiConverter gaijiConverter;
	
	/** Epub圧縮出力用クラス */
	Epub3Writer writer;
	
	////////////////////////////////
	// 変換前に初期化すること
	/** BookInfo */
	BookInfo bookInfo;
	/** 縦書き用変換 bookInfo.verticalと同じ */
	public boolean vertical;
	
	/** 現在処理中の行番号 */
	public int lineNum;
	
	//セクション毎に初期化
	/** 改ページ後の文字数 */
	int pageByteSize;
	/** セクション内の文字数(変換前の注記タグ含む) 空ページチェック用 */
	int sectionCharLength;
	/** 栞用ID連番 xhtml内連番 */
	int lineIdNum;
	/** タグの階層 */
	int tagLevel = 0;
	/** 開いて閉じていないタグ（出力しない表題の間も数える）。改ページと本文の終わりで閉じる。
	 * 表題を本文の行の前で終えたら、表題の間に開いたものを本文の頭に書き直す（internal #37） */
	final ArrayList<String> openTags = new ArrayList<String>();
	/** 本文の頭に書き直す、表題の間に開いたタグ。null なら無し */
	ArrayList<String> reopenTags = null;
	
	/** 画像の次の行にキャプション指定有り */
	boolean nextLineIsCaption = false;
	/** キャプション出力中で画像タグが閉じていないならtrue */
	boolean inImageTag = false;
	
	////////////////////////////////
	//改ページトリガ ファイル名は入れ替えて利用する
	/** 改ページ通常 */
	final static PageBreakType pageBreakNormal = new PageBreakType(true, 0, PageBreakType.IMAGE_PAGE_NONE);
	/** 改ページ左右中央 */
	final static PageBreakType pageBreakMiddle = new PageBreakType(true, PageBreakType.PAGE_MIDDLE, PageBreakType.IMAGE_PAGE_NONE);
	/** 改ページ左 */
	final static PageBreakType pageBreakBottom = new PageBreakType(true, PageBreakType.PAGE_BOTTOM, PageBreakType.IMAGE_PAGE_NONE);
	/** 左右中央 (長い節なので従来の表組み) */
	final static PageBreakType pageBreakMiddleTable = new PageBreakType(true, PageBreakType.PAGE_MIDDLE_TABLE, PageBreakType.IMAGE_PAGE_NONE);
	/** 左右中央 (1列に収まらない行があるので、ブロックの高さを決めて折り返す) */
	final static PageBreakType pageBreakMiddleWrap = new PageBreakType(true, PageBreakType.PAGE_MIDDLE_WRAP, PageBreakType.IMAGE_PAGE_NONE);
	/** 改ページ画像単一ページ サイズに応じて自動調整 */
	final static PageBreakType pageBreakImageAuto = new PageBreakType(true, 0, PageBreakType.IMAGE_PAGE_AUTO);
	/** 改ページ画像単一ページ 幅100% */
	final static PageBreakType pageBreakImageW = new PageBreakType(true, 0, PageBreakType.IMAGE_PAGE_W);
	/** 改ページ画像単一ページ 高さ100% */
	final static PageBreakType pageBreakImageH = new PageBreakType(true, 0, PageBreakType.IMAGE_PAGE_H);
	/** 改ページ画像単一ページ 拡大しない */
	final static PageBreakType pageBreakImageNoFit = new PageBreakType(true, 0, PageBreakType.IMAGE_PAGE_NOFIT);
	/** 改ページ「底本：」の前 */
	final static PageBreakType pageBreakNoChapter = new PageBreakType(true, 0, PageBreakType.IMAGE_PAGE_NONE, true);
	
	/** 見出し仮対応出力用
	 * 章の最初の本文をsetChapterNameでセットしたらtrue */
	//boolean chapterStarted = true;
	
	/** コンストラクタ
	 * 変換テーブルやクラスがstaticで初期化されていなければ初期化
	 * @param _msgBuf ログ出力用バッファ
	 * @throws IOException */
	public AozoraEpub3Converter(Epub3Writer writer, String jarPath) throws IOException
	{
		this.writer = writer;
		
		//初期化されていたら終了
		if (inited) return;
		
		//拡張ラテン変換 (JAR内リソースまたはファイルシステムから読み込み)
		File latinFile = new File(jarPath+"chuki_latin.txt");
		if (latinFile.exists()) {
			latinConverter = new LatinConverter(latinFile);
		} else {
			// JAR内リソースとして読み込み
			InputStream latinStream = AozoraEpub3Converter.class.getResourceAsStream("/chuki_latin.txt");
			if (latinStream == null) throw new IOException("chuki_latin.txt not found");
			latinConverter = new LatinConverter(latinStream, "chuki_latin.txt");
		}
		
		// 外字変換 (JAR内リソースまたはファイルシステムから読み込み)
		Path ivsFile = Path.of(jarPath+"chuki_ivs.txt");
		if (Files.exists(ivsFile)) {
			gaijiConverter = new AozoraGaijiConverter(jarPath);
		} else {
			// JAR内リソースとして読み込み
			gaijiConverter = new AozoraGaijiConverter();
			InputStream ivsStream = AozoraEpub3Converter.class.getResourceAsStream("/chuki_ivs.txt");
			if (ivsStream != null) gaijiConverter.loadChukiFileFromStream(ivsStream, "chuki_ivs.txt", gaijiConverter.chukiUtfMap);
			InputStream utfStream = AozoraEpub3Converter.class.getResourceAsStream("/chuki_utf.txt");
			if (utfStream != null) gaijiConverter.loadChukiFileFromStream(utfStream, "chuki_utf.txt", gaijiConverter.chukiUtfMap);
			InputStream altStream = AozoraEpub3Converter.class.getResourceAsStream("/chuki_alt.txt");
			if (altStream != null) gaijiConverter.loadChukiFileFromStream(altStream, "chuki_alt.txt", gaijiConverter.chukiAltMap);
		}
		
		//注記タグ変換
		Path chukiTagFile = Path.of(jarPath+"chuki_tag.txt");
		BufferedReader src;
		if (Files.exists(chukiTagFile)) {
			src = new BufferedReader(new InputStreamReader(Files.newInputStream(chukiTagFile), "UTF-8"));
		} else {
			InputStream tagStream = AozoraEpub3Converter.class.getResourceAsStream("/chuki_tag.txt");
			if (tagStream == null) throw new IOException("chuki_tag.txt not found");
			src = new BufferedReader(new InputStreamReader(tagStream, "UTF-8"));
		}
		String line;
		int lineNum = 0;
		try {
			while ((line = src.readLine()) != null) {
				lineNum++;
				if (line.length() > 0 && line.charAt(0)!='#') {
					try {
						String[] values = line.split("\t");
						//タグ取得 3列目は行末タグ
						String[] tags;
						if (values.length == 1) tags = new String[]{""};
						else if (values.length > 2 && values[2].length() > 0) tags = new String[]{values[1], values[2]};
						else tags = new String[]{values[1]};
						chukiMap.put(values[0], tags);
						//注記フラグ
						if (values.length > 3 && values[3].length() > 0) {
							switch (values[3].charAt(0)) {
							case '1': chukiFlagNoBr.add(values[0]); break;
							case '2': chukiFlagNoRubyStart.add(values[0]); break;
							case '3': chukiFlagNoRubyEnd.add(values[0]); break;
							case 'P': chukiFlagPageBreak.add(values[0]); break;
							case 'M': chukiFlagPageBreak.add(values[0]); chukiFlagMiddle.add(values[0]); break;
							case 'K': chukiKunten.add(values[0]); break;
							case 'L': chukiFlagPageBreak.add(values[0]); chukiFlagBottom.add(values[0]); break;
							}
						}
						
					} catch (Exception e) {
						LogAppender.error(lineNum, "chuki_tag.txt", line);
					}
				}
			}
		} finally {
			src.close();
		}
		//TODO パターンとprintfのFormatを設定ファイルから読み込みできるようにする (printfの引数の演算処理はフラグで切り替え？)
		chukiPatternMap.put("折り返し", Pattern.compile("^［＃ここから([０-９]+)字下げ、折り返して([０-９]+)字下げ(.*)］"));
		chukiPatternMap.put("字下げ字詰め", Pattern.compile("^［＃ここから([０-９]+)字下げ、([０-９]+)字詰め.*］"));
		chukiPatternMap.put("字下げ複合", Pattern.compile("^［＃ここから([０-９]+)字下げ.*］"));
		chukiPatternMap.put("字下げ終わり複合", Pattern.compile("^［＃ここで字下げ.*終わり"));
		
		//前方参照注記
		Path chukiSufFile = Path.of(jarPath+"chuki_tag_suf.txt");
		if (Files.exists(chukiSufFile)) {
			src = new BufferedReader(new InputStreamReader(Files.newInputStream(chukiSufFile), "UTF-8"));
		} else {
			InputStream sufStream = AozoraEpub3Converter.class.getResourceAsStream("/chuki_tag_suf.txt");
			if (sufStream == null) throw new IOException("chuki_tag_suf.txt not found");
			src = new BufferedReader(new InputStreamReader(sufStream, "UTF-8"));
		}
		lineNum = 0;
		try {
			while ((line = src.readLine()) != null) {
				lineNum++;
				if (line.length() > 0 && line.charAt(0)!='#') {
					try {
						String[] values = line.split("\t");
						//タグ取得 3列目は行末タグ
						String[] tags;
						if (values.length > 2 && values[2].length() > 0) tags = new String[]{values[1], values[2]};
						else tags = new String[]{values[1]};
						sufChukiMap.put(values[0], tags);
						//別名
						if (values.length > 3 && values[3].length() > 0) sufChukiMap.put(values[3]+values[0], tags);
						
					} catch (Exception e) {
						LogAppender.error(lineNum, "chuki_tag_suf.txt", line);
					}
				}
			}
		} finally {
			src.close();
		}
		
		//単純文字置換
		Path replaceFile = Path.of(jarPath+"replace.txt");
		if (Files.exists(replaceFile)) {
			replaceMap = new HashMap<Character, String>();
			replace2Map = new HashMap<String, String>();
			src = new BufferedReader(new InputStreamReader(Files.newInputStream(replaceFile), "UTF-8"));
			lineNum = 0;
			try {
				while ((line = src.readLine()) != null) {
					lineNum++;
					if (line.length() > 0 && line.charAt(0)!='#') {
						try {
							String[] values = line.split("\t");
							if (values[0].length() == 1) {
								replaceMap.put(values[0].charAt(0), values[1]);
							} else if (values[0].length() == 2) {
									replace2Map.put(values[0], values[1]);
							} else {
								LogAppender.error(lineNum, replaceFile.getFileName().toString()+" too long ", line);
							}
						} catch (Exception e) {
							LogAppender.error(lineNum, replaceFile.getFileName().toString(), line);
						}
					}
				}
			} finally {
				src.close();
			}
		}
		
		//外字フォント一覧取得
		Path gaijiPath = Path.of(writer.getGaijiFontPath());
		if (Files.isDirectory(gaijiPath)) {
			utf16FontMap = new HashMap<Integer, String>();
			utf32FontMap = new HashMap<Integer, String>();
			ivs16FontMap = new HashMap<String, String>();
			ivs32FontMap = new HashMap<String, String>();
			String subPath = "";
			List<Path> fontFiles;
			try (Stream<Path> stream = Files.list(gaijiPath)) {
				fontFiles = stream.toList();
			}
			for (Path fontFile : fontFiles) {
				if (Files.isRegularFile(fontFile)) {
					String fontFileName = fontFile.getFileName().toString();
					String fileName = fontFileName.toLowerCase();
					String ext = fileName.substring(fileName.lastIndexOf(".")+1);
					if ("ttf".equals(ext) || "ttc".equals(ext) || "otf".equals(ext)) {
						if (fileName.startsWith("u")){
							if (fileName.indexOf("-u") > 0) {
								String className = fileName.substring(1, fileName.length()-ext.length()-1);
								String[] strs = className.split("-u");
								if (strs.length > 2) {
									LogAppender.warn(-1, "IVS以外の合成フォントは対応しません", fontFileName);
								} else {
									int[] codes = new int[]{Integer.parseInt(strs[0], 16), Integer.parseInt(strs[1], 16)};
									if (0xe0100 <= codes[1] && codes[1] <= 0xe01ef) {
										if (codes[0] < 0xFFFF) {
											ivs16FontMap.put("u"+className, subPath+fontFileName);
										} else {
											ivs32FontMap.put("u"+className, subPath+fontFileName);
										}
									} else {
										LogAppender.warn(-1, "IVS以外の合成フォントは対応しません", fontFileName);
									}
								}
							} else {
								int code = 0;
								try { code = Integer.valueOf(fileName.substring(1, fileName.length()-ext.length()-1), 16); } catch (Exception e) { /* 意図的: ファイル名の hex 部不正時は code=0 のままスキップ */ }
								if (code <= 0xFFFF) {
									utf16FontMap.put(code, subPath+fontFileName);
								} else {
									utf32FontMap.put(code, subPath+fontFileName);
								}
							}
						}
					}
				}
			}
			if (utf16FontMap.size() == 0) utf16FontMap = null;
			if (utf32FontMap.size() == 0) utf32FontMap = null;
			if (ivs16FontMap.size() == 0) ivs16FontMap = null;
			if (ivs32FontMap.size() == 0) ivs32FontMap = null;
		}
		
		inited = true;
	}
	
	/** 挿絵なし設定 */
	public void setNoIllust(boolean noIllust)
	{
		this.noIllust = noIllust;
	}
	
	/** 画像Float出力 */
	public void setImageFloat(boolean imageFloatPage, boolean imageFloatBlock)
	{
		this.imageFloatPage = imageFloatPage;
		this.imageFloatBlock = imageFloatBlock;
	}
	
	/**  栞用id付きspanの出力設定
	 * @param withIdSpan 栞用id付きspanを出力するならtrue */
	public void setWithMarkId(boolean withIdSpan)
	{
		this.withMarkId = withIdSpan;
	}
	/**  3文字の半角数字 3文字の!か?の回転を設定
	 * @param autoYoko 回転を設定するならtrue */
	public void setAutoYoko(boolean autoYoko, boolean autoYokoNum1, boolean autoYokoNum3, boolean autoYokoEQ1)
	{
		this.autoYoko = autoYoko;
		this.autoYokoNum1 = autoYokoNum1;
		this.autoYokoNum3 = autoYokoNum3;
		this.autoYokoEQ1 = autoYokoEQ1;
	}
	/** 文字出力設定
	 * @param dakuten 濁点出力設定 0=そのまま 1=重ねる 2=フォント利用 */
	public void setCharOutput(int dakutenType, boolean printIvsBMP, boolean printIvsSSP)
	{
		this.dakutenType = dakutenType;
		this.printIvsBMP = printIvsBMP;
		this.printIvsSSP = printIvsSSP;
	}

	/** 外字の注記表示フォールバック設定
	 * @param gaijiFallbackLevel 抑止を開始する水準 0=フォールバックしない
	 *   JisLevelUtil.LEVEL_3 / LEVEL_4 / LEVEL_OUT のいずれか
	 * @param gaijiFallbackCode 注記に水準コードも含める */
	public void setGaijiFallback(int gaijiFallbackLevel, boolean gaijiFallbackCode)
	{
		this.gaijiFallbackLevel = gaijiFallbackLevel;
		this.gaijiFallbackCode = gaijiFallbackCode;
	}
	
	/** コメント行内出力設定 */
	public void setCommentPrint(boolean commentPrint, boolean commentConvert)
	{
		this.commentPrint = commentPrint;
		this.commentConvert = commentConvert;
	}
	
	/** 空行除去
	 * @param maxEmptyLine 空行最大 0なら制限なし */
	public void setRemoveEmptyLine(int removeEmptyLine, int maxEmptyLine)
	{
		this.removeEmptyLine = removeEmptyLine;
		this.maxEmptyLine = maxEmptyLine;
		if (this.maxEmptyLine == 0) this.maxEmptyLine = Integer.MAX_VALUE; 
	}
	
	/** 行頭字下げ
	 * @param forceIndent */
	public void setForceIndent(boolean forceIndent)
	{
		this.forceIndent = forceIndent;
	}
	
	/** 目次抽出 */
	public void setChapterLevel(int maxLength, boolean excludeSeqencialChapter, boolean useNextLineChapterName, boolean section, boolean h, boolean h1, boolean h2, boolean h3,
			boolean userSameLineChapter,
			boolean chapterName, boolean autoChapterNumOnly, boolean autoChapterNumTitle, boolean autoChapterNumParen, boolean autoChapterNumParenTitle,
			String chapterPattern)
	{
		this.maxChapterNameLength = maxLength;
		
		this.chapterSection = section;
		//見出し
		if (chapterChukiMap == null) chapterChukiMap = new HashMap<String, Integer>();
		else chapterChukiMap.clear();
		if (h) {
			chapterChukiMap.put("ここから見出し", ChapterLineInfo.TYPE_CHUKI_H);
			chapterChukiMap.put("見出し", ChapterLineInfo.TYPE_CHUKI_H);
			if (userSameLineChapter) chapterChukiMap.put("同行見出し", ChapterLineInfo.TYPE_CHUKI_H);
		}
		if (h1) {
			chapterChukiMap.put("ここから大見出し", ChapterLineInfo.TYPE_CHUKI_H1);
			chapterChukiMap.put("大見出し", ChapterLineInfo.TYPE_CHUKI_H1);
			if (userSameLineChapter) chapterChukiMap.put("同行大見出し", ChapterLineInfo.TYPE_CHUKI_H1);
		}
		if (h2) {
			chapterChukiMap.put("ここから中見出し", ChapterLineInfo.TYPE_CHUKI_H2);
			chapterChukiMap.put("中見出し", ChapterLineInfo.TYPE_CHUKI_H2);
			if (userSameLineChapter) chapterChukiMap.put("同行中見出し", ChapterLineInfo.TYPE_CHUKI_H2);
		}
		if (h3) {
			chapterChukiMap.put("ここから小見出し", ChapterLineInfo.TYPE_CHUKI_H3);
			chapterChukiMap.put("小見出し", ChapterLineInfo.TYPE_CHUKI_H3);
			if (userSameLineChapter) chapterChukiMap.put("同行小見出し", ChapterLineInfo.TYPE_CHUKI_H3);
		}
		
		this.useNextLineChapterName = useNextLineChapterName;
		this.excludeSeqencialChapter = excludeSeqencialChapter;
		
		this.autoChapterName = chapterName;
		this.autoChapterNumOnly = autoChapterNumOnly;
		this.autoChapterNumTitle = autoChapterNumTitle;
		this.autoChapterNumParen = autoChapterNumParen;
		this.autoChapterNumParenTitle = autoChapterNumParenTitle;
		
		this.chapterPattern = null;
		if (!"".equals(chapterPattern))
			try {
				this.chapterPattern = Pattern.compile(chapterPattern);
			} catch (Exception e) { LogAppender.println("[WARN] 目次抽出のその他パターンが正しくありません: "+chapterPattern); }
	}
	
	public int getSpaceHyphenation()
	{
		return this.spaceHyphenation;
	}
	public void setSpaceHyphenation(int type)
	{
		this.spaceHyphenation = type;
	}
	
	public void setChukiRuby(boolean chukiRuby, boolean chukiKogaki)
	{
		this.chukiRuby = chukiRuby;
		this.chukiKogaki = chukiKogaki;
	}
	
	/** 自動強制改行設定 */
	public void setForcePageBreak(int forcePageBreakSize, int emptyLine, int emptySize, int chapterLevel, int chapterSize)
	{
		this.forcePageBreakSize = forcePageBreakSize;
		this.forcePageBreakEmptyLine = emptyLine;
		this.forcePageBreakEmptySize = emptySize;
		this.forcePageBreakChapterLevel = chapterLevel;
		this.forcePageBreakChapterSize = chapterSize;
		//this.forcePageBreakPattern = pattern;
		
		this.forcePageBreak  = forcePageBreakSize > 0 || (emptyLine > 0 && emptySize > 0) || (chapterLevel > 0 && chapterSize > 0);
		//行での強制改行は他の改行設定より大きくする
		if (emptyLine > 0) this.forcePageBreakSize = Math.max(this.forcePageBreakSize, emptySize);
		if (chapterLevel > 0) this.forcePageBreakSize = Math.max(this.forcePageBreakSize, chapterSize);
	}
	
	/** 左右中央の節で、これを超える行数 (文字のある行と、その間の空行) なら1ページに収まらないとみなす */
	static final int MIDDLE_LONG_LINES = 10;
	/** 左右中央の節で、1行がこれを超える字数 (表示文字・空白・字下げ) なら1列に収まらないとみなす
	 * (列の終わりまで届くとBooksは白紙のページを足し、Thoriumは列の終わりの文字を切る。大見出し150%で狭い端末の1列に収まる長さ)。
	 * そういう行のある節は、ブロックの高さをページより短く決めて (div.vrtl.wrap、80vh) 列の終わりより手前で折り返す (internal #8) */
	public static final int MIDDLE_LONG_LINE_CHARS = 20;
	/** 折り返す左右中央の節 (div.vrtl.wrap) の1列の字数。高さ 80vh なので MIDDLE_LONG_LINE_CHARS の 8 割
	 * (vertical_middle.css の html.hltr div.vrtl.wrap の height と組。変えるときは両方を変える) */
	public static final int MIDDLE_WRAP_COLUMN_CHARS = 16;
	/** 左右中央の節を従来の表組みに倒す注記 (地付き・字上げは表の高さがないと下寄せにならない、大きな文字は1列の字数が読めない、改行は列の数が読めない) */
	final static Pattern middleTableChukiPattern = Pattern.compile("地付き|字上げ|大きな文字|^改行$|字詰め|折り返して");
	/** 字下げ注記 (N字下げ・ここからN字下げ・ここからN字下げ、…) の字数。桁が多すぎるものは数えずに表組みに倒す */
	final static Pattern middleIndentChukiPattern = Pattern.compile("^(ここから)?([０-９]{1,3})字下げ");
	/** 字下げ注記で字数が読めないもの (桁が多い・半角) */
	final static Pattern middleIndentOverChukiPattern = Pattern.compile("^(ここから)?[0-9０-９]+字下げ");
	/** 数えている左右中央の注記行 数えていなければ-1 */
	int middleCountLine = -1;
	/** 数えている左右中央の節の行数 (文字のある行と、その間の空行) */
	int middleCountLines = 0;
	/** 数えている左右中央の節で、文字のある行の後に続いている空行の数 (次に文字のある行が来たら行数に足す) */
	int middleCountBlankLines = 0;
	/** 数えている左右中央の節に、1列に収まらない行があればtrue (折り返して出す) */
	boolean middleCountWrap = false;
	/** 数えている左右中央の節を折り返して出したときの列の数 (行ごとに、字下げを除いた1列の字数で割った列と、間の空行) */
	int middleCountWrapColumns = 0;
	/** 数えている左右中央の節を表組みに倒すか（理由が 1 つでもあれば倒す。{@link #forceMiddleTable} だけが理由を足す） */
	private boolean middleCountForceTable() { return !this.middleForceReasons.isEmpty(); }
	/** 数えている左右中央の節を表組みに倒した理由（出た順。計器 internal #8 用） */
	java.util.LinkedHashSet<String> middleForceReasons = new java.util.LinkedHashSet<String>();
	/** 数えている左右中央の節を表組みに倒し、理由を控える */
	private void forceMiddleTable(String reason)
	{
		this.middleForceReasons.add(reason);
	}
	/** ブロックの字下げ (ここからN字下げ) の字数 */
	int middleBlockIndent = 0;
	/** 改ページで閉じた短い左右中央の節の {注記行, 改ページの行}。改ページの次が画像単ページなら表紙で改ページが省かれることがあるので、走査の後で確かめる */
	ArrayList<int[]> middleClosedByPageBreak = new ArrayList<int[]>();
	
	/** 左右中央の節の長さを1行ぶん数える (getBookInfoの事前走査から呼ぶ)
	 * 横書きの親の中の縦書きのブロックはページを超えると分割されずに本文が見えなくなり、
	 * 列の終わりまで届く行があると白紙のページや文字の切れが出るため、
	 * 行数が多い節は従来の表組みで出力し (監査34)、1列に収まらない行のある節はブロックの高さを決めて折り返す
	 * (折り返した列が多すぎれば表組み。internal #8)。
	 * 迷う形 (画像・下寄せ・大きな文字等) は従来の表組みに倒す
	 * @param edgeSpaces 事前走査で除去した行頭・行末の空白の数 */
	void countMiddleSection(BookInfo bookInfo, String noRubyLine, int lineNum, int edgeSpaces)
	{
		//左右中央の節の外で、注記も無ければ数えるものは無い
		if (this.middleCountLine < 0 && noRubyLine.indexOf("［＃") < 0) return;
		//左右中央の節（章の中扉）には柱（作品名）を出さない。Web 小説の長い題は 1 列に収まらず、節が表組みに倒れて
		//ページの右に寄っていた（利用者の本棚で中扉 57 節中 49 節。internal #8）。
		//ここで外す行を決めて控え、書き出し（convertTextLineToEpub3）はその控えだけを見る（数える側と書き出す側を揃える）。
		//節の中の行か、この行で節が始まるなら外す。柱だけの行は、行ごと出さない（空の列を作らない）
		if (noRubyLine.indexOf("柱］") >= 0 && (this.middleCountLine >= 0 || containsMiddleChuki(noRubyLine))) {
			String removed = CharUtils.removeHashira(noRubyLine);
			if (removed.length() != noRubyLine.length()) {
				bookInfo.addHashiraDropLine(lineNum);
				if (removed.isBlank()) bookInfo.addIgnoreLine(lineNum);
				noRubyLine = removed;
			}
		}
		Matcher m = chukiPattern.matcher(noRubyLine);
		int pos = 0;
		boolean lineCounted = false;
		//行頭・行末の空白と、ブロックの字下げも1字ずつ場所を取る
		int lineChars = edgeSpaces + this.middleBlockIndent;
		//字下げはブロックの上の余白になり、折り返した列ごとに場所を取る
		int lineIndent = this.middleBlockIndent;
		while (true) {
			boolean found = m.find();
			int end = found ? m.start() : noRubyLine.length();
			if (this.middleCountLine >= 0) {
				//空白も1字ぶん場所を取る。サロゲートペアは1字
				//(ルビの開始の｜は removeRuby で除去済みで、残る｜はエスケープされて表示されるもの。内部エスケープの印は数えない)
				int chars = 0;
				for (int i=pos; i<end; i++) {
					char c = noRubyLine.charAt(i);
					if (!Character.isLowSurrogate(c) && c != CharUtils.ESCAPE) chars++;
				}
				if (chars > 0) {
					lineChars += chars;
					if (lineChars > MIDDLE_LONG_LINE_CHARS) this.middleCountWrap = true;
					if (!lineCounted) {
						//間の空行も1列ずつ場所を取る
						this.middleCountLines += this.middleCountBlankLines + 1;
						this.middleCountWrapColumns += this.middleCountBlankLines;
						this.middleCountBlankLines = 0;
						lineCounted = true;
					}
				}
			}
			if (!found) break;
			pos = m.end();
			String chukiTag = m.group();
			String chukiName = chukiTag.substring(2, chukiTag.length()-1);
			//字下げ
			Matcher im = middleIndentChukiPattern.matcher(chukiName);
			if (im.find()) {
				int indent = Integer.parseInt(CharUtils.fullToHalf(im.group(2)));
				//ここからN字下げ は同じ行の後ろの文字にも効く
				if (im.group(1) != null) this.middleBlockIndent = indent;
				lineChars += indent;
				lineIndent += indent;
			} else if (middleIndentOverChukiPattern.matcher(chukiName).find()) {
				if (this.middleCountLine >= 0) this.forceMiddleTable("indent-unreadable");
			} else if ((chukiName.startsWith("ここで字下げ") && chukiName.endsWith("終わり")) || chukiName.endsWith("字下げ終わり")) {
				//この行の字下げ (lineIndent) は減らさない。同じ行の1行の字下げや、出力の閉じ方の写しを持たずに、
				//見積もりを多め (表組みに倒れる側) に保つ
				this.middleBlockIndent = 0;
			}
			if (chukiFlagPageBreak.contains(chukiName)) {
				//変換時は改ページで字下げを閉じる
				this.middleBlockIndent = 0;
				//閉じる節に、この行の改ページより前の文字の列を足す
				this.addLineWrapColumns(lineCounted, lineChars, lineIndent);
				this.endMiddleSection(bookInfo, chukiFlagMiddle.contains(chukiName) ? -1 : lineNum);
				if (chukiFlagMiddle.contains(chukiName)) {
					this.middleCountLine = lineNum;
					this.middleCountLines = 0;
					this.middleCountBlankLines = 0;
					this.middleCountWrap = false;
					this.middleCountWrapColumns = 0;
					this.middleForceReasons = new java.util.LinkedHashSet<String>();
					//同じ行の注記より前の文字は前の節のもの
					lineCounted = false;
					lineChars = edgeSpaces + this.middleBlockIndent;
					lineIndent = this.middleBlockIndent;
				}
			} else if (this.middleCountLine >= 0) {
				//画像注記と、タグ (chukiPatternが一致するタグは img・a だけ。どちらも表組みに倒す。ほかの <…> は文字として上で数えている)
				if (isImageChukiTag(chukiTag)) this.forceMiddleTable("image");
				else if (chukiTag.startsWith("<")) this.forceMiddleTable("tag");
				//地付き・字上げ・大きな文字
				if (chukiTag.startsWith("［＃")) {
					Matcher tm = middleTableChukiPattern.matcher(chukiName);
					if (tm.find()) this.forceMiddleTable("chuki:" + tm.group());
				}
			}
		}
		//行の終わりで、この行の字数から折り返したときの列の数を足す (改ページで閉じた節には閉じる前に足してある)
		this.addLineWrapColumns(lineCounted, lineChars, lineIndent);
	}
	/** 数えている左右中央の節に、この行の文字が折り返して取る列を足す (行の終わりと、同じ行の改ページで節を閉じる前に呼ぶ) */
	private void addLineWrapColumns(boolean lineCounted, int lineChars, int lineIndent)
	{
		if (this.middleCountLine >= 0 && lineCounted) this.middleCountWrapColumns += wrapColumns(lineChars, lineIndent);
	}
	/** 折り返す左右中央の節で、1列に字下げのほかこれだけの字が入らなければ、その行は1ページに収まらないとみなす */
	static final int MIDDLE_WRAP_MIN_CHARS = 4;
	/** 折り返す左右中央の節 (div.vrtl.wrap) で、この行が取る列の数。字下げは列ごとに場所を取るので、1列に入る字数から引く
	 * (1列に収まる行は1列。折り返す行で、残りが MIDDLE_WRAP_MIN_CHARS より少なければ、列の上限を超える数を返して表組みに倒す) */
	static int wrapColumns(int lineChars, int lineIndent)
	{
		int perColumn = MIDDLE_WRAP_COLUMN_CHARS - lineIndent;
		int text = Math.max(1, lineChars - lineIndent);
		if (text <= perColumn) return 1;
		if (perColumn < MIDDLE_WRAP_MIN_CHARS) return MIDDLE_LONG_LINES + 1;
		return (text + perColumn - 1) / perColumn;
	}
	/** 行に左右中央の注記（ページの左右中央 など）があるか */
	private static boolean containsMiddleChuki(String line)
	{
		Matcher m = chukiPattern.matcher(line);
		while (m.find()) {
			String tag = m.group();
			if (tag.startsWith("［＃") && chukiFlagMiddle.contains(tag.substring(2, tag.length()-1))) return true;
		}
		return false;
	}
	/** 左右中央の節の中の空行を数える。文字のある行の前後の空行は出力されない (mapIgnoreLine) ので、間の空行だけ後で行数に足す */
	void countMiddleBlankLine()
	{
		if (this.middleCountLine >= 0 && this.middleCountLines > 0) this.middleCountBlankLines++;
	}
	/** 数えている左右中央の節を閉じ、長ければbookInfoに登録
	 * @param pageBreakLine 閉じた改ページの行 (左右中央の注記・ファイルの終わりで閉じたら-1) */
	void endMiddleSection(BookInfo bookInfo, int pageBreakLine)
	{
		if (this.middleCountLine < 0) return;
		if (this.middleCountLines > MIDDLE_LONG_LINES) this.forceMiddleTable("lines>" + MIDDLE_LONG_LINES);
		//折り返すと列が増えて1ページに収まらない
		if (this.middleCountWrap && this.middleCountWrapColumns > MIDDLE_LONG_LINES) this.forceMiddleTable("wrap-columns>" + MIDDLE_LONG_LINES);
		bookInfo.recordMiddleSection(this.middleCountLine, this.middleCountLines, this.middleForceReasons);
		if (this.middleCountForceTable()) {
			bookInfo.addLongMiddleLine(this.middleCountLine);
		} else if (pageBreakLine >= 0) {
			this.middleClosedByPageBreak.add(new int[]{this.middleCountLine, pageBreakLine});
		}
		//表組みに倒さなかった節だけ、折り返す印を付ける (後で画像単ページで倒すときは外す)
		if (this.middleCountWrap && !this.middleCountForceTable()) bookInfo.addWrapMiddleLine(this.middleCountLine);
		this.middleCountLine = -1;
	}
	/** 走査の後で、改ページの次が画像単ページの節を表組みに倒す (表紙に移す画像の前の改ページは変換時に省かれ、後ろの本文が同じ節に入る) */
	void endMiddleSectionScan(BookInfo bookInfo)
	{
		this.endMiddleSection(bookInfo, -1);
		for (int[] closed : this.middleClosedByPageBreak) {
			if (bookInfo.isImageSectionLine(closed[1]+1)) {
				bookInfo.addLongMiddleLine(closed[0]);
				bookInfo.removeWrapMiddleLine(closed[0]);
				bookInfo.addMiddleSectionReason(closed[0], "image-page-after");
			}
		}
		this.middleClosedByPageBreak.clear();
	}
	/** 画像注記 （ファイル名.拡張子） かimgタグならtrue。訓点送り仮名 （…） と区別するため、. が （ と ） の間にあるもの */
	static boolean isImageChukiTag(String chukiTag)
	{
		if (chukiTag.toLowerCase().startsWith("<img")) return true;
		int imageStartIdx = chukiTag.lastIndexOf('（');
		if (imageStartIdx < 0) return false;
		int imageEndIdx = chukiTag.indexOf("）", imageStartIdx);
		int imageDotIdx = chukiTag.indexOf('.', imageStartIdx);
		return imageDotIdx > -1 && imageDotIdx < imageEndIdx;
	}
	
	/** タイトルと著作者を取得. 行番号も保存して出力時に変換出力
	 * 章洗濯用に見出しの行もここで取得
	 * @param src 青空テキストファイルのReader
	 * @param imageInfoReader テキスト内の画像ファイル名を格納して返却
	 * @param titleType 表題種別
	 * @param coverFileName 表紙ファイル名 nullなら表紙無し ""は先頭ファイル "*"は同じファイル名 */
	public BookInfo getBookInfo(File srcFile, BufferedReader src, ImageInfoReader imageInfoReader, TitleType titleType, boolean pubFirst) throws Exception
	{
		try {
		BookInfo bookInfo = new BookInfo(srcFile);
		
		String line;
		this.lineNum = -1;
		//前の行のバッファ [1行前, 2行前]
		String[] preLines = new String[]{null, null};
		
		//コメントブロック内
		boolean inComment = false;
		//コメントが始まったらtrue
		boolean firstCommentStarted = false;
		
		//最初のコメント開始行
		int firstCommentLineNum = -1;
		
		//先頭行
		String[] firstLines = new String[10];
		//先頭行の開始行番号
		int firstLineStart = -1;
		//文字のある行を覚え終えたらtrue
		boolean textLineScanDone = false;
		
		//タイトルページ開始行 画像等がなければ-1 タイトルなしは-2
		//int preTitlePageBreak = titleType==TitleType.NONE ? -2 : -1;
		
		//コメント内の行数
		int commentLineNum = 0;
		//コメント開始行
		int commentLineStart = -1;
		
		//直線の空行
		int lastEmptyLine = -1;
		
		//目次用見出し自動抽出
		boolean autoChapter = this.autoChapterName || this.autoChapterNumTitle || this.autoChapterNumOnly || this.autoChapterNumParen || this.autoChapterNumParenTitle || this.chapterPattern != null;
		//改ページ後の目次を追加するならtrue
		boolean addSectionChapter = true;
		//見出し注記の後の文字を追加
		boolean addChapterName = false;
		//見出しの次の行を繋げるときに見出しの次の行番号を設定
		int addNextChapterName = -1;
		//ブロック見出し注記、次の行を繋げる場合に設定
		ChapterLineInfo preChapterLineInfo = null;
		
		//左右中央の節の長さ
		this.middleCountLine = -1;
		this.middleBlockIndent = 0;
		this.middleClosedByPageBreak.clear();
		
		//最後まで回す
		while ((line = src.readLine()) != null) {
			this.lineNum++;
			//BOM除去 本文の経路 (convertTextToEpub3) と揃える
			//除かないと表題の頭に U+FEFF が付き、dc:title と出力ファイル名に入る (本家 #5)
			if (this.lineNum == 0) line = CharUtils.removeBOM(line);
			
			//見出し等の取得のため前方参照注記は変換 外字文字は置換
			String spacedLine = this.replaceChukiSufTag(this.convertGaijiChuki(line, true, false));
			line = CharUtils.removeSpace(spacedLine);
			//除去した行頭・行末の空白の数 (左右中央の節の行の長さに数える)
			int edgeSpaces = spacedLine.length() - line.length();
			//注記と画像のチェックなので先にルビ除去
			String noRubyLine = CharUtils.removeRuby(line);
			
			//コメント除外 50文字以上をコメントにする
			if (noRubyLine.startsWith("--------------------------------")) {
				if (!noRubyLine.startsWith("--------------------------------------------------")) {
					LogAppender.warn(lineNum, "コメント行の文字数が足りません");
				} else {
					if (firstCommentLineNum == -1) firstCommentLineNum = this.lineNum;
					//コメントブロックに入ったらタイトル著者終了
					firstCommentStarted = true;
					//左右中央の節の中で出力されるコメント (区切り線を含む) は数えずに表組みに倒す
					if (this.commentPrint && this.middleCountLine >= 0) this.forceMiddleTable("comment");
					if (inComment) {
						//コメント行終了
						if (commentLineNum > 20) LogAppender.warn(lineNum, "コメントが "+commentLineNum+" 行 ("+(commentLineStart+1)+") -");
						commentLineNum = 0;
						inComment = false; continue;
					}
					else {
						if (lineNum > 10 && !(commentPrint && commentConvert)) LogAppender.warn(lineNum, "コメント開始行が10行目以降にあります");
						//コメント行開始
						commentLineStart = this.lineNum;
						inComment = true;
						continue;
					}
				}
				if (inComment) commentLineNum++;
			}
			
			//空行チェック
			if (noRubyLine.equals("") || noRubyLine.equals(" ") || noRubyLine.equals("　")) {
				lastEmptyLine = lineNum;
				//出力しないコメントの中の空行は数えない
				if (!(inComment && !this.commentPrint)) this.countMiddleBlankLine();
				//空行なので次の行へ
				continue;
			}
			
			if (inComment && !this.commentPrint) continue;
			
			//左右中央の節の長さを数える
			//出力するコメントの行は、節の中にあれば表組みに倒す。変換するコメントの中の左右中央の注記は節を開く
			if (inComment) {
				if (this.commentConvert) this.countMiddleSection(bookInfo, noRubyLine, lineNum, edgeSpaces);
				if (this.middleCountLine >= 0) this.forceMiddleTable("comment");
			} else {
				this.countMiddleSection(bookInfo, noRubyLine, lineNum, edgeSpaces);
			}
			
			//2行前が改ページと画像の行かをチェックして行番号をbookInfoに保存
			if (!noIllust) this.checkImageOnly(bookInfo, preLines, noRubyLine, this.lineNum);
			
			//見出しのChapter追加
			if (addChapterName) {
				if (preChapterLineInfo == null) addChapterName = false; //前の見出しがなければ中止
				else {
					String name = this.getChapterName(noRubyLine);
					//字下げ注記等は飛ばして次の行を見る
					if (name.length() > 0) {
						preChapterLineInfo.setChapterName(name);
						preChapterLineInfo.lineNum = lineNum;
						addChapterName = false;
						//次の行を繋げる設定
						if (this.useNextLineChapterName) addNextChapterName = lineNum+1;
						addSectionChapter = false; //改ページ後のChapter出力を抑止
					}
					//必ず文字が入る
					preChapterLineInfo = null;
				}
			}
			//画像のファイル名の順にimageInfoReaderにファイル名を追加
			Matcher m = chukiPattern.matcher(noRubyLine);
			while (m.find()) {
				String chukiTag = m.group();
				String chukiName = chukiTag.substring(2, chukiTag.length()-1);
				
				if (chukiFlagPageBreak.contains(chukiName)) {
					//改ページ注記ならフラグON
					addSectionChapter = true;
				} else if (chapterChukiMap.containsKey(chukiName)) {
					//見出し注記
					//注記の後に文字がなければブロックなので次の行 (次の行にブロック注記はこない？)
					int chapterType = chapterChukiMap.get(chukiName);
					if (noRubyLine.length() == m.start()+chukiTag.length())  {
						preChapterLineInfo = new ChapterLineInfo(lineNum+1, chapterType, addSectionChapter, ChapterLineInfo.getLevel(chapterType), lastEmptyLine==lineNum-1);
						bookInfo.addChapterLineInfo(preChapterLineInfo);
						addChapterName = true; //次の行を見出しとして利用
						addNextChapterName = -1;
					}
					else {
						bookInfo.addChapterLineInfo(
								new ChapterLineInfo(lineNum, chapterType, addSectionChapter, ChapterLineInfo.getLevel(chapterType), lastEmptyLine==lineNum-1, this.getChapterName(noRubyLine.substring(m.end()))) );
						if (this.useNextLineChapterName) addNextChapterName = lineNum+1; //次の行を連結
						addChapterName = false; //次の行を見出しとして利用しない
					}
					addSectionChapter = false; //改ページ後のChapter出力を抑止
				}
				
				String lowerChukiTag = chukiTag.toLowerCase();
				int imageStartIdx = chukiTag.lastIndexOf('（');
				if (imageStartIdx > -1) {
					int imageEndIdx = chukiTag.indexOf("）", imageStartIdx);
					int imageDotIdx = chukiTag.indexOf('.', imageStartIdx);
					//訓点送り仮名チェック ＃の次が（で.を含まない
					if (imageDotIdx > -1 && imageDotIdx < imageEndIdx) {
						//画像ファイル名を取得し画像情報を格納
						String imageFileName = this.getImageChukiFileName(chukiTag, imageStartIdx);
						if (imageFileName != null) {
							imageInfoReader.addImageFileName(imageFileName);
							if (bookInfo.firstImageLineNum == -1) {
								//小さい画像は無視
								ImageInfo imageInfo = imageInfoReader.getImageInfo(imageInfoReader.correctExt(imageFileName));
								if (imageInfo != null && imageInfo.getWidth() > 64 && imageInfo.getHeight() > 64) {
									bookInfo.firstImageLineNum = lineNum;
									bookInfo.firstImageIdx = imageInfoReader.countImageFileNames()-1;
								}
							}
						}
					}
				} else if (lowerChukiTag.startsWith("<img")) {
					//src=の値抽出
					String imageFileName = this.getTagAttr(chukiTag, "src");
					if (imageFileName != null) {
						imageInfoReader.addImageFileName(imageFileName);//画像がなければそのまま追加
						if (bookInfo.firstImageLineNum == -1) {
							//小さい画像は無視
							ImageInfo imageInfo = imageInfoReader.getImageInfo(imageInfoReader.correctExt(imageFileName));
							if (imageInfo != null && imageInfo.getWidth() > 64 && imageInfo.getHeight() > 64) {
								bookInfo.firstImageLineNum = lineNum;
								bookInfo.firstImageIdx = imageInfoReader.countImageFileNames()-1;
							}
						}
					}
				}
			}
			
			//見出し行パターン抽出 パターン抽出時はレベル+10
			//TODO パターンと目次レベルは設定可能にする 空行指定の場合はpreLines利用
			if (autoChapter && bookInfo.getChapterLevel(lineNum) == 0) {
				//文字列から注記と前の空白を除去
				//柱（章の扉ページの作品名）は自動の章の判定に使わない（作品名が「1 …」のような形でも章にしない。監査項目 20）
				String noChukiLine = CharUtils.removeSpace(CharUtils.removeTag(CharUtils.removeHashira(noRubyLine)));
				
				//その他パターン
				if (this.chapterPattern != null) {
					if (this.chapterPattern.matcher(noChukiLine).find()) {
						bookInfo.addChapterLineInfo(new ChapterLineInfo(lineNum, ChapterLineInfo.TYPE_PATTERN, addSectionChapter, ChapterLineInfo.getLevel(ChapterLineInfo.TYPE_PATTERN), lastEmptyLine==lineNum-1, this.getChapterName(noRubyLine)));
						if (this.useNextLineChapterName) addNextChapterName = lineNum+1; //次の行を連結
						addSectionChapter = false; //改ページ後のChapter出力を抑止
					}
				}
				int noChukiLineLength = noChukiLine.length();
				if (this.autoChapterName) {
					boolean isChapter = false;
					//数字を含まない章名
					for (int i=0; i<this.chapterName.length; i++) {
						String prefix = this.chapterName[i];
						if (noChukiLine.startsWith(prefix)) {
							if (noChukiLine.length() == prefix.length()) { isChapter = true; break; } 
							else if (isChapterSeparator(noChukiLine.charAt(prefix.length()))) { isChapter = true; break; }
						}
					}
					//数字を含む章名
					if (!isChapter) {
						for (int i=0; i<this.chapterNumPrefix.length; i++) {
							String prefix = this.chapterNumPrefix[i];
							if (noChukiLine.startsWith(prefix)) {
								int idx = prefix.length();
								//次が数字かチェック
								while (noChukiLineLength > idx && isChapterNum(noChukiLine.charAt(idx))) idx++;
								if (idx <= prefix.length()) break; //数字がなければ抽出しない
								//後ろをチェック prefixに対応するsuffixで回す
								for (String suffix : this.chapterNumSuffix[i]) {
									if (!"".equals(suffix)) {
										if (noChukiLine.substring(idx).startsWith(suffix)) {
											idx += suffix.length();
											if (noChukiLine.length() == idx) { isChapter = true; break; } 
											else if (isChapterSeparator(noChukiLine.charAt(idx))) { isChapter = true; break; }
										}
									} else {
										if (noChukiLine.length() == idx) { isChapter = true; break; } 
										else if (isChapterSeparator(noChukiLine.charAt(idx))) { isChapter = true; break; }
									}
								}
							}
						}
					}
					if (isChapter) {
						bookInfo.addChapterLineInfo(new ChapterLineInfo(lineNum, ChapterLineInfo.TYPE_CHAPTER_NAME, addSectionChapter, ChapterLineInfo.getLevel(ChapterLineInfo.TYPE_CHAPTER_NAME), lastEmptyLine==lineNum-1, this.getChapterName(noRubyLine)));
						if (this.useNextLineChapterName) addNextChapterName = lineNum+1; //次の行を連結
						addChapterName = false; //次の行を見出しとして利用
						addSectionChapter = false; //改ページ後のChapter出力を抑止
					}
				}
				if (this.autoChapterNumOnly || this.autoChapterNumTitle) {
					//数字
					int idx = 0;
					while (noChukiLineLength > idx && isChapterNum(noChukiLine.charAt(idx))) idx++;
					if (idx > 0) {
						if (this.autoChapterNumOnly && noChukiLine.length()==idx ||
							this.autoChapterNumTitle && noChukiLine.length() > idx && isChapterSeparator(noChukiLine.charAt(idx))) { 
							bookInfo.addChapterLineInfo(new ChapterLineInfo(lineNum, ChapterLineInfo.TYPE_CHAPTER_NUM, addSectionChapter, ChapterLineInfo.getLevel(ChapterLineInfo.TYPE_CHAPTER_NUM), lastEmptyLine==lineNum-1, this.getChapterName(noRubyLine)));
							if (this.useNextLineChapterName) addNextChapterName = lineNum+1; //次の行を連結
							addChapterName = false; //次の行を見出しとして利用しない
							addSectionChapter = false; //改ページ後のChapter出力を抑止
						}
					}
				}
				if (this.autoChapterNumParen || this.autoChapterNumParenTitle) {
					//括弧内数字のみ
					for (int i=0; i<this.chapterNumParenPrefix.length; i++) {
						String prefix = this.chapterNumParenPrefix[i];
						if (noChukiLine.startsWith(prefix)) {
							int idx = prefix.length();
							//次が数字かチェック
							while (noChukiLineLength > idx && isChapterNum(noChukiLine.charAt(idx))) idx++;
							if (idx <= prefix.length()) break; //数字がなければ抽出しない
							//後ろをチェック
							String suffix = this.chapterNumParenSuffix[i];
							if (noChukiLine.substring(idx).startsWith(suffix)) {
								idx += suffix.length();
								if (this.autoChapterNumParen && noChukiLine.length()==idx ||
									this.autoChapterNumParenTitle && noChukiLine.length()>idx && isChapterSeparator(noChukiLine.charAt(idx))) {
									bookInfo.addChapterLineInfo(new ChapterLineInfo(lineNum, ChapterLineInfo.TYPE_CHAPTER_NUM, addSectionChapter, 13, lastEmptyLine==lineNum-1, this.getChapterName(noRubyLine)));
									if (this.useNextLineChapterName) addNextChapterName = lineNum+1; //次の行を連結
									addChapterName = false; //次の行を見出しとして利用しない
									addSectionChapter = false; //改ページ後のChapter出力を抑止
								}
							}
						}
					}
				}
			}
			//改ページ後の注記以外の本文を追加
			if (this.chapterSection && addSectionChapter) {
				//底本：は目次に出さない
				if (noRubyLine.length() > 2 && noRubyLine.charAt(0)=='底' && noRubyLine.charAt(1)=='本' && noRubyLine.charAt(2)=='：' ) {
					addSectionChapter = false; //改ページ後のChapter出力を抑止
				} else {
					//記号のみの行は無視して次の行へ
					String name = this.getChapterName(noRubyLine);
					if (name.replaceAll("◇|◆|□|■|▽|▼|☆|★|＊|＋|×|†|　", "").length() > 0) {
						bookInfo.addChapterLineInfo(new ChapterLineInfo(lineNum, ChapterLineInfo.TYPE_PAGEBREAK, true, 1, lastEmptyLine==lineNum-1, name));
						if (this.useNextLineChapterName) addNextChapterName = lineNum+1;
						addSectionChapter = false; //改ページ後のChapter出力を抑止
					}
				}
			}
			
			//見出しの次の行＆見出しでない
			if (addNextChapterName == lineNum && bookInfo.getChapterLineInfo(lineNum) == null) {
				//見出しの次の行を繋げる
				String name = this.getChapterName(noRubyLine);
				if (name.length() > 0) {
					ChapterLineInfo info = bookInfo.getChapterLineInfo(lineNum-1);
					if (info != null) info.joinChapterName(name);
				}
				addNextChapterName = -1;
			}
			
			//文字のある行を覚える（表題の塊の判定と同じ）。表題の後で表題ページを延ばすのを、この行で止める（internal #37）
			//表題の塊は先頭行から firstLines の長さまでなので、それより後の文字の行が 1 つ見つかるまでで足りる
			String replaced = null;
			//表題の前にコメントが始まったら表題は無いので、覚えなくてよい
			if (firstCommentStarted && firstLineStart < 0) textLineScanDone = true;
			if (!textLineScanDone && !inComment) {
				replaced = CharUtils.getChapterName(noRubyLine, 0);
				if (replaced.length() > 0) {
					bookInfo.addTextLine(this.lineNum);
					if (firstLineStart >= 0 && this.lineNum > firstLineStart+firstLines.length) textLineScanDone = true;
				}
			}
			//コメント行の後はタイトル取得はしない
			if (!firstCommentStarted) {
				if (replaced == null) replaced = CharUtils.getChapterName(noRubyLine, 0);
				if (firstLineStart == -1) {
					//改ページチェック
					//タイトル前の改ページ位置を保存
					//if (isPageBreakLine(noRubyLine))
					//	preTitlePageBreak = lineNum;
					//文字の行が来たら先頭行開始
					if (replaced.length() > 0) {
						firstLineStart = this.lineNum;
						firstLines[0] = line;
					}
				} else {
					//改ページで終了
					if (isPageBreakLine(noRubyLine)) firstCommentStarted = true;
					if (this.lineNum-firstLineStart > firstLines.length-1) {
						firstCommentStarted = true;
					} else if (replaced.length() > 0) {
						firstLines[this.lineNum-firstLineStart] = line;
					}
				}
			}
			//前の2行を保存
			preLines[1] = preLines[0];
			preLines[0] = noRubyLine;
		}
		//最後の左右中央の節と、改ページの次が画像単ページの節
		this.endMiddleSectionScan(bookInfo);
		
		//行数設定
		bookInfo.totalLineNum = lineNum;
		
		if (inComment) {
			LogAppender.error(commentLineStart, "コメントが閉じていません");
		}
		
		//表題と著者を先頭行から設定
		bookInfo.setMetaInfo(titleType, pubFirst, firstLines, firstLineStart, firstCommentLineNum);
		//bookInfo.preTitlePageBreak = preTitlePageBreak; //タイトルがあればタイトル前の改ページ状況を設定
		
		//タイトルのChapter追加
		if (bookInfo.titleLine > -1) {
			//表題は setMetaInfo で getChapterName を通してある。もう一度通すと、外字の［］に戻した文字が注記に見えて消える。ここでは長さだけ切る
			String name = CharUtils.truncateName(bookInfo.title, this.maxChapterNameLength);
			ChapterLineInfo chapterLineInfo = bookInfo.getChapterLineInfo(bookInfo.titleLine);
			if (chapterLineInfo == null) bookInfo.addChapterLineInfo(new ChapterLineInfo(bookInfo.titleLine, ChapterLineInfo.TYPE_TITLE, true, 0, false, name));
			else { chapterLineInfo.type = ChapterLineInfo.TYPE_TITLE; chapterLineInfo.level = 0; }
			//1行目がタイトルでなければ除外
			if (bookInfo.titleLine > 0) {
				for (int i=bookInfo.titleLine-1; i>=0; i--) bookInfo.removeChapterLineInfo(i);
			}
		}
		
		if (bookInfo.orgTitleLine > 0) bookInfo.removeChapterLineInfo(bookInfo.orgTitleLine);
		if (bookInfo.subTitleLine > 0) bookInfo.removeChapterLineInfo(bookInfo.subTitleLine);
		if (bookInfo.subOrgTitleLine > 0) bookInfo.removeChapterLineInfo(bookInfo.subOrgTitleLine);
		
		//目次ページの見出しを除外
		//前後2行前と2行後に3つ以上に抽出した見出しがある場合連続する見出しを除去
		if (this.excludeSeqencialChapter) bookInfo.excludeTocChapter();
		
		return bookInfo;
		} catch (Exception e) {
			logger.error("BookInfo 解析中にエラー (lineNum={})", lineNum, e);
			LogAppender.error(lineNum, "");
			throw e;
		}
	}
	
	/** 目次やタイトル用の文字列を取得 ルビ関連の文字 ｜《》 は除外済で他の特殊文字は内部エスケープ（CharUtils.ESCAPE） */
	private String getChapterName(String line)
	{
		return CharUtils.getChapterName(line, this.maxChapterNameLength);
	}
	
	/** 文字が章の数字ならtrue */
	private boolean isChapterNum(char c)
	{
		for (char num : this.chapterNumChar) {
			if (c == num) return true;
		}
		return false;
	}
	/** 文字が章の後の区切り文字ならtrue */
	private boolean isChapterSeparator(char c)
	{
		for (char sep : this.chapterSeparator) {
			if (c == sep) return true;
		}
		return false;
	}
	
	/** 改ページのある行か判別 */
	private boolean isPageBreakLine(String line)
	{
		Matcher m = chukiLeftPattern.matcher(line);
		while (m.find()) {
			return chukiFlagPageBreak.contains(m.group(1));
		}
		return false;
	}
	
	/** 改ページ処理があったら次のセクションの情報をbookInfoに追加 */
	private void checkImageOnly(BookInfo bookInfo, String[] preLines, String line, int lineNum)
	{
		//現在の行が改ページ
		if (preLines[0] == null) return;
		if (line.indexOf('］') <= 3) return;
		String curChuki = line.substring(2, line.indexOf('］')); //現在行の行頭注記
		if (chukiFlagPageBreak.contains(curChuki)) {
			//2行前の行末が改ページまたは現在行が先頭から2行目
			if (preLines[1] == null ||
				(preLines[1].indexOf('］') > 3 && chukiFlagPageBreak.contains(preLines[1].substring(preLines[1].lastIndexOf('＃')+1, preLines[1].length()-1)))
				) {
				//1行前が画像
				if (
					(preLines[0].startsWith("［＃") && preLines[0].matches("^［＃.*（.+\\..+") && preLines[0].indexOf('］') == preLines[0].length()-1) ||
					(preLines[0].toLowerCase().startsWith("<img") && preLines[0].indexOf('>') == preLines[0].length()-1)
				) {
					//画像単一ページの画像行に設定
					String fileName = null;
					if (preLines[0].toLowerCase().startsWith("<img")) {
						fileName = getTagAttr(preLines[0], "src");
					} else {
						fileName = getImageChukiFileName(preLines[0], preLines[0].indexOf('（'));
					}
					bookInfo.addImageSectionLine(lineNum-1, fileName);
				}
			}
		}
	}
	
	/** タグからattr取得 */
	public String getTagAttr(String tag, String attr)
	{
		String lowerTag = tag.toLowerCase();
		int srcIdx = lowerTag.indexOf(" "+attr+"=");
		if (srcIdx == -1) return null;
		int start = srcIdx+attr.length()+2;
		while (start < lowerTag.length() && isHtmlSpace(lowerTag.charAt(start))) start++;
		if (start >= lowerTag.length()) return null;
		int end = -1;
		if (lowerTag.charAt(start) == '"') end = lowerTag.indexOf('"', start+1);
		else if (lowerTag.charAt(start) == '\'') end = lowerTag.indexOf('\'', start+1);
		else {
			// 引用符の無い値は '>' か、次の属性（空白の後の「名前=」）の前で終わる。
			// <img src=a.png alt=x> の src は a.png。<img src=挿絵 1.png> のように空白を含む名前は前から通っていたので切らない
			end = lowerTag.indexOf('>', start);
			if (end == -1) end = lowerTag.length();
			Matcher next = NEXT_ATTR.matcher(tag).region(start, end);
			if (next.find()) end = next.start();
			String value = tag.substring(start, end).trim();
			// <img src=a.png /> の閉じの / は名前に入れない（空白の無い a.png/ は前と同じく値のまま。href の末尾の / を落とさない）
			if (value.endsWith(" /")) value = value.substring(0, value.length()-1).trim();
			return value;
		}
		if (end == -1) { end = lowerTag.indexOf('>', start); start--; }
		if (end == -1) { end = lowerTag.indexOf(' ', start); start--; }
		if (end != -1) return tag.substring(start+1, end).trim();
		return null;
	}
	
	/** 引用符の無い値の後ろに続く次の属性（ASCII の空白＋名前＋=） */
	private static final Pattern NEXT_ATTR = Pattern.compile("[ \\t\\n\\f\\r]+[A-Za-z_:][-A-Za-z0-9_:.]*[ \\t\\n\\f\\r]*=");
	
	/** HTML の属性の区切りになる空白（ASCII だけ。全角空白は値の内） */
	static boolean isHtmlSpace(char c)
	{
		return c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == '\r';
	}
	
	/** 画像注記にキャプション付きの指定がある場合true */
	public boolean hasImageCaption(String chukiTag)
	{
		return chukiTag.indexOf("キャプション付き") > 0;
	}
	
	/** 画像注記からファイル名取得
	 * @param startIdx 画像注記の'（'の位置 */
	public String getImageChukiFileName(String chukiTag, int startIdx)
	{
		int endIdx = chukiTag.indexOf('、', startIdx+1);
		if (endIdx == -1) endIdx = chukiTag.indexOf('）', startIdx+1);
		else endIdx = Math.min(endIdx, chukiTag.indexOf('）', startIdx+1));
		//注記の中身は文字の出力を通らないので、外字の［］の代わりの文字と印はここで戻す（ファイル名として探す前に）
		if (startIdx < endIdx) return CharUtils.removeEscape(chukiTag.substring(startIdx+1, endIdx));
		return null;
	}
	
	
	////////////////////////////////////////////////////////////////
	//	変換処理
	////////////////////////////////////////////////////////////////
	public void cancel()
	{
		this.canceled = true;
	}
	
	/** 青空テキストをePub3のXHTMLに変換
	 * @param out 出力先Writer
	 * @param src 入力テキストReader
	 * @param bookInfo 事前読み込みで取得したメタ情報他  */
	public void convertTextToEpub3(BufferedWriter out, BufferedReader src, BookInfo bookInfo) throws Exception
	{
		try {
		
		//ダミー切り替え用
		BufferedWriter orgOut = out;
			
		this.canceled = false;
		
		//BookInfoの参照を保持
		this.bookInfo = bookInfo;
		
		String line;
		
		////////////////////////////////
		//変換開始字のメンバ変数の初期化
		this.pageByteSize = 0;
		this.sectionCharLength = 0;
		this.gaijiFallbackCount = 0;
		this.lineNum = -1;
		this.lineIdNum = 1;
		this.tagLevel = 0;
		this.openTags.clear();
		this.reopenTags = null;
		this.inJisage = -1;
		//最初のページの改ページフラグを設定
		this.setPageBreakTrigger(pageBreakNormal);
		////////////////////////////////
		
		//直前のtagLevel=0の行
		int lastZeroTagLevelLineNum = -1;
		
		//タイトル目の画像等をバッファ
		ArrayList<String> preTitleBuf = null;
		
		//コメントブロック内
		boolean inComment = false;
		
		//タイトルを出力しない
		boolean skipTitle = false;
		//表題ページを延ばし始めたときの空行の数（表題の塊の中の空行）。延ばしていなければ -1
		int titleEmptyLines = -1;
		//バッファ中は画像は処理しない
		boolean noImage = false;
		
		//表題をバッファ処理
		if (this.bookInfo.titleBlockLeavesBody()) {
			//ページ出力設定
			bookInfo.insertTitlePage = true;
			//開始位置がタグの中なら次の行へ
			skipTitle = true;
			//outがnullなら改ページと出力はされない
			out = null;
			//バッファ
			preTitleBuf = new ArrayList<String>();
			noImage = true;
		}
		
		//先頭行取得
		line = src.readLine();
		if (line == null) {
			return;
		}
		//BOM除去
		line = CharUtils.removeBOM(line);
		do {
			lineNum++;
			
			if (skipTitle) {
				//タイトル文字行前までバッファ
				if (bookInfo.metaLineStart > lineNum) {
					preTitleBuf.add(line);
				}
				//タイトル文字行 前の行のバッファがあれば出力
				if (bookInfo.metaLineStart == lineNum && preTitleBuf.size() > 0) {
					noImage = false;
					if (lastZeroTagLevelLineNum >= 0) {
						//タイトル行前のtagLevel=0の行以前のバッファを出力
						int lineNumBak = this.lineNum;
						this.pageByteSize = 0;
						this.sectionCharLength = 0;
						this.lineNum = 0;
						this.lineIdNum = 1;
						this.tagLevel = 0;
						this.openTags.clear();
						this.inJisage = -1;
						int i = 0;
						while (this.lineNum < lineNumBak) {
							//出力しない行を飛ばす（バッファも行番号と同じだけ進める。進めないと同じ行で回り続けた: internal #83）
							if (bookInfo.isIgnoreLine(this.lineNum)) { this.lineNum++; i++; continue; }
							if (this.lineNum <= lastZeroTagLevelLineNum)
								convertTextLineToEpub3(orgOut, preTitleBuf.get(i++), this.lineNum, false, false);
							else
								convertTextLineToEpub3(out, preTitleBuf.get(i++), this.lineNum, false, false);
								
							this.lineNum++;
						}
					}
					preTitleBuf.clear();
				}
				//タイトルページの改ページ
				if (bookInfo.titleEndLine+1 == lineNum) {
					//表題の前後で開いたブロックの注記は、閉じるまで表題に含める。含めるのは、前走査が表題の塊に数えない文字の無い行まで
					//（閉じないと最後の行まで含めて本文が空になる。internal #37）。文字の行が来たら表題をここで終え、開いたタグは本文の頭に書き直す
					if (tagLevel > 0 && bookInfo.isTextLine(lineNum)) {
						LogAppender.warn(lineNum, "表題の前後で開いたブロックの注記が、表題の後の本文まで続いています。表題をこの行の前で終え、注記は本文で続けます");
						//タグは開いたまま（tagLevel もそのまま）。まだ書いていないので、本文の頭（改ページの後）に書き直す
						this.reopenTags = new ArrayList<String>(this.openTags);
						skipTitle = false;
						out = orgOut;
						noImage = false;
						//表題の後の改ページ。閉じて終える道（addPageBreakLine → isPageBreakLine）と同じく、書いた物があれば改ページする。
						//改ページの行はタグの中だと次の行へ送られるので、ここで直接指定する
						//空行は、閉じて終える道と同じく表題の塊の後のものだけ残す（改ページの指定は空行を捨てるので、後で戻す）
						int emptyLines = this.printEmptyLines - (titleEmptyLines >= 0 ? titleEmptyLines : this.printEmptyLines);
						if (this.sectionCharLength > 0) this.setPageBreakTrigger(pageBreakNormal);
						this.printEmptyLines = emptyLines;
					}
					else if (tagLevel > 0) {
						//延ばし始めた所までの空行は表題の塊の中のもの
						if (titleEmptyLines < 0) titleEmptyLines = this.printEmptyLines;
						bookInfo.titleEndLine++;
					}
					else {
						skipTitle = false;
						//ダミーから戻す
						out = orgOut;
						noImage = false;
						bookInfo.addPageBreakLine(bookInfo.titleEndLine+1);
					}
				}
			}
			
			//改ページ指定行なら改ページフラグ設定 タグ内は次の行へ
			if (bookInfo.isPageBreakLine(lineNum) && this.sectionCharLength > 0) {
				//タグの中なら次の行へ
				if (this.tagLevel == 0) this.setPageBreakTrigger(pageBreakNormal);
				else bookInfo.addPageBreakLine(lineNum+1);
			}
			
			//コメント除外
			if (line.startsWith("--------------------------------------------------")) {
				if (commentPrint) {
					if (inComment) { inComment = false; }
					else { inComment = true; }
				} else {
					if (inComment) { inComment = false; continue;
					} else {
						//コメント開始
						inComment = true; continue;
					}
				}
			}
			if (inComment) {
				if (commentPrint) {
					if (!commentConvert) {
						//そのまま出力
						StringBuilder buf = new StringBuilder();
						char[] ch = line.toCharArray();
						for (int idx=0; idx<ch.length; idx++) {
							switch (ch[idx]) {
							case '&': buf.append("&amp;"); break;
							case '<': buf.append("&lt;"); break;
							case '>': buf.append("&gt;"); break;
							default: buf.append(ch[idx]);
							}
						}
						this.printLineBuffer(out, buf, lineNum, false);
						continue;
					}
				} else {
					continue;
				}
			}
			
			//出力しない行を飛ばす
			if (bookInfo.isIgnoreLine(lineNum)) continue;
			
			if (lineNum == bookInfo.titleLine) {
				printLineBuffer(out, new StringBuilder(chukiMap.get("表題前")[0]), -1, true);
				convertTextLineToEpub3(out, line, lineNum, false, noImage);
				printLineBuffer(out, new StringBuilder(chukiMap.get("表題後")[0]), -1, true);
			} else if (lineNum == bookInfo.orgTitleLine) {
				printLineBuffer(out, new StringBuilder(chukiMap.get("原題前")[0]), -1, true);
				convertTextLineToEpub3(out, line, lineNum, false, noImage);
				printLineBuffer(out, new StringBuilder(chukiMap.get("原題後")[0]), -1, true);
			} else if (lineNum == bookInfo.subTitleLine) {
				printLineBuffer(out, new StringBuilder(chukiMap.get("副題前")[0]), -1, true);
				convertTextLineToEpub3(out, line, lineNum, false, noImage);
				printLineBuffer(out, new StringBuilder(chukiMap.get("副題後")[0]), -1, true);
			} else if (lineNum == bookInfo.subOrgTitleLine) {
				printLineBuffer(out, new StringBuilder(chukiMap.get("副原題前")[0]), -1, true);
				convertTextLineToEpub3(out, line, lineNum, false, noImage);
				printLineBuffer(out, new StringBuilder(chukiMap.get("副原題後")[0]), -1, true);
			} else if (lineNum == bookInfo.creatorLine) {
				printLineBuffer(out, new StringBuilder(chukiMap.get("著者前")[0]), -1, true);
				convertTextLineToEpub3(out, line, lineNum, false, noImage);
				printLineBuffer(out, new StringBuilder(chukiMap.get("著者後")[0]), -1, true);
			} else if (lineNum == bookInfo.subCreatorLine) {
				printLineBuffer(out, new StringBuilder(chukiMap.get("副著者前")[0]), -1, true);
				convertTextLineToEpub3(out, line, lineNum, false, noImage);
				printLineBuffer(out, new StringBuilder(chukiMap.get("副著者後")[0]), -1, true);
			} else {
				convertTextLineToEpub3(out, line, lineNum, false, noImage);
			}
			if (this.canceled) return;
			if (this.writer.jProgressBar != null && lineNum % 10 == 0){
				this.writer.jProgressBar.setValue(lineNum/10);
				this.writer.jProgressBar.repaint();
			}
			
			if (tagLevel == 0) lastZeroTagLevelLineNum = lineNum;
		} while ((line = src.readLine()) != null);
		
		//最後まで閉じていないタグを閉じる
		if (out != null && !this.openTags.isEmpty()) {
			LogAppender.error(lineNum, "タグが閉じていません");
			closeOpenTags(out);
		}

		//フォールバック件数を報告する 無言で本文の表現を変えない
		if (this.gaijiFallbackCount > 0) {
			LogAppender.println("外字を注記表示にしました: "+this.gaijiFallbackCount+" 件");
		}

		} catch (Exception e) {
			logger.error("EPUB 用テキスト変換中にエラー (lineNum={})", lineNum, e);
			LogAppender.error(lineNum, "");
			throw e;
		}
	}
	
	/** 文字列内の外字を変換
	 * ・外字はUTF-16文字列に変換
	 * ・特殊文字のうち※《》｜＃ は文字の前に内部エスケープの印（CharUtils.ESCAPE）をつけてエスケープ。［］ は代わりの文字（CharUtils.GAIJI_OPEN_BRACKET/GAIJI_CLOSE_BRACKET）に置き換える
	 * @param line 行文字列
	 * @param escape ※での特殊文字のエスケープをするならtrue
	 * @return 外字変換済の行文字列 */
	public String convertGaijiChuki(String line, boolean escape)
	{
		return convertGaijiChuki(line, escape, true);
	}
	/** 変換した外字を出力する。escape なら特殊文字（{@link CharUtils#isEscapableChar(char)}）の前に内部エスケープの印（{@link CharUtils#ESCAPE}）をつけて文字出力時に例外処理
	 * コードや外字表から得た文字は1文字とは限らない（異体字セレクタ付きや U+XXXX-U+YYYY の2文字）ので、全部の文字を見る。
	 * 代替文字（chuki_alt.txt）は ［＃縦中横］!!!［＃縦中横終わり］ のように注記やルビを書けるので、1文字のときだけ見る（従来どおり）。
	 * U+のコードのみの注記も含めすべての外字変換で通すこと。
	 * 抜けると裸の特殊文字が残り、ルビ・注記の記号として読まれる */
	static void appendGaiji(StringBuilder buf, String gaiji, boolean escape, boolean isAlter)
	{
		if (!escape || (isAlter && gaiji.length() != 1)) {
			buf.append(gaiji);
			return;
		}
		for (int i=0; i<gaiji.length(); i++) {
			char c = gaiji.charAt(i);
			//［］は注記の正規表現に拾われないよう、代わりの文字にする（出力で戻す）
			if (c == '［') { buf.append(CharUtils.GAIJI_OPEN_BRACKET); continue; }
			if (c == '］') { buf.append(CharUtils.GAIJI_CLOSE_BRACKET); continue; }
			if (CharUtils.isEscapableChar(c)) buf.append(CharUtils.ESCAPE);
			buf.append(c);
		}
	}
	public String convertGaijiChuki(String line, boolean escape, boolean logged)
	{
		//本文に内部エスケープの印（制御文字）があれば落とす。残すとエスケープと読まれる（XML にも書けない文字）
		line = CharUtils.stripInternalChars(line);
		/*
		・外字
		 ※の場合は外字に変換
		 ※［＃「さんずい＋垂」、unicode6DB6］
		 ※［＃「さんずい＋垂」、U+6DB6、235-7］
		 ※［＃「てへん＋劣」、第3水準1-84-77］
		 ※［＃二の字点、1-2-22］
		・特殊文字
		《　→　※［＃始め二重山括弧、1-1-52］
		 》　→　※［＃終わり二重山括弧、1-1-53］
		 ［　→　※［＃始め角括弧、1-1-46］
		 ］　→　※［＃終わり角括弧、1-1-47］
		 〔　→　※［＃始めきっこう（亀甲）括弧、1-1-44］
		 〕　→　※［＃終わりきっこう（亀甲）括弧、1-1-45］
		 ｜　→　※［＃縦線、1-1-35］
		 ＃　→　※［＃井げた、1-1-84］
		 ※　→　※［＃米印、1-2-8］
		・アクセント 〔e'tiquette〕
		・くの字点 〳〴〵
		*/
		
		Matcher m = gaijiChukiPattern.matcher(line);
		int begin = 0;
		int chukiStart = 0;
		
		//外字が無ければそのまま返却
		if (!m.find()) return line;
		
		//変換後の文字列を出力するバッファ
		StringBuilder buf = new StringBuilder();
		
		do {
			String chuki = m.group();
			chukiStart = m.start();
			
			buf.append(line.substring(begin, chukiStart));
			
			//外字はUTF-8に変換してそのまま継続
			if (chuki.charAt(0) == '※') {
				String chukiInner = chuki.substring(3, chuki.length()-1);
				//U+のコードのみの注記
				if (chukiInner.startsWith("U+") || chukiInner.startsWith("u+")) {
					String gaiji = gaijiConverter.codeToCharString(chukiInner);
					if (gaiji != null) {
						//端末で表示できない可能性が高い水準なら変換せず注記表示にする
						if (this.isGaijiFallback(gaiji)) {
							if (logged) LogAppender.info(lineNum, "外字を注記表示", chuki);
							buf.append(this.gaijiFallbackString(chukiInner, hasInnerChuki(line, m.start())));
						} else {
							appendGaiji(buf, gaiji, escape, false);
						}
						begin = chukiStart+chuki.length();
						continue;
					}
				}
				//、の後ろにコードがある場合
				String[] chukiValues = chukiInner.split("、");
				//注記文字グリフ or 代替文字変換
				String gaiji = gaijiConverter.toAlterString(chukiValues[0]);
				boolean isAlter = gaiji != null;
				//注記内なら注記タグは除外する
				if (gaiji != null) {
					if (hasInnerChuki(line, m.start())) {
						gaiji = gaiji.replaceAll(chukiPattern.pattern(), "");
					}
				}
				//コード変換
				if (gaiji == null && chukiValues.length > 3) {
					gaiji = gaijiConverter.codeToCharString(chukiValues[3]);
				}
				//コード変換
				if (gaiji == null && chukiValues.length > 2) {
					gaiji = gaijiConverter.codeToCharString(chukiValues[2]);
				}
				//コード変換
				if (gaiji == null && chukiValues.length > 1) {
					gaiji = gaijiConverter.codeToCharString(chukiValues[1]);
				}
				//注記名称で変換
				if (gaiji == null) {
					gaiji = gaijiConverter.toUtf(chukiValues[0]);
				}
				//端末で表示できない可能性が高い水準なら変換せず注記表示にする
				//変換に成功した外字が対象なので、変換不可時の既存フォールバックより手前で判定する
				if (this.isGaijiFallback(gaiji)) {
					if (logged) LogAppender.info(lineNum, "外字を注記表示", chuki);
					String label = this.gaijiFallbackCode ? chukiInner : chukiValues[0];
					buf.append(this.gaijiFallbackString(label, hasInnerChuki(line, m.start())));
					begin = chukiStart+chuki.length();
					continue;
				}

				//外字注記変換をログに出力
				if (gaiji != null) {
					//if (logged) LogAppender.info(lineNum, "外字注記", chuki+" → U+"+Integer.toHexString(AozoraGaijiConverter.toUtfCode(gaiji)));
					appendGaiji(buf, gaiji, escape, isAlter);
					begin = chukiStart+chuki.length();
					continue;
				}
				
				//変換不可 画像指定付き外字なら画像注記に変更
				if (hasInnerChuki(line, m.start())) {
					gaiji = "〓";
					LogAppender.warn(lineNum, "外字注記内に注記があります", chuki);
				} else {
					//画像指定外字
					int imageStartIdx = chuki.indexOf('（', 2);
					if (imageStartIdx > -1 && chuki.indexOf('.', 2) != -1) {
						//※を消して内部処理用画像注記に変更 ［＃（ファイル名）#GAIJI#］
						gaiji = chuki.substring(1, chuki.length()-1)+"#GAIJI#］";
					} else {
						//画像以外
						if (logged) LogAppender.info(lineNum, "外字未変換", chuki);
						gaiji = "〓［＃行右小書き］（"+chukiValues[0]+"）［＃行右小書き終わり］";
					}
				}
				buf.append(gaiji);
				
			} else if (chuki.charAt(0) == '〔') {
				//拡張ラテン文字変換
				String inner = chuki.substring(1, chuki.length()-1);
				//〔の次が半角でなければ〔の中を再度外字変換
				if (!CharUtils.isHalfSpace(inner.toCharArray())) {
					buf.append('〔').append(convertGaijiChuki(inner, true)).append('〕');
				} else {
					//System.out.println(chuki);
					buf.append(latinConverter.toLatinString(inner));
				}
			} else if (chuki.charAt(0) == '／') {
				//くの字点
				if (chuki.charAt(1) == '″') buf.append("〴");
				else buf.append("〳");
				buf.append("〵");
			}
			
			begin = chukiStart+chuki.length();
		} while (m.find());
		
		//残りの文字をつなげて返却
		return buf.toString()+line.substring(begin);
	}

	/** 外字を注記表示にフォールバックすべきか
	 * <p>変換自体は成功しているが、端末フォントに無く ? や豆腐になる可能性が高い水準の場合に true。</p>
	 * @param gaiji 変換後の文字列 null 可
	 * @return 設定水準以上の文字を含む場合 true */
	boolean isGaijiFallback(String gaiji)
	{
		if (gaiji == null || this.gaijiFallbackLevel <= 0) return false;
		//仮名＋濁点/半濁点は 2 文字で 1 字なので対で判断する
		//片方だけ落とすと濁点が孤立して 〓゛ になる
		if (isDakutenKana(gaiji)) return this.isDakutenPairFallback(gaiji.charAt(0), gaiji.charAt(1));
		if (!JisLevelUtil.exceeds(gaiji, this.gaijiFallbackLevel)) return false;
		//1文字フォントがあれば端末フォントに依存せず表示できるので抑止しない
		//convertGaijiChuki は convertChar のフォント探索より手前で動くため、ここで先に見る必要がある
		return !hasGaijiFont(gaiji);
	}

	/** 仮名＋濁点/半濁点の 2 文字か
	 * <p>形だけの判定で、端末で表示できるかは見ない。表示可否は
	 * {@link #isDakutenPairFallback(char, char)} が vertical と dakutenType を見て決める。</p>
	 * <p>結合文字 (U+3099/U+309A) は {@link #convertEscapedText(StringBuilder, char[], int, int)} の
	 * 前処理で U+309B/U+309C に正規化されるが、convertGaijiChuki と目次経路 (Epub3Writer からの
	 * {@link #convertTcyText(String)}) はその手前・その外なので両方を受ける。
	 * {@link #hasGaijiFont(String)} が拾えないのは、この組み合わせが
	 * 1文字フォントのマップではなく出力時のファイル名解決で引かれるため。</p>
	 * @param str 判定する文字列 変換後の外字
	 * @return 仮名＋濁点/半濁点なら true */
	boolean isDakutenKana(String str)
	{
		if (str == null || str.length() != 2) return false;
		return isDakutenMark(str.charAt(1)) && isDakutenBase(str.charAt(0));
	}

	/** 濁点/半濁点か 結合文字 (U+3099/U+309A) と正規化後 (U+309B/U+309C) の両方を受ける */
	static boolean isDakutenMark(char ch)
	{
		return ch == '゙' || ch == '゚' || ch == '゛' || ch == '゜';
	}

	/** 濁点/半濁点を付ける基底字になりうるか
	 * <p>convertTcyText の濁点分岐と<b>同じ範囲</b>にすること (二の字点も濁点付きが存在する)。
	 * {@link CharUtils#isHiragana(char)} は `゛゜ー` 等にも true を返すが、
	 * 濁点分岐が元々それらを基底字として受けていたので、ここでも除外しない
	 * (除外すると `゛゛` の出力が変わってしまう)。</p> */
	static boolean isDakutenBase(char ch)
	{
		return CharUtils.isHiragana(ch) || CharUtils.isKatakana(ch) || ch == '〻';
	}

	/** 濁点側 (半濁点でない) か */
	static boolean isDakuten(char mark)
	{
		return mark == '゙' || mark == '゛';
	}

	/** 基底字を 〓 に落としたときに、その直後の濁点/半濁点も落とす
	 * <p>残すと `〓゛` になる。`i++` で読み飛ばすのでは足りない。
	 * convertTcyText は `begin`〜`end` の区間毎に呼ばれ、区間の切れ目が基底字と濁点の間に来ることがある
	 * (convertRubyText は文字種が変わる位置で区切るので `俠゛` は `俠` までで一度切れる)。
	 * 区間の外まで読み飛ばすことはできないので、このクラスの既存の「除去済み」表現である
	 * NULL 文字に置き換えて、どの経路から出力されても出ないようにする。</p>
	 * @param ch 行の文字配列 濁点の位置を書き換える
	 * @param idx 〓 に置き換えた基底字の位置 (4バイト文字なら下位サロゲートの位置) */
	static void dropDakutenMark(char[] ch, int idx)
	{
		if (idx+1 < ch.length && isDakutenMark(ch[idx+1])) ch[idx+1] = '\0';
	}

	/** 仮名＋濁点/半濁点を 1 文字に合成できるならその文字を返す
	 * <p>convertTcyText の濁点分岐と同じ組み合わせにすること。
	 * が・ぱ のように合成済みの文字がある組み合わせはその文字で出力されるため、
	 * 水準判定も合成後の文字に対して行う必要がある。</p>
	 * <p>基底字がもう濁音・半濁音 (が・ぱ 等) のときと、促音 (っ・ッ) のときは合成しない。
	 * 下の範囲判定は文字の番号に +1/+2 するだけなので、が゛→き・ぱ゜→び・っ゛→つ のように
	 * 別の字になってしまう (本家 hmdev/AozoraEpub3 #17)。
	 * 濁音・半濁音かどうかは、NFD に分解して 2 文字になるかで見る。</p>
	 * @return 合成できなければ 0 */
	static char composedDakuten(char base, char mark)
	{
		if (base == 'っ' || base == 'ッ') return 0;
		if (Normalizer.normalize(String.valueOf(base), Normalizer.Form.NFD).length() != 1) return 0;
		boolean dakuten = isDakuten(mark);
		if (dakuten) {
			if ('か' <= base && base <= 'と' || 'カ' <= base && base <= 'ト') return (char)(base+1);
			switch (base) {
			case 'ウ': return 'ヴ';
			case 'ワ': return 'ヷ';
			case 'ヲ': return 'ヺ';
			case 'う': return 'ゔ';
			case 'ゝ': return 'ゞ';
			case 'ヽ': return 'ヾ';
			}
		}
		if ('は' <= base && base <= 'ほ' || 'ハ' <= base && base <= 'ホ') {
			return dakuten ? (char)(base+1) : (char)(base+2);
		}
		return 0;
	}

	/** 仮名＋濁点/半濁点の対を注記表示にフォールバックすべきか
	 * <p>この対がどう出力されるかは vertical と dakutenType で変わるので、それに合わせて判断する。</p>
	 * <p><b>{@link #convertTcyText(StringBuilder, char[], int, int, boolean)} の濁点分岐を通る場合の判断</b>で、
	 * {@link #isGaijiFallback(String)} と convertTcyText 自身から呼ぶ。
	 * {@link #convertReplacedChar(StringBuilder, char[], int, boolean)}（同じ長さのルビ経路）は
	 * 合成も濁点フォントも通らず基底字がそのまま出るので、そちらでは使わず基底字だけで判断する。</p>
	 * <ul>
	 * <li>合成済みの文字になる (が・ぱ・ヷ 等) → 合成後の文字の水準で決まる</li>
	 * <li>縦書き + dakutenType=2 で同梱の dakuten フォントがある → 端末フォントに依存しないので抑止しない</li>
	 * <li>それ以外 (そのまま並べる / CSS で重ねる) → 基底字がそのまま出るので基底字の水準で決まる
	 *     (濁点 ゛゜ 自体は第1・2水準なので基底字だけ見ればよい)</li>
	 * </ul>
	 * @param base 基底字
	 * @param mark 濁点/半濁点
	 * @return 抑止すべきなら true */
	boolean isDakutenPairFallback(char base, char mark)
	{
		if (this.gaijiFallbackLevel <= 0) return false;
		if (!isDakutenMark(mark) || !isDakutenBase(base)) return false;
		if (this.vertical) {
			char composed = composedDakuten(base, mark);
			if (composed != 0) return JisLevelUtil.level(composed) >= this.gaijiFallbackLevel;
			if (this.dakutenType == 2 && this.hasDakutenFont(base, mark)) return false;
		}
		return JisLevelUtil.level(base) >= this.gaijiFallbackLevel;
	}

	/** 同梱の濁点フォント gaiji/dakuten/u&lt;base&gt;-u&lt;mark&gt;.ttf があるか
	 * <p>探索の仕方は {@link #printGlyphFontTag(StringBuilder, String, String, char)} と揃えること。
	 * 出力時にも同じ判定が走るので、同じ字が繰り返し現れる本文で stat が二重に増えないよう
	 * 結果をキャッシュする ({@link JisLevelUtil} の水準キャッシュと同じ考え方)。</p> */
	boolean hasDakutenFont(char base, char mark)
	{
		if (this.writer == null) return false;
		String className = "u"+Integer.toHexString(base)+(isDakuten(mark) ? "-u3099" : "-u309a");
		Boolean cached = this.dakutenFontCache.get(className);
		if (cached != null) return cached.booleanValue();
		boolean exists = Files.isRegularFile(Path.of(this.writer.getGaijiFontPath()+"dakuten/"+className+".ttf"));
		this.dakutenFontCache.put(className, Boolean.valueOf(exists));
		return exists;
	}

	/** 変換後の文字に対応する1文字フォントが gaiji/ にあるか
	 * <p>判定できるのは 1 文字(+IVS)の場合のみ。複数文字やタグを含む場合は false を返す。</p>
	 * @param gaiji 変換後の文字列
	 * @return 1文字フォントが登録されていれば true */
	boolean hasGaijiFont(String gaiji)
	{
		if (gaiji == null || gaiji.isEmpty()) return false;
		int codePoint = gaiji.codePointAt(0);
		int rest = gaiji.length() - Character.charCount(codePoint);
		if (rest > 0) {
			//IVS 付き 1 文字なら IVS 用のマップを見る それ以外の複数文字は対象外
			int ivs = gaiji.codePointAt(Character.charCount(codePoint));
			if (!JisLevelUtil.isVariationSelector(ivs)) return false;
			if (rest != Character.charCount(ivs)) return false;
			String className = "u"+Integer.toHexString(codePoint)+"-u"+Integer.toHexString(ivs);
			if (ivs16FontMap != null && ivs16FontMap.containsKey(className)) return true;
			if (ivs32FontMap != null && ivs32FontMap.containsKey(className)) return true;
			return false;
		}
		if (utf16FontMap != null && utf16FontMap.containsKey(codePoint)) return true;
		if (utf32FontMap != null && utf32FontMap.containsKey(codePoint)) return true;
		return false;
	}

	/** 注記を経由しない生の文字を記号に置き換えるべきか
	 * <p>1文字フォントの探索より後に呼ぶこと。フォントが同梱されていれば正しく表示できるので抑止しない。
	 * 旧 gaiji32 は Kobo の描画バグ回避のため 4バイト文字を一律に落としていたが、
	 * こちらは端末フォントのグリフ欠落が目的なので水準で判断する。</p>
	 * @param codePoint 判定するコードポイント
	 * @return 設定水準以上なら true */
	boolean isRawCharFallback(int codePoint)
	{
		if (this.gaijiFallbackLevel <= 0) return false;
		//結合濁点/半濁点は単体では字にならない 基底字と対で判断するのでここでは落とさない
		if (JisLevelUtil.isCombiningDakuten(codePoint)) return false;
		return JisLevelUtil.level(codePoint) >= this.gaijiFallbackLevel;
	}

	/** 1文字フォントを自前で探索しない出力経路で、生の文字を記号に置き換えるべきか
	 * <p>{@link #isRawCharFallback(int)} は「直前でフォント探索を済ませてある」前提だが、
	 * IVS 付きの分岐にはセレクタ無しのフォントを引かないものがあり、
	 * convertReplacedChar による直接出力(同じ長さのルビ等)にはフォント探索そのものが無い。
	 * それらの経路から呼んで「フォントがあれば抑止しない」規則を揃える。</p>
	 * <p>IVS 付きでもここに渡すのは基底字のコードポイントのみ。
	 * {@link JisLevelUtil} はセレクタを判定から除外するので水準は基底字だけで決まる。</p>
	 * @param codePoint 基底字のコードポイント
	 * @return 設定水準以上で1文字フォントも無ければ true */
	boolean isDirectCharFallback(int codePoint)
	{
		if (!this.isRawCharFallback(codePoint)) return false;
		return !this.hasGaijiFont(new String(Character.toChars(codePoint)));
	}

	/** 注記表示にフォールバックした文字列を組み立てる
	 * <p>変換不可時の既存フォールバック(「外字未変換」)と同じ書式にすること。
	 * 同じ見た目の出力が 2 種類あると利用者が混乱する。</p>
	 * <pre>
	 * ※［＃「廴＋囘」、第4水準2-12-11］
	 *   → 〓（「廴＋囘」）                    水準コードなし
	 *   → 〓（「廴＋囘」、第4水準2-12-11）    水準コードあり
	 * </pre>
	 * @param label （）内に出す説明文
	 * @param innerChuki 注記の中に居るか 中では注記タグを出せない
	 * @return 出力する文字列 */
	String gaijiFallbackString(String label, boolean innerChuki)
	{
		this.gaijiFallbackCount++;
		//注記内に行右小書き注記を出すと注記が入れ子になって壊れるので記号のみにする
		if (innerChuki) return "〓";
		return "〓［＃行右小書き］（"+label+"）［＃行右小書き終わり］";
	}

	/** 注記内かチェック
	 * @param gaijiStart これより前で注記が閉じていないかをチェック */
	private boolean hasInnerChuki(String line, int gaijiStart)
	{
		int chukiStartCount = 0;
		int end = gaijiStart;
		while ((end = line.lastIndexOf("［＃", end-1)) != -1) {
			chukiStartCount++;
		}
		int chukiEndCount = 0;
		end = gaijiStart;
		while ((end = line.lastIndexOf('］', end-1)) != -1) {
			chukiEndCount++;
		}
		return chukiStartCount > chukiEndCount;
	}
	
	/** 前方参照注記をインライン注記に変換
	 * 重複等の法則が変則すぎるのでバッファを利用
	 * 注記文字変換は2回目に行う
	 * 前にルビがあって｜で始まる場合は｜の前に追加 */
	String replaceChukiSufTag(String line)
	{
		//前方参照注記がなければそのまま返却
		if (line.indexOf("［＃「") == -1) return line;
		
		//注記内注記があれば除外
		StringBuilder buf = new StringBuilder();
		//最初の注記以後は文字判別で入れ子をチェック
		Matcher mTag = Pattern.compile("((［＃)|］)").matcher(line);
		int mTagEnd = 0;
		int innerTagLevel = 0;
		int innerTagStart = 0;
		while (mTag.find()) {
			//注記前まで出力
			if (innerTagLevel <= 1) buf.append(line.substring(mTagEnd, mTag.start()));
			mTagEnd = mTag.end();
			String tag = mTag.group();
			if ("］".equals(tag)) {
				//注記タグを出力
				if (innerTagLevel <= 1) buf.append(tag);
				else if (innerTagLevel == 2) LogAppender.warn(lineNum, "注記内に注記があります", line.substring(innerTagStart, mTagEnd));
				innerTagLevel--;
			} else {
				innerTagLevel++;
				//注記タグを出力
				if (innerTagLevel <= 1) buf.append(tag);
				else if (innerTagLevel == 2) innerTagStart = mTag.start();
			}
		}
		//後ろを出力
		buf.append(line.substring(mTagEnd));
		line = buf.toString();
		
		//"［＃「([^］]+)」([^」|^］]+)］"
		Matcher m = chukiSufPattern.matcher(line);
		if (!m.find()) return line;
		
		int chOffset = 0;
		buf = new StringBuilder(line);
		do {
			//System.out.println(m.group());
			String target = m.group(1);
			//target = target.replaceAll("《[^》]+》", "");
			String chuki = m.group(2);
			String[] tags = sufChukiMap.get(chuki);
			int chukiTagStart = m.start();
			int chukiTagEnd = m.end();
			
			//後ろにルビがあったら前に移動して位置を調整
			//閉じていないルビは動かさない -1 のまま substring すると前走査で例外になり変換全体が止まる
			int rubyEnd = -1;
			if (chukiTagEnd < line.length() && buf.charAt(chukiTagEnd+chOffset) == '《') {
				rubyEnd = findRubyEnd(buf, chukiTagEnd+chOffset+1);
			}
			if (rubyEnd != -1) {
				String ruby = buf.substring(chukiTagEnd+chOffset, rubyEnd+1);
				buf.delete(chukiTagEnd+chOffset, rubyEnd+1);
				buf.insert(chukiTagStart+chOffset, ruby);
				chukiTagStart += ruby.length();
				chukiTagEnd += ruby.length();
				LogAppender.warn(lineNum, "ルビが注記の後ろにあります", ruby);
			}
			
			if (chuki.endsWith("の注記付き終わり")) {
				//［＃注記付き］○○［＃「××」の注記付き終わり］の例外処理
				buf.delete(chukiTagStart+chOffset, chukiTagEnd+chOffset);
				buf.insert(chukiTagStart+chOffset, "《"+target+"》");
				//前にある［＃注記付き］を｜に置換
				int start = buf.lastIndexOf("［＃注記付き］", chukiTagStart+chOffset);
				if (start != -1) {
					buf.delete(start+1, start+7);
					buf.setCharAt(start, '｜');
					chOffset -= 6;
				}
				chOffset += target.length()+2 - (chukiTagEnd-chukiTagStart);
			} else if (tags != null) {
				//置換済みの文字列で注記追加位置を探す
				//内部エスケープの印は数えない（getTargetStart も印を飛ばして数える）
				int targetStart = this.getTargetStart(buf, chukiTagStart, chOffset, CharUtils.removeEscape(CharUtils.removeRuby(target)).length());
				
				//後ろタグ置換
				buf.delete(chukiTagStart+chOffset, chukiTagEnd+chOffset);
				buf.insert(chukiTagStart+chOffset, "［＃"+tags[1]+"］");
				//前タグinsert
				buf.insert(targetStart, "［＃"+tags[0]+"］");
				
				chOffset += tags[0].length() + tags[1].length() +6 - (chukiTagEnd-chukiTagStart);
				
			}
		} while (m.find());
		
		//注記タグ等を再度変換
		line = buf.toString();
		//「」が2つある注記 「○○」に「××」の注記
		m = chukiSufPattern2.matcher(line);
		//マッチしなければそのまま返却
		if (!m.find()) return line;
		chOffset = 0;
		do {
			String target = m.group(1);
			String chuki = m.group(2);
			String[] tags = sufChukiMap.get(chuki);
			//内部エスケープの印は数えない（getTargetStart も印を飛ばして数える）
			int targetLength = CharUtils.removeEscape(target).length();
			int chukiTagStart = m.start();
			int chukiTagEnd = m.end();
			
			//前方参照注記ではない
			if (tags == null) {
				if (chuki.endsWith("のルビ") || (chukiRuby && chuki.endsWith("の注記"))) {
					//ルビに変換 ママは除外
					if (chuki.startsWith("に「") && !chuki.startsWith("に「ママ")) {
						//［＃「青空文庫」に「あおぞらぶんこ」のルビ］
						int targetStart = this.getTargetStart(buf, chukiTagStart, chOffset, targetLength);
						//後ろタグ置換
						buf.delete(chukiTagStart+chOffset, chukiTagEnd+chOffset);
						String rt = chuki.substring(chuki.indexOf('「')+1, chuki.indexOf('」'));
						buf.insert(chukiTagStart+chOffset, "《"+rt+"》");
						//前に ｜ insert
						buf.insert(targetStart, "｜");
						chOffset += rt.length()+3 - (chukiTagEnd-chukiTagStart);
					//} else if (target.indexOf("」の左に「") > -1) {
						//［＃「青空文庫」の左に「あおぞらぶんこ」のルビ］
						//左ルビ未対応 TODO 行左小書き？
					}
				} else if (chukiKogaki && chuki.endsWith("の注記")) {
					//後ろに小書き表示 ママは除外
					if (chuki.startsWith("に「") && !chuki.startsWith("に「ママ")) {
						//［＃「青空文庫」に「あおぞらぶんこ」の注記］
						buf.delete(chukiTagStart+chOffset, chukiTagEnd+chOffset);
						String kogaki = "［＃小書き］"+chuki.substring(chuki.indexOf('「')+1, chuki.indexOf('」'))+"［＃小書き終わり］";
						buf.insert(chukiTagStart+chOffset, kogaki);
						chOffset += kogaki.length() - (chukiTagEnd-chukiTagStart);
					}
				}
			}
		} while (m.find());
		
		//置換後文字列を返却
		return buf.toString();
	}
	/** from 以降で最初のエスケープされていない》の位置 閉じていなければ -1
	 * 印＋》 はエスケープ済みの文字なのでルビの終わりではない。
	 * 途中で次のルビの《に出会ったら、このルビは閉じていない（読みの中に別のルビは入らない。
	 * 先へ進むと後ろのルビの》を拾い、別のルビや注記ごと動かしてしまう）。
	 * 読みの中の注記（外字変換で入る［＃小書き］など）は特別扱いしない。
	 * ［＃で打ち切ると小書き入りの閉じたルビを動かさなくなり、飛ばすとほかの注記を巻き込んだ */
	static int findRubyEnd(StringBuilder buf, int from)
	{
		for (int i=Math.max(from, 0); i<buf.length(); i++) {
			char c = buf.charAt(i);
			if (CharUtils.isEscapedChar(buf, i)) continue;
			if (c == '》') return i;
			if (c == '《') return -1;
		}
		return -1;
	}
	
	/** 前方参照注記の前タグ挿入位置を取得 */
	private int getTargetStart(StringBuilder buf, int chukiTagStart, int chOffset, int targetLength)
	{
		//置換済みの文字列で注記追加位置を探す
		int idx = chukiTagStart-1+chOffset;
		boolean hasRuby = false;
		int length = 0;
		//間にあるルビと注記タグは除外 印＋》等のエスケープをチェックする
		while (targetLength > length && idx >= 0) {
			char c = buf.charAt(idx);
			//内部エスケープの印は数えない（呼び出し側も対象の長さを印を除いて数えている）
			if (c == CharUtils.ESCAPE) {
				idx--;
				continue;
			}
			//エスケープ済みの文字（印＋文字）はどの記号でも普通の1文字。印も一緒に越える（印と文字の間に注記を入れない）
			if (CharUtils.isEscapedChar(buf, idx)) {
				length++;
				idx -= 2;
				continue;
			}
			switch (c) {
			case '》':
				int closeIdx = idx;
				idx--;
				//エスケープされていない《でだけ止まる エスケープ済みの文字は読みの一部として飛ばす
				while (idx >= 0 && !(buf.charAt(idx) == '《' && !CharUtils.isEscapedChar(buf, idx))) {
					idx--;
				}
				//ルビの《が無ければ》は普通の1文字として数える
				//行頭より前まで戻すと -1 を返して呼び出し側の insert で例外になり、変換全体が止まる
				if (idx < 0) {
					idx = closeIdx;
					length++;
					break;
				}
				hasRuby = true;
				break;
			case '］':
				//直前がエスケープ済みの文字なら、］は注記の終わりではなく普通の1文字（前と同じ判定）。直前の文字は次で数える
				if (idx > 0 && CharUtils.isEscapedChar(buf, idx-1)) {
					length++;
					break;
				}
				idx--;
				//注記の［まで飛ばす。注記の中のエスケープ済みの文字では止まらない（止まると注記の残りを対象として数える）
				while (idx >= 0 && !(buf.charAt(idx) == '［' && !CharUtils.isEscapedChar(buf, idx))) {
					idx--;
				}
				break;
			case '｜':
				//エスケープされていない｜はルビの始まりの印で、文字として数えない
				break;
			default:
				length++;
			}
			idx--;
		}
		//ルビがあれば先頭の｜を含める（エスケープ済みの｜は文字なので含めない）
		if (hasRuby && idx >= 0 && buf.charAt(idx) == '｜' && !CharUtils.isEscapedChar(buf, idx)) return idx;
		//対応する［《が無い入力の誤りでは行頭より前まで戻ることがある
		//-1 を返すと呼び出し側の insert で例外になり、前走査で起きるので変換全体が止まる
		if (idx < -1) return 0;
		//一つ戻す
		return idx + 1;
	}
	
	/** タイトル用にルビと外字画像注記と縦中横注記(縦書きのみ)のみ変換する
	 * @param line 外字と前方参照注記変換済文字列 */
	public String convertTitleLineToEpub3(String line) throws IOException
	{
		//扉ページの表題・著者にも柱は出さない（OPF の表題と同じく、名前には柱を使わない。監査項目 20）
		line = CharUtils.removeHashira(line);
		StringBuilder buf = new StringBuilder();
		char[] ch = line.toCharArray();
		int charStart = 0;
		// 自動縦中横抑止データを初期化（convertRubyText での二重適用を防ぐ）
		this.noTcyStart.clear();
		this.noTcyEnd.clear();

		Matcher m = chukiPattern.matcher(line);
		int chukiStart = 0;

		while (m.find()) {
			String chukiTag = m.group();
			String lowerChukiTag = chukiTag.toLowerCase();
			chukiStart = m.start();

			//fontの入れ子は可、圏点・縦横中はルビも付加
			//なぜか【＃マッチするので除外
			if (chukiTag.charAt(0) == '＃') {
				continue;
			}
			//<img </img> <a </a> 以外のタグは注記処理せず本文処理
			if (chukiTag.charAt(0) == '<' &&
				!(lowerChukiTag.startsWith("<img ") || lowerChukiTag.startsWith("</img>") || lowerChukiTag.startsWith("<a ") || lowerChukiTag.startsWith("</a>"))) {
				continue;
			}

			String chukiName = chukiTag.substring(2, chukiTag.length()-1);

			//注記の前まで本文出力
			if (charStart < chukiStart) {
				this.convertEscapedText(buf, ch, charStart, chukiStart);
			}

			//訓点・返り点と縦書き時の縦中横
			if (chukiKunten.contains(chukiName) || (this.vertical && chukiName.startsWith("縦中横"))) {
				//縦中横区間をTCY抑止対象として記録（convertRubyText での二重適用を防ぐ）
				if (this.vertical && chukiName.startsWith("縦中横")) {
					if (chukiName.endsWith("終わり")) { noTcyEnd.add(buf.length()); }
					else { noTcyStart.add(buf.length()); }
				}
				//注記変換
				buf.append(chukiMap.get(chukiName)[0]);
			} else {
				//外字画像
				int imageStartIdx = chukiTag.lastIndexOf('（');
				if (imageStartIdx > -1) {
					//訓点送り仮名チェック ＃の次が（で.を含まない
					if (imageStartIdx == 2 && chukiTag.endsWith("）］") && chukiTag.indexOf('.', 2) == -1) {
						buf.append(chukiMap.get("行右小書き")[0]);
						buf.append(chukiTag.substring(3, chukiTag.length()-2));
						buf.append(chukiMap.get("行右小書き終わり")[0]);
					} else if (chukiTag.indexOf('.', 2) == -1) {
						//拡張子を含まない
						
					} else {
						//画像ファイル名置換処理実行
						String srcFilePath = this.getImageChukiFileName(chukiTag, imageStartIdx);
						if (srcFilePath != null) {
							//外字の場合 (注記末尾がフラグ文字列になっている)
							if (chukiTag.endsWith("#GAIJI#］")) {
								String fileName = writer.getImageFilePath(srcFilePath.trim(), -1);
								//画像が解決できない場合は img を出力しない (src="null" になり epubcheck が RSC-007 で reject するため)
								//本文側 convertTextLineToEpub3 の外字画像処理と同じ扱い
								if (fileName != null) {
									buf.append(String.format(chukiMap.get("外字画像")[0], fileName));
								}
							}
						}
					}
				}
			}
			//注記の後ろを文字開始位置に設定
			charStart = chukiStart+chukiTag.length();
		}
		//注記の後ろの残りの文字
		if (charStart < ch.length) {
			this.convertEscapedText(buf, ch, charStart, ch.length);
		}
		
		return this.convertRubyText(buf.toString()).toString();
	}
	
	/** 青空テキスト行をePub3のXHTMLで出力
	 * @param out 出力先Writer
	 * @param line 変換前の行文字列
	 * @param noBr 改行を出力しない */
	void convertTextLineToEpub3(BufferedWriter out, String line, int lineNum, boolean noBr, boolean noImage) throws IOException
	{
		StringBuilder buf = new StringBuilder();
		
		//外字変換後に前方参照注記変換
		line = this.replaceChukiSufTag(this.convertGaijiChuki(line, true));
		
		//柱の印は 1 行の中で対にする。対にならない印は外す（注記の表で div にしているので、残すと XHTML の開閉が崩れる。監査項目 20）
		//外字の変換の後で見る（前走査と同じ順。前に見ると、※［＃ここで柱終わり］ のように外字の注記に飲まれた閉じを対に数える）
		String balanced = CharUtils.balanceHashira(line);
		//表題より前の行は 2 回通ることがある（下見と書き出し）。重なっても、出ないよりはよいので毎回出す
		if (balanced.length() != line.length()) LogAppender.warn(lineNum, "柱の注記が1行の中で閉じていないので、注記だけ外しました");
		line = balanced;
		//左右中央の節（章の中扉）には柱（作品名）を出さない。外す行は事前の走査が決める（countMiddleSection。数える側と揃える）
		if (this.bookInfo != null && this.bookInfo.isHashiraDropLine(lineNum)) line = CharUtils.removeHashira(line);
		
		//キャプション指定の画像の場合はすぐにキャプションでなければ画像タグを閉じる
		if (this.nextLineIsCaption) {
			if (!line.startsWith("［＃キャプション］") && !line.startsWith("［＃ここからキャプション］")) {
				LogAppender.warn(lineNum, "画像の次の行にキャプションがありません");
				buf.append(chukiMap.get("画像終わり")[0]);
				buf.append("\n");
				this.inImageTag = false;
			}
		}
		
		this.nextLineIsCaption = false;
		
		char[] ch = line.toCharArray();
		int charStart = 0;
		
		//行頭半角スペース除去
		/*if (this.removeHeadSpace && line.length() > begin+1) {
			switch (line.charAt(begin)) {
			case ' ': case ' ': begin++;
			}
		}*/
		//行頭インデント 先頭が「『―（以外 半角空白は除去
		if (this.forceIndent && ch.length > charStart+1) {
			switch (ch[charStart]) {
			//印（外字の特殊文字の前）は、前の ※ と同じく字下げしない（出力を変えない）
			case '　': case '「': case '『':  case '（': case '”': case '〈': case '【': case '〔': case '［': case '※': case CharUtils.ESCAPE: case CharUtils.GAIJI_OPEN_BRACKET:
				break;
			case ' ': case ' ':
				char c1 = ch[charStart+1];
				if (c1 == ' ' || c1 == ' ' || c1 == '　') charStart++;
				ch[charStart] = '　';
				break;
			default: buf.append('　');
			}
		}
		
		//割仲介し文字位置
		int wrcStart = 0;
		//割り注の改行挿入位置
		int wrcBrPos = -1;
		//〔〕or（）を外に出す場合に開始文字が設定されている
		char wrcStartChar = 0;
		
		//窓見出し内 行頭のみ
		boolean inMado = false;
		//行内地付き
		//boolean inlineBtm = false;
		//行の後でfloatのクリア
		//boolean clearRight = false;
		//boolean clearLeft = false;
		
		//aタグが出力されたらtrue
		boolean linkStarted = false;
		
		StringBuilder bufSuf = new StringBuilder();
		// 注記タグ変換
		Matcher m = chukiPattern.matcher(line);
		int chukiStart = 0;
		
		this.noTcyStart.clear();
		this.noTcyEnd.clear();
		//横組み中なら先頭から縦中横抑止
		if (inYoko) this.noTcyStart.add(0);
		
		while (m.find()) {
			String chukiTag = m.group();
			String lowerChukiTag = chukiTag.toLowerCase();
			chukiStart = m.start();
			
			//fontの入れ子は可、圏点・縦横中はルビも付加
			//なぜか【＃マッチするので除外
			if (chukiTag.charAt(0) == '＃') {
				continue;
			}
			//<img </img> <a </a> 以外のタグは注記処理せず本文処理
			if (chukiTag.charAt(0) == '<' &&
				!(lowerChukiTag.startsWith("<img ") || lowerChukiTag.equals("</img>") || lowerChukiTag.startsWith("<a ") || lowerChukiTag.equals("</a>"))) {
				continue;
			}
			
			//注記→タグ変換
			String chukiName = chukiTag.substring(2, chukiTag.length()-1);
			String[] tags = chukiMap.get(chukiName);
			
			if (wrcStart > 0 && chukiName.endsWith("割り注終わり")) {
				
				// 〕と）を外に出すかチェック
				char wrcEndChar = 0;
				if (wrcStartChar != 0) {
					wrcEndChar = ch[chukiStart-1];
				}
				
				//割り注の改行指定があったら改行を挿入
				if (charStart <= wrcBrPos && wrcBrPos <= chukiStart) {
					this.convertEscapedText(buf, ch, charStart, wrcBrPos);
					buf.append(chukiMap.get("改行")[0]);
					this.convertEscapedText(buf, ch, wrcBrPos, chukiStart-(wrcEndChar==0?0:1));
					wrcBrPos =-1;
				} else {
					this.convertEscapedText(buf, ch, charStart, chukiStart-(wrcEndChar==0?0:1));
				}
				
				//割り注終わりタグ出力
				buf.append(tags[0]);
				if (wrcEndChar != 0) buf.append(wrcEndChar);
				//長さ警告
				if (wrcStart != -1 && chukiStart - wrcStart > 60) LogAppender.warn(lineNum, "割り注が長すぎます");
				//割り注終了
				wrcStart = -1;
				wrcStartChar = 0;
				wrcBrPos = -1;
				
				//continueするのでループの後処理
				//注記の後ろを文字開始位置に設定
				charStart = chukiStart+chukiTag.length();
				continue;
			}
			
			//注記の前まで本文出力
			if (charStart < chukiStart) {
				//割り注の改行指定があったら改行を挿入
				if (charStart <= wrcBrPos && wrcBrPos <= chukiStart) {
					this.convertEscapedText(buf, ch, charStart, wrcBrPos);
					buf.append(chukiMap.get("改行")[0]);
					this.convertEscapedText(buf, ch, wrcBrPos, chukiStart);
					wrcBrPos =-1;
				} else {
					this.convertEscapedText(buf, ch, charStart, chukiStart);
				}
			}
			
			//縦中横抑止
			//横組みチェック
			if (chukiName.endsWith("横組み")) { inYoko = true; noTcyStart.add(buf.length()); }
			else if (inYoko && chukiName.endsWith("横組み終わり")) { inYoko = false; noTcyEnd.add(buf.length()); }
			//縦中横チェック
			if (!inYoko) {
				if (chukiName.startsWith("縦中横")) {
					if (chukiName.endsWith("終わり")) { noTcyEnd.add(buf.length()); }
					else { noTcyStart.add(buf.length()); }
				}
			}
			
			if (tags != null) {
				//タグを出力しないフラグ 字下げや窓見出しエラー用
				boolean noTagAppend = false;
				
				////////////////////////////////////////////////////////////////
				//改ページ注記
				////////////////////////////////////////////////////////////////
				if (chukiFlagPageBreak.contains(chukiName) && !bookInfo.isNoPageBreakLine(lineNum)) {
					//字下げ状態エラー出力
					if (inJisage >= 0) {
						LogAppender.warn(inJisage, "字下げ注記省略");
						buf.append(chukiMap.get("字下げ省略")[0]);
						inJisage = -1;
					}
					
					//改ページの前に文字があれば出力
					if (buf.length() > 0) this.flushPendingLine(out, buf, lineNum);
					
					noBr = true;
					//改ページの後ろに文字があれば</br>は出力
					if (ch.length > charStart+chukiTag.length()) noBr = false;
					
					//改ページフラグ設定
					if (chukiFlagMiddle.contains(chukiName)) {
						//左右中央 1ページに収まらない長い節は従来の表組み、1列に収まらない行のある節は折り返す
						this.setPageBreakTrigger(bookInfo.isLongMiddleLine(lineNum) ? pageBreakMiddleTable
								: bookInfo.isWrapMiddleLine(lineNum) ? pageBreakMiddleWrap : pageBreakMiddle);
					} else if (chukiFlagBottom.contains(chukiName)) {
						//ページ左
						this.setPageBreakTrigger(pageBreakBottom);
					} else if (bookInfo.isImageSectionLine(lineNum+1)) {
						//次の行が画像単ページの表紙
						if (writer.getImageIndex() == bookInfo.coverImageIndex && bookInfo.insertCoverPage) {
							//先頭画像で表紙に移動なら改ページしない
							this.setPageBreakTrigger(null);
						} else {
							this.setPageBreakTrigger(pageBreakImageAuto);
							pageBreakImageAuto.srcFileName = bookInfo.getImageSectionFileName(lineNum+1);
							pageBreakImageAuto.imagePageType = this.writer.getImagePageType(this.pageBreakTrigger.srcFileName, this.tagLevel, lineNum, this.hasImageCaption(chukiTag));
						}
					} else {
						this.setPageBreakTrigger(pageBreakNormal);
					}
				}
				////////////////////////////////////////////////////////////////
				
				//字下げフラグ処理
				else if (chukiName.endsWith("字下げ")) {
					if (inJisage >= 0) {
						LogAppender.warn(inJisage, "字下げ注記省略");
						buf.append(chukiMap.get("字下げ省略")[0]);
						inJisage = -1;
					}
					//タグが閉じていればインラインなのでフラグは立てない
					if (tags.length > 1) inJisage = -1;//インライン
					else inJisage = lineNum; //ブロック開始
				}
				else if (chukiName.endsWith("字下げ終わり")) {
					if (inJisage == -1) {
						LogAppender.info(lineNum, "字下げ終わり重複");
						noTagAppend = true;
					}
					inJisage = -1;
				}
				//窓見出しは行頭のみ
				else if (chukiName.startsWith("窓")) {
					//注記以外の文字があるかチェック
					if (!inMado && line.substring(0, chukiStart).replaceAll("［＃[^］]+］", "").replaceAll("^( |　)*$", "").length() > 0) {
						LogAppender.warn(lineNum, "行頭のみ対応: "+chukiName);
						noTagAppend = true;
					} else {
						if (inMado && chukiName.endsWith("終わり")) {
							inMado = false;
							//clearLeft = true;
						} else inMado = true;
					}
				}
				//行内地付き Kobo調整中
				/*else if (buf.length() > 0 && chukiName.startsWith("地付き")) {
					if (inlineBtm && (chukiName.endsWith("終わり") || chukiName.endsWith("終り"))) {
						inlineBtm = false;
						chukiName = "行内"+chukiName;
						tags = chukiMap.get(chukiName);
					} else {
						inlineBtm = true;
						clearRight = true;
						chukiName = "行内"+chukiName;
						tags = chukiMap.get(chukiName);
					}
				}*/
				//割り注開始時
				else if (chukiName.endsWith("割り注")) {
					//割り注終わりの位置を取得
					wrcStart = chukiStart+chukiTag.length();
					wrcStartChar = 0;
					wrcBrPos = -1;
					
					int wrcEnd = line.indexOf("［＃割り注終わり］", wrcStart);
					if (wrcEnd == -1) wrcEnd = line.indexOf("［＃ここで割り注終わり］", wrcStart);
					if (wrcEnd == -1) {
						LogAppender.error(lineNum, "割り注終わりなし");
						wrcStart = -1;
					} else {
						//前後の 〔or（ があるかチェック 割り注注記の前もチェック
						if (chukiStart == 0 || ch[chukiStart-1] != '〔' && ch[chukiStart-1] != '（' ) {
							if ((ch[wrcStart] == '〔' && line.indexOf('〕', wrcStart) == wrcEnd-1) || (ch[wrcStart] == '（' && line.indexOf('）', wrcStart) == wrcEnd-1)) {
								wrcStartChar = ch[wrcStart];
								//１文字出力して注記の位置を1文字後ろにずらす
								buf.append(ch[wrcStart]);
								chukiStart++;
							}
						}
						
						//改行がなければ追加位置を指定 半角文字は0.5で加算
						//割り注内の他の注記を除いた文字数を取得 末尾が。かもチェック 
						int start = wrcStart+(wrcStartChar==0?0:1);
						int end = wrcEnd-(wrcStartChar==0?0:1);
						if (ch[end] == '。') end--;
						int blength = 0;
						boolean hasBr = false;
						boolean inChuki = false;
						boolean inRuby = false;
						for (int i=start; i<end; i++) {
							if (inChuki) {
								if (ch[i]=='］') inChuki = false;
							} else if (i < end-1 && ch[i]=='［' && ch[i+1]=='＃') {
								if (i < end-4 && ch[i+2]=='改' && ch[i+3]=='行' && ch[i+4]=='］') {
									hasBr = true;
									break;
								}
								inChuki = true;
								i++;
							} else if (inRuby) {
								//読みの中のエスケープ済みの文字（印＋》など）は印ごと越える。読みは数えない
								if (ch[i] == CharUtils.ESCAPE) i++;
								else if (ch[i]=='》') inRuby = false;
							} else if (ch[i] == CharUtils.ESCAPE) {
								//印は幅を持たない。次のエスケープ済みの文字を数えて、印と一緒に越える
								if (i+1 < end) blength += CharUtils.isHalf(ch[i+1]) ? 1 : 2;
								i++;
							} else if (i < end-1 && ch[i]=='《') {
								inRuby = true;
							} else {
								if (CharUtils.isHalf(ch[i])) blength++;
								else blength+=2;
							}
						}
						if (!hasBr) {
							int half = (int)Math.ceil(blength/2.0);
							blength = 0;
							inChuki = false;
							inRuby = false;
							for (int i=start; i<end; i++) {
								if (inChuki) {
									if (ch[i]=='］') inChuki = false;
								} else if (i < end-1 && ch[i]=='［' && ch[i+1]=='＃') {
									inChuki = true;
									i++;
								} else if (inRuby) {
									//読みの中では切らない。エスケープ済みの文字は印ごと越える
									if (ch[i] == CharUtils.ESCAPE) i++;
									else if (ch[i]=='》') inRuby = false;
								} else if (ch[i] == CharUtils.ESCAPE) {
									//印と次の文字の間では切らない。切るなら印の前
									if (blength >= half) {
										wrcBrPos = i;
										break;
									}
									if (i+1 < end) blength += CharUtils.isHalf(ch[i+1]) ? 1 : 2;
									i++;
								} else if (i < end-1 && ch[i]=='《') {
									inRuby = true;
								} else {
									if (blength >= half) {
										wrcBrPos = i;
										break;
									}
									if (CharUtils.isHalf(ch[i])) blength++;
									else blength+=2;
								}
							}
							//改行位置を取得 、。は禁則処理する
							//括弧が無いと wrcBrPos が -1 のときも ch[-1] を読んで変換全体が止まった（割り注が 1 文字だけのとき）
							if (wrcBrPos > 0 && wrcBrPos < ch.length &&
								(ch[wrcBrPos] == '、' || ch[wrcBrPos] == '。')) wrcBrPos++;
						}
					}
				}
				else if (chukiName.endsWith("キャプション終わり")) {
					if (this.inImageTag) {
						buf.append(chukiMap.get("画像終わり")[0]);
						buf.append("\n");
						this.inImageTag = false;
						noBr = true;
					}
				}
				//タグ出力
				if (!noTagAppend) {
					buf.append(tags[0]);
					//行末で閉じる指定のタグをバッファに追加
					if (tags.length > 1) {
						bufSuf.insert(0, tags[1]);
					}
				}
				//ブロック注記の改行無しチェック
				if (chukiFlagNoBr.contains(chukiName)) noBr = true;
				
			} else {
				//画像 (訓点 ［＃（ス）］ は . があるかで判断)
				// ［＃表紙（表紙.jpg）］［＃（表紙.jpg）］［＃「キャプション」のキャプション付きの図（表紙.jpg、横321×縦123）入る）］
				// 
				int imageStartIdx = chukiTag.lastIndexOf('（');
				if (imageStartIdx > -1) {
					//訓点送り仮名チェック ＃の次が（で.を含まない
					if (imageStartIdx == 2 && chukiTag.endsWith("）］") && chukiTag.indexOf('.', 2) == -1) {
						buf.append(chukiMap.get("行右小書き")[0]);
						buf.append(chukiTag.substring(3, chukiTag.length()-2));
						buf.append(chukiMap.get("行右小書き終わり")[0]);
					} else if (chukiTag.indexOf('.', 2) == -1) {
						//拡張子を含まない
						LogAppender.info(lineNum, "注記未変換", chukiTag);
					} else {
						//ダミー出力時は画像注記は無視
						if (!noImage) {
							//画像ファイル名置換処理実行
							String srcFilePath = this.getImageChukiFileName(chukiTag, imageStartIdx);
							if (srcFilePath == null) {
								LogAppender.error(lineNum, "注記エラー", chukiTag);
							} else {
								srcFilePath = srcFilePath.trim();
								//外字のすぐ後ろがルビならルビ開始文字をチェックしてなければ外字の前に｜をつける(1文字のみ対応)
								if (ch.length-1 > chukiStart+chukiTag.length() && ch[chukiStart+chukiTag.length()] == '《') {
									boolean hasRubyStart = false;
									for (int i=chukiStart-1; i>=0; i--) {
										if (ch[i] == '｜') { hasRubyStart = true; i = -1; }
										else if (ch[i] == '》') i = -1;
									}
									if (!hasRubyStart) {
										if (!chukiTag.endsWith("#GAIJI#］")) LogAppender.info(lineNum, "画像にルビ", srcFilePath);
										buf.append('｜');
									}
								}
								//外字の場合 (注記末尾がフラグ文字列になっている)
								if (chukiTag.endsWith("#GAIJI#］")) {
									//String ext = srcFilePath.substring(srcFilePath.lastIndexOf('.')+1).toLowerCase();
									//ttf.ttc.otfなら外字フォント
									//if ("ttf".equals(ext) || "ttc".equals(ext) || "otf".equals(ext)) {
										//外字ファイルを出力対象に登録して連番を取得
										//String className = writer.addGaijiFontFile(srcFilePath);
										//buf.append("<span class=\"glyph ").append(className).append("\">").append('〓').append("</span>");
										//LogAppender.info(lineNum, "外字フォント利用", srcFilePath);
									//} else {
										String imgFileName = writer.getImageFilePath(srcFilePath.trim(), lineNum);
										if (imgFileName != null) {
											buf.append(String.format(chukiMap.get("外字画像")[0], imgFileName));
											//ログ出力
											LogAppender.info(lineNum, "外字画像利用", srcFilePath);
										}
									//}
								} else { 
									if (noIllust && !writer.isCoverImage()) {
										LogAppender.info(lineNum, "挿絵除外", chukiTag);
									} else {
										String dstFileName = writer.getImageFilePath(srcFilePath, lineNum);
										if (dstFileName != null) { //先頭に移動してここで出力しない場合はnull
											if (bookInfo.isImageSectionLine(lineNum)) noBr = true;
											//画像注記またはページ出力
											if (printImageChuki(out, buf, srcFilePath, dstFileName, this.hasImageCaption(chukiTag), lineNum)) noBr = true;
										}
									}
								}
							}
						}
					}
				} else if (lowerChukiTag.startsWith("<img")) {
					if (noIllust && !writer.isCoverImage()) {
						LogAppender.info(lineNum, "挿絵除外", chukiTag);
					} else {
						//ダミー出力時は画像注記は無視
						if (!noImage) {
							//src=の値抽出
							String srcFilePath = this.getTagAttr(chukiTag, "src");
							if (srcFilePath == null) {
								LogAppender.error(lineNum, "画像注記エラー", chukiTag);
							} else {
								//単ページ画像の場合は<p>タグを出さない
								String dstFileName = writer.getImageFilePath(srcFilePath.trim(), lineNum);
								if (dstFileName != null) { //先頭に移動してここで出力しない場合はnull
									if (bookInfo.isImageSectionLine(lineNum)) noBr = true;
									//画像注記またはページ出力
									if (printImageChuki(out, buf, srcFilePath, dstFileName, this.hasImageCaption(chukiTag), lineNum)) noBr = true;
								}
							}
						}
					}
				} else if (lowerChukiTag.startsWith("<a")) {
					if (linkStarted) {
						buf.append("</a>");
					}
					
					String href = getTagAttr(chukiTag, "href");
					if (href != null && href.startsWith("http")) {
						buf.append(chukiTag.replaceAll("&", "&amp;"));
						linkStarted = true;
					} else {
						linkStarted = false;
					}
				} else if (lowerChukiTag.equals("</a>")) {
					if (linkStarted) {
						buf.append(chukiTag);
					}
				}
				
				else {
					//インデント字下げ
					boolean patternMatched = false;
					Matcher m2 = chukiPatternMap.get("折り返し").matcher(chukiTag);
					if (m2.find()) {
						//字下げフラグ処理
						if (inJisage >= 0) {
							LogAppender.warn(inJisage, "字下げ注記省略");
							buf.append(chukiMap.get("字下げ省略")[0]);
						}
						inJisage = lineNum;
						
						int arg0 = Integer.parseInt(CharUtils.fullToHalf(m2.group(1)));
						int arg1 = Integer.parseInt(CharUtils.fullToHalf(m2.group(2)));
						buf.append(chukiMap.get("折り返し1")[0]+arg1);
						buf.append(chukiMap.get("折り返し2")[0]+(arg0-arg1));
						buf.append(chukiMap.get("折り返し3")[0]);
						
						noBr = true;//ブロック字下げなので改行なし
						patternMatched = true;
					}
					//インデント字下げ
					if (!patternMatched) {
						m2 = chukiPatternMap.get("字下げ字詰め").matcher(chukiTag);
						if (m2.find()) {
							//字下げフラグ処理
							if (inJisage >= 0) {
								LogAppender.warn(inJisage, "字下げ注記省略");
								buf.append(chukiMap.get("字下げ省略")[0]);
							}
							inJisage = lineNum;
							
							int arg0 = Integer.parseInt(CharUtils.fullToHalf(m2.group(1)));
							int arg1 = Integer.parseInt(CharUtils.fullToHalf(m2.group(2)));
							buf.append(chukiMap.get("字下げ字詰め1")[0]+arg0);
							buf.append(chukiMap.get("字下げ字詰め2")[0]+arg1);
							buf.append(chukiMap.get("字下げ字詰め3")[0]);
							
							noBr = true;//ブロック字下げなので改行なし
							patternMatched = true;
						}
					}
					//字下げ複合は字下げの後の複合注記をclassに追加
					if (!patternMatched) {
						m2 = chukiPatternMap.get("字下げ複合").matcher(chukiTag);
						if (m2.find()) {
							//字下げフラグ処理
							if (inJisage >= 0) {
								LogAppender.warn(inJisage, "字下げ注記省略");
								buf.append(chukiMap.get("字下げ省略")[0]);
							}
							inJisage = lineNum;
							
							int arg0 = Integer.parseInt(CharUtils.fullToHalf(m2.group(1)));
							buf.append(chukiMap.get("字下げ複合1")[0]+arg0);
							//複合注記クラス追加
							if (chukiTag.indexOf("破線罫囲み") > 0) buf.append(" ").append(chukiMap.get("字下げ破線罫囲み")[0]);
							else if (chukiTag.indexOf("罫囲み") > 0) buf.append(" ").append(chukiMap.get("字下げ罫囲み")[0]);
							if (chukiTag.indexOf("破線枠囲み") > 0) buf.append(" ").append(chukiMap.get("字下げ破線枠囲み")[0]);
							else if (chukiTag.indexOf("枠囲み") > 0) buf.append(" ").append(chukiMap.get("字下げ枠囲み")[0]);
							if (chukiTag.indexOf("中央揃え") > 0) buf.append(" ").append(chukiMap.get("字下げ中央揃え")[0]);
							if (chukiTag.indexOf("横書き") > 0) buf.append(" ").append(chukiMap.get("字下げ横書き")[0]);
							//複合字下げclass閉じる
							buf.append(chukiMap.get("字下げ複合2")[0]);
							
							noBr = true;//ブロック字下げなので改行なし
							patternMatched = true;
						}
					}
					//字下げ終わり複合注記
					if (!patternMatched) {
						m2 = chukiPatternMap.get("字下げ終わり複合").matcher(chukiTag);
						if (m2.find()) {
							if (inJisage == -1) LogAppender.error(lineNum, "字下げ注記エラー");
							else buf.append(chukiMap.get("ここで字下げ終わり")[0]);
							inJisage = -1;
							
							noBr = true;
							patternMatched = true;
						}
					}
					
					//注記未変換
					if (!patternMatched) {
						if (chukiTag.indexOf("底本では") == -1 && chukiTag.indexOf("に「ママ」") == -1 && chukiTag.indexOf("」はママ") == -1)
							LogAppender.info(lineNum, "注記未変換", chukiTag);
					}
				}
			}
			//注記の後ろを文字開始位置に設定
			charStart = chukiStart+chukiTag.length();
		}
		//注記の後ろの残りの文字
		if (charStart < ch.length) {
			this.convertEscapedText(buf, ch, charStart, ch.length);
		}
		//行末タグを追加
		if (bufSuf.length() > 0) buf.append(bufSuf.toString());
		
		//底本：で前が改ページでなければ改ページ追加
		if (separateColophon) {
			if (this.sectionCharLength > 0 && buf.length() > 2 && buf.charAt(0)=='底' && buf.charAt(1)=='本' && buf.charAt(2)=='：' ) {
				//字下げ状態エラー出力
				if (inJisage >= 0) {
					LogAppender.error(inJisage, "字下げ注記エラー");
				} else {
					this.setPageBreakTrigger(pageBreakNoChapter);
				}
			}
		}
		
		//ルビ変換＋自動縦中横してからバッファを出力
		this.printLineBuffer(out, this.convertRubyText(buf.toString()), lineNum, noBr||this.inImageTag);
		
		//クリア Kobo 調整中
		/*if (clearRight && clearLeft) out.append(chukiMap.get("クリア")[0]);
		else if (clearRight) out.append(chukiMap.get("右クリア")[0]);
		else if (clearLeft) out.append(chukiMap.get("左クリア")[0]);*/
	}
	
	/**
	 * 行の途中で、ここまでの本文を先に書き出す（改ページの注記・単ページの挿絵の前）。
	 * buf は convertEscapedText のままなので、行の終わりと同じく convertRubyText を通す（通さないと内部エスケープの印が XHTML に出る）。
	 * 自動縦中横を抑える位置（noTcyStart/End）は buf の中の位置なので、書き出した分だけ前へずらす。
	 * 書き出した所で横組みなどの中なら、続きの先頭から抑える（ずらさないと、後ろの本文が古い位置で判定される。internal #34）
	 */
	private void flushPendingLine(BufferedWriter out, StringBuilder buf, int lineNum) throws IOException
	{
		int flushed = buf.length();
		//書き出す範囲の終わりで抑えている途中か。convertRubyText と同じ切り替え（抑えていないときの開始・抑えているときの終わりだけが効く）でたどる
		boolean open = false;
		for (int i=0; i<flushed; i++) {
			if (!open && this.noTcyStart.contains(i)) open = true;
			else if (open && this.noTcyEnd.contains(i)) open = false;
		}
		StringBuilder converted = this.convertRubyText(buf.toString());
		buf.setLength(0);
		HashSet<Integer> starts = new HashSet<Integer>();
		HashSet<Integer> ends = new HashSet<Integer>();
		for (int p : this.noTcyStart) if (p >= flushed) starts.add(p - flushed);
		for (int p : this.noTcyEnd) if (p >= flushed) ends.add(p - flushed);
		//書き出した位置ちょうどで抑止が終わるなら、続きの先頭は抑止しない（開始と終わりを先頭に並べると開始が勝ってしまう）
		if (open && ends.remove(0)) open = false;
		if (open) starts.add(0);
		this.noTcyStart.clear(); this.noTcyStart.addAll(starts);
		this.noTcyEnd.clear(); this.noTcyEnd.addAll(ends);
		this.printLineBuffer(out, converted, lineNum, true);
	}

	/** 行の中のタグの深さの増減（開いた数−閉じた数。printLineBuffer と同じ数え方。&lt;… /&gt; は開いて閉じる。前の行のタグを閉じればマイナス） */
	static int tagDepth(CharSequence line)
	{
		int tagStart = 0, tagEnd = 0;
		boolean inTag = false;
		int length = line.length();
		for (int i=0; i<length; i++) {
			if (inTag) {
				if (line.charAt(i) == '/' && i+1 < length && line.charAt(i+1) == '>') tagEnd++;
				if (line.charAt(i) == '>') inTag = false;
			} else if (line.charAt(i) == '<') {
				if (i<length-1 && line.charAt(i+1) == '/') tagEnd++;
				else tagStart++;
				inTag = true;
			}
		}
		return tagStart - tagEnd;
	}

	/** 画像タグを出力
	 * @return 単ページ出力ならtrue */
	private boolean printImageChuki(BufferedWriter out, StringBuilder buf, String srcFileName, String dstFileName, boolean hasCaption, int lineNum) throws IOException
	{
		//サイズを%で指定 倍率指定が無効または画像が小さいなら0
		double ratio = this.writer.getImageWidthRatio(srcFileName, hasCaption);
		//サイズを取得して画面サイズとの%を指定
		//単ページにするのはタグの外だけ。tagLevel は書き出した行のタグしか数えないので、この行の中で開いたタグ（閉じたタグは引く）も足す
		//（数えないと、開いた <span> を前のページへ、閉じタグを次のページへ書いて、両方の XHTML が壊れる。internal #34）。
		//tagLevel は行の途中の改ページで 0 に戻され、閉じタグでマイナスになることがあるので、マイナスは 0 とみなす。
		//浮かせる単ページ（imageFloatPage）は本文を書き出さずページも分けないので、行の中のタグは数えない（前と同じ）
		int level = Math.max(0, this.tagLevel);
		if (!(ratio != -1 && this.imageFloatPage)) level = Math.max(0, level + tagDepth(buf));
		int imagePageType = this.writer.getImagePageType(srcFileName, level, lineNum, hasCaption);
		
		if (imagePageType == PageBreakType.IMAGE_INLINE_W) {
			if (ratio <= 0) buf.append(String.format(chukiMap.get("画像横")[0], dstFileName));
			else buf.append(String.format(chukiMap.get("画像幅")[0], ratio, dstFileName));
		} else if (imagePageType == PageBreakType.IMAGE_INLINE_H) {
			if (ratio <= 0) buf.append(String.format(chukiMap.get("画像縦")[0], dstFileName));
			else buf.append(String.format(chukiMap.get("画像幅")[0], ratio, dstFileName));
		} else if (imagePageType == PageBreakType.IMAGE_INLINE_TOP_W) {
			if (ratio <= 0) buf.append(String.format(chukiMap.get("画像上横")[0], dstFileName));
			else buf.append(String.format(chukiMap.get("画像幅上")[0], ratio, dstFileName));
		} else if (imagePageType == PageBreakType.IMAGE_INLINE_BOTTOM_W) {
			if (ratio <= 0) buf.append(String.format(chukiMap.get("画像下横")[0], dstFileName));
			else buf.append(String.format(chukiMap.get("画像幅下")[0], ratio, dstFileName));
		} else if (imagePageType == PageBreakType.IMAGE_INLINE_TOP) {
			if (ratio <= 0) buf.append(String.format(chukiMap.get("画像上")[0], dstFileName));
			else buf.append(String.format(chukiMap.get("画像幅上")[0], ratio, dstFileName));
		} else if (imagePageType == PageBreakType.IMAGE_INLINE_BOTTOM) {
			if (ratio <= 0) buf.append(String.format(chukiMap.get("画像下")[0],  dstFileName));
			else buf.append(String.format(chukiMap.get("画像幅下")[0], ratio, dstFileName));
		} else if (imagePageType != PageBreakType.IMAGE_PAGE_NONE) {
			if (ratio != -1 && this.imageFloatPage) {
				//単ページfloat表示
				if (imagePageType == PageBreakType.IMAGE_PAGE_W) {
					buf.append(String.format(chukiMap.get("画像単横浮")[0], dstFileName));
				} else if (imagePageType == PageBreakType.IMAGE_PAGE_H) {
					buf.append(String.format(chukiMap.get("画像単縦浮")[0], dstFileName));
				} else {
					if (ratio <= 0) buf.append(String.format(chukiMap.get("画像単浮")[0], dstFileName));
					else buf.append(String.format(chukiMap.get("画像単幅浮")[0], ratio, dstFileName));
				}
			} else {
				//単ページ出力 タグの外のみ
				//改ページの前に文字があれば前のページに出力
				//buf は convertEscapedText のままで、ルビ・文字の変換（convertRubyText）がまだ。行の終わりと同じく通してから出す
				//（通さないと内部エスケープの印 \u0001 が XHTML に出て XML として壊れ、ルビも記号のまま出る）
				if (buf.length() > 0) this.flushPendingLine(out, buf, lineNum);
				buf.append(String.format(chukiMap.get("画像")[0], dstFileName));
				buf.append(chukiMap.get("画像終わり")[0]);
				//単ページ出力
				this.printImagePage(out, buf, lineNum, srcFileName, dstFileName, imagePageType);
				return true;
			}
		} else {
			if (ratio != -1 && imageFloatBlock) {
				//画像float表示
				if (ratio <= 0) buf.append(String.format(chukiMap.get("画像浮")[0], dstFileName));
				else buf.append(String.format(chukiMap.get("画像幅浮")[0], ratio, dstFileName));
			} else {
				//画像通常表示
				if (ratio <= 0) buf.append(String.format(chukiMap.get("画像")[0], dstFileName));
				else buf.append(String.format(chukiMap.get("画像幅")[0], ratio, dstFileName));
			}
		}
		//キャプショがある場合はタグを閉じない
		if (hasCaption) {
			this.inImageTag = true;
			this.nextLineIsCaption = true;
		} else {
			buf.append(chukiMap.get("画像終わり")[0]);
		}
		return false;
	}
	
	/** 注記で分割された文字列単位でエスケープ処理を行う
	 * <>&のエスケープと《》置換、IVSや不正な文字を除去して文字列を出力バッファに出力
	 * ルビ変換前に呼び出す */
	private void convertEscapedText(StringBuilder buf, char[] ch, int begin, int end) throws IOException
	{
		//先頭にあるIVSは除去
		switch (ch[begin]) {
		case 0xDB40:
			begin+=2;
			LogAppender.warn(lineNum, "先頭にあるIVSを除去します");
			break;
		case 0xFE00: case 0xFE01: case 0xFE02: case 0xFE03: case 0xFE04: case 0xFE05: case 0xFE06: case 0xFE07:
		case 0xFE08: case 0xFE09: case 0xFE0A: case 0xFE0B: case 0xFE0C: case 0xFE0D: case 0xFE0E: case 0xFE0F:
			begin++;
			LogAppender.warn(lineNum, "先頭にあるIVSを除去します");
			break;
		}
		
		//事前に《,》の代替文字をエスケープ済（印＋《,印＋》）に変換
		for (int i=begin+1; i<end; i++) {
			switch (ch[i]) {
			case '<':
				if (ch[i-1] == '<' && (i == begin+1 || ch[i-2] != '<') && (end-1==i || ch[i+1] != '<')) {
					ch[i-1] = CharUtils.ESCAPE; ch[i] = '《';
				}
				break;
			case '>':
				if (ch[i-1] == '>' && (i == begin+1 || ch[i-2] != '>') && (end-1==i || ch[i+1] != '>')) {
					ch[i-1] = CharUtils.ESCAPE; ch[i] = '》';
				}
				break;
			case '＜':
				if (ch[i-1] == '＜' && (i == begin+1 || ch[i-2] != '＜') && (end-1==i || ch[i+1] != '＜')) {
					ch[i-1] = CharUtils.ESCAPE; ch[i] = '《';
				}
				break;
			case '＞':
				if (ch[i-1] == '＞' && (i == begin+1 || ch[i-2] != '＞') && (end-1==i || ch[i+1] != '＞')) {
					ch[i-1] = CharUtils.ESCAPE; ch[i] = '》';
				}
				break;
			//濁点半濁点の結合文字は通常の文字に変換 半角は横書きの場合があるのでそのまま
			case '゙': ch[i] = '゛'; break;
			case '゚': ch[i] = '゜'; break;
			}
		}
		//NULLは除去
		for (int idx=begin; idx<end; idx++) {
			switch (ch[idx]) {
			case '\0':
				break;
			case '&': buf.append("&amp;"); break;
			case '<': buf.append("&lt;"); break;
			case '>': buf.append("&gt;"); break;
			default: 
				buf.append(ch[idx]);
			}
		}
	}
	
	/** ルビタグに変換して出力
	 * 特殊文字は内部エスケープの印が前についているので（印＋｜《》）ルビ処理しない
	 * ・ルビ （前｜漢字《かんじ》 → 前<ruby>漢字<rt>かんじ</rt></ruby>）
	 * ・</ruby><ruby> と連続する場合はタグを除去
	 * @param buf 出力先バッファ
	 * @param ch ルビ変換前の行文字列 */
	StringBuilder convertRubyText(String line) throws IOException
	{
		StringBuilder buf = new StringBuilder();
		char[] ch = line.toCharArray();
		
		int begin = 0;
		int end = ch.length;
		boolean noRuby = false;
		
		// ルビと文字変換
		int rubyStart = -1;// ルビ開始位置
		int rubyTopStart = -1;// ぶりがな開始位置
		boolean inRuby = false;
		//boolean isAlphaRuby = false; //英字へのルビ
		RubyCharType rubyCharType = RubyCharType.NULL;
		
		String rubyStartChuki = chukiMap.get("ルビ開始")[0];
		String rubyEndChuki = chukiMap.get("ルビ終了")[0];
		
		boolean noTcy = false;
		boolean noTcyAtRubyStart = false; // rubyStart 設定時の noTcy 値を保持
		for (int i=begin; i<end; i++) {

			//縦中横と横書きの中かチェック
			if (!noTcy && noTcyStart.contains(i)) noTcy = true;
			else if (noTcy && noTcyEnd.contains(i)) noTcy = false;

			switch (ch[i]) {
			case '｜':
				//エスケープ文字なら処理しない
				if (!CharUtils.isEscapedChar(ch, i)) {
					//前まで出力
					if (rubyStart != -1) convertTcyText(buf, ch, rubyStart, i, noTcyAtRubyStart);
					rubyStart = i + 1;
					noTcyAtRubyStart = noTcy;
					inRuby = true;
				}
				break;
			case '《':
				//エスケープ文字なら処理しない
				//親文字の無い《はルビにせず文字として出力する
				//ルビとして開くと、後ろの《や》や｜や行末で《以降が捨てられていた
				if (!CharUtils.isEscapedChar(ch, i)) {
					if (rubyStart != -1) {
						inRuby = true;
						rubyTopStart = i;
					} else if (!noRuby) {
						LogAppender.warn(lineNum, "ルビ開始文字無し");
					}
				}
				break;
			}
			
			// ルビ内ならルビの最後でrubyタグ出力
			if (inRuby) {
				// ルビ終わり エスケープ文字なら処理しない
				if (ch[i] == '》' && !CharUtils.isEscapedChar(ch, i)) {
					if (rubyStart != -1 && rubyTopStart != -1) {
						if (noRuby)
							convertTcyText(buf, ch, rubyStart, rubyTopStart, noTcyAtRubyStart); //本文
						else {
							//長すぎるルビを警告
							if (rubyTopStart-rubyStart >= 30) {
								//タグは除去 面倒なので文字列で置換
								if (line.substring(rubyStart, rubyTopStart).replaceAll("<[^>]+>", " ").length() >= 30)
									LogAppender.warn(lineNum, "ルビが長すぎます");
							}
							//同じ長さで同じ文字なら一文字づつルビを振る
							//親文字か読みに内部エスケープの印があれば使わない（印も1文字に数え、読みが空の親文字に付く）
							//親文字は char ではなく字で数える（4バイト文字の対と、後ろの異体字セレクタを基底字ごと 1 字にまとめる。監査項目 33）
							//読みは同じ BMP の字の繰り返しに限る
							//安い判定（読みが同じ字の繰り返しか）を先に。ほとんどのルビはここで外れるので、字の区切りを作らない
							//（読みが空の ｜《》 も前と同じくこの分岐を通る。出力を変えないため）
							int[] rubyUnits = (CharUtils.isSameChars(ch, rubyTopStart+1, i)
									&& (rubyTopStart+1 >= i || !Character.isSurrogate(ch[rubyTopStart+1])) && !CharUtils.hasEscape(ch, rubyStart, i))
									? rubyBaseUnits(ch, rubyStart, rubyTopStart) : null;
							if (rubyUnits != null && rubyUnits.length-1 == i-rubyTopStart-1) {
								if (buf.indexOf(rubyEndChuki, buf.length()-rubyEndChuki.length()) == -1) {
									buf.append(rubyStartChuki);
								} else {
									buf.setLength(buf.length()-rubyEndChuki.length());
								}
								int unitCount = rubyUnits.length-1;
								for (int j=0; j<unitCount; j++) {
									int unitStart = rubyUnits[j];
									//本文が除去済み(NULL)の文字は前の文字とまとめられている
									//仮名＋濁点を対で 〓 に落とすと 2 文字目が NULL になるので、
									//そのままだと本文の無い <rt> が残って 1 文字に 2 つルビが付く
									if (ch[unitStart] == '\0') continue;
									//1 char の字は従来どおり。4バイト文字・異体字セレクタ付きの字は、対を割らないよう convertTcyText で字ごと出す
									//（外字フォント・〓 への置き換え・IVS の出力設定も、ルビを一つにまとめた場合と同じになる）
									if (rubyUnits[j+1]-unitStart == 1) convertReplacedChar(buf, ch, unitStart, noTcy); //本文
									else convertTcyText(buf, ch, unitStart, rubyUnits[j+1], noTcy); //本文
									buf.append(chukiMap.get("ルビ前")[0]);
									convertReplacedChar(buf, ch, rubyTopStart+1+j, true);//ルビ
									//まとめられた分のルビも同じ<rt>に入れる 読みを落とさない
									while (j+1 < unitCount && ch[rubyUnits[j+1]] == '\0') {
										j++;
										convertReplacedChar(buf, ch, rubyTopStart+1+j, true);//ルビ
									}
									buf.append(chukiMap.get("ルビ後")[0]);
								}
								buf.append(rubyEndChuki);
							} else {
								if (buf.indexOf(rubyEndChuki, buf.length()-rubyEndChuki.length()) == -1) {
									buf.append(rubyStartChuki);
								} else {
									buf.setLength(buf.length()-rubyEndChuki.length());
								}
								convertTcyText(buf, ch, rubyStart, rubyTopStart, noTcyAtRubyStart); //本文
								buf.append(chukiMap.get("ルビ前")[0]);
								convertTcyText(buf, ch, rubyTopStart+1, i, true);//ルビ
								buf.append(chukiMap.get("ルビ後")[0]);
								buf.append(rubyEndChuki);
							}
						}
					}
					inRuby = false;
					rubyStart = -1;
					rubyTopStart = -1;
				}
			} else {
				//ルビ開始位置チェック
				if (rubyStart != -1) {
					// ルビ開始チェック中で漢字以外または英字以外ならキャンセルして出力
					boolean charTypeChanged = false;
					switch (rubyCharType) {
					case ALPHA: if (!CharUtils.isHalfSpace(ch[i]) || ch[i]=='>') charTypeChanged = true; break;
					case FULLALPHA: if (!(CharUtils.isFullAlpha(ch[i]) || CharUtils.isFullNum(ch[i]))) charTypeChanged = true; break;
					case KANJI: if (!CharUtils.isKanji(ch, i)) charTypeChanged = true; break;
					case HIRAGANA: if (!CharUtils.isHiragana(ch[i])) charTypeChanged = true; break;
					case KATAKANA: if (!CharUtils.isKatakana(ch[i])) charTypeChanged = true; break;
					default:
					}
					if (charTypeChanged) {
						// rubyStartから前までを出力
						convertTcyText(buf, ch, rubyStart, i, noTcyAtRubyStart);
						rubyStart = -1; rubyCharType = RubyCharType.NULL;
					}
				}
				//ルビが終了したか開始されていない
				if (rubyStart == -1) {
					// ルビ中でなく漢字
					if (CharUtils.isKanji(ch, i)) {
						rubyStart = i; noTcyAtRubyStart = noTcy; rubyCharType = RubyCharType.KANJI;
					} else if (CharUtils.isHiragana(ch[i])) {
						//全角英数字
						rubyStart = i; noTcyAtRubyStart = noTcy; rubyCharType = RubyCharType.HIRAGANA;
					} else if (CharUtils.isKatakana(ch[i])) {
						//全角英数字
						rubyStart = i; noTcyAtRubyStart = noTcy; rubyCharType = RubyCharType.KATAKANA;
					} else if (CharUtils.isHalfSpace(ch[i]) && ch[i]!='>') {
						//英数字または空白
						rubyStart = i; noTcyAtRubyStart = noTcy; rubyCharType = RubyCharType.ALPHA;
					} else if (CharUtils.isFullAlpha(ch[i]) || CharUtils.isFullNum(ch[i])) {
						//全角英数字
						rubyStart = i; noTcyAtRubyStart = noTcy; rubyCharType = RubyCharType.FULLALPHA;
					}
					// ルビ中でなく漢字、半角以外は出力 数字と!?は英字扱いになっている
					else {
						convertReplacedChar(buf, ch, i, noTcy); rubyCharType = RubyCharType.NULL;
					}
				}
			}
		}
		if (rubyStart != -1) {
			// ルビ開始チェック中で漢字以外ならキャンセルして出力
			convertTcyText(buf, ch, rubyStart, end, noTcyAtRubyStart);
		}
		
		return buf;
	}
	
	/** ルビ変換 外部呼び出し用 */
	public String convertTcyText(String text) throws IOException
	{
		StringBuilder buf = new StringBuilder();
		convertTcyText(buf, text.toCharArray(), 0, text.length(), false);
		return buf.toString();
	}
	
	/** １文字フォント用タグを出力 */
	private boolean printGlyphFontTag(StringBuilder buf, String gaijiFileName, String className, char baseChar)
	{
		Path gaijiPath = Path.of(writer.getGaijiFontPath()+gaijiFileName);
		if (!Files.isRegularFile(gaijiPath)) return false;
		writer.addGaijiFont(className, gaijiPath.toFile());
		buf.append("<span class=\"glyph ").append(className).append("\">").append(baseChar).append("</span>");
		return true;
	}
	
	/** 同じ長さのルビで 1 字ずつ振るときの、親文字の字の区切り（監査項目 33）
	 * <p>4バイト文字（サロゲートの対）は 1 字、後ろに続く異体字セレクタ（U+FE00～FE0F、U+E0100～ の対）は基底字に含める。
	 * 区切りは {@link #convertTcyText(StringBuilder, char[], int, int, boolean)} がまとめて出す範囲と揃える。
	 * サロゲートと異体字セレクタの無い親文字では 1 char が 1 字なので、従来の char 単位と同じ区切りになる。</p>
	 * @return 各字の先頭の位置と、最後に end を並べた配列。単独のサロゲート・基底字の無いセレクタがあれば null（1 字ずつ振らない） */
	static int[] rubyBaseUnits(char[] ch, int begin, int end)
	{
		//崩れたルビ（漢《あ｜字》など）では｜で親文字の始まりだけが動き、範囲が逆になる。1 字ずつは振らない
		if (end < begin) return null;
		int[] units = new int[end-begin+1];
		int count = 0;
		int k = begin;
		while (k < end) {
			char c = ch[k];
			//字の頭に、基底字の無いセレクタや下位サロゲートが来たら 1 字ずつは振らない
			if (Character.isLowSurrogate(c) || (c >= 0xFE00 && c <= 0xFE0F)) return null;
			if (c == 0xDB40 && k+1 < end && Character.isLowSurrogate(ch[k+1])
					&& com.github.hmdev.util.JisLevelUtil.isVariationSelector(Character.toCodePoint(c, ch[k+1]))) return null;
			int next = k+1;
			if (Character.isHighSurrogate(c)) {
				if (next >= end || !Character.isLowSurrogate(ch[next])) return null;
				next++;
			}
			//後ろの異体字セレクタは基底字の字に含める（NULL に付いたセレクタは振り分けられないので 1 字ずつ振らない）
			if (next < end && ch[next] >= 0xFE00 && ch[next] <= 0xFE0F) {
				if (c == '\0') return null;
				next++;
			} else if (next+1 < end && ch[next] == 0xDB40 && Character.isLowSurrogate(ch[next+1])
					&& com.github.hmdev.util.JisLevelUtil.isVariationSelector(Character.toCodePoint(ch[next], ch[next+1]))) {
				if (c == '\0') return null;
				next += 2;
			}
			units[count++] = k;
			k = next;
		}
		units[count++] = end;
		return java.util.Arrays.copyOf(units, count);
	}

	/** 縦中横変換してbufに出力
	 * 1文字フォントがある場合もここで出力 */
	private void convertTcyText(StringBuilder buf, char[] ch, int begin, int end, boolean noTcy) throws IOException
	{
		for (int i=begin; i<end; i++) {
			//外字の［］の代わりの文字は、文字を見て決める処理（外字の水準・置換表）より前に［］へ戻す
			CharUtils.restoreGaijiBracket(ch, i);

			String gaijiFileName = null;
			//4バイト文字
			if (i<end-1 && Character.isHighSurrogate(ch[i])) {
				//文字コード
				int code = Character.toCodePoint(ch[i], ch[i+1]);
				//TODO 非対応文字チェック
				
				//4バイト文字＋IVS(U+E0100～)
				if (i<end-3 && ch[i+2] == 0xDB40) {
					String ivsCode = Integer.toHexString(Character.toCodePoint(ch[i+2], ch[i+3]));
					if (ivs32FontMap != null) {
						String className = "u"+Integer.toHexString(code)+"-u"+ivsCode;
						gaijiFileName = ivs32FontMap.get(className);
						if (gaijiFileName != null) {
							//フォントファイルを出力対象に追加して外字タグ出力
							if (this.printGlyphFontTag(buf, gaijiFileName, className, '〓')) {
								LogAppender.info(lineNum, "外字フォント利用(IVS含む)", ""+ch[i]+ch[i+1]+ch[i+2]+ch[i+3]+"("+gaijiFileName+")");
								i+=3; //IVSの次へ
								continue;
							}
						}
					}
					if (utf32FontMap != null) {
						//1文字フォントの後ろにIVSがあるかチェック
						gaijiFileName = utf32FontMap.get(code);
						if (gaijiFileName != null) {
							if (this.printGlyphFontTag(buf, gaijiFileName, "u"+Integer.toHexString(code), '〓')) {
								LogAppender.warn(lineNum, "外字フォント利用(IVS除外)", ""+ch[i]+ch[i+1]+"("+gaijiFileName+") -"+ivsCode);
								i+=3; //IVSの次へ
								continue;
							}
						}
					}
					//端末で表示できない可能性が高い水準なら記号に置き換える (docs/gaiji-fallback-plan.md 機能1)
					//1文字フォントの探索より後、IVS出力より前に置くこと 置き換えるときはIVSも一緒に落とす
					if (this.isDirectCharFallback(code)) {
						buf.append('〓');
						this.gaijiFallbackCount++;
						LogAppender.info(lineNum, "拡張漢字を〓に置換(IVS除外)",
								""+ch[i]+ch[i+1]+"(u+"+Integer.toHexString(code)+"+"+ivsCode+")");
						i+=3; //IVSの次へ
						dropDakutenMark(ch, i); //付いている濁点も落とす 残すと 〓゛ になる
						continue;
					}
					//4バイト文字とIVSを出力
					/*if (!gaiji32) {
						//4バイト文字を出力しない
						buf.append("〓");
						i+=3; //IVSの次へ
						LogAppender.info(lineNum, "4バイト文字とIVSを除外", "-"+ch[i]+ch[i+1]+"("+Integer.toHexString(code)+"+"+ivsCode+")");
						continue;
					}*/
					if (printIvsSSP) {
						if (this.vertical) buf.append(chukiMap.get("正立")[0]);
						buf.append(ch[i]);
						buf.append(ch[i+1]);
						buf.append(ch[i+2]);
						buf.append(ch[i+3]);
						if (this.vertical) buf.append(chukiMap.get("正立終わり")[0]);
						LogAppender.info(lineNum, "拡張漢字＋IVSを出力します",
								""+ch[i]+ch[i+1]+ch[i+2]+ch[i+3]+"(u+"+Integer.toHexString(code)+"+"+ivsCode+")");
					} else {
						buf.append(ch[i]);
						buf.append(ch[i+1]);
						LogAppender.info(lineNum, "拡張漢字出力(IVS除外)",
								""+ch[i]+ch[i+1]+"(u+"+Integer.toHexString(code)+") -"+ivsCode);
					}
					i+=3; //IVSの次へ
					continue;
				}
				//4バイト文字＋IVS(U+FE00～)
				if (i<end-2 && ch[i+2] >= 0xFE00 && ch[i+2] <= 0xFE0F) {
					if (ivs32FontMap != null) {
						String className = "u"+Integer.toHexString(code)+"-u"+Integer.toHexString(ch[i+2]);
						gaijiFileName = ivs32FontMap.get(className);
						if (gaijiFileName != null) {
							//フォントファイルを出力対象に追加して外字タグ出力
							if (this.printGlyphFontTag(buf, gaijiFileName, className, '〓')) {
								LogAppender.info(lineNum, "外字フォント利用(IVS含む)", ""+ch[i]+ch[i+1]+ch[i+2]+"("+gaijiFileName+")");
								i+=2; //IVSの次へ
								continue;
							}
						}
					}
					//端末で表示できない可能性が高い水準なら記号に置き換える (docs/gaiji-fallback-plan.md 機能1)
					//1文字フォントの探索より後、IVS出力より前に置くこと 置き換えるときはIVSも一緒に落とす
					if (this.isDirectCharFallback(code)) {
						buf.append('〓');
						this.gaijiFallbackCount++;
						LogAppender.info(lineNum, "拡張漢字を〓に置換(IVS除外)",
								""+ch[i]+ch[i+1]+"(u+"+Integer.toHexString(code)+"+"+Integer.toHexString(ch[i+2])+")");
						i+=2; //IVSの次へ
						dropDakutenMark(ch, i); //付いている濁点も落とす 残すと 〓゛ になる
						continue;
					}
					//4バイト文字とIVSを出力
					/*if (!gaiji32) {
						//4バイト文字を出力しない
						buf.append("〓");
						i+=2; //IVSの次へ
						LogAppender.info(lineNum, "4バイト文字とIVSを除外", "-"+ch[i]+ch[i+1]+"("+Integer.toHexString(code)+"+"+(Integer.toHexString(ch[i+2]))+")");
						continue;
					}*/
					if (printIvsBMP) {
						if (this.vertical) buf.append(chukiMap.get("正立")[0]);
						buf.append(ch[i]);
						buf.append(ch[i+1]);
						buf.append(ch[i+2]);
						if (this.vertical) buf.append(chukiMap.get("正立終わり")[0]);
						LogAppender.info(lineNum, "拡張漢字＋IVSを出力します",
								""+ch[i]+ch[i+1]+ch[i+2]+"(u+"+Integer.toHexString(code)+"+"+(Integer.toHexString(ch[i+2]))+")");
					} else {
						buf.append(ch[i]);
						buf.append(ch[i+1]);
						LogAppender.info(lineNum, "拡張漢字出力(IVS除外)",
								""+ch[i]+ch[i+1]+"(u+"+Integer.toHexString(code)+") -"+(Integer.toHexString(ch[i+2]))+")");
					}
					i+=2; //IVSの次へ
					continue;
				}
				//IVSなし１文字フォントあり
				if (utf32FontMap != null) {
					gaijiFileName = utf32FontMap.get(code);
					if (gaijiFileName != null) {
						if (this.printGlyphFontTag(buf, gaijiFileName, "u"+Integer.toHexString(code), '〓')) {
							LogAppender.info(lineNum, "外字フォント利用", ""+ch[i]+ch[i+1]+"("+gaijiFileName+")");
							i++; //次の文字へ
							continue;
						}
					}
				}
				//端末で表示できない可能性が高い水準なら記号に置き換える (docs/gaiji-fallback-plan.md 機能1)
				//1文字フォントの探索より後に置くこと フォントがあれば正しく表示できるので抑止しない
				//注記を経由していないので何の字かの情報が無く 〓 のみになる
				if (this.isRawCharFallback(code)) {
					buf.append('〓');
					this.gaijiFallbackCount++;
					LogAppender.info(lineNum, "拡張漢字を〓に置換", ""+ch[i]+ch[i+1]+"(u+"+Integer.toHexString(code)+")");
					i++; //次の文字へ
					//4バイト文字に付いた濁点も一緒に落とす 残すと 〓゛ になる
					dropDakutenMark(ch, i);
					continue;
				}
				//通常の4バイト文字
				/*if (!gaiji32) {
					//4バイト文字を出力しない
					buf.append("〓");
				} else {*/
					buf.append(ch[i]);
					buf.append(ch[i+1]);
					LogAppender.info(lineNum, "拡張漢字出力", ""+ch[i]+ch[i+1]+"(u+"+Integer.toHexString(code)+")");
				/*}*/
				i++; //次の文字へ
				continue;
				
			}
			
			//2バイト文字 U+FFFF以下
			//TODO 非対応文字チェック
			
			//2バイト文字＋IVS(U+E0100～)
			if (i<end-2 && ch[i+1] == 0xDB40) {
				String ivsCode = Integer.toHexString(Character.toCodePoint(ch[i+1], ch[i+2]));
				if (ivs16FontMap != null) {
					String className = "u"+Integer.toHexString((int)ch[i])+"-u"+ivsCode;
					gaijiFileName = ivs16FontMap.get(className);
					if (gaijiFileName != null) {
						if (this.printGlyphFontTag(buf, gaijiFileName, className, '〓')) {
							LogAppender.info(lineNum, "外字フォント利用(IVS含む)", ""+ch[i]+ch[i+1]+ch[i+2]+"("+gaijiFileName+")");
							i+=2; //IVSの次へ
							continue;
						}
					}
				}
				if (utf16FontMap != null && utf16FontMap.containsKey((int)ch[i])) {
					gaijiFileName = utf16FontMap.get((int)ch[i]);
					if (gaijiFileName != null) {
						if (this.printGlyphFontTag(buf, gaijiFileName, "u"+Integer.toHexString((int)ch[i]), '〓')) {
							LogAppender.warn(lineNum, "外字フォント利用(IVS除外)", ""+ch[i]+"("+gaijiFileName+") -"+ivsCode);
							i+=2; //IVSの次へ
							continue;
						}
					}
				}
				//端末で表示できない可能性が高い水準なら記号に置き換える (docs/gaiji-fallback-plan.md 機能1)
				//1文字フォントの探索より後、IVS出力より前に置くこと 置き換えるときはIVSも一緒に落とす
				if (this.isDirectCharFallback(ch[i])) {
					buf.append('〓');
					this.gaijiFallbackCount++;
					LogAppender.info(lineNum, "文字を〓に置換(IVS除外)",
							""+ch[i]+"(u+"+Integer.toHexString(ch[i])+"+"+ivsCode+")");
					i+=2; //IVSの次へ
					dropDakutenMark(ch, i); //付いている濁点も落とす 残すと 〓゛ になる
					continue;
				}
				//2バイト文字とIVSを出力
				if (printIvsSSP) {
					if (this.vertical) buf.append(chukiMap.get("正立")[0]);
					buf.append(ch[i]);
					buf.append(ch[i+1]);
					buf.append(ch[i+2]);
					if (this.vertical) buf.append(chukiMap.get("正立終わり")[0]);
					LogAppender.info(lineNum, "IVSを出力します",
							""+ch[i]+ch[i+1]+ch[i+2]+"(u+"+Integer.toHexString(ch[i])+"+"+ivsCode+")");
				} else {
					buf.append(ch[i]);
					LogAppender.info(lineNum, "IVS除外",
							ch[i]+"(u+"+Integer.toHexString(ch[i])+") -"+ivsCode);
				}
				i+=2; //IVSの次へ
				continue;
			}
			//2バイト文字＋IVS(U+FE00～)
			if (i<end-1 && ch[i+1] >= 0xFE00 && ch[i+1] <= 0xFE0F) {
				if (ivs32FontMap != null) {
					String className = "u"+Integer.toHexString(ch[i])+"-u"+Integer.toHexString(ch[i+1]);
					gaijiFileName = ivs32FontMap.get(className);
					if (gaijiFileName != null) {
						if (this.printGlyphFontTag(buf, gaijiFileName, className, '〓')) {
							LogAppender.info(lineNum, "外字フォント利用(IVS含む)", ""+ch[i]+"("+gaijiFileName+")");
							i++; //IVSの次へ
							continue;
						}
					}
				}
				//IVS無しの1文字フォント
				if (utf16FontMap != null && utf16FontMap.containsKey((int)ch[i])) {
					gaijiFileName = utf16FontMap.get((int)ch[i]);
					if (gaijiFileName != null) {
						if (this.printGlyphFontTag(buf, gaijiFileName, "u"+Integer.toHexString((int)ch[i]), '〓')) {
							LogAppender.info(lineNum, "外字フォント利用(IVS除外)", ""+ch[i]+"("+gaijiFileName+") -"+Integer.toHexString(ch[i+1]));
							i++; //IVSの次へ
							continue;
						}
					}
				}
				
				//端末で表示できない可能性が高い水準なら記号に置き換える (docs/gaiji-fallback-plan.md 機能1)
				//1文字フォントの探索より後、IVS出力より前に置くこと 置き換えるときはIVSも一緒に落とす
				if (this.isDirectCharFallback(ch[i])) {
					buf.append('〓');
					this.gaijiFallbackCount++;
					LogAppender.info(lineNum, "文字を〓に置換(IVS除外)",
							""+ch[i]+"(u+"+Integer.toHexString(ch[i])+"+"+Integer.toHexString(ch[i+1])+")");
					i++; //IVSの次へ
					dropDakutenMark(ch, i); //付いている濁点も落とす 残すと 〓゛ になる
					continue;
				}
				//2バイト文字とIVSを出力
				if (printIvsBMP) {
					buf.append(ch[i]);
					buf.append(ch[i+1]);
					LogAppender.info(lineNum, "IVSを出力します", ""+ch[i]+ch[i+1]+"(u+"+Integer.toHexString(ch[i])+"+"+Integer.toHexString(ch[i+1])+")");
				} else {
					buf.append(ch[i]);
					LogAppender.info(lineNum, "IVS除外",  ch[i]+"(u+"+Integer.toHexString(ch[i])+") -"+Integer.toHexString(ch[i+1]));
				}
				i++; //IVSの次へ
				continue;
			}
			
			//IVS無しの1文字フォント
			if (utf16FontMap != null && utf16FontMap.containsKey((int)ch[i])) {
				//通常文字の外字指定 ほぼすべての文字が対象になるので先にcontainsKeyで判定
				gaijiFileName = utf16FontMap.get((int)ch[i]);
				if (gaijiFileName != null) {
					if (this.printGlyphFontTag(buf, gaijiFileName, "u"+Integer.toHexString((int)ch[i]), '〓')) {
						LogAppender.info(lineNum, "外字フォント利用", ""+ch[i]+"("+gaijiFileName+")");
						//次の文字へ
						continue;
					}
				}
			}
			
			//仮名＋濁点/半濁点は 2 文字で 1 字なので対で判断する
			//基底字だけ 〓 にすると濁点が孤立して 〓゛ になる (docs/gaiji-fallback-plan.md 残作業)
			boolean dakutenPair = this.gaijiFallbackLevel > 0 && i+1 < ch.length
					&& isDakutenMark(ch[i+1]) && isDakutenBase(ch[i]);
			if (dakutenPair && this.isDakutenPairFallback(ch[i], ch[i+1])) {
				buf.append('〓');
				this.gaijiFallbackCount++;
				LogAppender.info(lineNum, "濁点付き文字を〓に置換", ""+ch[i]+ch[i+1]);
				dropDakutenMark(ch, i); //濁点も一緒に落とす
				continue;
			}
			//端末で表示できない可能性が高い水準なら記号に置き換える (docs/gaiji-fallback-plan.md 機能1)
			//1文字フォントの探索より後に置くこと フォントがあれば正しく表示できるので抑止しない
			//対で出せる濁点付きの基底字はここで落とさず下の濁点分岐に任せる
			if (!dakutenPair && this.isRawCharFallback(ch[i])) {
				buf.append('〓');
				this.gaijiFallbackCount++;
				LogAppender.info(lineNum, "文字を〓に置換", ""+ch[i]+"(u+"+Integer.toHexString(ch[i])+")");
				//仮名でない基底字(漢字など)に付いた濁点も一緒に落とす 残すと 〓゛ になる
				dropDakutenMark(ch, i);
				continue;
			}

			//1文字フォントもIVSもない場合
			//自動縦中横処理
			if (this.vertical && !(inYoko || noTcy)) {
				switch (ch[i]) {
				case '0': case '1': case '2': case '3': case '4': case '5': case '6': case '7': case '8': case '9':
					//数字2文字を縦横中で出力
					if (this.autoYoko) {
						if (this.autoYokoNum3 && i+2<ch.length && CharUtils.isNum(ch[i+1]) && CharUtils.isNum(ch[i+2])) {
							//数字3文字
							//前後が半角かチェック
							if (!this.checkTcyPrev(ch, i-1)) break;
							if (!this.checkTcyNext(ch, i+3)) break;
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(ch[i+1]);
							buf.append(ch[i+2]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							i+=2;
							continue;
						} else if (i+1<ch.length && CharUtils.isNum(ch[i+1])) {
							//数字2文字
							//前後が半角かチェック
							if (!this.checkTcyPrev(ch, i-1)) break;
							if (!this.checkTcyNext(ch, i+2)) break;
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(ch[i+1]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							i++;
							continue;
						} else if (this.autoYokoNum1 && (i==0 || !CharUtils.isNum(ch[i-1])) && (i+1==ch.length || !CharUtils.isNum(ch[i+1]))) {
							//数字1文字
							//前後が半角かチェック
							if (!this.checkTcyPrev(ch, i-1)) break;
							if (!this.checkTcyNext(ch, i+1)) break;
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							continue;
						}
						//begin～end外もチェックする
						//1月1日のような場合
						if (i+3<ch.length && ch[i+1]=='月' && '0'<=ch[i+2] && ch[i+2]<='9' && (
							ch[i+3]=='日' || (i+4<ch.length && '0'<=ch[i+3] && ch[i+3]<='9' && ch[i+4]=='日'))) {
							//1月2日 1月10日 の1を縦中横
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							continue;
						}
						if (i>1 && i+1<ch.length && (ch[i-1]=='年' && ch[i+1]=='月' || ch[i-1]=='月' && ch[i+1]=='日' || ch[i-1]=='第' && (ch[i+1]=='刷' || ch[i+1]=='版' || ch[i+1]=='巻'))) {
							//年3月 + 月4日 + 第5刷 + 第6版 + 第7巻 の数字１文字縦中横
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							continue;
						}
						if (i>2 && (ch[i-2]=='明'&&ch[i-1]=='治' || ch[i-2]=='大'&&ch[i-1]=='正' || ch[i-2]=='昭'&&ch[i-1]=='和' || ch[i-2]=='平'&&ch[i-1]=='成')) {
							//月5日 の5を縦中横
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							continue;
						}
					}
					break;
				case '!': case '?':
					if (autoYoko) {
						if (autoYokoEQ3 && i+2<ch.length && (ch[i+1]=='!' || ch[i+1]=='?') && (ch[i+2]=='!' || ch[i+2]=='?')) {
							//!? 3文字を縦中横で出力
							//前後が半角かチェック
							if (!this.checkTcyPrev(ch, i-1)) break;
							if (!this.checkTcyNext(ch, i+3)) break;
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(ch[i+1]);
							buf.append(ch[i+2]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							i+=2;
							continue;
						} else if (i+1<ch.length && (ch[i+1]=='!' || ch[i+1]=='?')) {
							//!? 2文字を縦横中で出力
							//前後が半角かチェック
							if (!this.checkTcyPrev(ch, i-1)) break;
							if (!this.checkTcyNext(ch, i+2)) break;
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(ch[i+1]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							i++;
							continue;
						} else if (autoYokoEQ1 && (i==0 || !CharUtils.isNum(ch[i-1])) && (i+1==ch.length || !CharUtils.isNum(ch[i+1]))) {
							//!? 1文字
							//前後が半角かチェック
							if (!this.checkTcyPrev(ch, i-1)) break;
							if (!this.checkTcyNext(ch, i+1)) break;
							buf.append(chukiMap.get("縦中横")[0]);
							buf.append(ch[i]);
							buf.append(chukiMap.get("縦中横終わり")[0]);
							continue;
						}
					}
					break;
				}
			}
			
			if (this.vertical) {
				//ひらがな/カタカナ＋濁点/半濁点 結合文字も対応
				if (i+1<ch.length && isDakutenMark(ch[i+1])) {
					if (isDakutenBase(ch[i])) {
						//目次経路 (Epub3Writer からの convertTcyText) は convertEscapedText の
						//U+3099/U+309A → U+309B/U+309C 正規化を通らないので、ここで濁点側を見て揃える
						boolean dakuten = isDakuten(ch[i+1]);
						//通常の濁点文字ならその文字で出力
						char composed = composedDakuten(ch[i], ch[i+1]);
						if (composed != 0) {
							buf.append(composed);
							i++;
							continue;
						}
						if (this.dakutenType == 1 && !(inYoko || noTcy)) {
							//濁点をspanで重ねて表示 ルビ内無効
							buf.append("<span class=\"dakuten\">");
							buf.append(ch[i]);
							buf.append("<span>");
							buf.append(dakuten ? '゛' : '゜');
							buf.append("</span></span>");
							i++;
							continue;
						} else if (this.dakutenType == 2) {
							//1文字フォントで出力
							String className = "u"+Integer.toHexString(ch[i]);
							className += dakuten ? "-u3099" : "-u309a";
							//if (this.printGlyphFontTag(buf, "dakuten/"+className+".ttf", className, '〓')) {
							if (this.printGlyphFontTag(buf, "dakuten/"+className+".ttf", className, ch[i])) {
								LogAppender.info(lineNum, "濁点フォント利用", ""+ch[i]+ch[i+1]);
								i++;
								continue;
							}
						}
					}
				}
				
				//英字縦中横
				//if (autoAlpha2 ) {
				//	
				//}
			}
			//自動縦中横で出力していたらcontinueしていてここは実行されない
			convertReplacedChar(buf, ch, i, noTcy);
		}
	}
	
	/** 自動縦中横の前の半角チェック タグは無視
	 * @param i 縦中横文字の前の文字の位置 */
	boolean checkTcyPrev(char[] ch, int i)
	{
		while (i >= 0) {
			if (ch[i] == '>') {
				do {
					i--;
				} while (i >= 0 && ch[i] != '<');
				i--;
				continue;
			}
			if (ch[i] == ' ') {
				i--; //半角スペースは無視
				continue;
			}
			if (CharUtils.isHalf(ch[i])) return false;
			return true;
		}
		return true;
	}
	/** 自動縦中横の後ろ半角チェック タグは無視
	 * @param i 縦中横文字の次の文字の位置 */
	boolean checkTcyNext(char[] ch, int i)
	{
		while (i < ch.length) {
			if (ch[i] == '<') {
				do {
					i++;
				} while (i < ch.length && ch[i] != '>');
				i++;
				continue;
			}
			if (ch[i] == ' ') {
				i++; //半角スペースは無視
				continue;
			}
			if (CharUtils.isHalf(ch[i])) return false;
			return true;
		}
		return true;
	}
	
	/** 出力バッファに文字出力 
	 * < と > と & は &lt; &gt; &amp; に置換 */
	private void convertReplacedChar(StringBuilder buf, char[] ch, int idx, boolean noTcy) throws IOException
	{
		//NULL文字なら何も出力しない
		if (ch[idx] == '\0') return;
		//外字の［］の代わりの文字は、文字を見て決める処理（外字の水準・置換表・2文字置換の前の文字）より前に［］へ戻す
		CharUtils.restoreGaijiBracket(ch, idx);

		//端末で表示できない可能性が高い水準なら記号に置き換える (docs/gaiji-fallback-plan.md 機能1)
		//convertTcyText を通らずここに直接来る経路(同じ長さのルビを1文字ずつ振る場合など)の受け皿。
		//4バイト文字はここでは対を判定できないので convertTcyText 側に任せる。
		//異体字セレクタ自体は字ではないので置き換えない。
		//この経路には合成も濁点フォントも無く基底字がそのまま出るので、
		//濁点の対でも判断材料は基底字だけ (isDakutenPairFallback は convertTcyText 用なので使わない)。
		if (this.gaijiFallbackLevel > 0 && !Character.isSurrogate(ch[idx])
				&& !JisLevelUtil.isVariationSelector(ch[idx])) {
			if (this.isDirectCharFallback(ch[idx])) {
				buf.append('〓');
				this.gaijiFallbackCount++;
				LogAppender.info(lineNum, "文字を〓に置換", ""+ch[idx]+"(u+"+Integer.toHexString(ch[idx])+")");
				//基底字に付いている濁点/半濁点も一緒に落とす
				//基底字だけ 〓 にすると濁点が孤立して 〓゛ になる (docs/gaiji-fallback-plan.md 残作業)
				dropDakutenMark(ch, idx);
				return;
			}
		}

		//String str = latinConverter.toLatinGlyphString(ch);
		//if (str != null) out.write(str);
		//else out.write(ch);
		int length = buf.length();
		
		//内部エスケープの印は出力しない。次の文字はエスケープ済みの文字として出す
		if (ch[idx] == CharUtils.ESCAPE) return;
		boolean escaped = idx > 0 && CharUtils.isEscapableChar(ch[idx]) && ch[idx-1] == CharUtils.ESCAPE;
		
		if (replaceMap != null) {
			String replaced = replaceMap.get(ch[idx]);
			//置換して終了
			if (replaced != null) {
				buf.append(replaced);
				return;
			}
		}
		//エスケープ文字なら2文字前を見る
		if (idx > 1 || (idx == 1 && !escaped)) {
			if (replace2Map != null) {
				String replaced = replace2Map.get(""+ch[idx-(escaped?2:1)]+ch[idx]);
				//置換して終了
				if (replaced != null) {
					//エスケープ済みの文字のときは前の文字を消さない（前は※を消すだけで、前の文字は残していた。同じ出力にする）
					if (!escaped) buf.setLength(length-1);//1文字削除
					buf.append(replaced);
					return;
				}
			}
		}
		//エスケープ文字を出力
		if (escaped) {
			buf.append(ch[idx]);
			ch[idx] = '　'; //次の文字の2文字置換（replace2Map）にエスケープ済みの文字を使わせない（前と同じ）
			return;
		}
		
		//文字の間の全角スペースを禁則調整
		if (!(inYoko || noTcy)) {
			switch (this.spaceHyphenation) {
			case 1:
				if (idx > 20 && ch[idx]=='　' && buf.length()>0 && buf.charAt(buf.length()-1)!='　' && (idx-1==ch.length || idx+1<ch.length && ch[idx+1]!='　')) {
					buf.append("<span class=\"fullsp\"> </span>");
					return;
				}
				break;
			case 2:
				if (idx > 20 && ch[idx]=='　' && buf.length()>0 && buf.charAt(buf.length()-1)!='　' && (idx-1==ch.length || idx+1<ch.length && ch[idx+1]!='　')) {
					buf.append((char)(0x2000)).append((char)(0x2000));
					return;
				}
				/*if (idx+1<ch.length && ch[idx]!='　' && +ch[idx+1]=='　') {
					buf.append("<span class=\"withsp\">");
					buf.append(ch[idx]);
					buf.append("</span>");
					ch[idx+1]='\0';//出力しないNULL文字に変更
					return;
				}*/
				break;
			}
		}
		
		//横組み内は処理しない
		if (this.vertical && !inYoko) {
			switch (ch[idx]) {
			case '≪': buf.append("《"); break;
			case '≫': buf.append("》"); break;
			case '“': buf.append("〝"); break;
			case '”': buf.append("〟"); break;
			//case '〝': ch[i] = '“'; break;
			//case '〟': ch[i] = '”'; break;
			case '―': buf.append("─"); break; //コード違いのダッシュ
			//ローマ数字等 Readerは修正されたけど一応残す
			//正立しない文字: ¶⇔⇒≡√∇∂∃∠⊥⌒∽∝∫∬∮∑∟⊿≠≦≧∈∋⊆⊇⊂⊃∧∨↑↓→←∀
			//正立フラグで調整
			case '÷': case '±': case '∞': case '∴': case '∵':
			//正立する文字 Reader最新ファームでは修正された
			case 'Ⅰ': case 'Ⅱ': case 'Ⅲ': case 'Ⅳ': case 'Ⅴ': case 'Ⅵ': case 'Ⅶ': case 'Ⅷ': case 'Ⅸ': case 'Ⅹ': case 'Ⅺ': case 'Ⅻ':
			case 'ⅰ': case 'ⅱ': case 'ⅲ': case 'ⅳ': case 'ⅴ': case 'ⅵ': case 'ⅶ': case 'ⅷ': case 'ⅸ': case 'ⅹ': case 'ⅺ': case 'ⅻ':
			case '⓪': case '①': case '②': case '③': case '④': case '⑤': case '⑥': case '⑦': case '⑧': case '⑨': case '⑩':
			case '⑪': case '⑫': case '⑬': case '⑭': case '⑮': case '⑯': case '⑰': case '⑱': case '⑲': case '⑳':
			case '㉑': case '㉒': case '㉓': case '㉔': case '㉕': case '㉖': case '㉗': case '㉘': case '㉙': case '㉚':
			case '㉛': case '㉜': case '㉝': case '㉞': case '㉟': case '㊱': case '㊲': case '㊳': case '㊴': case '㊵':
			case '㊶': case '㊷': case '㊸': case '㊹': case '㊺': case '㊻': case '㊼': case '㊽': case '㊾': case '㊿':
			case '△': case '▽': case '▲': case '▼': case '☆': case '★':
			case '♂': case '♀': case '♪': case '♭': case '§': case '†': case '‡': 
			case '‼': case '⁇': case '⁉': case '⁈':
			case '©': case '®': case '⁑': case '⁂':
			case '◐': case '◑': case '◒': case '◓': case '▷': case '▶': case '◁': case '◀':
			case '♤': case '♠': case '♢': case '♦': case '♡': case '♥': case '♧': case '♣': case '❤':
			case '☖': case '☗': case '☎': case '☁': case '☂': case '☃': case '♨': case '▱': case '⊿': case '✿':
			case '☹': case '☺': case '☻':
			case '✓': case '✔': case '␣': case '⏎': case '♩': case '♮': case '♫': case '♬': case 'ℓ': case '№': case '℡':
			case 'ℵ': case 'ℏ': case '℧':
				//縦中横の中でなければタグで括る
				if (!noTcy) {
					buf.append(chukiMap.get("正立")[0]);
					buf.append(ch[idx]);
					buf.append(chukiMap.get("正立終わり")[0]);
				} else {
					buf.append(ch[idx]);
				}
				break;
			default: buf.append(ch[idx]);
			}
		} else {
			switch (ch[idx]) {
			case '≪': buf.append("《"); break;
			case '≫': buf.append("》"); break;
			case '―': buf.append("─"); break;
			default: buf.append(ch[idx]);
			}
		}
	}
	
	////////////////////////////////////////////////////////////////
	// 画像単一ページチェック
	/** 前後に改ページを入れて画像を出力 
	 * @throws IOException */
	private void printImagePage(BufferedWriter out, StringBuilder buf, int lineNum, String srcFileName, String dstFileName, int imagePageType) throws IOException
	{
		//画像の前に改ページがある場合
		boolean hasPageBreakTriger = this.pageBreakTrigger != null && !this.pageBreakTrigger.noChapter;
		
		//画像単ページとしてセクション出力
		switch (imagePageType) {
		case PageBreakType.IMAGE_PAGE_W:
			this.setPageBreakTrigger(pageBreakImageW);
			pageBreakImageW.srcFileName = srcFileName;
			pageBreakImageW.dstFileName = dstFileName;
			break;
		case PageBreakType.IMAGE_PAGE_H:
			this.setPageBreakTrigger(pageBreakImageH);
			pageBreakImageH.srcFileName = srcFileName;
			pageBreakImageH.dstFileName = dstFileName;
			break;
		case PageBreakType.IMAGE_PAGE_NOFIT:
			this.setPageBreakTrigger(pageBreakImageNoFit);
			pageBreakImageNoFit.srcFileName = srcFileName;
			pageBreakImageNoFit.dstFileName = dstFileName;
			break;
		default:
			this.setPageBreakTrigger(pageBreakImageAuto);
			pageBreakImageAuto.srcFileName = srcFileName;
			pageBreakImageAuto.dstFileName = dstFileName;
		}
		printLineBuffer(out, buf, lineNum, true);
		
		if (hasPageBreakTriger) this.setPageBreakTrigger(pageBreakNormal);
		else this.setPageBreakTrigger(pageBreakNoChapter);
	}
	
	////////////////////////////////////////////////////////////////
	// 出力処理
	/** 本文があれば改ページするフラグ */
	PageBreakType pageBreakTrigger = null;
	/** 左右中央の前の空行を除外するフラグ */
	boolean skipMiddleEmpty;
	/** 改ページ前の空行 */
	int printEmptyLines = 0;
	
	/** 直前で見出しが出力された行番号 複数出力防止用 */
	int lastChapterLine = -1;
	
	/** 改ページ用のトリガを設定
	 * 設定済みだが連続行で書かれていたり空行除外で改行されていない場合は上書きされて無視される
	 * @param trigger 改ページトリガ nullなら改ページ設定キャンセル
	 * @param 改ページの後ろに文字がある場合に改行を出すならfalse */
	void setPageBreakTrigger(PageBreakType trigger)
	{
		//改ページ前の空行は無視
		this.printEmptyLines = 0;
		this.pageBreakTrigger = trigger;
		if (this.pageBreakTrigger != null && this.pageBreakTrigger.pageType != PageBreakType.PAGE_NORMAL) this.skipMiddleEmpty = true;
	}
	
	/** 開いたままのタグを、後から開いた順に閉じる */
	private void closeOpenTags(BufferedWriter out) throws IOException
	{
		for (int i=this.openTags.size()-1; i>=0; i--) {
			Matcher m = TAG_NAME.matcher(this.openTags.get(i));
			if (m.find()) out.write("</"+m.group(1)+">");
		}
		out.write("\n");
		this.openTags.clear();
	}
	static final Pattern TAG_NAME = Pattern.compile("^<([A-Za-z][A-Za-z0-9]*)");
	
	/** 行の中のタグを順に見て、開いたタグを openTags に積み、閉じたら最後の開きを外す（printLineBuffer と同じく &lt;… /&gt; は数えない） */
	public static void trackOpenTags(String line, List<String> openTags)
	{
		int i = 0, length = line.length();
		while ((i = line.indexOf('<', i)) >= 0) {
			int end = line.indexOf('>', i);
			if (end < 0) break;
			if (i+1 < length && line.charAt(i+1) == '/') {
				if (!openTags.isEmpty()) openTags.remove(openTags.size()-1);
			} else if (line.charAt(end-1) != '/') {
				openTags.add(line.substring(i, end+1));
			}
			i = end+1;
		}
	}
	
	/** 行の文字列を出力
	 * 改ページフラグがあれば改ページ処理を行う
	 * @param out 出力先
	 * @param buf 出力する行
	 * @param noBr pタグで括れない次以降の行で閉じるブロック注記がある場合
	 * @param chapterLevel Chapterレベル 指定無し=0, 大見出し=1, 中見出し=2, 見出し=2, 小見出し=3 (パターン抽出時は設定に合わせるか目次リストで選択したレベル)
	 * @throws IOException */
	private void printLineBuffer(BufferedWriter out, StringBuilder buf, int lineNum, boolean noBr) throws IOException
	{
		String line = buf.toString();
		//内部エスケープの印は convertRubyText で消えているはず。残っていれば変換を通っていない道があるので、
		//XHTML を壊さないよう外し、開発用のログに残す（XML 1.0 は制御文字を許さない）
		//外字の［］の代わりの文字も同じ（文字の出力で［］に戻っているはず）。removeEscape は何も無ければ同じ文字列を返す
		String cleaned = CharUtils.removeEscape(line);
		if (cleaned != line) {
			logger.warn("変換されていない本文が出力に来ました（{} 行目）。内部の文字を外します", lineNum+1);
			line = cleaned;
		}
		//印を外したときは line が短くなるので、長さは line から取る（buf から取ると走査が line の外へ出る）
		int length = line.length();
		//すべて空白は空行にする
		if (CharUtils.isSpace(line)) { line = ""; length = 0; }
		
		int idIdx = 1;
		String chapterId = null;
		
		ChapterLineInfo chapterLineInfo = null;
		//空白除去の時はスペースのみの行は空行扱い
		if (this.removeEmptyLine > 0 && length > 0 && CharUtils.isSpace(line)) {
			line = "";
			length = 0;
		}
		if (length == 0) {
			//空行なら行数をカウント 左右中央の時の本文前の空行は無視
			if (!this.skipMiddleEmpty && !noBr) {
				this.printEmptyLines++;
			}
			//バッファクリア
			buf.setLength(0);
			return;
		}
		
		//バッファ内の文字列出力
		//見出し階層レベル
		chapterLineInfo = this.bookInfo.getChapterLineInfo(lineNum);
		
		//タグの階層をチェック (強制改ページ判別用に先にやっておく)
		int tagStart = 0;
		int tagEnd = 0;
		boolean inTag = false;
		for (int i=0; i<length; i++) {
			if (inTag) {
				if (line.charAt(i) == '/' && line.charAt(i+1) == '>') tagEnd++;
				if (line.charAt(i) == '>') inTag = false;
			} else {
				if (line.charAt(i) == '<') {
					if (i<length-1 && line.charAt(i+1) == '/') tagEnd++;
					else tagStart++;
					inTag = true;
				}
			}
		}
		
		if (out != null) {
			
		//強制改ページ処理
		//改ページトリガが設定されていない＆タグの外
		if (this.forcePageBreak && this.pageBreakTrigger == null && this.tagLevel == 0) {
			//行単位で強制改ページ
			if (this.pageByteSize > this.forcePageBreakSize) {
				this.setPageBreakTrigger(pageBreakNoChapter);
			} else {
				if (forcePageBreakEmptyLine > 0 && this.printEmptyLines >= forcePageBreakEmptyLine && this.pageByteSize > this.forcePageBreakEmptySize) {
					//空行での分割
					this.setPageBreakTrigger(pageBreakNoChapter);
				} else if (forcePageBreakChapterLevel > 0 && this.pageByteSize > this.forcePageBreakChapterSize) {
					//章での分割 次の行が見出しで次の行がタグの中になる場合１行前で改ページ
					if (chapterLineInfo != null) this.setPageBreakTrigger(pageBreakNoChapter);
					else if (tagStart-tagEnd > 0 && this.bookInfo.getChapterLevel(lineNum+1) > 0) this.setPageBreakTrigger(pageBreakNoChapter);
				}
			}
		}
		
		//改ページフラグが設定されていて、空行で無い場合
		if (this.pageBreakTrigger != null) {
			//空ページでの改ページ
			//if (sectionCharLength == 0) {
			//	out.write(chukiMap.get("改行")[0]);
			//}
			
			//閉じていないタグを閉じてから改ページする（閉じないとページの XHTML が壊れる。internal #37）
			//表題の後に書き直すタグ（reopenTags）は、まだ書いていないので閉じない
			boolean reopen = this.reopenTags != null;
			if (!reopen && !this.openTags.isEmpty()) {
				LogAppender.error(lineNum, "タグが閉じていません");
				closeOpenTags(out);
			}
			//改ページ処理
			if (this.pageBreakTrigger.pageType != PageBreakType.PAGE_NORMAL) {
				//左右中央
				this.writer.nextSection(out, lineNum, this.pageBreakTrigger.pageType, PageBreakType.IMAGE_PAGE_NONE, null);
			} else {
				//その他
				this.writer.nextSection(out, lineNum, PageBreakType.PAGE_NORMAL, this.pageBreakTrigger.imagePageType, this.pageBreakTrigger.srcFileName);
			}
			
			//ページ情報初期化
			this.pageByteSize = 0;
			this.sectionCharLength = 0;
			//改ページで開いたブロックは終わる。表題の後に書き直すタグは改ページの後も開いたまま
			if (!reopen) this.tagLevel = 0;
			this.lineIdNum = 0;
			
			this.pageBreakTrigger = null;
		}
		
		//表題の間に開いたタグを、本文の頭（改ページの後）に書き直す
		if (this.reopenTags != null) {
			out.write(String.join("", this.reopenTags));
			out.write("\n");
			this.reopenTags = null;
		}
		
		this.skipMiddleEmpty = false;
		//空行は行数がカウントされているので文字出力前に出力
		if (this.printEmptyLines > 0) {
			String br = chukiMap.get("改行")[0];
			int lines = Math.min(this.maxEmptyLine, this.printEmptyLines-this.removeEmptyLine);
			//見出し後3行以内開始の空行は1行は残す
			if (lastChapterLine >= lineNum-this.printEmptyLines-2) {
				lines = Math.max(1, lines);
			}
			for (int i=lines-1; i>=0; i--) {
				out.write("<p>");
				out.write(br);
				out.write("</p>\n");
			}
			this.pageByteSize += (br.length()+8)*lines;
			this.printEmptyLines = 0;
		}
		
		this.lineIdNum++;
		if (noBr) {
			//見出し用のID設定
			if (chapterLineInfo != null) {
				chapterId = "kobo."+this.lineIdNum+"."+(idIdx++);
				if (line.startsWith("<")) {
					//タグがあるのでIDを設定
					line = line.replaceFirst("(<[\\d|\\w]+)", "$1 id=\""+chapterId+"\"");
				} else {
					//タグでなければ一文字目をspanに入れる
					out.write("<span id=\""+chapterId+"\">"+line.charAt(0)+"</span>");
					this.pageByteSize += (chapterId.length() + 20);
					line = line.substring(1);
				}
			}
		} else {
			//改行用のp出力 見出しなら強制ID出力 koboの栞用IDに利用可能なkobo.のIDで出力
			if (this.withMarkId || (chapterLineInfo != null && !chapterLineInfo.pageBreakChapter)) {
				chapterId = "kobo."+this.lineIdNum+"."+(idIdx++);
				out.write("<p id=\""+chapterId+"\">");
				this.pageByteSize += (chapterId.length() + 14);
			}
			else {
				out.write("<p>");
				this.pageByteSize += 7;
			}
		}
		out.write(line);
		//ページバイト数加算
		if (this.forcePageBreak) this.pageByteSize += line.getBytes("UTF-8").length;
		
		//改行のpを閉じる
		if (!noBr) {
			out.write("</p>\n");
		}
		
		//見出しのChapterをWriterに追加 同じ行で数回呼ばれるので初回のみ
		if (chapterLineInfo != null && lastChapterLine != lineNum) {
			String name = chapterLineInfo.getChapterName();
			if (name != null && name.length() > 0) {
				//自動抽出で+10されているのは1桁のレベルに戻す
				boolean pageBreakLine = chapterLineInfo.type == ChapterLineInfo.TYPE_PAGEBREAK;
				//「その他パターン」は利用者が決めた見出しなので入れない
				boolean autoLine = chapterLineInfo.type == ChapterLineInfo.TYPE_CHAPTER_NAME || chapterLineInfo.type == ChapterLineInfo.TYPE_CHAPTER_NUM;
				this.writer.addChapter(chapterLineInfo.pageBreakChapter ? null : chapterId, name, chapterLineInfo.level%10, pageBreakLine, autoLine);
				lastChapterLine = lineNum;
			}
		}
		
		this.sectionCharLength += length;
		
		}
		
		//開いたタグを覚える。閉じたら外す
		//表題・著者などの前後に付ける枠（行番号 -1）は前後で対なので数えない（数えると、表題の行の注記の開きの代わりに枠の開きが残る）
		if (tagStart+tagEnd > 0 && lineNum >= 0) trackOpenTags(line, this.openTags);
		
		//タグの階層を変更
		this.tagLevel += tagStart-tagEnd;
		
		//バッファクリア
		buf.setLength(0);
	}
}
