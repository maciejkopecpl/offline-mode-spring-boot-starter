package pl.maciejkopec.offlinemode.service;

/**
 * Identifies a recording.
 *
 * @param name file name (without extension) used to read and write the recording
 * @param legacyName file name used by versions up to 3.0.x
 * @param legacyAmbiguous {@code true} when the legacy name could also belong to a different method,
 *     so a file with that name must not be trusted
 */
public record OfflineKey(String name, String legacyName, boolean legacyAmbiguous) {

  public boolean hasLegacyName() {
    return legacyName != null && !legacyName.equals(name);
  }
}
