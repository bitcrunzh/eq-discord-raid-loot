package eqloot.server.registry.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<MemberEntity, Long> {

    List<MemberEntity> findByServerId(long serverId);

    Optional<MemberEntity> findByServerIdAndDiscordUserId(long serverId, long discordUserId);
}
