package pl.maciejkopec.offlinemode.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ResourceLoader;
import org.springframework.util.ResourceUtils;
import pl.maciejkopec.offlinemode.config.OfflineModeConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;

/**
 * Reads and writes recordings in the configured location. <br>
 * A location without a prefix is a directory in the file system, relative to the working directory.
 */
@RequiredArgsConstructor
@Slf4j
public class FileHandler {

  private static final String EXTENSION = ".json";
  private final OfflineModeConfiguration configuration;
  private final ResourceLoader resourceLoader;

  public Optional<String> read(final OfflineKey key) throws IOException {
    final var METHOD = "read(OfflineKey)";
    log.debug("Entering {}", METHOD);

    var content = readFile(key.name());
    if (content.isEmpty() && key.hasLegacyName()) {
      content = readLegacyFile(key);
    }

    log.debug("Leaving {} key={} found={}", METHOD, key, content.isPresent());
    return content;
  }

  public void write(final OfflineKey key, final String serializedObject) {
    final var METHOD = "write(OfflineKey, String)";
    log.debug("Entering {}", METHOD);

    try {
      final var dir = Files.createDirectories(resolveDirectory());
      final var file = dir.resolve(key.name() + EXTENSION);
      Files.writeString(file, serializedObject);
      log.debug("Writing file completed. file={}", file);
    } catch (final IOException | InvalidPathException e) {
      log.error(
          "Failed to write a file in {} for key {}", configuration.getPath(), key.name(), e);
    } finally {
      log.debug("Leaving {}", METHOD);
    }
  }

  private Optional<String> readLegacyFile(final OfflineKey key) throws IOException {
    // Legacy names were not escaped, so they could point outside of the configured directory.
    if (Arrays.asList(key.legacyName().split("[/\\\\]")).contains("..")) {
      return Optional.empty();
    }

    final var content = readFile(key.legacyName());
    if (content.isPresent() && key.legacyAmbiguous()) {
      log.warn(
          "Ignoring '{}{}', because this name may belong to a different method. Rename it to '{}{}' or record it again.",
          key.legacyName(),
          EXTENSION,
          key.name(),
          EXTENSION);
      return Optional.empty();
    }

    return content;
  }

  private Optional<String> readFile(final String name) throws IOException {
    if (isFileSystemLocation()) {
      final var content = readFromDirectory(name);
      if (content.isPresent() || hasPrefix()) {
        return content;
      }
    }

    // Versions up to 3.0.x also resolved a location without a prefix with the ResourceLoader.
    return readFromResource(name);
  }

  private Optional<String> readFromDirectory(final String name) throws IOException {
    final Path file;
    try {
      file = resolveDirectory().resolve(name + EXTENSION);
    } catch (final InvalidPathException e) {
      return Optional.empty();
    }

    return Files.isRegularFile(file)
        ? Optional.of(Files.readString(file, StandardCharsets.UTF_8))
        : Optional.empty();
  }

  private Optional<String> readFromResource(final String name) throws IOException {
    final var resource =
        resourceLoader.getResource(configuration.getPath() + "/" + name + EXTENSION);
    return resource.exists()
        ? Optional.of(resource.getContentAsString(StandardCharsets.UTF_8))
        : Optional.empty();
  }

  private Path resolveDirectory() throws IOException {
    final var path = configuration.getPath();
    if (!hasPrefix()) {
      return Path.of(path);
    }

    final var resource = resourceLoader.getResource(path);
    if (path.startsWith(ResourceUtils.CLASSPATH_URL_PREFIX) && !resource.exists()) {
      final var relativePath =
          path.substring(ResourceUtils.CLASSPATH_URL_PREFIX.length()).replaceFirst("^/+", "");
      return resourceLoader
          .getResource(ResourceUtils.CLASSPATH_URL_PREFIX)
          .getFile()
          .toPath()
          .resolve(relativePath);
    }

    return resource.getFile().toPath();
  }

  private boolean hasPrefix() {
    return ResourceUtils.isUrl(configuration.getPath());
  }

  private boolean isFileSystemLocation() {
    return !hasPrefix() || configuration.getPath().startsWith(ResourceUtils.FILE_URL_PREFIX);
  }
}
