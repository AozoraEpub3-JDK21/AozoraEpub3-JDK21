import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;

import com.github.hmdev.converter.AozoraEpub3Converter;
import com.github.hmdev.image.ImageInfoReader;
import com.github.hmdev.info.BookInfo;
import com.github.hmdev.util.VelocityTestUtils;
import com.github.hmdev.writer.Epub3Writer;

/**
 * 発行者は OPF へ逃がして書く（internal #85）。表題・著者は CharUtils.escapeHtml を通っていたが、発行者だけ生のままで、
 * GUI の確認画面で「A&B Books」と入れると OPF が XML として読めなくなった。
 * 呼び方は AozoraEpub3LongFileNameTest と同じ（テンプレートの場所と専用の VelocityEngine を渡す）。
 */
public class AozoraEpub3PublisherEscapeTest {

	@Rule
	public TemporaryFolder tempFolder = new TemporaryFolder();

	@Test
	public void aPublisherWithMarkupCharactersKeepsTheOpfReadable() throws Exception {
		String publisher = "A&B <Books> \"1\"";
		File dir = tempFolder.newFolder();
		File txt = new File(dir, "in.txt");
		Files.write(txt.toPath(), "作品\n著者\n\n本文\n".getBytes(StandardCharsets.UTF_8));
		Epub3Writer writer = new Epub3Writer(VelocityTestUtils.templateDir() + File.separator, VelocityTestUtils.engineForTemplateSubpath(""));
		AozoraEpub3Converter converter = new AozoraEpub3Converter(writer, VelocityTestUtils.templateDir().getParent() + File.separator);
		ImageInfoReader imageInfoReader = new ImageInfoReader(true, txt);
		BookInfo bookInfo = AozoraEpub3.getBookInfo(txt, "txt", 0, imageInfoReader, converter, "UTF-8",
			BookInfo.TitleType.TITLE_AUTHOR, false);
		assertNotNull(bookInfo);
		bookInfo.publisher = publisher;
		File epub = AozoraEpub3.getOutFile(txt, tempFolder.newFolder(), bookInfo, true, ".epub");
		assertTrue(AozoraEpub3.convertFile(txt, "txt", epub, converter, writer, "UTF-8", bookInfo, imageInfoReader, 0));

		try (ZipFile zip = new ZipFile(epub)) {
			ZipEntry opf = Collections.list(zip.entries()).stream().filter(e -> e.getName().endsWith(".opf")).findFirst().orElseThrow();
			byte[] bytes = zip.getInputStream(opf).readAllBytes();
			DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
			f.setNamespaceAware(true);
			//XML として読める（逃がしていないと & で例外）
			Document doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
			assertEquals(publisher, doc.getElementsByTagNameNS("http://purl.org/dc/elements/1.1/", "publisher").item(0).getTextContent());
		}
	}
}
