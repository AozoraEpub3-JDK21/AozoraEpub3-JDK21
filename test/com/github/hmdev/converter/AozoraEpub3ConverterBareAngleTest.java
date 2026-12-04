package com.github.hmdev.converter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.BufferedWriter;
import java.io.StringWriter;

import org.junit.Before;
import org.junit.Test;

import com.github.hmdev.info.BookInfo;
import com.github.hmdev.writer.Epub3Writer;

/**
 * 本文の裸の &lt;…&gt;（img・a 以外）の中の注記も注記として扱う（internal #86）。
 * 注記とタグを探す表が &lt;.+?&gt; だったので、&lt; から &gt; までが 1 つのタグとして飛ばされ、中の注記が文字のまま出た。
 * 閉じだけが外にあると、開いていない &lt;/span&gt; で XHTML が壊れた。Web 変換は &amp;lt; を裸の &lt; に戻すので当たる
 */
public class AozoraEpub3ConverterBareAngleTest
{
	AozoraEpub3Converter converter;

	@Before
	public void setUp() throws Exception
	{
		converter = new AozoraEpub3Converter(new Epub3Writer(""), "");
		converter.bookInfo = new BookInfo(null);
		converter.vertical = true;
	}

	String convertLine(String src) throws Exception
	{
		StringWriter out = new StringWriter();
		BufferedWriter bw = new BufferedWriter(out);
		converter.convertTextLineToEpub3(bw, src, 0, false, false);
		bw.flush();
		return out.toString().strip();
	}

	static int count(String s, String sub)
	{
		int n = 0;
		for (int i = s.indexOf(sub); i >= 0; i = s.indexOf(sub, i + 1)) n++;
		return n;
	}

	@Test
	public void annotationsInsideABareAngleBracketAreConverted() throws Exception
	{
		String out = convertLine("a<b［＃傍点］強調［＃傍点終わり］c>d");
		assertFalse(out, out.contains("［＃"));
		assertTrue(out, out.contains("&lt;b"));
		assertTrue(out, out.contains("c&gt;d"));
		assertEquals(out, count(out, "<span"), count(out, "</span>"));
	}

	@Test
	public void aCloseOutsideTheBracketDoesNotLeaveALoneSpan() throws Exception
	{
		String out = convertLine("a<b［＃傍点］強調>d［＃傍点終わり］");
		assertFalse(out, out.contains("［＃"));
		assertEquals(out, count(out, "<span"), count(out, "</span>"));
	}

	@Test
	public void otherTagsStayAsText() throws Exception
	{
		String out = convertLine("x<b>y</b>z");
		assertTrue(out, out.contains("&lt;b&gt;y&lt;/b&gt;z"));
	}
}
