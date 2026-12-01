package eqloot.server.registry.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EqCharacterRepository extends JpaRepository<EqCharacterEntity, Long> {

    List<EqCharacterEntity> findByServerId(long serverId);

    List<EqCharacterEntity> findByMemberId(long memberId);
}
