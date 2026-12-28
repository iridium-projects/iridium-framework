package io.iridium4j.security.runtime;

import io.iridium4j.security.model.SecurityClaims;
import io.iridium4j.security.spi.Role;
import io.iridium4j.security.spi.RoleMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class EnumRoleIndexTest {

  enum KeycloakRole implements Role {
    USER("app_user"),
    ADMIN("realm-admin"),
    AUDITOR("AUDITOR");

    private final String external;

    KeycloakRole(final String external) {
      this.external = external;
    }

    @Override
    public String externalName() {
      return this.external;
    }
  }

  enum DuplicateRole implements Role {
    FIRST("same"),
    SECOND("same");

    private final String external;

    DuplicateRole(final String external) {
      this.external = external;
    }

    @Override
    public String externalName() {
      return this.external;
    }
  }

  @Test
  void mapsExternalRoleNamesToTypedEnumConstantsAndIgnoresUnknowns() {
    final EnumRoleIndex<KeycloakRole> index = EnumRoleIndex.of(KeycloakRole.class);
    final RoleMapper<KeycloakRole> mapper = claims -> index.mapAll(claims.rawRoles());

    assertEquals(Optional.of(KeycloakRole.ADMIN), index.find("realm-admin"));
    assertEquals(Optional.empty(), index.find("REALM-ADMIN"));
    assertEquals(Optional.empty(), index.find("unknown-role"));

    final SecurityClaims claims = SecurityClaims.of("alice", List.of("app_user", "realm-admin", "irrelevant"));
    assertEquals(Set.of(KeycloakRole.USER, KeycloakRole.ADMIN), mapper.map(claims));
  }

  @Test
  void supportsCaseInsensitiveLookupAndRejectsDuplicateExternalNames() {
    final EnumRoleIndex<KeycloakRole> index = EnumRoleIndex.caseInsensitive(KeycloakRole.class);
    assertEquals(Optional.of(KeycloakRole.ADMIN), index.find("REALM-ADMIN"));
    assertTrue(index.mapAll(List.of("APP_USER", "auditor")).containsAll(Set.of(KeycloakRole.USER, KeycloakRole.AUDITOR)));

    assertThrows(IllegalStateException.class, () -> EnumRoleIndex.of(DuplicateRole.class));
  }
}
