package com.github.hmdev.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.Assume;
import org.junit.Test;

import com.github.hmdev.web.ExtractInfo.ExtractId;

/**
 * FC2 小説の目次のページから、あらすじ（DESCRIPTION）を取る（internal #89）。
 * 2026-12 の作りでは「感想を読む/書く」のボタンも li.novel_comment で、あらすじの p.novel_comment より前にあるので、
 * .novel_comment:0 がボタンの文言を取っていた。
 * 変換はあらすじを getExtractFirstElement で取って書き出すので、試験も同じ入口で当てる
 */
public class WebAozoraConverterFc2DescriptionTest {

	private static final String BUTTON = "<ul class=\"comereview\"><li class=\"novel_comment\">"
		+ "<a href=\"/comment.php?mode=rd&amp;nid=1\" class=\"commentbtn\">感想を読む/書く</a></li>"
		+ "<li class=\"novel_review\"></li></ul>";

	private static File webConfigPath() {
		Path here = Paths.get(".").toAbsolutePath().normalize();
		while (here != null && !Files.isDirectory(here.resolve("web"))) here = here.getParent();
		Assume.assumeTrue("web/ が見つからない", here != null);
		return here.resolve("web").toFile();
	}

	private static Element descriptionOf(String bodyHtml) throws Exception {
		Document doc = Jsoup.parse("<html><body>" + bodyHtml + "</body></html>", "https://novel.fc2.com/novel.php?mode=tc&nid=1");
		WebAozoraConverter converter = new WebAozoraConverter("novel.fc2.com", webConfigPath());
		return converter.getExtractFirstElement(doc, converter.queryMap.get(ExtractId.DESCRIPTION));
	}

	@Test
	public void theSynopsisIsTakenNotTheCommentButton() throws Exception {
		Element e = descriptionOf(BUTTON + "<p class=\"novel_comment\">あらすじの一行目<br /><br />二行目</p>");
		assertEquals("あらすじの一行目 二行目", e.text());
	}

	@Test
	public void aWorkWithNoSynopsisGetsNoneNotTheButton() throws Exception {
		assertNull(descriptionOf(BUTTON));
	}

	@Test
	public void aPageWithOnlyTheOldMarkupStillGivesItsSynopsis() throws Exception {
		assertEquals("昔の形のあらすじ", descriptionOf("<div class=\"novel_comment\">昔の形のあらすじ</div>").text());
	}
}
