package io.iridium4j.data.repository;

import io.iridium4j.data.entity.Column;
import io.iridium4j.data.entity.Entity;
import io.iridium4j.data.entity.Id;
import io.iridium4j.data.entity.Table;
import io.iridium4j.validation.annotation.Email;
import io.iridium4j.validation.annotation.NotBlank;

@Entity
@Table(name = "users")
public record User(
    @Id(strategy = Id.GenerationStrategy.IDENTITY) Long id,
    @Column(name = "email", nullable = false, unique = true) @NotBlank @Email String email,
    @Column(name = "active") boolean active) {
}
