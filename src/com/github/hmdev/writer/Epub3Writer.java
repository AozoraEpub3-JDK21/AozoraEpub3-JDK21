package com.github.hmdev.writer;

import java.awt.image.BufferedImage;
import java.awt.image.ByteLookupTable;
import java.awt.image.LookupOp;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.CRC32;

import javax.swing.JProgressBar;

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.Template;
import org.apache.velocity.app.Velocity;
import org.apache.velocity.app.VelocityEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.github.hmdev.converter.AozoraEpub3Converter;
import com.github.hmdev.converter.PageBreakType;
import com.github.hmdev.image.ImageInfoReader;
import com.github.hmdev.image.ImageUtils;
import com.github.hmdev.info.BookInfo;
import com.github.hmdev.info.BookLedger;
import com.github.hmdev.info.ChapterInfo;
import com.github.hmdev.info.ChapterLineInfo;
import com.github.hmdev.info.GaijiInfo;
import com.github.hmdev.info.FixedPageSize;
import com.github.hmdev.info.ImageInfo;
import com.github.hmdev.info.SectionInfo;
import com.github.hmdev.util.CharUtils;
import com.github.hmdev.util.LogAppender;
import com.github.hmdev.util.NetUtils;
import com.github.junrar.Archive;
import com.github.junrar.rarfile.FileHeader;

/** ePub3用のファイル一式をZipで固めたファイルを生成.
 * 本文は改ページでセクション毎に分割されて xhtml/以下に 0001.xhtml 0002.xhtml の連番ファイル名で格納
 * 画像は images/以下に 0001.jpg 0002.png のようにリネームして格納
 */
public class Epub3Writer
{
	private static final Logger logger = LoggerFactory.getLogger(Epub3Writer.class);

	/** MIMETYPEパス */
	final static String MIMETYPE_PATH = "mimetype";
	
	/** ORBパス */
	final static String OPS_PATH = "OPS/";
	/** 画像格納パス */
	final static String IMAGES_PATH = "images/";
	/** CSS格納パス */
	final static String CSS_PATH = "css/";
	/** xhtml格納パス */
	final static String XHTML_PATH = "xhtml/";
	
	/** フォントファイル格納パス */
	final static String FONTS_PATH = "fonts/";
	/** 外字フォント格納パス */
	final static String GAIJI_PATH = "gaiji/";
	
	/** 縦書きcss */
	final static String VERTICAL_TEXT_CSS = "vertical_text.css";
	/** 縦書きcss Velocityテンプレート */
	final static String VERTICAL_TEXT_CSS_VM = "vertical_text.vm";
	/** 横書きcss */
	final static String HORIZONTAL_TEXT_CSS = "horizontal_text.css";
	/** 横書きcss Velocityテンプレート */
	final static String HORIZONTAL_TEXT_CSS_VM = "horizontal_text.vm";
	
	/** xhtmlヘッダVelocityテンプレート */
	final static String XHTML_HEADER_VM = "xhtml_header.vm";
	/** xhtmlフッタVelocityテンプレート */
	final static String XHTML_FOOTER_VM = "xhtml_footer.vm";
	
	/** タイトルページxhtml */
	final static String TITLE_FILE = "title.xhtml";
	/** タイトル縦中央 Velocityテンプレート */
	final static String TITLE_M_VM = "title_middle.vm";
	/** タイトル横書き Velocityテンプレート */
	final static String TITLE_H_VM = "title_horizontal.vm";
	
	/** navファイル */
	final static String XHTML_NAV_FILE = "nav.xhtml";
	/** navファイル Velocityテンプレート */
	final static String XHTML_NAV_VM = "xhtml_nav.vm";
	
	/** 表紙XHTMLファイル */
	final static String COVER_FILE = "cover.xhtml";
	/** 表紙ページ Velocityテンプレート */
	final static String COVER_VM = "cover.vm";
	
	/** SVG画像ページ Velocityテンプレート */
	final static String SVG_IMAGE_VM = "svg_image.vm";
	
	/** opfファイル */
	final static String PACKAGE_FILE = "package.opf";
	/** opfファイル Velocityテンプレート */
	final static String PACKAGE_VM = "package.vm";
	
	/** tocファイル */
	final static String TOC_FILE = "toc.ncx";
	/** tocファイル Velocityテンプレート */
	final static String TOC_VM = "toc.ncx.vm";
	/** OPF の manifest で toc.ncx を指す item */
	private final static java.util.regex.Pattern OPF_NCX_ITEM = java.util.regex.Pattern.compile("<item\\b[^>]*\\bhref\\s*=\\s*[\"'](?:\\./)?toc\\.ncx[\"']");
	
	/** コピーのみのファイル */
	final static String[] TEMPLATE_FILE_NAMES_VERTICAL = new String[]{
		"META-INF/container.xml",
		//OPS_PATH+CSS_PATH+"vertical_text.css",
		OPS_PATH+CSS_PATH+"vertical_middle.css",
		OPS_PATH+CSS_PATH+"vertical_image.css",
		OPS_PATH+CSS_PATH+"vertical_font.css",
		OPS_PATH+CSS_PATH+"vertical.css"
	};
	final static String[] TEMPLATE_FILE_NAMES_HORIZONTAL = new String[]{
		"META-INF/container.xml",
		//OPS_PATH+CSS_PATH+"horizontal_text.css",
		OPS_PATH+CSS_PATH+"horizontal_middle.css",
		OPS_PATH+CSS_PATH+"horizontal_image.css",
		OPS_PATH+CSS_PATH+"horizontal_font.css",
		OPS_PATH+CSS_PATH+"horizontal.css"
	};
	String[] getTemplateFiles()
	{
		if (this.bookInfo != null && this.bookInfo.vertical) return TEMPLATE_FILE_NAMES_VERTICAL;
		return TEMPLATE_FILE_NAMES_HORIZONTAL;
	}
	
	////////////////////////////////
	//Properties
	/** 画面サイズ 横 */
	int dispW = 600;
	/** 画面サイズ 縦 */
	int dispH = 800;
	
	/** 画像最大幅 0は指定なし */
	int maxImageW = 0;
	/** 画像最大高さ 0は指定なし */
	int maxImageH = 0;
	/** 最大画素数 10000未満は指定なし */
	int maxImagePixels = 0;
	
	/** 画像拡大表示倍率 0なら無効 */
	float imageScale = 1;
	
	/** 画像回り込み設定 0:なし 1:上 2:下 */
	int imageFloatType = 0;
	/** 画像回り込み幅 幅高さが以下なら回り込み */
	int imageFloatW = 0;
	/** 画像回り込み高さ 幅高さが以下なら回り込み */
	int imageFloatH = 0;
	
	/** 縦横指定サイズ以上を単ページ化する時の横 */
	int singlePageSizeW = 400;
	/** 縦横指定サイズ以上を単ページ化する時の縦 */
	int singlePageSizeH = 600;
	/** 縦に関係なく横がこれ以上なら単ページ化 */
	int singlePageWidth = 550;
	
	/** 単ページ表示時のサイズ指定方法 */
	int imageSizeType = SectionInfo.IMAGE_SIZE_TYPE_HEIGHT;
	
	/** 単ページで画像を拡大する */
	boolean fitImage = true;
	
	/** 画像を縦横比に合わせて回転する 右 90 左 -90 */
	int rotateAngle = 0;
	
	/** 余白自動調整 横 除去% */
	int autoMarginLimitH = 0;
	/** 余白自動調整 縦 除去% */
	int autoMarginLimitV = 0;
	/** 余白の白画素判別レベル 黒:0～白:100 */
	int autoMarginWhiteLevel = 100;
	/** 余白除去後に追加する余白 */
	float autoMarginPadding = 0;
	/** ノンブル除去種別 */
	int autoMarginNombre = 0;
	/** ノンブルの大きさ */
	float autoMarginNombreSize = 0.03f;
	
	/** 表紙サイズ 横 */
	int coverW = 600;
	/** 表紙サイズ 縦 */
	int coverH = 800;
	
	/** jpeg圧縮率 */
	float jpegQuality = 0.8f;
	
	/** ガンマフィルタ */
	LookupOp gammaOp;
	
	/** nav.xhtml階層化 */
	boolean navNest = false;
	/** EPUB 2 向けの要素（meta name="cover" と toc.ncx）を出力する */
	boolean legacyOutput = false;
	/** 出力の拡張子。呼び出し側が決める（出力先のファイル名は一時ファイルのことがあるので当てにしない） */
	String outputExt = ".epub";
	/** toc.ncx階層化 */
	boolean ncxNest = false;
	
	/** svgタグのimageでxhtml出力 */
	boolean isSvgImage = false;
	
	/** 拡張子に.mobiが選択されていてkindlegenがある場合 */
	boolean isKindle = false;
	
	/** page余白 単位含む */
	String[] pageMargin = {"0", "0", "0", "0"};
	/** body余白 */
	String[] bodyMargin = {"0", "0", "0", "0"};
	/** 行の高さ em */
	float lineHeight;
	/** 文字サイズ % */
	int fontSize = 100;
	/** 太字注記を太字ゴシックで表示 */
	boolean boldUseGothic = true;
	/** ゴシック体注記を太字ゴシックで表示 */
	boolean gothicUseBold = true;
	
	////////////////////////////////
	/** 出力先ePubのZipストリーム ConverterからのnextSection呼び出しで利用 */
	ZipArchiveOutputStream zos;
	
	/** ファイル名桁揃え用 */
	final static DecimalFormat decimalFormat = new DecimalFormat("0000");
	/** 更新日時フォーマット 2011-06-29T12:00:00Z
	 *  元コードの static SimpleDateFormat と同じくクラスロード時にシステム TZ を捕捉。
	 *  ja_JP_JP (和暦) / th_TH (仏暦) 等の非グレゴリオロケールでは legacy SimpleDateFormat と異なり
	 *  常に ISO/Gregorian 年を出力する (EPUB 3.3 dcterms:modified の ISO 8601 仕様準拠寄り)。
	 *  withLocale(Locale.ROOT) はこの ISO/Gregorian 化が意図的であることを明示する。 */
	static final DateTimeFormatter MODIFIED_FORMATTER =
		DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
			.withLocale(Locale.ROOT)
			.withZone(ZoneId.systemDefault());
	
	/** セクション番号自動追加用インデックス */
	int sectionIndex = 0;
	/** 画像番号自動追加用インデックス */
	int imageIndex = 0;
	
	/** 改ページでセクション分割されたセクション番号(0001)を格納 カバー画像(cover)等も含む */
	ArrayList<SectionInfo> sectionInfos;
	/** 章の名称を格納(仮) */
	ArrayList<ChapterInfo> chapterInfos;
	
	/** 外字フォント情報 */
	ArrayList<GaijiInfo> vecGaijiInfo;
	/** 外字フォント重複除去 */
	HashSet<String> gaijiNameSet;
	
	/** 画像情報リスト Velocity埋め込み */
	ArrayList<ImageInfo> imageInfos;
	
	/** 出力対象のファイル名 (青空テキストの挿絵注記で追加され 重複出力のチェックに利用) */
	HashSet<String> outImageFileNames; 
	
	/** Velocity変数格納コンテキスト */
	VelocityContext velocityContext;
	/** 注入可能な VelocityEngine。未設定時は静的 Velocity を使用 */
	private VelocityEngine velocityEngine;
	
	/** テンプレートパス */
	String templatePath;
	
	/** 出力中の書籍情報 */
	BookInfo bookInfo;
	/** 出力中の画像情報 */
	ImageInfoReader imageInfoReader;
	
	/** プログレスバー AozoraConverterからも使う 利用しない場合はnull */
	public JProgressBar jProgressBar;
	
	/** 処理キャンセルフラグ */
	boolean canceled = false;
	
	/** コンストラクタ
	 * @param templatePath epubテンプレート格納パス文字列 最後は"/"
	 */
	public Epub3Writer(String templatePath)
	{
		this.templatePath = templatePath;
		//Velocity初期化: ファイルシステム優先、JAR内リソース代替
		initVelocity();
		this.sectionInfos = new ArrayList<SectionInfo>();
		this.chapterInfos = new ArrayList<ChapterInfo>();
		this.vecGaijiInfo = new ArrayList<GaijiInfo>();
		this.gaijiNameSet = new HashSet<String>();
		this.imageInfos = new ArrayList<ImageInfo>();
		this.outImageFileNames = new HashSet<String>();
	}
	
	/** Velocity初期化（ファイルシステム優先、JAR内リソース代替） */
	private void initVelocity() {
		// Velocity 2.5 は、次の版で変わる設定 (runtime.strict_math など) の警告を既定で出す。
		// 利用者には直せず、変換のたびに画面に出るので止める
		Path templateDir = Path.of(templatePath);
		if (Files.isDirectory(templateDir)) {
			// ファイルシステムにテンプレートがある場合
			Properties p = new Properties();
			p.setProperty("resource.loaders", "file");
			p.setProperty("resource.loader.file.class", "org.apache.velocity.runtime.resource.loader.FileResourceLoader");
			p.setProperty("resource.loader.file.path", templatePath);
			p.setProperty("resource.loader.file.cache", "false");
			p.setProperty("runtime.deprecation.warn", "false");
			Velocity.init(p);
		} else {
			// JAR内リソースから読み込み
			Properties p = new Properties();
			p.setProperty("resource.loaders", "class");
			p.setProperty("resource.loader.class.class", "org.apache.velocity.runtime.resource.loader.ClasspathResourceLoader");
			p.setProperty("resource.loader.class.cache", "false");
			p.setProperty("runtime.deprecation.warn", "false");
			Velocity.init(p);
		}
	}

	/** コンストラクタ（Velocityエンジン注入版）
	 * @param templatePath テンプレート格納パス（最後は"/")
	 * @param velocityEngine 事前設定済みの VelocityEngine（ファイルローダ等を外部設定可能）
	 */
	public Epub3Writer(String templatePath, VelocityEngine velocityEngine)
	{
		this.templatePath = templatePath;
		this.velocityEngine = velocityEngine;
		this.sectionInfos = new ArrayList<SectionInfo>();
		this.chapterInfos = new ArrayList<ChapterInfo>();
		this.vecGaijiInfo = new ArrayList<GaijiInfo>();
		this.gaijiNameSet = new HashSet<String>();
		this.imageInfos = new ArrayList<ImageInfo>();
		this.outImageFileNames = new HashSet<String>();
	}

	/** VelocityEngine を後から設定（テスト等で使用） */
	public void setVelocityEngine(VelocityEngine velocityEngine) {
		this.velocityEngine = velocityEngine;
	}

	/** テンプレートをマージして Writer に出力。改行は LF にそろえる（テンプレートの改行は置き場や git の設定で変わるため） */
	protected void mergeTemplate(String templateFilePath, BufferedWriter out) throws IOException {
		LfWriter lf = new LfWriter(out);
		mergeTemplateTo(templateFilePath, lf);
		//例外のときは流さない（流すときの失敗で、元の「Failed to merge template」が隠れないように）
		lf.flush();
	}

	private void mergeTemplateTo(String templateFilePath, java.io.Writer bw) throws IOException {
		try {
			if (this.velocityEngine != null) {
				String resourceName = templateFilePath;
				if (this.templatePath != null && templateFilePath.startsWith(this.templatePath)) {
					resourceName = templateFilePath.substring(this.templatePath.length());
				}
				Template t = this.velocityEngine.getTemplate(resourceName, "UTF-8");
				t.merge(this.velocityContext, bw);
			} else {
				// パスを調整: ファイルシステムにない場合は "template/" から始まるリソースパスに変換
				String resourcePath = templateFilePath;
				Path templateDir = Path.of(templatePath);
				boolean templateDirExists = Files.exists(templateDir);
				if (templateDirExists && templateFilePath.startsWith(templatePath)) {
				// 外部ファイルシステムのテンプレートを使用する場合、
				// FileResourceLoaderはベースパス（templatePath）からの相対パスを期待する
				resourcePath = templateFilePath.substring(templatePath.length());
				while (resourcePath.startsWith("/")) {
					resourcePath = resourcePath.substring(1);
				}
			} else if (!templateDirExists && templateFilePath.startsWith(templatePath)) {
					// JAR内リソース用のパスに変換（ClasspathResourceLoaderは"/"から始まらないパスを期待）
					// パスから余分なスラッシュを削除
					String relativePath = templateFilePath.substring(templatePath.length());
					while (relativePath.startsWith("/")) {
						relativePath = relativePath.substring(1);
					}
					resourcePath = "template/" + relativePath;
					try {
						Template t = Velocity.getTemplate(resourcePath, "UTF-8");
						t.merge(this.velocityContext, bw);
						return;
					} catch (Exception e) {
						// フォールバック: template プレフィックスなしで試す
						try {
							Template t = Velocity.getTemplate("OPS/" + relativePath, "UTF-8");
							t.merge(this.velocityContext, bw);
							return;
						} catch (Exception e2) {
							throw e;
						}
					}
				}
				Velocity.mergeTemplate(resourcePath, "UTF-8", this.velocityContext, bw);
			}
		} catch (Exception e) {
			throw new IOException("Failed to merge template: " + templateFilePath, e);
		}
	}
	/** プログレスバー設定 */
	public void setProgressBar(JProgressBar jProgressBar)
	{
		this.jProgressBar = jProgressBar;
	}
	/** 画像のリサイズ用パラメータを設定 */
	public void setImageParam(int dispW, int dispH, int coverW, int coverH,
			int resizeW, int resizeH,
			int singlePageSizeW, int singlePageSizeH, int singlePageWidth,
			int imageSizeType, boolean fitImage, boolean isSvgImage, int rotateAngle,
			float imageScale, int imageFloatType, int imageFloatW, int imageFloatH,
			float jpegQuality, float gamma,
			int autoMarginLimitH, int autoMarginLimitV, int autoMarginWhiteLevel, float autoMarginPadding, int autoMarginNombre, float nombreSize)
	{
		this.dispW = dispW;
		this.dispH = dispH;
		
		this.maxImageW = resizeW;
		this.maxImageH = resizeH;
		
		this.singlePageSizeW = singlePageSizeW;
		this.singlePageSizeH = singlePageSizeH;
		this.singlePageWidth = singlePageWidth;
		
		//0なら無効
		this.imageScale = imageScale;
		this.imageFloatType = imageFloatType;
		this.imageFloatW = imageFloatW;
		this.imageFloatH = imageFloatH;
		
		this.imageSizeType = imageSizeType;
		this.fitImage = fitImage;
		this.isSvgImage = isSvgImage;
		this.rotateAngle = rotateAngle;
		
		this.coverW = coverW;
		this.coverH = coverH;
		
		this.jpegQuality = jpegQuality;
		
		/*
		if (gamma < 1 && gamma > 0) gammaOp = new RescaleOp(1/gamma, -256*1/gamma+256, null);
		else if (gamma > 1) gammaOp = new RescaleOp(gamma, 0, null);*/
		if (gamma != 1) {
			byte[] table = new byte[256];
			for (int i=0; i<256; i++) {
				table[i] = (byte)Math.min(255, Math.round(255*Math.pow((i/255.0), 1/gamma)));
			}
			gammaOp = new LookupOp(new ByteLookupTable(0, table), null);
		} else gammaOp = null;
		
		this.autoMarginLimitH = autoMarginLimitH;
		this.autoMarginLimitV = autoMarginLimitV;
		this.autoMarginWhiteLevel = autoMarginWhiteLevel;
		this.autoMarginPadding = autoMarginPadding;
		this.autoMarginNombre = autoMarginNombre;
		this.autoMarginNombreSize = nombreSize;
	}
	
	/**
	 * NAV の目次を入れ子にする。項目ごとに、a の後ろへ続ける文字列を決める。
	 * ol は深さが飛んでも 1 段ずつ開く（li の中に ol は 1 つで、a の次にしか置けない）。
	 * 呼ぶ前に、名前の無い項目を除き、表題のレベルを次の見出しにそろえておく。
	 */
	static void nestNavChapters(List<ChapterInfo> chapterInfos)
	{
		int[] levels = navLevels(chapterInfos);
		//開いている ol ごとの、今の項目の深さ
		ArrayDeque<Integer> open = new ArrayDeque<>();
		for (int i = 0; i < levels.length; i++) {
			ChapterInfo chapterInfo = chapterInfos.get(i);
			if (open.isEmpty()) open.push(levels[i]);
			if (i == levels.length-1) {
				chapterInfo.setNavAfter("</li>" + "</ol></li>".repeat(open.size()-1));
				break;
			}
			int next = levels[i+1];
			if (next > levels[i]) {
				chapterInfo.setNavAfter("\n\t\t\t<ol>");
				open.push(next);
				continue;
			}
			StringBuilder after = new StringBuilder("</li>");
			open.pop();
			//親の深さが次の項目以上の間は ol を閉じる
			while (!open.isEmpty() && open.peek() >= next) {
				open.pop();
				after.append("</ol></li>");
			}
			open.push(next);
			chapterInfo.setNavAfter(after.toString());
		}
	}

	/**
	 * 形から自動で拾った行は、注記の見出しより浅くなることがある。前書きの「第三部」や本文の「第三話」の下に後の話がみな入り、
	 * Kindle Previewer では開くまで見えない（2026-11-02 に FC2 と Arcadia の実作品で確認）。本の構造でないと見てよい次の場合は、
	 * 改ページの後の本文の行と同じ扱いにし、後ろの注記の見出しと同じ深さにする。
	 * <ul>
	 * <li>注記の見出しを直接の子に持つ行が 1 つ以下（部が 1 つでは階層にしても情報がない。本の残りが隠れるだけ）</li>
	 * <li>その行より前に、親のいない注記の見出しがある（本文の途中で拾った行）</li>
	 * </ul>
	 * 「第一部」が 2 つ以上あって注記の話を従える本と、注記より深い自動の行（大見出しの下の「1」「2」）はそのまま。
	 * 表題のレベルと NCX もこの結果を使うので、それらを決める前に呼ぶ。
	 */
	static void demoteStrayAutoLines(List<ChapterInfo> chapterInfos)
	{
		List<ChapterInfo> stray = new ArrayList<>();
		List<Integer> headingLevels = new ArrayList<>();
		int parents = 0;
		ChapterInfo firstHeading = null;
		boolean orphanBefore = false;
		for (int i = 0; i < chapterInfos.size(); i++) {
			ChapterInfo chapterInfo = chapterInfos.get(i);
			if (chapterInfo.pageBreakLine) continue;
			if (!chapterInfo.autoLine) {
				if (firstHeading == null) firstHeading = chapterInfo;
				continue;
			}
			ChapterInfo nextHeading = null;
			boolean direct = true;
			for (int j = i+1; j < chapterInfos.size() && nextHeading == null; j++) {
				ChapterInfo next = chapterInfos.get(j);
				if (next.pageBreakLine) continue;
				if (next.autoLine) direct = false;
				else nextHeading = next;
			}
			if (nextHeading == null || nextHeading.getChapterLevel() <= chapterInfo.getChapterLevel()) continue;
			if (direct) parents++;
			//最初の親の候補より前の見出しだけを見る（後ろの部の前には、前の部の見出しが当然ある）
			if (stray.isEmpty() && firstHeading != null && firstHeading.getChapterLevel() > chapterInfo.getChapterLevel()) orphanBefore = true;
			stray.add(chapterInfo);
			headingLevels.add(nextHeading.getChapterLevel());
		}
		if (parents > 1 && !orphanBefore) return;
		for (int i = 0; i < stray.size(); i++) {
			stray.get(i).pageBreakLine = true;
			stray.get(i).chapterLevel = headingLevels.get(i);
		}
	}

	/**
	 * 目次での深さ。改ページの後の本文の行はレベルが大見出しと同じだが、本の構造ではないので親にしない。
	 * 前の項目と次の見出しの深いほうに置く。
	 */
	private static int[] navLevels(List<ChapterInfo> chapterInfos)
	{
		int[] levels = new int[chapterInfos.size()];
		for (int i = 0; i < levels.length; i++) {
			ChapterInfo chapterInfo = chapterInfos.get(i);
			levels[i] = chapterInfo.getChapterLevel();
			if (!chapterInfo.pageBreakLine) continue;
			int level = i > 0 ? levels[i-1] : levels[i];
			for (int j = i+1; j < levels.length; j++) {
				if (!chapterInfos.get(j).pageBreakLine) {
					level = Math.max(level, chapterInfos.get(j).getChapterLevel());
					break;
				}
			}
			levels[i] = level;
		}
		return levels;
	}

	/** EPUB 2 向けの要素（meta name="cover" と toc.ncx）を出力するか */
	public void setLegacyOutput(boolean legacyOutput)
	{
		this.legacyOutput = legacyOutput;
	}
	
	/** 出力の拡張子を設定する（.epub .kepub.epub .fxl.kepub.epub .mobi など） */
	public void setOutputExt(String outputExt)
	{
		this.outputExt = outputExt == null ? ".epub" : outputExt;
	}
	
	/** 拡張子が .mobi か（.mobi と、GUI の .mobi+.epub）。kindlegen に渡す本の印 */
	static boolean isMobiExt(String outputExt)
	{
		return outputExt.trim().toLowerCase(Locale.ROOT).startsWith(".mobi");
	}
	
	/** kindlegen で .mobi にする本か（拡張子が .mobi）。GUI の .mobi・.mobi+.epub（kindlegen があるときだけ選べる）と、
	 * CLI の -ext .mobi（CLI は kindlegen を走らせないので、後で利用者が kindlegen にかける本）。.mobi+.epub で残す EPUB も kindlegen に渡した物と同じ。
	 * kindlegen 向けの書き分け（toc の印の無い平らな nav、目次の項目名をそのまま）はこの本だけに残す。
	 * Kindle 向けの EPUB（CLI の -device kindle）は EPUB の規則どおりに書く（internal #64 項目 4） */
	boolean forKindlegen()
	{
		return isMobiExt(this.outputExt);
	}
	
	/**
	 * 今回の出力に EPUB 2 向けの要素を入れるか。
	 * Kobo 向け（.kepub.epub）は端末が無く測れていないので、.mobi は目次が NCX 頼りなので、設定によらず入れる。
	 */
	static boolean usesLegacyOutput(boolean legacyOutput, boolean kindle, String outputExt)
	{
		String ext = outputExt.trim().toLowerCase(Locale.ROOT);
		return legacyOutput || kindle || ext.endsWith(".kepub.epub") || isMobiExt(outputExt);
	}
	
	/** OPF の manifest が toc.ncx を載せているか（差し替えた package.vm でも実体とずれないように、これで決める） */
	/**
	 * NAV の目次の項目名。Apple Books は項目名の文字参照を戻したまま目次パネルの XHTML に入れるので、
	 * &amp;・&lt;・]]&gt; があるとパネルに XML のエラーが出て、ページ番号も消える（2026-11-02 に実測。&gt; と引用符は出ない）。
	 * それらを全角にする。本文と toc.ncx は変えない
	 */
	static String navLabel(String escapedName)
	{
		return escapedName.replace("]]&gt;", "]]＞").replace("&amp;", "＆").replace("&lt;", "＜");
	}

	static boolean opfListsNcx(String opf)
	{
		return OPF_NCX_ITEM.matcher(opf.replaceAll("(?s)<!--.*?-->", "")).find();
	}

	public void setTocParam(boolean navNest, boolean ncxNest)
	{
		this.navNest = navNest;
		this.ncxNest = ncxNest;
	}
	
	public void setStyles(String[] pageMargin, String[] bodyMargin, float lineHeight, int fontSize, boolean boldUseGothic, boolean gothicUseBold)
	{
		this.pageMargin = pageMargin;
		this.bodyMargin = bodyMargin;
		this.lineHeight = lineHeight;
		this.fontSize = fontSize;
		this.boldUseGothic = boldUseGothic;
		this.gothicUseBold = gothicUseBold;
	}
	
	/** 処理を中止 */
	public void cancel()
	{
		this.canceled = true;
	}

	/** 直前の write() がキャンセルで終了したか。
	 * キャンセル時は例外を投げずに戻るため、呼び出し側が「変換完了」と
	 * 報告しないようにこれで判別する */
	public boolean isCanceled()
	{
		return this.canceled;
	}
	
	/** テンプレートファイルまたはJAR内リソースからInputStreamを取得 */
	private InputStream getTemplateInputStream(String fileName) throws IOException
	{
		// まずファイルシステムをチェック（カスタムファイル優先）
		Path file = Path.of(templatePath+fileName);
		int idx = fileName.lastIndexOf('/');
		if (idx > 0) {
			Path customFile = Path.of(templatePath+fileName.substring(0, idx)+"_custom/"+fileName.substring(idx+1));
			if (Files.exists(customFile)) return Files.newInputStream(customFile);
		}
		if (Files.exists(file)) return Files.newInputStream(file);
		
		// JAR内リソースから読み込み
		InputStream stream = Epub3Writer.class.getResourceAsStream("/template/"+fileName);
		if (stream == null) {
			throw new IOException("Template not found: "+fileName);
		}
		return stream;
	}
	
	/** テンプレートのテキストファイル（container.xml・固定の CSS）をそのまま格納する。改行は LF にそろえる */
	private void writeFile(ZipArchiveOutputStream zos, String fileName) throws IOException
	{
		zos.putArchiveEntry(new ZipArchiveEntry(fileName));
		try (InputStream is = getTemplateInputStream(fileName)) {
			zos.write(toLf(is.readAllBytes()));
		}
		zos.closeArchiveEntry();
	}

	/** CRLF と単独の CR を LF にする（CR・LF は UTF-8 の多バイト文字の中には現れないのでバイトのまま扱える） */
	static byte[] toLf(byte[] b)
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream(b.length);
		for (int i = 0; i < b.length; i++) {
			if (b[i] == '\r') {
				out.write('\n');
				if (i + 1 < b.length && b[i + 1] == '\n') i++;
			} else {
				out.write(b[i]);
			}
		}
		return out.toByteArray();
	}
	
	/** epubファイルを出力
	 * @param converter 青空文庫テキスト変換クラス 画像のみの場合と切り替えて利用する
	 * @param src 青空文庫テキストファイルの入力Stream
	 * @param srcFile 青空文庫テキストファイル zip時の画像取得用
	 * @param zipTextFileName zipの場合はzip内のテキストファイルのパス付きファイル名
	 * @param epubFile 出力ファイル .epub拡張子
	 * @param bookInfo 書籍情報と縦横書き指定
	 * @param zipImageFileInfos zipの場合はzip内画像の情報 key=サブフォルダ付きの画像ファイル名
	 * @throws IOException */
	public void write(AozoraEpub3Converter converter, BufferedReader src, File srcFile, String srcExt, File epubFile, BookInfo bookInfo, ImageInfoReader imageInfoReader) throws Exception
	{
		//出力途中で発生したエラー。zos を閉じた後に epubFile を削除して再スローする
		Exception writeError = null;
		//出力が最後まで完走したか。catch (Exception) では拾えない Error (OutOfMemoryError 等) や
		//キャンセルによる早期 return も「未完走」として扱い、壊れた EPUB を残さないため
		boolean completed = false;
		//出力ファイルを開いたか。開く前に失敗した場合、既存の EPUB を消してはいけない
		boolean outputOpened = false;
		//書いている一時ファイル（完走したら epubFile へ置き換える）
		File partFile = null;
		//外側の try は「キャンセルによる早期 return でも後始末を通す」ため
		try {
		try {

		this.canceled = false;
		this.bookInfo = bookInfo;
		this.imageInfoReader = imageInfoReader;
		//インデックス初期化
		this.sectionIndex = 0;
		this.imageIndex = 0;
		this.sectionInfos.clear();
		this.chapterInfos.clear();
		this.vecGaijiInfo.clear();
		this.gaijiNameSet.clear();
		this.imageInfos.clear();
		this.outImageFileNames.clear();
		
		//Velocity用 共通コンテキスト設定
		this.velocityContext = new VelocityContext();
		
		//IDはタイトル著作者のハッシュで適当に生成
		String title = bookInfo.title==null?"":bookInfo.title;
		String creator = bookInfo.creator==null?"":bookInfo.creator;
		if ("".equals(bookInfo.creator)) bookInfo.creator = null;
		
		//固有ID。Web から取った作品は台帳の値（題が変わっても同じ本として扱われるように）
		if (bookInfo.identifier != null) velocityContext.put("identifier", bookInfo.identifier);
		else velocityContext.put("identifier", UUID.nameUUIDFromBytes((title+"-"+creator).getBytes()));
		//掲載元の URL
		if (BookLedger.isHttpUrl(bookInfo.sourceUrl)) velocityContext.put("source", CharUtils.escapeHtml(bookInfo.sourceUrl));
		//表紙の目次表示名
		velocityContext.put("cover_name", "表紙");
		
		//タイトル &<>はエスケープ
		velocityContext.put("title", CharUtils.escapeHtml(title));
		//タイトル読み &<>はエスケープ
		if (bookInfo.titleAs != null) velocityContext.put("titleAs", CharUtils.escapeHtml(bookInfo.titleAs));
		//著者 &<>はエスケープ
		velocityContext.put("creator", CharUtils.escapeHtml(creator));
		//著者読み &<>はエスケープ
		if (bookInfo.creatorAs != null) velocityContext.put("creatorAs", CharUtils.escapeHtml(bookInfo.creatorAs));
		//刊行者情報
		//表題・著者と同じく逃がす（そのままだと「A&B」で OPF が XML として読めなくなった: internal #85）
		if (bookInfo.publisher != null) velocityContext.put("publisher", CharUtils.escapeHtml(bookInfo.publisher));
		
		//書籍情報
		velocityContext.put("bookInfo", bookInfo);
		//更新日時
		velocityContext.put("modified", MODIFIED_FORMATTER.format(bookInfo.modified.toInstant()));
		
		
		//端末種別
		if (this.isKindle) velocityContext.put("kindle", true);
		if (this.forKindlegen()) velocityContext.put("kindlegen", true);
		boolean legacyElements = usesLegacyOutput(this.legacyOutput, this.isKindle, this.outputExt);
		velocityContext.put("legacyOutput", legacyElements);
		
		//SVG画像出力
		if (this.isSvgImage) velocityContext.put("svgImage", true);
		
		//スタイル
		velocityContext.put("pageMargin", this.pageMargin);
		velocityContext.put("bodyMargin", this.bodyMargin);
		velocityContext.put("lineHeight", this.lineHeight);
		velocityContext.put("fontSize", this.fontSize);
		velocityContext.put("boldUseGothic", this.boldUseGothic);
		velocityContext.put("gothicUseBold", this.gothicUseBold);
		
		//出力先ePubのZipストリーム生成
		//出力先を直接開かない。同じフォルダの一時ファイルに書き、完走したら置き換える（internal #84）。
		//直接開くと、上書きの変換を中止したり失敗したりしたときに、前からあった EPUB まで消えた。
		//一時ファイルの名前は .epub で終わらせない（本棚や一覧に並ばないように）。本の名前も入れない:
		//名前を 255 バイトに切った本（internal #16、ext4 など）に足すと上限を超え、長い題の本が作れなくなった（PR のレビュー）
		partFile = File.createTempFile(".aozoraepub3-", ".tmp", epubFile.getAbsoluteFile().getParentFile());
		zos = new ZipArchiveOutputStream(new BufferedOutputStream(Files.newOutputStream(partFile.toPath())));
		outputOpened = true;
		//mimetypeは非圧縮
		//STOREDで格納しCRCとsizeを指定する必要がある
		ZipArchiveEntry mimeTypeEntry = new ZipArchiveEntry(MIMETYPE_PATH);
		byte[] b = new byte[256];
		int len;
		try (InputStream is = getTemplateInputStream(MIMETYPE_PATH)) {
			len = is.read(b);
		}
		CRC32 crc32 = new CRC32();
		crc32.update(b, 0, len);
		mimeTypeEntry.setMethod(ZipArchiveEntry.STORED);
		mimeTypeEntry.setCrc(crc32.getValue());
		mimeTypeEntry.setSize(len);
		zos.putArchiveEntry(mimeTypeEntry);
		zos.write(b, 0, len);
		b = null;
		zos.closeArchiveEntry();
		
		zos.setLevel(9);
		//テンプレートのファイルを格納
		for (String fileName : getTemplateFiles()) {
			writeFile(zos, fileName);
		}
		
		//サブパスの文字長
		int archivePathLength = 0;
		if (this.bookInfo.textEntryName != null) archivePathLength = this.bookInfo.textEntryName.indexOf('/')+1;
		
		//zip出力用Writer
		BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
		
		//本文を出力
		this.writeSections(converter, src, bw, srcFile, srcExt, zos);
		if (this.canceled) return;
		
		//外字のcssを格納
		velocityContext.put("vecGaijiInfo", this.vecGaijiInfo);
		
		//スタイルと外字のcssを格納
		if (bookInfo.vertical) {
			zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+CSS_PATH+VERTICAL_TEXT_CSS));
			bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
			mergeTemplate(templatePath+OPS_PATH+CSS_PATH+VERTICAL_TEXT_CSS_VM, bw);
			bw.flush();
			zos.closeArchiveEntry();
		} else {
			zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+CSS_PATH+HORIZONTAL_TEXT_CSS));
			bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
			mergeTemplate(templatePath+OPS_PATH+CSS_PATH+HORIZONTAL_TEXT_CSS_VM, bw);
			bw.flush();
			zos.closeArchiveEntry();
		}
		
		//表紙をテンプレート＋メタ情報から生成 先に出力すると外字画像出力で表紙の順番が狂う
		if (!bookInfo.imageOnly && (bookInfo.titlePageType == BookInfo.TITLE_MIDDLE || bookInfo.titlePageType == BookInfo.TITLE_HORIZONTAL)) {
			String vmFilePath = templatePath+OPS_PATH+XHTML_PATH+TITLE_M_VM;
			if (bookInfo.titlePageType == BookInfo.TITLE_HORIZONTAL) {
				converter.vertical = false;
				vmFilePath = templatePath+OPS_PATH+XHTML_PATH+TITLE_H_VM;
			}
			//ルビと外字画像注記と縦中横注記(縦書きのみ)のみ変換する
			String line = bookInfo.getTitleText();
			if (line != null) {
				String convertedTitle = converter.convertTitleLineToEpub3(line);
				velocityContext.put("TITLE", convertedTitle);
				//タイトルページのfont-size段階調整用 タグを除いた表示文字数
				velocityContext.put("TITLE_LENGTH", displayTextLength(convertedTitle));
			}
			line = bookInfo.getSubTitleText();
			if (line != null) velocityContext.put("SUBTITLE", converter.convertTitleLineToEpub3(line));
			line = bookInfo.getOrgTitleText();
			if (line != null) velocityContext.put("ORGTITLE", converter.convertTitleLineToEpub3(line));
			line = bookInfo.getSubOrgTitleText();
			if (line != null) velocityContext.put("SUBORGTITLE", converter.convertTitleLineToEpub3(line));
			line = bookInfo.getCreatorText();
			if (line != null) velocityContext.put("CREATOR", converter.convertTitleLineToEpub3(line));
			line = bookInfo.getSubCreatorText();
			if (line != null) velocityContext.put("SUBCREATOR", converter.convertTitleLineToEpub3(line));
			line = bookInfo.getSeriesText();
			if (line != null) velocityContext.put("SERIES", converter.convertTitleLineToEpub3(line));
			line = bookInfo.getPublisherText();
			if (line != null) velocityContext.put("PUBLISHER", converter.convertTitleLineToEpub3(line));
			
			//package.opf内で目次前に出力
			zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+XHTML_PATH+TITLE_FILE));
			bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
			mergeTemplate(vmFilePath, bw);
			bw.flush();
			zos.closeArchiveEntry();
			
			velocityContext.put("title_page", true);
			
			//表題行を目次に出力するならtitle.xhtmlを追加 （本文内の行はchapterinfosに追加されていない）
			ChapterLineInfo titleLineInfo = bookInfo.getChapterLineInfo(bookInfo.titleLine);
			if (titleLineInfo != null) {
				chapterInfos.add(0, new ChapterInfo("title", null, bookInfo.title, ChapterLineInfo.LEVEL_TITLE));
			}
		}
		
		if (this.canceled) return;
		
		//表紙データと表示の画像情報
		byte[] coverImageBytes = null;
		ImageInfo coverImageInfo = null;
		if (bookInfo.coverFileName != null && bookInfo.coverFileName.length() > 0) {
			//外部画像ファイルを表紙にする
			//表紙情報をimageInfosに追加
			try {
				//表紙設定解除
				for(ImageInfo imageInfo2 : imageInfos) {
					imageInfo2.setIsCover(false);
				}
				BufferedInputStream bis;
				if (bookInfo.coverFileName.startsWith("http")) {
					bis = new BufferedInputStream(NetUtils.openStream(new URI(bookInfo.coverFileName).toURL()), 8192);
				} else {
					bis = new BufferedInputStream(Files.newInputStream(Path.of(bookInfo.coverFileName)), 8192);
				}
				ByteArrayOutputStream baos = new ByteArrayOutputStream();
				try {
					byte[] buf = new byte[8192];
					while ((len = bis.read(buf)) > 0) {
						baos.write(buf, 0, len);
					}
					coverImageBytes = baos.toByteArray();
				} finally {
					bis.close();
					baos.close();
				}
				ByteArrayInputStream bais = new ByteArrayInputStream(coverImageBytes);
				try {
					coverImageInfo = ImageInfo.getImageInfo(bais);
				} finally {
					bais.close();
				}
				if (coverImageInfo == null) {
					//画像として読めない形式（WebP・画像でないファイル）
					LogAppender.println("表紙画像フォーマットエラー: "+bookInfo.coverFileName);
				} else {
					//書く形式はここで決める。OPF は表紙の画像より先に書くので、後で変えると media-type が食い違う（Kindle で OPF-029。internal #64）
					//EPUB に書けない形式（BMP）は PNG に、Kindle 向けは JPEG に直す。前は BMP を「表紙画像フォーマットエラー」で外していた（internal #77）
					coverImageInfo.setId("0000");
					coverImageInfo.setOutFileName("0000."+coverImageInfo.settleOutFormat(isKindle));
					coverImageInfo.setIsCover(true);
					this.imageInfos.add(0, coverImageInfo);
				}
			} catch (Exception e) {
				logger.error("表紙画像の解析に失敗: {}", bookInfo.coverFileName, e);
			}
		} else if (bookInfo.coverImage != null) {
			//表紙画像が編集されていた場合
			//すべてのページの表紙設定解除
			for(ImageInfo imageInfo2 : imageInfos) {
				imageInfo2.setIsCover(false);
			}
			//プレビューでトリミングされた表紙
			String ext = "jpg";
			if (bookInfo.coverExt != null) {
				ext = bookInfo.coverExt;
			} else if (bookInfo.coverImageIndex > -1) {
				ImageInfo imageInfo = imageInfoReader.getImageInfo(bookInfo.coverImageIndex);
				if (imageInfo != null) ext = imageInfo.getExt();
			}
			//編集した絵は書き直すので、EPUB に書ける形式にする（BMP の挿絵を表紙にしたときなど。internal #77）
			if (!ImageInfo.isPageFormat(ext)) ext = "png";
			if (isKindle || ext.equals("jpeg")) ext = "jpg";
			coverImageInfo = ImageInfo.getImageInfo(ext, bookInfo.coverImage, -1);
			coverImageInfo.setId("0000");
			coverImageInfo.setOutFileName("0000."+ext);
			coverImageInfo.setIsCover(true);
			this.imageInfos.add(0, coverImageInfo);
		} else {
			//本文にないzip内の表紙を出力対象に追加 (テキストからの相対パス)
			if (bookInfo.coverImageIndex > -1 && imageInfoReader.countImageFileNames() > bookInfo.coverImageIndex) {
				if (!com.github.hmdev.io.ArchiveTextExtractor.isPlainText(srcExt)) {
					String imageFileName = imageInfoReader.getImageFileName(bookInfo.coverImageIndex);
					if (imageFileName != null) {
						ImageInfo imageInfo = imageInfoReader.getImageInfo(imageFileName);
						//画像だけの本で、読めずに外した画像（id が無い）は表紙にしない。名前の無いまま manifest に載る（internal #77）
						if (imageInfo != null && !(bookInfo.imageOnly && imageInfo.getId() == null)) {
							imageFileName = imageFileName.substring(archivePathLength);
							outImageFileNames.add(imageFileName);
							//表紙フラグも設定
							for(ImageInfo imageInfo2 : imageInfos) {
								imageInfo2.setIsCover(false);
							}
							imageInfo.setIsCover(true);
							if (!this.imageInfos.contains(imageInfo)) this.imageInfos.add(imageInfo);
						}
					}
				}
			}
		}
		
		//表紙ページ出力 先頭画像表示時は画像出力時にカバー指定するので出力しない
		SectionInfo coverSectionInfo = null;
		if (bookInfo.insertCoverPage) {
			//追加用の情報取得にのみ使う
			ImageInfo insertCoverInfo = coverImageInfo;
			if (insertCoverInfo == null && bookInfo.coverImageIndex > -1) {
				//本文中の挿絵の場合
				insertCoverInfo = imageInfoReader.getImageInfo(bookInfo.coverImageIndex);
				//画像だけの本で、表紙に選んだ画像が書かれていない（読めずに外した）なら表紙のページは作らない（internal #77）
				if (insertCoverInfo != null && bookInfo.imageOnly && insertCoverInfo.getId() == null) insertCoverInfo = null;
				if (insertCoverInfo != null) {
					insertCoverInfo.setIsCover(true);
					if (!bookInfo.imageOnly && insertCoverInfo.getId() == null) {
						//zip内の画像で追加処理されていない
						this.imageIndex++;
						String imageId = decimalFormat.format(this.imageIndex);
						insertCoverInfo.setId(imageId);
						//形式は外部の表紙と同じ決まりで、名前と中身と OPF をそろえる。前は Kindle で名前だけ .jpg、BMP は .bmp のままだった（internal #77）
						insertCoverInfo.setOutFileName(imageId+"."+insertCoverInfo.settleOutFormat(isKindle));
					}
				}
			}
			if (insertCoverInfo != null) {
				SectionInfo sectionInfo = new SectionInfo("cover-page");
				//画像だけの本はページの中に割合で置くので合わせない
				if (this.imageSizeType != SectionInfo.IMAGE_SIZE_TYPE_AUTO && !bookInfo.imageOnly) {
					//画像が横長なら幅100% それ以外は高さ100%
					if ((double)insertCoverInfo.getWidth()/insertCoverInfo.getHeight() >= (double)this.coverW/this.coverH) sectionInfo.setImageFitW(true);
					else sectionInfo.setImageFitH(true);
				} else {
					sectionInfo.setImageFitW(false);
					sectionInfo.setImageFitH(false);
				}
				this.velocityContext.put("coverImage", insertCoverInfo);
				//本文にページが無い画像の本は、表紙の大きさをページの大きさにする
				if (bookInfo.imageOnly && !this.velocityContext.containsKey("pageSize")) {
					this.velocityContext.put("pageSize", new FixedPageSize(insertCoverInfo.getPageWidth(), insertCoverInfo.getPageHeight()));
				}
				//ページは、別ファイルの表紙を出力してから書く（viewport に出力した画像の大きさを使うため）
				coverSectionInfo = sectionInfo;
			} else {
				//画像がなかったら表紙ページ無し
				bookInfo.insertCoverPage = false;
			}
		}
		
		//package.opf 出力
		velocityContext.put("sections", sectionInfos);
		velocityContext.put("images", imageInfos);
		//アクセシビリティ情報の材料。表紙は読むのに要らない。JPEG は動かないので光の点滅の心配が無い
		boolean hasContentImage = false;
		boolean stillImagesOnly = true;
		for (ImageInfo imageInfo : imageInfos) {
			if (!imageInfo.getIsCover()) hasContentImage = true;
			if (!imageInfo.getExt().matches("^(jpeg|jpg)$")) stillImagesOnly = false;
		}
		velocityContext.put("hasContentImage", hasContentImage);
		velocityContext.put("stillImagesOnly", stillImagesOnly);
		velocityContext.put("vecGaijiInfo", this.vecGaijiInfo);
		//toc.ncx の実体は OPF の項目に合わせて書くので、先に文字列へ作る
		java.io.StringWriter opf = new java.io.StringWriter();
		BufferedWriter opfOut = new BufferedWriter(opf);
		mergeTemplate(templatePath+OPS_PATH+PACKAGE_VM, opfOut);
		opfOut.flush();
		zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+PACKAGE_FILE));
		bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
		bw.write(opf.toString());
		bw.flush();
		zos.closeArchiveEntry();
		
		//nullを除去
		for (int i=chapterInfos.size()-1; i>=0; i--) {
			if (chapterInfos.get(i).getChapterName() == null) chapterInfos.remove(i);
		}
		demoteStrayAutoLines(chapterInfos);
		
		//表題のレベルを次の見出しと同じにする（先頭が表題でない本は、本物の見出しなので変えない）
		if (bookInfo.insertTitleToc && chapterInfos.size() >= 2 && chapterInfos.get(0).chapterLevel == ChapterLineInfo.LEVEL_TITLE) {
			int next = 1;
			while (next < chapterInfos.size()-1 && chapterInfos.get(next).pageBreakLine) next++;
			chapterInfos.get(0).chapterLevel = chapterInfos.get(next).chapterLevel;
		}
		
		//目次の階層情報を設定
		//レベルを0から開始に変更
		int[] chapterCounts = new int[10];
		for (ChapterInfo chapterInfo : chapterInfos) {
			chapterCounts[chapterInfo.getChapterLevel()]++;
		}
		int[] newLevel = new int[10];
		int level = 0;
		for (int i=0; i<chapterCounts.length; i++) {
			if (chapterCounts[i] > 0) newLevel[i] = level++;
		}
		for (ChapterInfo chapterInfo : chapterInfos) {
			chapterInfo.chapterLevel = newLevel[chapterInfo.chapterLevel];
		}
		
		int ncxDepth = 1;
		if (this.ncxNest) {
			ChapterInfo preChapterInfo = null;
			int minLevel = 99; int maxLevel = 0;
			//navPointを閉じる回数を設定
			int[] navPointLevel = new int[10]; //navPointを開始したレベルidxに1を設定
			for (ChapterInfo chapterInfo : chapterInfos) {
				if (preChapterInfo != null) {
					int preLevel = preChapterInfo.chapterLevel;
					int curLevel = chapterInfo.chapterLevel;
					minLevel = Math.min(minLevel, curLevel);
					maxLevel = Math.max(maxLevel, curLevel);
					navPointLevel[preLevel] = 1;
					if (preLevel < curLevel) {
						//前より小さい場合
						preChapterInfo.navClose = 0;
					} else if (preLevel > curLevel) {
						//前より大きい
						int close = 0;
						for (int i=curLevel; i<navPointLevel.length; i++) {
							if (navPointLevel[i] == 1) {
								close++;
								navPointLevel[i] = 0;
							}
						}
						preChapterInfo.navClose = close;
					} else {
						preChapterInfo.navClose = 1;
						navPointLevel[preLevel] = 0;
					}
				}
				preChapterInfo = chapterInfo;
			}
			if (minLevel<maxLevel) ncxDepth = maxLevel-minLevel+1;
			
			//一番最後は閉じる
			if (chapterInfos.size() > 0) {
				ChapterInfo chapterInfo = chapterInfos.get(chapterInfos.size() - 1);
				if (chapterInfo != null) {
					int close = 1;
					for (int i=0; i<navPointLevel.length; i++) {
						if (navPointLevel[i] == 1) {
							close++;
						}
					}
					chapterInfo.navClose = close;
				}
			}
		}
		
		//velocityに設定 1～
		velocityContext.put("ncx_depth", ncxDepth);
		
		//NAV の目次の階層。Kindle 向けの EPUB も同じ（Kindle Previewer 4 は nav の入れ子を目次パネルの階層にする。前は Kindle だけ平らだった。internal #64 項目 4）
		//kindlegen で .mobi にする本は前のまま（平らな nav と toc.ncx を kindlegen に読ませる）
		if (this.navNest && !this.forKindlegen()) nestNavChapters(chapterInfos);
		
		//出力前に縦中横とエスケープ処理
		if (!bookInfo.imageOnly) {
			converter.vertical = bookInfo.tocVertical;
			int spaceHyphenation = converter.getSpaceHyphenation();
			converter.setSpaceHyphenation(0);
			StringBuilder buf = new StringBuilder();
			//kindlegen に渡す本（.mobi）の目次ページは変えない（kindlegen の変換は Books の目次パネルと関係がない）。Kindle 向けの EPUB は他の EPUB と同じ
			boolean keepNavLabels = this.forKindlegen();
			for (ChapterInfo chapterInfo : chapterInfos) {
				buf.setLength(0);
				String converted = CharUtils.escapeHtml(chapterInfo.getChapterName());
				if (bookInfo.tocVertical) {
					converted = converter.convertTcyText(converted);
				}
				chapterInfo.setChapterName(converted);
				if (!keepNavLabels) chapterInfo.setNavLabel(navLabel(converted));
			}
			//戻す
			converter.vertical = bookInfo.vertical;
			converter.setSpaceHyphenation(spaceHyphenation);
		}
		
		//navファイル
		velocityContext.put("chapters", chapterInfos);
		zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+XHTML_PATH+XHTML_NAV_FILE));
		bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
		mergeTemplate(templatePath+OPS_PATH+XHTML_PATH+XHTML_NAV_VM, bw);
		bw.flush();
		zos.closeArchiveEntry();
		
		//tocファイル
		velocityContext.put("chapters", chapterInfos);
		if (opfListsNcx(opf.toString())) {
			zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+TOC_FILE));
			bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
			mergeTemplate(templatePath+OPS_PATH+TOC_VM, bw);
			bw.flush();
			zos.closeArchiveEntry();
		}
		
		//入力ロックを早期解放する（後段のフォント・画像出力を待たない）。
		//クローズ失敗は出力の成否と無関係なので警告に留める（finally 側と同じ方針）
		if (src != null) {
			try { src.close(); } catch (IOException e) { logger.warn("入力ストリームのクローズに失敗", e); }
		}

		if (this.canceled) return;
		//プログレスバーにテキスト進捗分を追加
		if (this.jProgressBar != null && !bookInfo.imageOnly) this.jProgressBar.setValue(bookInfo.totalLineNum/10);
		
		//フォントファイル格納
		if (!bookInfo.imageOnly) {
			Path fontsPath = Path.of(templatePath+OPS_PATH+FONTS_PATH);
			if (Files.exists(fontsPath)) {
				List<Path> fontFiles;
				try (Stream<Path> stream = Files.list(fontsPath)) {
					fontFiles = stream.toList();
				}
				for (Path fontFile : fontFiles) {
					String outFileName = OPS_PATH+FONTS_PATH+fontFile.getFileName().toString();
					zos.putArchiveEntry(new ZipArchiveEntry(outFileName));
					try (InputStream is = getTemplateInputStream(outFileName)) {
						byte[] buf = new byte[8192];
						int fontLen;
						while ((fontLen = is.read(buf)) > 0) {
							zos.write(buf, 0, fontLen);
						}
					}
					zos.closeArchiveEntry();
				}
			}
		}
		
		//外字ファイル格納
		for (GaijiInfo gaijiInfo : this.vecGaijiInfo) {
			File gaijiFile = gaijiInfo.getFile();
			if (gaijiFile.exists()) {
				String outFileName = OPS_PATH+GAIJI_PATH+gaijiFile.getName();
				zos.putArchiveEntry(new ZipArchiveEntry(outFileName));
				try (InputStream fis = Files.newInputStream(gaijiFile.toPath())) {
					byte[] buf = new byte[8192];
					while ((len = fis.read(buf)) > 0) {
						zos.write(buf, 0, len);
					}
				}
				zos.closeArchiveEntry();
			}
		}
		
		zos.setLevel(0);
		////////////////////////////////////////////////////////////////////////////////////////////////
		//表紙指定があればそれを入力に設定 先頭画像のisCoverはfalseになっている
		//プレビューで編集された場合はここで追加する
		////////////////////////////////
		//表紙編集時のイメージ出力
		if (coverImageInfo != null) {
			try {
				final ImageInfo cover = coverImageInfo;
				if (bookInfo.coverImage != null) {
					//プレビューで編集されている場合。編集した絵は元のバイト列と違うので、写して戻さない
					final BufferedImage edited = bookInfo.coverImage;
					this.putImageEntry(cover, "表紙（編集した画像）", null, false, out -> this.writeCoverImage(edited, out, cover));
					bookInfo.coverImage = null; //同じ画像が使われている場合は以後はファイルから読み込ませる
				} else {
					final byte[] raw = coverImageBytes;
					//形式を直す表紙（BMP・Kindle の JPEG）は元のバイト列を写して戻せない。読めなければ代わりの画像（JPEG は白）になる
					final String coverName = bookInfo.coverFileName;
					this.putImageEntry(cover, coverName, cover.isReencode() ? null : raw, false, out -> {
						if (!cover.isReencode()) {
							this.writeCoverImage(new ByteArrayInputStream(raw), out, cover);
							return;
						}
						BufferedImage decoded = readOrUnreadable(raw, coverName);
						//形式を直す表紙も、そのままの形式の表紙と同じく表紙の大きさへ縮める
						//（前は Kindle の PNG の表紙だけ、プレビューで編集した表紙の道へ回して縮めていなかった）
						ImageUtils.writeImage(null, normalizeForPage(decoded), out, cover, this.jpegQuality, this.gammaOp,
								0, this.coverW, this.coverH, this.dispW, this.dispH, 0, 0, 0, 0, 0, 0);
					});
				}
				imageInfos.remove(0);//カバー画像は出力済みなので削除
				if (this.jProgressBar != null) this.jProgressBar.setValue(this.jProgressBar.getValue()+10);
			} catch (Exception e) {
				logger.error("表紙画像取得エラー: {}", bookInfo.coverFileName, e);
				LogAppender.error("表紙画像取得エラー: "+bookInfo.coverFileName);
			}
		}
		if (this.canceled) return;
		
		//表紙ページ出力
		if (coverSectionInfo != null) {
			this.velocityContext.put("sectionInfo", coverSectionInfo);
			zos.setLevel(9); //ここからの画像は無圧縮だが、ページは圧縮する
			zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+XHTML_PATH+COVER_FILE));
			bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
			mergeTemplate(templatePath+OPS_PATH+XHTML_PATH+COVER_VM, bw);
			bw.flush();
			zos.closeArchiveEntry();
			zos.setLevel(0);
		}
		
		//本文画像出力 (画像のみの場合は出力済)
		if (com.github.hmdev.io.ArchiveTextExtractor.isPlainText(srcExt)) {
			////////////////////////////////
			//txtの場合はファイルシステムから取得
			for (String srcImageFileName : imageInfoReader.getImageFileNames()) {
				srcImageFileName = imageInfoReader.correctExt(srcImageFileName); //拡張子修正
				if (outImageFileNames.contains(srcImageFileName)) {
					ImageInfo imageInfo = imageInfoReader.getImageInfo(srcImageFileName);
					if (imageInfo == null) {
						LogAppender.println("[WARN] 画像ファイルなし: "+srcImageFileName);
					} else {
						File imageFile;
						try {
							imageFile = imageInfoReader.getImageFileSafe(srcImageFileName);
						} catch (IOException e) {
							LogAppender.println("[WARN] 画像パスが不正のためスキップ: " + srcImageFileName);
							continue;
						}
						if (imageFile.exists()) {
							byte[] raw;
							try (InputStream fis = Files.newInputStream(imageFile.toPath())) {
								raw = fis.readAllBytes();
							}
							this.writeImageBytes(srcImageFileName, imageInfo, raw);
							outImageFileNames.remove(srcImageFileName);
						}
					}
				}
				if (this.canceled) return;
				if (this.jProgressBar != null) this.jProgressBar.setValue(this.jProgressBar.getValue()+10);
			}
		} else if (!bookInfo.imageOnly) {
			if ("rar".equals(srcExt)) {
				////////////////////////////////
				//Rar
				Archive archive = new Archive(srcFile);
				try {
				for (FileHeader fileHeader : archive.getFileHeaders()) {
					if (!fileHeader.isDirectory()) {
						String entryName = fileHeader.getFileName();
						if (entryName.length() == 0) entryName = "";
						entryName = entryName.replace('\\', '/');
						//アーカイブ内のサブフォルダは除外してテキストからのパスにする
						//本文より浅い階層のエントリは対象外（substring の SIOOBE 回避）
						if (entryName.length() < archivePathLength) continue;
						String srcImageFileName = entryName.substring(archivePathLength);
						if (outImageFileNames.contains(srcImageFileName)) {
							InputStream is = archive.getInputStream(fileHeader);
							try {
								this.writeArchiveImage(srcImageFileName, is);
							} finally {
								is.close();
							}
						}
					}
				}
				} finally { archive.close(); }
			} else {
				////////////////////////////////
				//Zip
				//目次から 1 つずつ開く（使う画像だけ展開する。壊れたテキストがあっても画像を読める。internal #36）
				final int pathLength = archivePathLength;
				final java.util.Set<String> wanted = outImageFileNames;
				com.github.hmdev.io.ZipEntries.forEach(srcFile.toPath(), false, (rawName, opener) -> {
					try {
						//アーカイブ内のサブフォルダは除外してテキストからのパスにする
						String entryName = sanitizeArchiveEntryName(rawName);
						//本文より浅い階層のエントリは対象外（substring の SIOOBE 回避）
						if (entryName.length() < pathLength) return true;
						String srcImageFileName = entryName.substring(pathLength);
						if (wanted.contains(srcImageFileName)) {
							try (java.io.InputStream is = opener.open()) {
								this.writeArchiveImage(srcImageFileName, is);
							}
						}
					} catch (IllegalArgumentException | IndexOutOfBoundsException e) {
						System.err.println("Skipping suspicious archive entry: " + e.getMessage());
						// 疑わしいエントリはスキップ
					}
					return true;
				});
			}
		}
		
		//エラーがなければ100%
		if (this.jProgressBar != null) this.jProgressBar.setValue(this.jProgressBar.getMaximum());

		//ここまで到達したら出力は完走している
		completed = true;

		} catch (Exception e) {
			//ログは投げた先（convertFile）が 1 回だけ出す。ここでも出すと同じトレースが 2 回出た（internal #77）
			writeError = e;
		} finally {
			//入力ストリームを閉じる（キャンセル・途中例外で未クローズのまま残ると
			//Windows では入力ファイルがロックされ削除・再変換に失敗する）
			//成功経路では既に閉じられているが Reader.close() は冪等
			if (src != null) {
				try {
					src.close();
				} catch (Exception e) {
					//入力側のクローズ失敗は出力の成否とは無関係なので警告に留める
					logger.warn("入力ストリームのクローズに失敗", e);
				}
			}
			try {
			//ePub3出力ファイルを閉じる
			if (zos != null) zos.close();
			} catch (Exception e) {
				//ZipOutputStream.close() は central directory の書き出しを含むため
				//失敗は EPUB の破損を意味する。警告で済ませず失敗として扱う
				logger.warn("EPUB 出力ストリームのクローズに失敗", e);
				if (writeError == null) writeError = e;
				else writeError.addSuppressed(e);
			}
			//メンバ変数解放
			this.velocityContext = null;
			this.bookInfo = null;
			this.imageInfoReader = null;
		}
		} finally {
			//未完走なら出力途中の壊れた EPUB を残さない
			//（zos.close() 後に削除する。Windows ではオープン中のファイルは削除できない）
			//キャンセルは本文出力途中の return で抜けるため、外側 finally に置く必要がある
			//outputOpened で「今回の実行が作ったファイル」に限定し、
			//出力先を開く前に失敗したケースで既存の EPUB を消さないようにする
			if (partFile != null && completed && writeError == null) {
				//完走したら置き換える。前の本の権限を引き継ぐ（一時ファイルの既定の権限にしない。HeadlessWebConversion と同じ）
				try {
					if (epubFile.exists()) {
						try {
							Files.setPosixFilePermissions(partFile.toPath(), Files.getPosixFilePermissions(epubFile.toPath()));
						} catch (UnsupportedOperationException | IOException e) {
							/* 意図的: POSIX でない（Windows）なら何もしない */
						}
					}
					try {
						Files.move(partFile.toPath(), epubFile.toPath(),
							java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
					} catch (java.nio.file.AtomicMoveNotSupportedException e) {
						Files.move(partFile.toPath(), epubFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
					}
				} catch (Exception e) {
					//置き換えられない（Windows で本が開かれているなど）。前の本はそのまま。理由と、前の本が残ったことを言う
					//（例外の文だけだと「一時ファイル -> 本」のパスしか出なかった）
					writeError = new IOException("EPUB を置き換えられませんでした（ほかのアプリで開かれていませんか）。前のファイルはそのままです : "
						+ epubFile.getPath() + " (" + e + ")", e);
				}
			}
			if (partFile != null && partFile.exists()) {
				//未完走・置き換えの失敗: 書きかけを残さない。前からある EPUB には触らない
				try {
					Files.deleteIfExists(partFile.toPath());
					if (outputOpened && !completed) {
						//消したのは書きかけだけ。同じ名前の前の本があれば、それは残っている
						LogAppender.println((this.canceled ? "中止したため出力途中のファイルを削除しました : "
							: "出力途中のファイルを削除しました : ")+epubFile.getPath()
							+ (epubFile.exists() ? "（前のファイルはそのままです）" : ""));
					}
				} catch (Exception e) {
					logger.warn("出力途中ファイルの削除に失敗: {}", partFile, e);
				}
			}
		}
		if (writeError != null) throw writeError;
	}
	
	/** アーカイブ内の画像を出力 */
	void writeArchiveImage(String srcImageFileName, InputStream is) throws IOException
	{
		srcImageFileName = imageInfoReader.correctExt(srcImageFileName); //拡張子修正
		ImageInfo imageInfo = imageInfoReader.getImageInfo(srcImageFileName);
		//Zip内テキストの場合はidと出力ファイル名が登録されていなければ出力しない。
		if (imageInfo != null) {
			if (imageInfo.getId() != null) {
				//回転チェック
				if ((double)imageInfo.getWidth()/imageInfo.getHeight() >= (double)this.dispW/this.dispH) {
					if (this.rotateAngle != 0 && this.dispW < this.dispH && (double)imageInfo.getHeight()/imageInfo.getWidth() < (double)this.dispW/this.dispH) { //縦長画面で横長
						imageInfo.rotateAngle = this.rotateAngle;
					}
				} else {
					if (this.rotateAngle != 0 && this.dispW > this.dispH && (double)imageInfo.getHeight()/imageInfo.getWidth() > (double)this.dispW/this.dispH) { //横長画面で縦長
						imageInfo.rotateAngle = this.rotateAngle;
					}
				}
				//Zip,Rarからの直接読み込みは失敗するので一旦バイト配列にする
				ByteArrayOutputStream baos = new ByteArrayOutputStream();
				byte[] buf = new byte[16384];
				int len;
				while ((len = is.read(buf)) > 0) {
					baos.write(buf, 0, len);
				}
				byte[] bytes = baos.toByteArray();
				baos.close();
				this.writeImageBytes(srcImageFileName, imageInfo, bytes);
			}
			if (this.canceled) return;
			if (this.jProgressBar != null) this.jProgressBar.setValue(this.jProgressBar.getValue()+10);
		}
	}
	
	/** 画像のバイト列を本に書く。PNG に直す画像（BMP）は元の形式のまま写さず、読み直して PNG で書く（internal #77）。
	 * 読めない・書けないときは、{@link #putImageEntry} の決まりで、外すか代わりの透明な画像を入れる */
	void writeImageBytes(String srcImageFileName, ImageInfo imageInfo, byte[] bytes) throws IOException
	{
		//PNG に直す画像（BMP）の元のバイト列は ext の形式ではないので、写して戻さない
		//画像だけの本は、画像をページと OPF より先に書くので外せる。本文の本は挿絵のページと OPF を書き終えている
		this.putImageEntry(imageInfo, srcImageFileName, imageInfo.isReencode() ? null : bytes, this.bookInfo != null && this.bookInfo.imageOnly, out -> {
			if (!imageInfo.isReencode()) {
				this.writeImage(new ByteArrayInputStream(bytes), out, imageInfo);
				return;
			}
			BufferedImage decoded = normalizeForPage(readOrUnreadable(bytes, srcImageFileName));
			LogAppender.println("画像形式変換: "+srcImageFileName+" → "+imageInfo.getOutFileName());
			this.writeImage(decoded, out, imageInfo);
		});
	}
	
	/** 入力のせいで本にできない（読める画像が 1 枚も無いなど）。想定内なので、受けた側はトレースを出さずにメッセージだけ出す（internal #77） */
	public static class NotConvertibleException extends IOException
	{
		private static final long serialVersionUID = 1L;
		public NotConvertibleException(String message) { super(message); }
	}
	
	/** 画像が読めない（壊れている）こと。想定内なので、ログはトレース無しの 1 行にする */
	static class UnreadableImageException extends IOException
	{
		private static final long serialVersionUID = 1L;
		UnreadableImageException(String name, Throwable cause) { super("画像が読み込めません: "+name, cause); }
	}
	
	/** 画像を読む。読めなければ UnreadableImageException。
	 * 画素数で上限は設けない（大きな正しいスキャンを白くしない）。この 1 枚を読むのにメモリが尽きたら、読めない画像として扱う */
	static BufferedImage readOrUnreadable(byte[] bytes, String name) throws UnreadableImageException
	{
		BufferedImage image = null;
		Throwable cause = null;
		try { image = ImageUtils.readImage(null, new ByteArrayInputStream(bytes)); }
		catch (Exception | OutOfMemoryError e) { cause = e; } //この 1 枚の読み込みで尽きたメモリは、外せば戻る
		if (image == null) throw new UnreadableImageException(name, cause);
		return image;
	}
	
	/** 読めない画像の代わりに入れる、同じ縦横比の画像。大きすぎる寸法（壊れたヘッダ）は縮める。
	 * 挿絵は透明（白は夜の配色で黒い紙面に白い四角が出る）。表紙は白（透明だと本棚で題名も無い空のカードになる。Thorium）。
	 * JPEG は透過を持てないので、どちらも白になる（書くときに白地へ重なる） */
	static BufferedImage placeholderImage(int width, int height, boolean opaque)
	{
		double scale = Math.min(1, Math.sqrt(4000000.0/Math.max(1, (long)width*height)));
		int w = Math.max(1, (int)Math.round(Math.max(1, width)*scale));
		int h = Math.max(1, (int)Math.round(Math.max(1, height)*scale));
		if (!opaque) return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); //全画素が透明
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D g = image.createGraphics();
		try {
			g.setColor(java.awt.Color.WHITE);
			g.fillRect(0, 0, w, h);
		} finally { g.dispose(); }
		return image;
	}
	
	/** 形式を直す画像（BMP・Kindle の表紙）を、縮小・回転の道が扱える形にそろえる。
	 * それらの道はパレットを保たない（1〜4 ビットは灰色 16 段の表に、回転は既定の表に替わる）し、TYPE_CUSTOM の回転は作れない。
	 * <ul><li>白と黒 2 色のパレット（白黒の読み取り）は、そのまま（小さい 1 ビットの PNG のまま。回転の既定の表も白黒）
	 * <li>灰色だけのパレットは TYPE_BYTE_GRAY（灰色の段を保ったまま小さい）
	 * <li>色のあるパレット・透明・ほかの型は、白地の TYPE_INT_RGB（全部透明の BMP が白紙のページにならない）</ul> */
	static BufferedImage normalizeForPage(BufferedImage image)
	{
		int type = image.getType();
		if (type == BufferedImage.TYPE_INT_RGB || type == BufferedImage.TYPE_3BYTE_BGR || type == BufferedImage.TYPE_BYTE_GRAY) return image;
		int target = BufferedImage.TYPE_INT_RGB;
		if (image.getColorModel() instanceof java.awt.image.IndexColorModel && !image.getColorModel().hasAlpha()) {
			java.awt.image.IndexColorModel palette = (java.awt.image.IndexColorModel)image.getColorModel();
			boolean gray = true;
			boolean blackWhite = palette.getMapSize() <= 2;
			for (int i = 0; i < palette.getMapSize(); i++) {
				int r = palette.getRed(i);
				if (r != palette.getGreen(i) || r != palette.getBlue(i)) { gray = false; break; }
				if (r != 0 && r != 255) blackWhite = false;
			}
			if (gray && blackWhite && type == BufferedImage.TYPE_BYTE_BINARY) return image;
			if (gray) {
				//drawImage で TYPE_BYTE_GRAY に描くと、色空間の変換で灰色が明るくずれる（136 が 193 になった）。表の値をそのまま写す
				BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
				java.awt.image.Raster src = image.getRaster();
				java.awt.image.WritableRaster dst = out.getRaster();
				int[] row = new int[image.getWidth()];
				for (int y = 0; y < image.getHeight(); y++) {
					src.getSamples(0, y, image.getWidth(), 1, 0, row);
					for (int x = 0; x < row.length; x++) row[x] = palette.getRed(row[x]);
					dst.setSamples(0, y, image.getWidth(), 1, 0, row);
				}
				return out;
			}
		}
		BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), target);
		java.awt.Graphics2D g = out.createGraphics();
		try {
			g.setColor(java.awt.Color.WHITE);
			g.fillRect(0, 0, image.getWidth(), image.getHeight());
			g.drawImage(image, 0, 0, null);
		} finally { g.dispose(); }
		return out;
	}
	
	/** タイトルページの表示文字数を返す
	 * ルビのrt/rpの中身と全タグを除去し、外字img・文字実体参照は1文字として数える */
	static int displayTextLength(String html)
	{
		if (html == null) return 0;
		String text = html.replaceAll("<rt[^>]*>.*?</rt>", "").replaceAll("<rp[^>]*>.*?</rp>", "");
		text = text.replaceAll("<img[^>]*>", "〓");
		text = text.replaceAll("<[^>]+>", "");
		text = text.replaceAll("&[#a-zA-Z0-9]{1,9};", "〓");
		return text.codePointCount(0, text.length());
	}

	/** 画像を out へ書く処理（加工が失敗すると投げる） */
	@FunctionalInterface
	interface ImageEncode { void writeTo(OutputStream out) throws IOException; }
	
	/** 画像の項目を書く。加工（縮小・回転・余白除去・コントラスト）はバッファに書き、できたときだけ項目を開く。
	 * 項目を開いてから加工すると、失敗したとき空か途中までの画像が OPF に載ったまま残った（MED-004・PKG-021。internal #64）。
	 * 加工が投げたか、何も書かなかったら、raw（元のバイト列。出力の形式のまま写せる物だけ渡す）を写す＝加工しない設定と同じ物になる。
	 * 本文の本では挿絵のページを先に書いているので、回転のつもりで組んだページに回していない画像が入る（壊れた画像なので、見た目は諦める）。
	 * raw が無いとき、droppable なら書かずに外す（id を外して imageInfos から除き、false を返す。ページと OPF より先に書く画像だけ）。
	 * 外せない（ページや OPF が既に指している）なら、同じ縦横比の透明な画像を入れる（項目の無い画像や空の画像を OPF に残さない）。 */
	boolean putImageEntry(ImageInfo imageInfo, String srcName, byte[] raw, boolean droppable, ImageEncode encode) throws IOException
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Exception failure = null;
		try {
			encode.writeTo(out);
			if (out.size() == 0) failure = new IOException("画像が空になりました");
		} catch (UnreadableImageException e) {
			failure = e;
			//壊れた画像は想定内なので、トレースは出さない
			logger.warn("{} ({})", e.getMessage(), String.valueOf(e.getCause()));
		} catch (IOException e) {
			failure = e;
			//壊れた画像は想定内なので、トレースは出さない
			logger.warn("画像の加工に失敗: {} ({})", imageInfo.getOutFileName(), e.toString());
		} catch (RuntimeException e) {
			failure = e;
			//加工の側の不具合かもしれないので、トレースを残す
			logger.error("画像の加工に失敗: {}", imageInfo.getOutFileName(), e);
		}
		if (failure != null) {
			//利用者に見せる名前は元のファイル名。なぜ書けなかったか（読めない／加工できない）も分ける
			String why = failure instanceof UnreadableImageException ? "画像が読み込めないので" : "画像を加工できないので";
			if (raw == null && droppable) {
				LogAppender.error(why+"外します : "+srcName);
				imageInfo.setId(null);
				imageInfo.setIsCover(false);
				this.imageInfos.remove(imageInfo);
				return false;
			}
			imageInfo.rotateAngle = 0;
			if (raw == null) {
				//ログは実際に入れる物を言う（JPEG は透明にできない）
				boolean opaque = imageInfo.getIsCover() || imageInfo.getExt().startsWith("jp");
				LogAppender.error(why+(opaque ? "代わりに白い画像を入れます : " : "代わりに透明な画像を入れます : ")+srcName);
				//代わりの画像の書き出しが投げると、OPF とページが指す画像が無いまま残る。png・gif は透明のまま、jpeg は白地に重ねて書ける
				out.reset();
				BufferedImage blank = placeholderImage(imageInfo.getWidth(), imageInfo.getHeight(), opaque);
				ImageUtils.writeImage(null, blank, out, imageInfo, this.jpegQuality, null, 0, 0, 0, this.dispW, this.dispH, 0, 0, 0, 0, 0, 0);
				raw = out.toByteArray();
			} else {
				LogAppender.println("[WARN] 画像を加工できないので元のまま入れます : "+srcName);
				imageInfo.setOutWidth(imageInfo.getWidth());
				imageInfo.setOutHeight(imageInfo.getHeight());
			}
		}
		zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+IMAGES_PATH+imageInfo.getOutFileName()));
		if (failure != null) zos.write(raw);
		else out.writeTo(zos);
		zos.closeArchiveEntry();
		return true;
	}
	
	/** 表紙画像を出力 編集済の画像なのでリサイズしない */
	void writeCoverImage(BufferedImage srcImage, OutputStream zos, ImageInfo imageInfo) throws IOException
	{
		imageInfo.rotateAngle = 0; //回転させない
		ImageUtils.writeImage(null, srcImage, zos,imageInfo, this.jpegQuality, this.gammaOp,
				0, 0, 0, this.dispW, this.dispH,
				0, 0, 0, 0, 0, 0);
	}
	/** 表紙画像を出力 */
	void writeCoverImage(InputStream is, OutputStream zos, ImageInfo imageInfo) throws IOException
	{
		imageInfo.rotateAngle = 0; //回転させない
		ImageUtils.writeImage(is, null, zos,imageInfo, this.jpegQuality, this.gammaOp,
				0, this.coverW, this.coverH, this.dispW, this.dispH,
				0, 0, 0, 0, 0, 0);
	}
	/** 画像を出力 */
	void writeImage(InputStream is, OutputStream zos, ImageInfo imageInfo) throws IOException
	{
		ImageUtils.writeImage(is, null, zos, imageInfo, this.jpegQuality, this.gammaOp,
				this.maxImagePixels, this.maxImageW, this.maxImageH, this.dispW, this.dispH,
				this.autoMarginLimitH, this.autoMarginLimitV, this.autoMarginWhiteLevel, this.autoMarginPadding, this.autoMarginNombre, this.autoMarginNombreSize);
	}
	/** 画像を出力 */
	void writeImage(BufferedImage srcImage, OutputStream zos, ImageInfo imageInfo) throws IOException
	{
		ImageUtils.writeImage(null, srcImage, zos, imageInfo, this.jpegQuality, this.gammaOp,
				this.maxImagePixels, this.maxImageW, this.maxImageH, this.dispW, this.dispH,
				this.autoMarginLimitH,  this.autoMarginLimitV, this.autoMarginWhiteLevel, this.autoMarginPadding, this.autoMarginNombre, this.autoMarginNombreSize);
	}
	
	/** 本文を出力する */
	void writeSections(AozoraEpub3Converter converter, BufferedReader src, BufferedWriter bw, File srcFile, String srcExt, ZipArchiveOutputStream zos) throws Exception
	{
		//this.startSection(0, bookInfo.startMiddle);
		
		//ePub3変換して出力
		//改ページ時にnextSection() を、画像出力時にgetImageFilePath() 呼び出し
		converter.vertical = bookInfo.vertical;
		//表題の後に空行が無く、本文の先頭が表題の塊に飲まれた（監査 35）。読み方は変えずに、直し方を添えて知らせる。
		//表題ページの設定と確認画面での読み直しが済んだここで見る（塊が本文に残る設定なら何も消えていない）
		if (bookInfo.titleBlockRunOnLine != -1 && bookInfo.titleBlockLeavesBody()) {
			LogAppender.warn(bookInfo.titleBlockRunOnLine, "表題・著者の後に空行がありません", bookInfo.titleBlockRunOnDesc());
		}
		converter.convertTextToEpub3(bw, src, bookInfo);
		bw.flush();
		
		//本文の行が 1 つも無いと節が開かれていない（表題の後に空行が無く、短い本文が全部表題の塊として
		//読まれたときなど）。そのまま閉じると zip の項目が無いまま書いて変換全体が落ちていたので、空の節を開く（監査 35）
		if (this.sectionIndex == 0) {
			//空の本を黙って作らない
			LogAppender.println("[WARN] 本文がありませんでした。表題の後に空行が無いと、先頭の数行は表題・著者として読まれます。"+BookInfo.TITLE_BLOCK_ADVICE);
			this.startSection(0, PageBreakType.PAGE_NORMAL, PageBreakType.IMAGE_PAGE_NONE, null);
		}
		this.endSection();
	}
	
	/** 次のチャプター用のZipArchiveEntryに切替え 
	 * チャプターのファイル名はcpaterFileNamesに追加される (0001)
	 * @throws IOException */
	public void nextSection(BufferedWriter bw, int lineNum, int pageType, int imagePageType, String srcImageFilePath) throws IOException
	{
		//タイトル置き換え時は出力しない
		if (this.sectionIndex >0) {
			bw.flush();
			this.endSection();
		}
		this.startSection(lineNum, pageType, imagePageType, srcImageFilePath);
	}
	/** セクション開始. 
	 * @throws IOException */
	void startSection(int lineNum, int pageType, int imagePageType, String srcImageFilePath) throws IOException
	{
		this.sectionIndex++;
		String sectionId = decimalFormat.format(this.sectionIndex);
		//package.opf用にファイル名
		SectionInfo sectionInfo = new SectionInfo(sectionId);
		//次の行が単一画像なら画像専用指定
		switch (imagePageType) {
		case PageBreakType.IMAGE_PAGE_W:
			//幅100％指定
			sectionInfo.setImagePage(true);
			sectionInfo.setImageFitW(true);
			break;
		case PageBreakType.IMAGE_PAGE_H:
			//高さ100%指定
			sectionInfo.setImagePage(true);
			sectionInfo.setImageFitH(true);
			break;
		case PageBreakType.IMAGE_PAGE_NOFIT:
			sectionInfo.setImagePage(true);
			break;
		}
		if (pageType == PageBreakType.PAGE_MIDDLE) sectionInfo.setMiddle(true);
		else if (pageType == PageBreakType.PAGE_MIDDLE_TABLE) { sectionInfo.setMiddle(true); sectionInfo.setMiddleTable(true); }
		else if (pageType == PageBreakType.PAGE_MIDDLE_WRAP) sectionInfo.setMiddle(true);
		else if (pageType == PageBreakType.PAGE_BOTTOM) sectionInfo.setBottom(true);
		//縦書きの短い左右中央は、横書きの親の中に縦書きのブロックを置く (Kindleは従来の表組み 監査34)
		sectionInfo.setHltr(sectionInfo.isMiddle() && !sectionInfo.isMiddleTable() && !sectionInfo.isImagePage()
				&& this.bookInfo != null && this.bookInfo.vertical && !this.isKindle);
		//1列に収まらない行のある節は、縦書きのブロックの高さを決めて折り返す (横書きの親のときだけ。Kindle・横書きは表組み)
		sectionInfo.setMiddleWrap(sectionInfo.isHltr() && pageType == PageBreakType.PAGE_MIDDLE_WRAP);
		this.sectionInfos.add(sectionInfo);
		//セクション開始は名称がnullなので改ページ処理で文字列が設定されなければ出力されない 階層レベルは1
		//this.addChapter(null, null, 1);
		
		this.zos.putArchiveEntry(new ZipArchiveEntry(OPS_PATH+XHTML_PATH+sectionId+".xhtml"));
		
		//ヘッダ出力
		BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
		//出力開始するセクションに対応したSectionInfoを設定
		this.velocityContext.put("sectionInfo", sectionInfo);
		mergeTemplate(this.templatePath+OPS_PATH+XHTML_PATH+XHTML_HEADER_VM, bw);
		bw.flush();
	}
	/** セクション終了. 
	 * @throws IOException */
	void endSection() throws IOException
	{
		//フッタ出力
		BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(zos, "UTF-8"));
		mergeTemplate(this.templatePath+OPS_PATH+XHTML_PATH+XHTML_FOOTER_VM, bw);
		bw.flush();
		
		this.zos.closeArchiveEntry();
	}
	/** 章を追加 */
	public void addChapter(String chapterId, String name, int chapterLevel)
	{
		addChapter(chapterId, name, chapterLevel, false, false);
	}
	/**
	 * @param pageBreakLine 見出しではなく、改ページの後の本文の行から作った項目なら true
	 * @param autoLine 注記ではなく、章の名前や数字の形から自動で拾った項目なら true
	 */
	public void addChapter(String chapterId, String name, int chapterLevel, boolean pageBreakLine, boolean autoLine)
	{
		SectionInfo sectionInfo = this.sectionInfos.get(this.sectionInfos.size() - 1);
		ChapterInfo chapterInfo = new ChapterInfo(sectionInfo.sectionId, chapterId, name, chapterLevel);
		chapterInfo.pageBreakLine = pageBreakLine;
		chapterInfo.autoLine = autoLine;
		this.chapterInfos.add(chapterInfo);
	}
	/** 追加済の章の名称を変更 */
	/*public void updateChapterName(String name)
	{
		this.chapterInfos.lastElement().setChapterName(name);
	}
	/** 最後の章の情報を返却 */
	/*public ChapterInfo getLastChapterInfo()
	{
		if (this.chapterInfos.size() == 0) return null;
		return this.chapterInfos.lastElement();
	}*/
	
	/** 外字用フォントを追加 */
	public void addGaijiFont(String className, File gaijiFile)
	{
		if (this.gaijiNameSet.contains(className)) return;
		this.vecGaijiInfo.add(new GaijiInfo(className, gaijiFile));
		this.gaijiNameSet.add(className);
	}
	
	/** 連番に変更した画像ファイル名を返却.
	 * 重複していたら前に出力したときの連番ファイル名を返す
	 * 返り値はxhtmlからの相対パスにする (../images/0001.jpg)
	 * 変更前と変更後のファイル名はimageFileNamesに格納される (images/0001.jpg)
	 * @return 画像タグを出力しない場合はnullを返す
	 * @throws IOException 
	 *  */
	public String getImageFilePath(String srcImageFileName, int lineNum) throws IOException
	{
		boolean isCover = false;
		
		ImageInfo imageInfo = this.imageInfoReader.getImageInfo(srcImageFileName);
		//拡張子修正
		if (imageInfo == null) {
			//画像があるかチェック
			String altImageFileName = this.imageInfoReader.correctExt(srcImageFileName);
			imageInfo = this.imageInfoReader.getImageInfo(altImageFileName);
			if (imageInfo != null) {
				LogAppender.warn(lineNum, "画像拡張子変更", srcImageFileName);
				srcImageFileName = altImageFileName;
			}
		}
		this.imageIndex++; //0001から開始 (本文内の順番に合せるため、ファイルが無くてもカウント)
		if (imageInfo != null) {
			String imageId = imageInfo.getId();
			//画像は未だ出力されていない
			if (imageId == null) {
				imageId = decimalFormat.format(this.imageIndex);
				this.imageInfos.add(imageInfo);
				this.outImageFileNames.add(srcImageFileName);
				if (this.imageIndex-1 == this.bookInfo.coverImageIndex) {
					//imageInfo.setIsCover(true);
					isCover = true;
				}
			}
			//EPUB に書けない形式（BMP）の挿絵は PNG に直して書く。前は .bmp のまま入り、RSC-032 になっていた（internal #77）
			String outImageFileName = imageId+"."+imageInfo.settleOutFormat(false);
			imageInfo.setId(imageId);
			imageInfo.setOutFileName(outImageFileName);
			
			//先頭に表紙ページ移動の場合でカバーページならnullを返して本文中から削除
			if (bookInfo.insertCoverPage && isCover) return null;
			return "../"+IMAGES_PATH+outImageFileName;
		} else {
			LogAppender.warn(lineNum, "画像ファイルなし", srcImageFileName);
		}
		return null;
	}
	
	public boolean isCoverImage()
	{
		return (this.imageIndex == this.bookInfo.coverImageIndex); 
	}
	
	/** 現在の出力済画像枚数を返す 0なら未出力 */
	public int getImageIndex()
	{
		return this.imageIndex;
	}
	
	/** 画像が単一ページ画像にできるかチェック
	 * @param srcFilePath テキスト内の画像相対パス文字列
	 * @throws IOException */
	public int getImagePageType(String srcFilePath, int tagLevel, int lineNum, boolean hasCaption)
	{
		try {
			ImageInfo imageInfo = this.imageInfoReader.getImageInfo(srcFilePath);
			//拡張子修正
			if (imageInfo == null) imageInfo = this.imageInfoReader.getImageInfo(this.imageInfoReader.correctExt(srcFilePath));
			
			if (imageInfo == null) return PageBreakType.IMAGE_PAGE_NONE;
			
			float imageOrgWidth = imageInfo.getWidth();
			float imageOrgHeight = imageInfo.getHeight();
			float imageWidth = imageOrgWidth;
			float imageHeight = imageOrgHeight;
			if (this.imageScale > 0) {
				imageWidth *= imageScale;
				imageHeight *= imageScale;
			}
			
			//回り込みサイズ以下
			if (this.imageFloatType != 0 &&
				(imageOrgWidth >= 64 || imageOrgHeight >= 64) &&
				imageOrgWidth <= this.imageFloatW && imageOrgHeight <= this.imageFloatH) {
				if (this.imageFloatType==1) {
					if (imageWidth > dispW) return PageBreakType.IMAGE_INLINE_TOP_W;
					return PageBreakType.IMAGE_INLINE_TOP;
				} else {
					if (imageWidth > dispW) return PageBreakType.IMAGE_INLINE_BOTTOM_W;
					return PageBreakType.IMAGE_INLINE_BOTTOM;
				}
			}
			//指定サイズ以下なら単ページ化 (タグ外かつキャプションが無い場合のみ)
			if (imageOrgWidth >= this.singlePageWidth || imageOrgWidth >= singlePageSizeW && imageOrgHeight >= singlePageSizeH) {
				if (tagLevel == 0) {
					if (!hasCaption) {
						if (imageWidth <= this.dispW && imageHeight < this.dispH) {
							//画面より小さい場合
							if (!this.fitImage) return PageBreakType.IMAGE_PAGE_NOFIT;
						} else {
							//画面より大きく、サイズ指定無し
							if (this.imageSizeType == SectionInfo.IMAGE_SIZE_TYPE_AUTO) return PageBreakType.IMAGE_PAGE_NOFIT;
						}
						//拡大または縮小指定
						//画面より横長
						if (imageWidth/imageHeight > (double)this.dispW/this.dispH) {
							if (this.rotateAngle != 0 && this.dispW < this.dispH && imageWidth > imageHeight*1.1) { //縦長画面で110%以上横長
								imageInfo.rotateAngle = this.rotateAngle;
								if (imageHeight/imageWidth > (double)dispW/dispH) return PageBreakType.IMAGE_PAGE_W; //回転後画面より横長
								return PageBreakType.IMAGE_PAGE_H;
							} else {
								return PageBreakType.IMAGE_PAGE_W;
							}
						}
						//画面より縦長
						else {
							if (this.rotateAngle != 0 && this.dispW > this.dispH && imageWidth*1.1 < imageHeight) { //横長画面で110%以上縦長
								imageInfo.rotateAngle = this.rotateAngle;
								if (imageHeight/imageWidth > (double)dispW/dispH) return PageBreakType.IMAGE_PAGE_W; //回転後画面より横長
								return PageBreakType.IMAGE_PAGE_H;
							} else {
								return PageBreakType.IMAGE_PAGE_H;
							}
						}
					} else {
						LogAppender.warn(lineNum, "キャプションがあるため画像単ページ化されません");
					}
				} else {
					LogAppender.warn(lineNum, "タグ内のため画像単ページ化できません");
				}
			}
			
			//単ページ化も回り込みもない
			if (imageWidth > dispW) { //横がはみ出している
				if (imageWidth/imageHeight > (double)dispW/dispH) return PageBreakType.IMAGE_INLINE_W;
				else return PageBreakType.IMAGE_INLINE_H; //縦の方が長い
			}
			if (imageHeight > dispH) return PageBreakType.IMAGE_INLINE_H; //縦がはみ出している


		} catch (Exception e) {
			logger.warn("画像ページ判定でエラーが発生", e);
		}
		return PageBreakType.IMAGE_PAGE_NONE;
	}
	
	/** 画像の画面内の比率を取得 表示倍率指定反映後
	 * @return 画面幅にタイする表示比率% 倍率1の場合は0 小さい画像は-1を返す */
	public double getImageWidthRatio(String srcFilePath, boolean hasCaption)
	{
		//0なら無効
		if (this.imageScale == 0) return 0;
		
		double ratio = 0;
		try {
			ImageInfo imageInfo = this.imageInfoReader.getImageInfo(srcFilePath);
			if (imageInfo != null) {
				//外字や数式は除外 行方向に64px以下
				if (this.bookInfo.vertical) {
					if (imageInfo.getWidth() <= 64) return -1;
				} else if (imageInfo.getHeight() <= 64) return -1;
				
				//回転時は縦横入れ替え
				int imgW = imageInfo.getWidth();
				int imgH = imageInfo.getHeight();
				if (imageInfo.rotateAngle == 90 || imageInfo.rotateAngle == 270) {
					imgW = imageInfo.getHeight();
					imgH = imageInfo.getWidth();
				}
				double wRatio = (double)imgW/this.dispW*this.imageScale*100;
				double hRatio = (double)imgH/this.dispH*this.imageScale*100;
				//縦がはみ出ている場合は調整
				if (hasCaption) {
					//キャプションがある場合は高さを90%にする
					if (hRatio >= 90) {
						wRatio *= 100/hRatio;
						wRatio *= 0.9;
					}
				} else if (hRatio >= 100) {
					wRatio *= 100/hRatio;
					
				}
				ratio = wRatio;
			}
		} catch (Exception e) {
			logger.warn("画像比率計算でエラーが発生: {}", srcFilePath, e);
		}
		return Math.min(100, ratio);
	}
	
	/** Kindleかどうかを設定 Kindleなら例外処理を行う */
	public void setIsKindle(boolean isKindle)
	{
		this.isKindle = isKindle;
		
	}
	
	/** 外字フォントファイルが格納されているテンプレートパスを取得 */
	public String getGaijiFontPath()
	{
		return GAIJI_PATH;
	}
	
	/**
	 * Path Traversal 脆弱性対策
	 * ZipEntry のパス名から安全なファイル名を抽出する
	 * @param entryName ZipEntry の名前
	 * @return 正規化されたファイル名
	 * @throws IllegalArgumentException パストラバーサル攻撃が検出された場合
	 */
	static String sanitizeArchiveEntryName(String entryName) throws IllegalArgumentException
	{
		if (entryName == null || entryName.isEmpty()) {
			throw new IllegalArgumentException("Entry name cannot be null or empty");
		}
		
		// 絶対パスの検出
		if (entryName.startsWith("/") || entryName.startsWith("\\")) {
			throw new IllegalArgumentException("Absolute path detected in archive entry: " + entryName);
		}
		
		// パストラバーサル攻撃の検出
		if (entryName.contains("..") || entryName.contains("~") || entryName.contains("$")) {
			throw new IllegalArgumentException("Path traversal attempt detected: " + entryName);
		}
		
		// バックスラッシュをスラッシュに統一
		String normalized = entryName.replace("\\", "/");
		
		// ダブルスラッシュを単一スラッシュに
		while (normalized.contains("//")) {
			normalized = normalized.replace("//", "/");
		}
		
		return normalized;
	}
	
}
