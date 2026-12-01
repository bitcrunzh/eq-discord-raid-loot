package eqloot.server.registry.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscordServerRepository extends JpaRepository<DiscordServerEntity, Long> {
}
