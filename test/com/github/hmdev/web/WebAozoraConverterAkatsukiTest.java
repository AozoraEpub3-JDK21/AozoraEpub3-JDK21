package com.github.hmdev.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.BufferedWriter;
import java.io.File;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.junit.Assume;
import org.junit.Test;

import com.github.hmdev.web.ExtractInfo.ExtractId;

/**
 * 暁（アカツキ）の 2026-12 の作り直し（internal #88）。
 * 目次と本文の選び方が変わり、本文とあらすじは &lt;br&gt; を使わず、生の改行と white-space: pre-line で行を分けるようになった。
 * 改行を消していたので、一話がひと続きの段落になっていた
 */
public class WebAozoraConverterAkatsukiTest {

	private static final String TOC_URL = "https://www.akatsuki-novels.com/stories/index/novel_id~1";
	private static final String EP_URL = "https://www.akatsuki-novels.com/stories/view/10/novel_id~1";

	/** 2026-12-04 の目次のページの作りを縮めたもの */
	private static final String TOC = "<main id=\"main\"><article><header>"
		+ "<div class=\"flex\"><h1 class=\"min-w-0 text-xl font-bold\">作品の名前</h1></div>"
		+ "<p class=\"mt-1 text-sm text-muted\">\n    <a href=\"/users/someone\" class=\"hover:text-brand-600\">書いた人</a>\n  </p>\n"
		+ "<p class=\"mt-3 whitespace-pre-line text-sm\">あらすじの一行目\n\n二行目</p>"
		+ "</header>"
		+ "<ol class=\"mt-3\"><li class=\"pt-4 pb-1 text-sm font-bold\">本編</li>"
		//話のリンクの無い行に span > span があっても、日付の数がずれない
		+ "<li class=\"note\"><span><span>お知らせ</span></span></li>"
		+ episodeItem(10, "一話", "2026年12月1日")
		+ episodeItem(11, "二話", "2026年12月2日")
		+ "</ol></article></main>";

	private static String episodeItem(int id, String title, String date) {
		return "<li class=\"flex\">\n<span class=\"flex min-w-0\">\n<span class=\"w-8\">\n1\n</span>\n"
			+ "<a href=\"/stories/view/" + id + "/novel_id~1\" class=\"min-w-0\">\n" + title + "\n</a>\n</span>\n"
			+ "<span class=\"flex flex-wrap\">\n<span>398文字（約1分）</span>\n<span>" + date + "</span>\n</span>\n</li>";
	}

	/** 2026-12-04 の話のページの作りを縮めたもの */
	private static final String EPISODE = "<main id=\"main\"><article class=\"reading-column pb-16\">"
		+ "<nav><a href=\"/stories/index/novel_id~1\">作品の名前</a></nav>"
		+ "<div class=\"mt-2\"><h1 class=\"min-w-0 text-xl font-bold\">一話</h1></div>"
		+ "<div class=\"whitespace-pre-line reading-body mt-6\">　一行目。\n「台詞」\n\n　空行の後。 </div>"
		+ "<h2>この話の評価</h2></article></main>";

	private static File webConfigPath() {
		Path here = Paths.get(".").toAbsolutePath().normalize();
		while (here != null && !Files.isDirectory(here.resolve("web"))) here = here.getParent();
		Assume.assumeTrue("web/ が見つからない", here != null);
		return here.resolve("web").toFile();
	}

	private static WebAozoraConverter converter() throws Exception {
		return new WebAozoraConverter("www.akatsuki-novels.com", webConfigPath());
	}

	private static String print(WebAozoraConverter c, Element e) throws Exception {
		Method m = WebAozoraConverter.class.getDeclaredMethod("printNode", BufferedWriter.class, org.jsoup.nodes.Node.class, boolean.class);
		m.setAccessible(true);
		StringWriter sw = new StringWriter();
		try (BufferedWriter bw = new BufferedWriter(sw)) {
			m.invoke(c, bw, e, false);
		}
		return sw.toString();
	}

	private static Element div(String html) {
		return Jsoup.parseBodyFragment(html).body().child(0);
	}

	@Test
	public void theTableOfContentsIsRead() throws Exception {
		WebAozoraConverter c = converter();
		Document doc = Jsoup.parse(TOC, TOC_URL);
		assertEquals("作品の名前", c.getExtractText(doc, c.queryMap.get(ExtractId.TITLE)));
		assertEquals("書いた人", c.getExtractText(doc, c.queryMap.get(ExtractId.AUTHOR)));
		Elements hrefs = c.getExtractElements(doc, c.queryMap.get(ExtractId.HREF));
		assertNotNull(hrefs);
		assertEquals(2, hrefs.size());
		assertEquals("https://www.akatsuki-novels.com/stories/view/11/novel_id~1", hrefs.get(1).absUrl("href"));
		Elements dates = c.getExtractElements(doc, c.queryMap.get(ExtractId.SUB_UPDATE));
		assertEquals(2, dates.size());
		assertEquals("2026年12月2日", dates.get(1).text());
	}

	@Test
	public void theSynopsisKeepsItsLines() throws Exception {
		WebAozoraConverter c = converter();
		Element d = c.getExtractFirstElement(Jsoup.parse(TOC, TOC_URL), c.queryMap.get(ExtractId.DESCRIPTION));
		assertNotNull(d);
		assertEquals("あらすじの一行目\n\n二行目", print(c, d));
	}

	@Test
	public void theEpisodeBodyKeepsItsLines() throws Exception {
		WebAozoraConverter c = converter();
		Document doc = Jsoup.parse(EPISODE, EP_URL);
		assertEquals("一話", c.getExtractText(doc, c.queryMap.get(ExtractId.CONTENT_SUBTITLE)));
		Elements body = c.getExtractElements(doc, c.queryMap.get(ExtractId.CONTENT_ARTICLE));
		assertEquals(1, body.size());
		//行末の半角空白は pre-line の決まりで詰める。行頭の全角空白（字下げ）は残る。行頭の括弧には二分アキが付く（ほかのサイトと同じ）
		assertEquals("　一行目。\n［＃二分アキ］「台詞」\n\n　空行の後。", print(c, body.get(0)));
	}

	@Test
	public void newlinesAreStillDroppedWhereTheyAreNotKept() throws Exception {
		//改行を残す指定が無いところは今までどおり（なろうなどの HTML の折り返し）
		assertEquals("一行目二行目", print(converter(), div("<div>一行目\n二行目</div>")));
	}

	@Test
	public void theNearestWhiteSpaceRuleWins() throws Exception {
		WebAozoraConverter c = converter();
		assertEquals("上\n下", print(c, div("<div style=\"color: red; white-space: pre-wrap\">上\n下</div>")));
		assertEquals("上\n下", print(c, div("<pre>上\n下</pre>")));
		assertEquals("上下", print(c, div("<div class=\"whitespace-pre-line\"><span style=\"white-space: normal\">上\n下</span></div>")));
		assertEquals("上\n下", print(c, div("<div class=\"whitespace-pre-line\"><span>上\n下</span></div>")));
		//pre と pre-wrap は行末の半角空白も残す
		assertEquals("上 \n下", print(c, div("<pre>上 \n下</pre>")));
	}

	@Test
	public void indentationBetweenBlocksAddsNoBlankLines() throws Exception {
		//p・div の間の HTML の字下げは、改行を残す指定が無いときと同じ出力にする（p が改行を出す。空行を足さない）
		WebAozoraConverter c = converter();
		String inner = "\n  <p>一</p>\n  <p>二</p>\n";
		assertEquals(print(c, div("<div>" + inner + "</div>")), print(c, div("<div class=\"whitespace-pre-line\">" + inner + "</div>")));
	}

	@Test
	public void inlineAnnotationsCloseBeforeEachNewline() throws Exception {
		//文中の注記が行をまたぐと XHTML が壊れる。改行の前で閉じて、次の行で開き直す
		WebAozoraConverter c = converter();
		assertEquals("［＃取消線］一［＃取消線終わり］\n［＃取消線］二［＃取消線終わり］",
			print(c, div("<div class=\"whitespace-pre-line\"><s>一\n二</s></div>")));
		//<br> も同じ（改行を残す指定が無くても）
		assertEquals("［＃取消線］一［＃取消線終わり］\n［＃取消線］二［＃取消線終わり］",
			print(c, div("<div><s>一<br>二</s></div>")));
		//入れ子は内側から閉じ、外側から開く
		assertEquals("［＃取消線］［＃傍点］一［＃傍点終わり］［＃取消線終わり］\n［＃取消線］［＃傍点］二［＃傍点終わり］［＃取消線終わり］",
			print(c, div("<div><s><em class=\"emphasisDots\">一<br>二</em></s></div>")));
	}

	@Test
	public void spacesNextToInlineElementsStay() throws Exception {
		//pre-line で詰めるのは改行に接した空白だけ。文中の要素との間の空白は残す
		WebAozoraConverter c = converter();
		String firstLine = print(c, div("<div>前 <b>太</b> 後</div>"));
		assertEquals(firstLine + "\n次", print(c, div("<div class=\"whitespace-pre-line\">前 <b>太</b> 後 \n 次</div>")));
	}

	@Test
	public void aNewlineBeforeTheClosingTagIsNotALine() throws Exception {
		assertEquals("一\n二", print(converter(), div("<div class=\"whitespace-pre-line\">一\n二\n  </div>")));
	}

	@Test
	public void aBlankLineAfterABrStays() throws Exception {
		//br は塊ではない。ページでも br の改行と文字の改行が両方見える
		assertEquals("一\n\n二", print(converter(), div("<div class=\"whitespace-pre-line\">一<br>\n二</div>")));
	}

	@Test
	public void inheritFollowsTheParent() throws Exception {
		assertEquals("上\n下", print(converter(), div("<div class=\"whitespace-pre-line\"><span style=\"white-space: inherit\">上\n下</span></div>")));
		assertEquals("上下", print(converter(), div("<div class=\"whitespace-pre-line\"><span style=\"white-space: initial\">上\n下</span></div>")));
	}
}
