package eqloot.server.registry.persistence;

import java.time.Instant;
import java.util.Locale;

import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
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

/**
 * A registered EQ character. Characters are never deleted, only marked removed (R16).
 * {@code nameKey} is the lower-case name used for case-insensitive uniqueness (R7, R17).
 */
@Entity
@Table(name = "eq_character")
public class EqCharacterEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "server_id", nullable = false)
    private DiscordServerEntity server;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private MemberEntity member;

    @Column(nullable = false)
    private String name;

    @Column(name = "name_key", nullable = false)
    private String nameKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "eq_class", nullable = false)
    private EqClass eqClass;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EqRace race;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CharacterType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "persona_of_id")
    private EqCharacterEntity personaOf;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CharacterState state = CharacterState.ACTIVE;

    @Column(name = "removed_at")
    private Instant removedAt;

    protected EqCharacterEntity() {
    }

    public EqCharacterEntity(DiscordServerEntity server, MemberEntity member, String name, EqClass eqClass,
            EqRace race, CharacterType type) {
        this.server = server;
        this.member = member;
        setName(name);
        this.eqClass = eqClass;
        this.race = race;
        this.type = type;
    }

    public Long getId() {
        return id;
    }

    public DiscordServerEntity getServer() {
        return server;
    }

    public MemberEntity getMember() {
        return member;
    }

    public void setMember(MemberEntity member) {
        this.member = member;
    }

    public String getName() {
        return name;
    }

    /** Sets the name and its lower-case key together, so they never disagree. */
    public final void setName(String name) {
        this.name = name;
        this.nameKey = name.toLowerCase(Locale.ROOT);
    }

    public String getNameKey() {
        return nameKey;
    }

    public EqClass getEqClass() {
        return eqClass;
    }

    public void setEqClass(EqClass eqClass) {
        this.eqClass = eqClass;
    }

    public EqRace getRace() {
        return race;
    }

    public void setRace(EqRace race) {
        this.race = race;
    }

    public CharacterType getType() {
        return type;
    }

    public void setType(CharacterType type) {
        this.type = type;
    }

    public EqCharacterEntity getPersonaOf() {
        return personaOf;
    }

    public void setPersonaOf(EqCharacterEntity personaOf) {
        this.personaOf = personaOf;
    }

    public CharacterState getState() {
        return state;
    }

    public void setState(CharacterState state) {
        this.state = state;
    }

    public Instant getRemovedAt() {
        return removedAt;
    }

    public void setRemovedAt(Instant removedAt) {
        this.removedAt = removedAt;
    }

    public boolean isRemoved() {
        return removedAt != null;
    }
}
