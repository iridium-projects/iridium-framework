package cc.asylum.iridium.data.repository;

import cc.asylum.iridium.data.entity.Column;
import cc.asylum.iridium.data.entity.Entity;
import cc.asylum.iridium.data.entity.Id;
import cc.asylum.iridium.data.entity.Table;
import cc.asylum.iridium.validation.annotation.Email;
import cc.asylum.iridium.validation.annotation.NotBlank;

@Entity
@Table(name = "users")
public record User(
    @Id(strategy = Id.GenerationStrategy.IDENTITY) Long id,
    @Column(name = "email", nullable = false, unique = true) @NotBlank @Email String email,
    @Column(name = "active") boolean active) {
}
