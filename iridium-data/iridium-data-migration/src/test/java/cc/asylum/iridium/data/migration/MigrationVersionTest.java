package cc.asylum.iridium.data.migration;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MigrationVersionTest {

  @Test
  void parsesCanonicalForm() {
    final MigrationVersion version = MigrationVersion.parse("2026_12_13_001");

    assertEquals(LocalDate.of(2026, 12, 13), version.date());
    assertEquals(1, version.sequence());
    assertEquals("2026_12_13_001", version.value());
    assertEquals("2026_12_13_001", version.toString());
  }

  @Test
  void constructsViaFactories() {
    final MigrationVersion fromDate = MigrationVersion.of(LocalDate.of(2026, 12, 13), 7);
    final MigrationVersion fromParts = MigrationVersion.of(2026, 12, 13, 7);

    assertEquals(fromDate, fromParts);
    assertEquals("2026_12_13_007", fromParts.value());
  }

  @Test
  void valueZeroPadsSequence() {
    assertEquals("2026_12_13_000", MigrationVersion.parse("2026_12_13_0").value());
    assertEquals("2026_12_13_042", MigrationVersion.parse("2026_12_13_42").value());
    assertEquals("2026_12_13_1234", MigrationVersion.parse("2026_12_13_1234").value());
  }

  @Test
  void comparesChronologically() {
    final MigrationVersion earlier = MigrationVersion.parse("2026_12_12_999");
    final MigrationVersion sameDayEarlier = MigrationVersion.parse("2026_12_13_000");
    final MigrationVersion later = MigrationVersion.parse("2026_12_13_001");

    assertTrue(earlier.isBefore(sameDayEarlier));
    assertTrue(sameDayEarlier.isBefore(later));
    assertTrue(later.isAfter(earlier));
    assertFalse(earlier.isAfter(later));
    assertEquals(0, earlier.compareTo(MigrationVersion.parse("2026_12_12_999")));
  }

  @Test
  void rejectsMalformedInput() {
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse(null));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse(""));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse("   "));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse("V1"));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse("2026_12_13"));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse("2026_13_01_001"));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse("2026_12_32_001"));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse("2026_02_29_001"));
    assertThrows(IllegalArgumentException.class, () -> MigrationVersion.parse("2026_12_13_999999999999999"));
  }

  @Test
  void tryParseReturnsResult() {
    assertTrue(MigrationVersion.tryParse("2026_12_13_001").isOk());
    assertTrue(MigrationVersion.tryParse("2026_02_29_001").isErr());
    assertTrue(MigrationVersion.tryParse("2026_12_13_999999999999999").isErr());
  }

  @Test
  void rejectsInvalidConstructorArguments() {
    assertThrows(NullPointerException.class, () -> new MigrationVersion(null, 1));
    assertThrows(IllegalArgumentException.class, () -> new MigrationVersion(LocalDate.of(2026, 12, 13), -1));
    assertThrows(NullPointerException.class, () -> MigrationVersion.of(2026, 12, 13, 1).compareTo(null));
  }
}
