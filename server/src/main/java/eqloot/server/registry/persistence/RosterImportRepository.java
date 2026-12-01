package eqloot.server.registry.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RosterImportRepository extends JpaRepository<RosterImportEntity, Long> {

    List<RosterImportEntity> findByServerIdOrderByUploadedAtDesc(long serverId);
}
