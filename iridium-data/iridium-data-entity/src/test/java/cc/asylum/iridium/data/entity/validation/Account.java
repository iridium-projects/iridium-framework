package cc.asylum.iridium.data.entity.validation;

import cc.asylum.iridium.data.entity.Column;
import cc.asylum.iridium.data.entity.Entity;
import cc.asylum.iridium.data.entity.Id;
import cc.asylum.iridium.data.entity.Table;
import cc.asylum.iridium.validation.annotation.Email;
import cc.asylum.iridium.validation.annotation.NotBlank;
import cc.asylum.iridium.validation.annotation.Positive;

@Entity
@Table(name = "accounts")
public record Account(
    @Id(strategy = Id.GenerationStrategy.IDENTITY) Long id,
    @Column(name = "username", nullable = false) @NotBlank String username,
    @Column(name = "email", nullable = false) @Email String email,
    @Column(name = "age") @Positive int age) {
}
