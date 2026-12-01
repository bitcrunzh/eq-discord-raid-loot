package eqloot.server.registry.persistence;

import java.time.Instant;

import eqloot.server.registry.ChangeKind;
import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.CharacterType;
import eqloot.shared.EqClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A character change waiting for, or decided by, an officer (R9, R10, R11). */
@Entity
@Table(name = "character_change")
public class CharacterChangeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "character_id", nullable = false)
    private EqCharacterEntity character;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChangeKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_type")
    private CharacterType proposedType;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_class")
    private EqClass proposedClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by", nullable = false)
    private MemberEntity requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChangeStatus status = ChangeStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private MemberEntity decidedBy;

    @Column
    private String reason;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "discord_message_id")
    private Long discordMessageId;

    protected CharacterChangeEntity() {
    }

    /** {@code requestedAt} comes from the caller's clock, so tests can control time. */
    public CharacterChangeEntity(EqCharacterEntity character, ChangeKind kind, CharacterType proposedType,
            EqClass proposedClass, MemberEntity requestedBy, Instant requestedAt) {
        this.character = character;
        this.kind = kind;
        this.proposedType = proposedType;
        this.proposedClass = proposedClass;
        this.requestedBy = requestedBy;
        this.requestedAt = requestedAt;
    }

    public Long getId() {
        return id;
    }

    public EqCharacterEntity getCharacter() {
        return character;
    }

    public ChangeKind getKind() {
        return kind;
    }

    public CharacterType getProposedType() {
        return proposedType;
    }

    public EqClass getProposedClass() {
        return proposedClass;
    }

    public MemberEntity getRequestedBy() {
        return requestedBy;
    }

    public ChangeStatus getStatus() {
        return status;
    }

    public void setStatus(ChangeStatus status) {
        this.status = status;
    }

    public MemberEntity getDecidedBy() {
        return decidedBy;
    }

    public void setDecidedBy(MemberEntity decidedBy) {
        this.decidedBy = decidedBy;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(Instant decidedAt) {
        this.decidedAt = decidedAt;
    }

    public Long getDiscordMessageId() {
        return discordMessageId;
    }

    public void setDiscordMessageId(Long discordMessageId) {
        this.discordMessageId = discordMessageId;
    }
}
