package com.github.hmdev.web;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.Assume;
import org.junit.Test;

import com.github.hmdev.web.ExtractInfo.ExtractId;

/**
 * FC2 小説の目次のページから、あらすじ（DESCRIPTION）を取る（internal #89）。
 * 2026-12 の作りでは「感想を読む/書く」のボタンも li.novel_comment で、あらすじの p.novel_comment より前にあるので、
 * .novel_comment:0 がボタンの文言を取っていた
 */
public class WebAozoraConverterFc2DescriptionTest {

	private static File webConfigPath() {
		Path here = Paths.get(".").toAbsolutePath().normalize();
		while (here != null && !Files.isDirectory(here.resolve("web"))) here = here.getParent();
		Assume.assumeTrue("web/ が見つからない", here != null);
		return here.resolve("web").toFile();
	}

	private static String descriptionOf(String bodyHtml) throws Exception {
		Document doc = Jsoup.parse("<html><body>" + bodyHtml + "</body></html>", "https://novel.fc2.com/novel.php?mode=tc&nid=1");
		WebAozoraConverter converter = new WebAozoraConverter("novel.fc2.com", webConfigPath());
		return converter.getExtractText(doc, converter.queryMap.get(ExtractId.DESCRIPTION));
	}

	@Test
	public void theSynopsisIsTakenNotTheCommentButton() throws Exception {
		String text = descriptionOf(
			"<ul class=\"comereview\"><li class=\"novel_comment\">"
			+ "<a href=\"/comment.php?mode=rd&amp;nid=1\" class=\"commentbtn\">感想を読む/書く</a></li>"
			+ "<li class=\"novel_review\"></li></ul>"
			+ "<p class=\"novel_comment\">あらすじの一行目<br /><br />二行目</p>");
		assertEquals(true, text.contains("あらすじの一行目"));
		assertEquals(false, text.contains("感想"));
	}

	@Test
	public void aPageWithOnlyTheOldMarkupStillGivesItsSynopsis() throws Exception {
		String text = descriptionOf("<div class=\"novel_comment\">昔の形のあらすじ</div>");
		assertEquals(true, text.contains("昔の形のあらすじ"));
	}
}
