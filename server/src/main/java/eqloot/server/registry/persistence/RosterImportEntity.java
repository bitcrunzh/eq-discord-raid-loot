package eqloot.server.registry.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** An uploaded guild roster dump, kept so a cleanup can be reviewed and confirmed later (R12-R15). */
@Entity
@Table(name = "roster_import")
public class RosterImportEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "server_id", nullable = false)
    private DiscordServerEntity server;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by", nullable = false)
    private MemberEntity uploadedBy;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "text[]")
    private List<String> names = new ArrayList<>();

    protected RosterImportEntity() {
    }

    /** {@code uploadedAt} comes from the caller's clock, so tests can control time. */
    public RosterImportEntity(DiscordServerEntity server, MemberEntity uploadedBy, List<String> names,
            Instant uploadedAt) {
        this.server = server;
        this.uploadedBy = uploadedBy;
        this.names = new ArrayList<>(names);
        this.uploadedAt = uploadedAt;
    }

    public Long getId() {
        return id;
    }

    public DiscordServerEntity getServer() {
        return server;
    }

    public MemberEntity getUploadedBy() {
        return uploadedBy;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public List<String> getNames() {
        return List.copyOf(names);
    }
}
