package com.etheller.warsmash.corpus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.common.io.LittleEndianDataOutputStream;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

import mpq.HashLookup;
import mpq.util.Cryption;

/** Small maps written by the tests: an archive of uncompressed files, with files of every kind the readers know. */
final class FixtureMaps {
	private FixtureMaps() {
	}

	/** An MPQ of version 0 in which every file is stored whole. */
	static byte[] archive(final Map<String, byte[]> files) {
		int hashCount = 16;
		while (hashCount < (files.size() + 1) * 2) {
			hashCount *= 2;
		}
		final long[] hashes = new long[hashCount];
		final int[] blocks = new int[hashCount];
		java.util.Arrays.fill(hashes, -1L);
		java.util.Arrays.fill(blocks, -1);
		final ByteArrayOutputStream data = new ByteArrayOutputStream();
		final List<int[]> blockTable = new ArrayList<>();
		final Map<String, byte[]> all = new LinkedHashMap<>(files);
		final StringBuilder list = new StringBuilder();
		for (final String name : files.keySet()) {
			list.append(name).append("\r\n");
		}
		all.put("(listfile)", list.toString().getBytes(StandardCharsets.UTF_8));
		for (final Map.Entry<String, byte[]> entry : all.entrySet()) {
			final byte[] content = entry.getValue();
			blockTable.add(new int[] { 32 + data.size(), content.length, content.length,
					0x80000000 | 0x01000000 });
			data.write(content, 0, content.length);
			final HashLookup lookup = new HashLookup(entry.getKey());
			int slot = lookup.index & (hashCount - 1);
			while (blocks[slot] != -1) {
				slot = (slot + 1) & (hashCount - 1);
			}
			hashes[slot] = lookup.hash;
			blocks[slot] = blockTable.size() - 1;
		}
		final ByteBuffer hashTable = ByteBuffer.allocate(hashCount * 16).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < hashCount; i++) {
			hashTable.putLong(hashes[i]).putShort((short) 0).putShort((short) 0).putInt(blocks[i]);
		}
		final ByteBuffer blockBytes = ByteBuffer.allocate(blockTable.size() * 16).order(ByteOrder.LITTLE_ENDIAN);
		for (final int[] block : blockTable) {
			blockBytes.putInt(block[0]).putInt(block[1]).putInt(block[2]).putInt(block[3]);
		}
		final ByteBuffer hashPlain = ByteBuffer.wrap(hashTable.array());
		final ByteBuffer blockPlain = ByteBuffer.wrap(blockBytes.array());
		Cryption.encryptData(hashPlain, hashPlain, Cryption.KEY_HASH_TABLE);
		Cryption.encryptData(blockPlain, blockPlain, Cryption.KEY_BLOCK_TABLE);
		final int hashPosition = 32 + data.size();
		final int blockPosition = hashPosition + hashTable.capacity();
		final ByteBuffer header = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
		header.put(new byte[] { 'M', 'P', 'Q', 0x1a }).putInt(32).putInt(blockPosition + blockBytes.capacity())
				.putShort((short) 0).putShort((short) 3).putInt(hashPosition).putInt(blockPosition).putInt(hashCount)
				.putInt(blockTable.size());
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(header.array(), 0, 32);
		out.write(data.toByteArray(), 0, data.size());
		out.write(hashTable.array(), 0, hashTable.capacity());
		out.write(blockBytes.array(), 0, blockBytes.capacity());
		return out.toByteArray();
	}

	private static void string(final LittleEndianDataOutputStream out, final String value) throws IOException {
		out.write(value.getBytes(StandardCharsets.UTF_8));
		out.write(0);
	}

	/** A map information file of version 28 with two players and one force. */
	static byte[] w3i() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.writeInt(28);
		out.writeInt(3);
		out.writeInt(6034);
		out.writeInt(1);
		out.writeInt(31);
		out.writeInt(0);
		out.writeInt(11527);
		string(out, "name");
		string(out, "author");
		string(out, "description");
		string(out, "players");
		for (int i = 0; i < 8; i++) {
			out.writeFloat(i);
		}
		for (int i = 0; i < 6; i++) {
			out.writeInt(i);
		}
		out.writeInt(0);
		out.write('L');
		out.writeInt(-1);
		string(out, "");
		string(out, "");
		string(out, "");
		string(out, "");
		out.writeInt(0);
		string(out, "");
		string(out, "");
		string(out, "");
		string(out, "");
		out.writeInt(0);
		out.writeFloat(3000);
		out.writeFloat(5000);
		out.writeFloat(0.5f);
		out.write(new byte[] { 0, 0, 0, (byte) 255 });
		out.writeInt(0);
		string(out, "");
		out.write(0);
		out.write(new byte[] { (byte) 255, (byte) 255, (byte) 255, (byte) 255 });
		out.write(new byte[4]);
		out.writeInt(2);
		for (int i = 0; i < 2; i++) {
			out.writeInt(i);
			out.writeInt(1);
			out.writeInt(i + 1);
			out.writeInt(0);
			string(out, "p" + i);
			out.writeFloat(100 + i);
			out.writeFloat(200 + i);
			out.writeInt(0);
			out.writeInt(2 - i);
		}
		out.writeInt(1);
		out.writeInt(0);
		out.writeInt(-1);
		string(out, "force");
		return bytes.toByteArray();
	}

	static byte[] w3e() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.write("W3E!".getBytes(StandardCharsets.US_ASCII));
		out.writeInt(11);
		out.write('A');
		out.writeInt(0);
		out.writeInt(1);
		out.write("Adrt".getBytes(StandardCharsets.US_ASCII));
		out.writeInt(0);
		out.writeInt(3);
		out.writeInt(3);
		out.writeFloat(-192);
		out.writeFloat(-192);
		for (int i = 0; i < 9; i++) {
			out.writeShort(8192);
			out.writeShort(8192);
			out.write(0x10);
			out.write(0);
			out.write(0x20);
		}
		return bytes.toByteArray();
	}

	static byte[] wpm() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.write("MP3W".getBytes(StandardCharsets.US_ASCII));
		out.writeInt(0);
		out.writeInt(8);
		out.writeInt(8);
		out.write(new byte[64]);
		return bytes.toByteArray();
	}

	static byte[] doo() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.write("W3do".getBytes(StandardCharsets.US_ASCII));
		out.writeInt(8);
		out.write(new byte[] { 11, 0, 0, 0 });
		out.writeInt(0);
		out.write(new byte[] { 0, 0, 0, 0 });
		out.writeInt(0);
		return bytes.toByteArray();
	}

	static byte[] unitsDoo() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.write("W3do".getBytes(StandardCharsets.US_ASCII));
		out.writeInt(8);
		out.writeInt(11);
		out.writeInt(0);
		return bytes.toByteArray();
	}

	static byte[] w3r() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.writeInt(5);
		out.writeInt(0);
		return bytes.toByteArray();
	}

	static byte[] mdx() {
		final ByteBuffer buffer = new MdlxModel().saveMdx();
		final byte[] bytes = new byte[buffer.remaining()];
		buffer.duplicate().get(bytes);
		return bytes;
	}

	static byte[] tga() {
		final ByteBuffer buffer = ByteBuffer.allocate(18 + 16).order(ByteOrder.LITTLE_ENDIAN);
		buffer.put((byte) 0).put((byte) 0).put((byte) 2).put(new byte[5]).putShort((short) 0).putShort((short) 0)
				.putShort((short) 2).putShort((short) 2).put((byte) 32).put((byte) 8);
		buffer.put(new byte[16]);
		return buffer.array();
	}

	static byte[] text(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	static final String SLK = "ID;PWXL;N;E\nB;X2;Y2;D0\nC;X1;Y1;K\"unitID\"\nC;X2;Y1;K\"name\"\nC;X1;Y2;K\"hfoo\"\n"
			+ "C;X2;Y2;K\"Footman\"\nE\n";

	/** A map with a file for every reader, all of them good. */
	static byte[] goodJassMap() throws IOException {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", w3i());
		files.put("war3map.w3e", w3e());
		files.put("war3map.wpm", wpm());
		files.put("war3map.doo", doo());
		files.put("war3mapUnits.doo", unitsDoo());
		files.put("war3map.w3r", w3r());
		files.put("war3map.wts", text("STRING 1\n{\nHello\n}\n"));
		files.put("war3map.j", text("function main takes nothing returns nothing\nendfunction\n"
				+ "function config takes nothing returns nothing\nendfunction\n"));
		files.put("war3mapImported\\box.mdx", mdx());
		files.put("war3mapImported\\pixel.tga", tga());
		files.put("Units\\Fixture.slk", text(SLK));
		files.put("war3map.w3c", new byte[] { 1, 2, 3 });
		return archive(files);
	}

	static byte[] goodLuaMap() throws IOException {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", w3i());
		files.put("war3map.w3e", w3e());
		files.put("war3map.lua", text("function main() end\nfunction config() end\n"));
		return archive(files);
	}

	/** A map in which several files are wrong in their own way. */
	static byte[] brokenMap() throws IOException {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		final byte[] information = w3i();
		files.put("war3map.w3i", java.util.Arrays.copyOf(information, information.length / 2));
		files.put("war3map.w3e", text("not an environment"));
		files.put("war3map.j", text("function main takes nothing returns\nthis is not jass\n"));
		files.put("war3map.lua", text("function main( end end end"));
		files.put("war3mapImported\\bad.mdx", java.util.Arrays.copyOf(mdx(), 6));
		files.put("war3mapImported\\bad.tga", java.util.Arrays.copyOf(tga(), 10));
		return archive(files);
	}

	/** The game's own files as far as the tests need them. */
	static Path gameFolder(final Path root) throws IOException {
		final Path scripts = Files.createDirectories(root.resolve("Scripts"));
		Files.write(scripts.resolve("common.j"), text("native Foo takes nothing returns nothing\n"));
		Files.write(scripts.resolve("Blizzard.j"), text("function BJ takes nothing returns nothing\nendfunction\n"));
		Files.write(scripts.resolve("common.ai"), text("native AiFoo takes nothing returns nothing\n"));
		return root;
	}
}
