package com.github.hmdev.converter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Before;
import org.junit.Test;

import com.github.hmdev.writer.Epub3Writer;

/**
 * 本文の &lt;img&gt;・&lt;a&gt; から属性を取る getTagAttr（internal #87）。
 * 引用符の無い値は '>' まで取っていたので、&lt;img src=a.png alt=x&gt; が「a.png alt=x」という名前になり、挿絵が落ちた
 */
public class AozoraEpub3ConverterTagAttrTest
{
	AozoraEpub3Converter converter;

	@Before
	public void setUp() throws Exception
	{
		converter = new AozoraEpub3Converter(new Epub3Writer(""), "");
	}

	@Test
	public void anUnquotedValueEndsAtTheNextSpace()
	{
		assertEquals("a.png", converter.getTagAttr("<img src=a.png alt=x>", "src"));
		assertEquals("x", converter.getTagAttr("<img src=a.png alt=x>", "alt"));
		assertEquals("a.png", converter.getTagAttr("<img src=a.png\talt=x>", "src"));
	}

	@Test
	public void anUnquotedValueEndsAtTheCloseOfTheTag()
	{
		assertEquals("a.png", converter.getTagAttr("<img src=a.png>", "src"));
		assertEquals("a.png", converter.getTagAttr("<img src=a.png />", "src"));
	}

	@Test
	public void unquotedLinksKeepTheirTrailingSlash()
	{
		assertEquals("https://example.com/", converter.getTagAttr("<a href=https://example.com/>", "href"));
		assertEquals("https://example.com/a", converter.getTagAttr("<a href=https://example.com/a target=_blank>", "href"));
		assertEquals("https://example.com/", converter.getTagAttr("<a href= \"https://example.com/\">", "href"));
	}

	/** 前から通っていた、空白を含む引用符なしの名前は切らない（次の属性が続くときだけ切る） */
	@Test
	public void anUnquotedNameWithASpaceIsKeptWhenNoAttributeFollows()
	{
		assertEquals("挿絵 1.png", converter.getTagAttr("<img src=挿絵 1.png>", "src"));
		assertEquals("挿絵 1.png", converter.getTagAttr("<img src=挿絵 1.png alt=x>", "src"));
		assertEquals("挿絵 1.png", converter.getTagAttr("<img src=挿絵 1.png />", "src"));
	}

	@Test
	public void quotedValuesKeepTheirSpaces()
	{
		assertEquals("a b.png", converter.getTagAttr("<img src=\"a b.png\" alt=x>", "src"));
		assertEquals("a b.png", converter.getTagAttr("<img src='a b.png'>", "src"));
		assertEquals("A.PNG", converter.getTagAttr("<IMG SRC=\"A.PNG\">", "src"));
	}

	@Test
	public void anIdeographicSpaceStaysInTheValue()
	{
		assertEquals("挿絵　1.png", converter.getTagAttr("<img src=挿絵　1.png>", "src"));
		assertEquals("挿絵　1.png", converter.getTagAttr("<img src=挿絵　1.png alt=x>", "src"));
	}

	@Test
	public void spacesAfterTheEqualsSignAreSkipped()
	{
		assertEquals("a.png", converter.getTagAttr("<img src= \"a.png\">", "src"));
		assertEquals("a.png", converter.getTagAttr("<img src= a.png>", "src"));
	}

	@Test
	public void aMissingOrEmptyAttributeGivesNothingUseful()
	{
		assertNull(converter.getTagAttr("<img alt=x>", "src"));
		assertNull(converter.getTagAttr("<img src=", "src"));
		assertEquals("", converter.getTagAttr("<img src=>", "src"));
	}
}
