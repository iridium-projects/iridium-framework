package io.iridium4j.data.entity.validation;

import io.iridium4j.data.entity.Column;
import io.iridium4j.data.entity.Entity;
import io.iridium4j.data.entity.Id;
import io.iridium4j.data.entity.Table;
import io.iridium4j.validation.annotation.Email;
import io.iridium4j.validation.annotation.NotBlank;
import io.iridium4j.validation.annotation.Positive;

@Entity
@Table(name = "accounts")
public record Account(
    @Id(strategy = Id.GenerationStrategy.IDENTITY) Long id,
    @Column(name = "username", nullable = false) @NotBlank String username,
    @Column(name = "email", nullable = false) @Email String email,
    @Column(name = "age") @Positive int age) {
}
