package eqloot.server.registry.persistence;

import java.time.Instant;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/** A Discord server (guild) that uses the bot, with its settings. The id is the guild snowflake. */
@Entity
@Table(name = "discord_server")
public class DiscordServerEntity implements Persistable<Long> {

    @Id
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "officer_role_id")
    private Long officerRoleId;

    @Column(name = "loot_role_id")
    private Long lootRoleId;

    @Column(name = "officer_channel_id")
    private Long officerChannelId;

    @Column(name = "approval_required", nullable = false)
    private boolean approvalRequired;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    /** The id is assigned by Discord, so Spring Data cannot tell new rows from the id alone. */
    @Transient
    private boolean isNew = true;

    protected DiscordServerEntity() {
    }

    /** A server that joins now, by the system clock. Prefer the overload with a time from a {@code Clock}. */
    public DiscordServerEntity(long id, String name) {
        this(id, name, Instant.now());
    }

    /** {@code joinedAt} comes from the caller's clock, so tests can control time. */
    public DiscordServerEntity(long id, String name, Instant joinedAt) {
        this.id = id;
        this.name = name;
        this.joinedAt = joinedAt;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    @Override
    public Long getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getOfficerRoleId() {
        return officerRoleId;
    }

    public void setOfficerRoleId(Long officerRoleId) {
        this.officerRoleId = officerRoleId;
    }

    public Long getLootRoleId() {
        return lootRoleId;
    }

    public void setLootRoleId(Long lootRoleId) {
        this.lootRoleId = lootRoleId;
    }

    public Long getOfficerChannelId() {
        return officerChannelId;
    }

    public void setOfficerChannelId(Long officerChannelId) {
        this.officerChannelId = officerChannelId;
    }

    public boolean isApprovalRequired() {
        return approvalRequired;
    }

    public void setApprovalRequired(boolean approvalRequired) {
        this.approvalRequired = approvalRequired;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }
}
