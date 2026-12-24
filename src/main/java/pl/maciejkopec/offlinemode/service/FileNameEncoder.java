package pl.maciejkopec.offlinemode.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Turns arbitrary text into a portable file name. <br>
 * Characters that are not allowed in file names, that have a special meaning in URLs, or that are
 * not ASCII (some environments cannot use them in paths) are replaced with {@code =XX} for each of
 * their UTF-8 bytes. The {@code =} sign itself is always escaped, so {@code =} never appears in an
 * encoded value for any other reason.
 */
final class FileNameEncoder {

  static final char ESCAPE_CHARACTER = '=';
  static final String NULL = ESCAPE_CHARACTER + "null";

  /** Most file systems allow 255 bytes per name, the rest is left for the extension. */
  private static final int MAX_BYTES = 200;

  private static final int SHORTENED_PREFIX_BYTES = 120;
  private static final char MAX_ASCII = 0x7F;
  private static final String FORBIDDEN = "/\\:*?\"<>|%#" + ESCAPE_CHARACTER;

  private FileNameEncoder() {}

  static String escape(final String text) {
    return escape(text, "");
  }

  static String escape(final String text, final String additionalCharacters) {
    final var result = new StringBuilder(text.length());
    for (final var value : text.getBytes(StandardCharsets.UTF_8)) {
      final var character = (char) (value & 0xFF);
      if (character > MAX_ASCII
          || Character.isISOControl(character)
          || FORBIDDEN.indexOf(character) >= 0
          || additionalCharacters.indexOf(character) >= 0) {
        result.append(ESCAPE_CHARACTER).append(String.format("%02X", (int) character));
      } else {
        result.append(character);
      }
    }
    return result.toString();
  }

  /** Replaces the end of a name that is too long with a hash of the whole name. */
  static String shorten(final String name) {
    if (byteLength(name) <= MAX_BYTES) {
      return name;
    }

    final var prefix = new StringBuilder();
    var bytes = 0;
    for (final var codePoint : name.codePoints().toArray()) {
      final var character = Character.toString(codePoint);
      bytes += byteLength(character);
      if (bytes > SHORTENED_PREFIX_BYTES) {
        break;
      }
      prefix.append(character);
    }

    return prefix.append(ESCAPE_CHARACTER).append("sha256-").append(hash(name)).toString();
  }

  /** First 128 bits of SHA-256, in hexadecimal form. */
  static String hash(final String text) {
    try {
      final var digest =
          MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest, 0, 16);
    } catch (final NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }

  private static int byteLength(final String text) {
    return text.getBytes(StandardCharsets.UTF_8).length;
  }
}
