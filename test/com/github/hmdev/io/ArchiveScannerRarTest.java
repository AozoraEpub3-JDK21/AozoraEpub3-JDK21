package com.github.hmdev.io;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.github.hmdev.image.ImageInfoReader;

/**
 * RAR（RAR4・RAR5）の書庫を読めること。
 *
 * <p>RAR を作る道具は自由に配れないので、無圧縮（stored）の書庫をここで組み立てる。
 * 見るのは見出しの読み取り・名前・項目の取り出しで、圧縮の展開そのものは junrar の側の試験に任せる。</p>
 */
public class ArchiveScannerRarTest
{
	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private static final byte[] FIRST = "題名\n著者\n\n一冊目の本文です。\n".getBytes(StandardCharsets.UTF_8);
	private static final byte[] SECOND = "題名二\n著者\n\n二冊目の本文です。\n".getBytes(StandardCharsets.UTF_8);

	/** 書庫に入れる 1 つ。crc は書庫に書く値（壊れた項目を作るときだけ中身と変える） */
	private record Item(String name, byte[] data, long crc)
	{
		Item(String name, byte[] data) { this(name, data, crc32(data)); }
	}

	@Test
	public void rar4IsRead() throws Exception
	{
		assertBooks(rar4("book.rar", books("book/1.txt", "book/2.txt")), "book/1.txt", "book/2.txt");
	}

	@Test
	public void rar5IsRead() throws Exception
	{
		//RAR5 の名前は UTF-8
		assertBooks(rar5("book.rar", books("本/一.txt", "本/二.txt")), "本/一.txt", "本/二.txt");
	}

	@Test
	public void aCorruptTextInRar4IsSkippedAndTheRestIsRead() throws Exception
	{
		assertCorruptTextIsSkipped(rar4("broken.rar", brokenFirst()));
	}

	@Test
	public void aCorruptTextInRar5IsSkippedAndTheRestIsRead() throws Exception
	{
		assertCorruptTextIsSkipped(rar5("broken.rar", brokenFirst()));
	}

	@Test
	public void anImageInRar4IsRead() throws Exception
	{
		assertImageIsRead(rar4("image.rar", List.of(new Item("book/1.txt", FIRST), new Item("book/fig.png", png()))));
	}

	@Test
	public void anImageInRar5IsRead() throws Exception
	{
		assertImageIsRead(rar5("image.rar", List.of(new Item("book/1.txt", FIRST), new Item("book/fig.png", png()))));
	}

	private static List<Item> books(String first, String second) throws Exception
	{
		return List.of(new Item(first, FIRST), new Item("book/fig.png", png()), new Item(second, SECOND));
	}

	private static List<Item> brokenFirst()
	{
		return List.of(new Item("1_bad.txt", FIRST, crc32(FIRST) ^ 1), new Item("2_good.txt", SECOND));
	}

	private static void assertBooks(File rar, String first, String second) throws Exception
	{
		List<ArchiveCache.TextEntry> texts = new ArrayList<>();
		List<String> images = new ArrayList<>();
		List<String> skipped = new ArrayList<>();
		ArchiveScanner.scanRar(rar.toPath(), texts, images, skipped);
		assertEquals(List.of(), skipped);
		assertEquals(List.of(first, second), texts.stream().map(t -> t.name).toList());
		assertArrayEquals(FIRST, texts.get(0).content);
		assertArrayEquals(SECOND, texts.get(1).content);
		assertEquals(List.of("book/fig.png"), images);
	}

	private static void assertCorruptTextIsSkipped(File rar) throws Exception
	{
		List<ArchiveCache.TextEntry> texts = new ArrayList<>();
		List<String> skipped = new ArrayList<>();
		ArchiveScanner.scanRar(rar.toPath(), texts, new ArrayList<>(), skipped);
		assertEquals(1, skipped.size());
		assertTrue(skipped.get(0), skipped.get(0).startsWith("1_bad.txt"));
		assertEquals(List.of("2_good.txt"), texts.stream().map(t -> t.name).toList());
		assertArrayEquals(SECOND, texts.get(0).content);
	}

	private static void assertImageIsRead(File rar) throws Exception
	{
		BufferedImage image = new ImageInfoReader(false, rar).getImage("book/fig.png");
		assertEquals(7, image.getWidth());
		assertEquals(5, image.getHeight());
	}

	private static byte[] png() throws Exception
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(7, 5, BufferedImage.TYPE_INT_RGB), "png", out);
		return out.toByteArray();
	}

	////////////////////////////////////////////////////////////////
	// 書庫の組み立て

	private File rar4(String name, List<Item> items) throws Exception
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes(new byte[]{ 'R', 'a', 'r', '!', 0x1A, 0x07, 0x00 });
		//書庫の見出し（予約 6 バイト）
		out.writeBytes(rar4Block(0x73, 0, new byte[6]));
		for (Item item : items) {
			ByteArrayOutputStream body = new ByteArrayOutputStream();
			byte[] entryName = item.name.replace('/', '\\').getBytes(StandardCharsets.US_ASCII);
			little(body, item.data.length, 4); //圧縮後の大きさ
			little(body, item.data.length, 4); //元の大きさ
			body.write(2);                     //Windows
			little(body, item.crc, 4);
			little(body, 0x5A210000L, 4);      //更新日時（DOS）
			body.write(20);                    //展開に要る版
			body.write(0x30);                  //無圧縮
			little(body, entryName.length, 2);
			little(body, 0x20, 4);             //属性
			body.writeBytes(entryName);
			out.writeBytes(rar4Block(0x74, 0x8000, body.toByteArray()));
			out.writeBytes(item.data);
		}
		out.writeBytes(rar4Block(0x7B, 0x4000, new byte[0]));
		return write(name, out);
	}

	/** 見出し 1 つ: CRC（種類から後ろの CRC32 の下 16 ビット）・種類・印・大きさ・中身 */
	private static byte[] rar4Block(int type, int flags, byte[] body)
	{
		ByteArrayOutputStream head = new ByteArrayOutputStream();
		head.write(type);
		little(head, flags, 2);
		little(head, 7 + body.length, 2);
		head.writeBytes(body);
		ByteArrayOutputStream block = new ByteArrayOutputStream();
		little(block, crc32(head.toByteArray()) & 0xffff, 2);
		block.writeBytes(head.toByteArray());
		return block.toByteArray();
	}

	private File rar5(String name, List<Item> items) throws Exception
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.writeBytes(new byte[]{ 'R', 'a', 'r', '!', 0x1A, 0x07, 0x01, 0x00 });
		//書庫の見出し（種類 1・印 0・書庫の印 0）
		out.writeBytes(rar5Block(new byte[]{ 1, 0, 0 }));
		for (Item item : items) {
			ByteArrayOutputStream body = new ByteArrayOutputStream();
			byte[] entryName = item.name.getBytes(StandardCharsets.UTF_8);
			body.write(2);                 //ファイル
			body.write(2);                 //後ろに中身が続く
			vint(body, item.data.length);  //圧縮後の大きさ
			body.write(4);                 //CRC32 がある
			vint(body, item.data.length);  //元の大きさ
			vint(body, 0x20);              //属性
			little(body, item.crc, 4);
			body.write(0);                 //無圧縮
			body.write(0);                 //Windows
			vint(body, entryName.length);
			body.writeBytes(entryName);
			out.writeBytes(rar5Block(body.toByteArray()));
			out.writeBytes(item.data);
		}
		out.writeBytes(rar5Block(new byte[]{ 5, 0, 0 }));
		return write(name, out);
	}

	/** 見出し 1 つ: CRC32（大きさから後ろ）・大きさ・中身 */
	private static byte[] rar5Block(byte[] body)
	{
		ByteArrayOutputStream head = new ByteArrayOutputStream();
		vint(head, body.length);
		head.writeBytes(body);
		ByteArrayOutputStream block = new ByteArrayOutputStream();
		little(block, crc32(head.toByteArray()), 4);
		block.writeBytes(head.toByteArray());
		return block.toByteArray();
	}

	private File write(String name, ByteArrayOutputStream out) throws Exception
	{
		File file = temp.newFile(name);
		Files.write(file.toPath(), out.toByteArray());
		return file;
	}

	private static void little(ByteArrayOutputStream out, long value, int bytes)
	{
		for (int i = 0; i < bytes; i++) out.write((int)(value >>> (8 * i)));
	}

	/** RAR5 の可変長の数（7 ビットずつ、続きがあれば最上位ビットを立てる） */
	private static void vint(ByteArrayOutputStream out, long value)
	{
		while (value >= 0x80) {
			out.write((int)(value & 0x7f) | 0x80);
			value >>>= 7;
		}
		out.write((int)value);
	}

	private static long crc32(byte[] data)
	{
		CRC32 crc = new CRC32();
		crc.update(data);
		return crc.getValue();
	}
}
