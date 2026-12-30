package dev.villageheart.core.talk;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Fetches the Fresh Animations resource pack (#162) into the player's own resource pack folder, from its creator's page on Modrinth: the pack
 * is never part of this mod. One fixed version, checked against its SHA-512. A pack of that name the player already has is used as it is.
 * Anything that goes wrong leaves nothing behind, and the next start tries again.
 */
public final class PackFetch {
	/** The version the talking was made with. */
	public static final URI URL = URI.create("https://cdn.modrinth.com/data/50dA9Sha/versions/Mhvuk1Hn/FreshAnimations_v1.11.3_1.20%2B.zip");
	public static final String SHA512 =
			"caf0f158dca509c5182156e2dfa8e959e302548062942982e1a4ba8b0f4813c3553c91ffcc8eda4dd2169db67ddc053a04237aeb1c4265de3fe0a3ca0d5fa23a";
	public static final String FILE = "FreshAnimations_v1.11.3_1.20+.zip";

	private static final int TIMEOUT_MS = 20_000;
	/** Far more than the pack (0.7 MB): whatever is longer is not it. */
	private static final long MAX_BYTES = 32L << 20;

	private PackFetch() {}

	public enum State {
		/** Not wanted, or done once before. */
		OFF,
		/** The player has the pack already. */
		THERE,
		DOWNLOADED,
		FAILED
	}

	/** @param pack the file (or folder) in the resource pack folder to switch on; null when there is none */
	public record Result(State state, String pack, String problem) {}

	/** Blocks until the download is done: never on the game's own thread. */
	public static Result run(TalkConfig config, Path packs, URI from, String sha512, String name) {
		if (!config.freshAnimations() || config.packSwitchedOn()) return new Result(State.OFF, null, "");
		Path part = packs.resolve(name + ".part");
		try {
			Files.createDirectories(packs);
			Optional<String> own = own(packs);
			if (own.isPresent()) return new Result(State.THERE, own.get(), "");
			String got = download(from, part);
			if (!got.equalsIgnoreCase(sha512)) throw new IOException("the SHA-512 of the download is " + got + ", not " + sha512);
			Files.move(part, packs.resolve(name), StandardCopyOption.REPLACE_EXISTING);
			return new Result(State.DOWNLOADED, name, "");
		} catch (IOException | RuntimeException e) {
			try {
				Files.deleteIfExists(part);
			} catch (IOException ignored) {
				// overwritten by the next try
			}
			return new Result(State.FAILED, null, e.toString());
		}
	}

	/** The player's own Fresh Animations: a zip or a folder whose name starts so, whatever stands between the words. */
	private static Optional<String> own(Path packs) throws IOException {
		try (Stream<Path> all = Files.list(packs)) {
			return all.filter(p -> Files.isDirectory(p) || p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"))
					.map(p -> p.getFileName().toString())
					.filter(n -> {
						String letters = n.replaceAll("§.", "").replaceAll("[^A-Za-z]", "").toLowerCase(Locale.ROOT);
						return letters.startsWith("freshanimations") && !letters.contains("extension"); // the creator's add-on is no use alone
					})
					.sorted().reduce((a, b) -> b); // the newest version by name
		}
	}

	/** Writes {@code from} to {@code to} and returns its SHA-512. */
	private static String download(URI from, Path to) throws IOException {
		MessageDigest sha;
		try {
			sha = MessageDigest.getInstance("SHA-512");
		} catch (NoSuchAlgorithmException e) {
			throw new IOException(e);
		}
		URLConnection c = from.toURL().openConnection();
		c.setConnectTimeout(TIMEOUT_MS);
		c.setReadTimeout(TIMEOUT_MS);
		if (c instanceof HttpURLConnection http && http.getResponseCode() != 200) throw new IOException("the server answered " + http.getResponseCode());
		try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(to)) {
			byte[] buf = new byte[16384];
			long all = 0;
			for (int n; (n = in.read(buf)) > 0; ) {
				if ((all += n) > MAX_BYTES) throw new IOException("the download is longer than " + MAX_BYTES + " bytes");
				sha.update(buf, 0, n);
				out.write(buf, 0, n);
			}
		}
		return HexFormat.of().formatHex(sha.digest());
	}
}
