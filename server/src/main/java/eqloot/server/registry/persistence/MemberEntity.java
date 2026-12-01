package eqloot.server.registry.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A Discord user within one Discord server. The same user in two servers is two members (R1, AC16). */
@Entity
@Table(name = "member")
public class MemberEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "server_id", nullable = false)
    private DiscordServerEntity server;

    @Column(name = "discord_user_id", nullable = false)
    private long discordUserId;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    protected MemberEntity() {
    }

    public MemberEntity(DiscordServerEntity server, long discordUserId, String displayName) {
        this.server = server;
        this.discordUserId = discordUserId;
        this.displayName = displayName;
    }

    public Long getId() {
        return id;
    }

    public DiscordServerEntity getServer() {
        return server;
    }

    public long getDiscordUserId() {
        return discordUserId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }
}
