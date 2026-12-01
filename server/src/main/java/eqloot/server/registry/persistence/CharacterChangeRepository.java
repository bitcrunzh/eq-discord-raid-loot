package eqloot.server.registry.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import eqloot.server.registry.ChangeStatus;

public interface CharacterChangeRepository extends JpaRepository<CharacterChangeEntity, Long> {

    List<CharacterChangeEntity> findByCharacterServerIdAndStatus(long serverId, ChangeStatus status);
}
