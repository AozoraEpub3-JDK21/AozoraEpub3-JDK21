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

/**
 * 位置の無い抽出規則（例: TITLE	h1.title）は、当たった要素を全部つないだ文字列を返す（internal #87）。
 * web/extract_sample.txt に「無しはすべて」とあるが、文字列を作ってから捨てて null を返していた。
 * 同梱の規則は全部に位置があるので、利用者の定義だけが当たっていた
 */
public class WebAozoraConverterExtractNoIndexTest {

	private static File webConfigPath() {
		Path here = Paths.get(".").toAbsolutePath().normalize();
		while (here != null && !Files.isDirectory(here.resolve("web"))) here = here.getParent();
		Assume.assumeTrue("web/ が見つからない", here != null);
		return here.resolve("web").toFile();
	}

	private static final Document DOC = Jsoup.parse("<html><body>"
		+ "<h1 class=\"title\">一の題</h1><h1 class=\"title\">二の題</h1>"
		+ "</body></html>", "https://example.com/");

	private static String extract(String... queries) throws Exception {
		WebAozoraConverter converter = new WebAozoraConverter("ncode.syosetu.com", webConfigPath());
		ExtractInfo[] infos = new ExtractInfo[queries.length];
		for (int i = 0; i < queries.length; i++) infos[i] = new ExtractInfo(queries[i], null, null);
		return converter.getExtractText(DOC, infos);
	}

	@Test
	public void aRuleWithoutAnIndexJoinsEveryMatch() throws Exception {
		assertEquals("一の題 二の題", extract("h1.title"));
	}

	@Test
	public void aRuleWithAnIndexStillTakesThatElement() throws Exception {
		assertEquals("二の題", extract("h1.title:1"));
		assertEquals("二の題", extract("h1.title:-1"));
	}

	@Test
	public void aRuleThatMatchesNothingFallsThroughToTheNext() throws Exception {
		assertEquals("一の題", extract("h2.none", "h1.title:0"));
	}
}
