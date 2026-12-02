package eqloot.server.registry.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import eqloot.server.registry.AddCharacter;
import eqloot.server.registry.ChangeKind;
import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.EditCharacter;
import eqloot.server.registry.RegistryResult;
import eqloot.shared.CharacterName;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
import eqloot.shared.RaceClassRules;

/**
 * The character registration rules (spec 002, R3 to R7, R9, R10, R16, R17), in plain Java.
 * Storage is reached through a {@link CharacterStore}; each call is expected to run in one unit
 * of work that the caller opens and ends.
 *
 * <p>Every rule is checked before anything is saved, so a refusal changes nothing.
 *
 * <p>When the server does not require approval, changes apply at once and characters are
 * {@link CharacterState#ACTIVE} (AC12). When it does (R9), a new character is saved as
 * {@link CharacterState#PENDING}, and a class change or a change between main and alt is saved
 * as a {@link CharacterChange} while the character keeps its current values (R10). Other edits
 * and removals still apply at once. An officer then approves or rejects the change; approving
 * checks the rules again, since the character may have changed in the meantime.
 *
 * <p>Choices where the spec is silent:
 * <ul>
 * <li>A persona's class change needs approval like any other class change.</li>
 * <li>A second request of the same kind while one is pending (another class, or another
 * main/alt type) is refused until an officer decides the first. Asking again for what is
 * already pending is accepted and changes nothing.</li>
 * <li>A character waiting to be approved keeps its class and type until it is decided. A
 * persona of such a character waits for approval too, and is approved after it. With approval
 * off (it was on when the character was added), adding a persona to such a character is refused
 * until an officer has decided, so no new work goes to the officers' queue.</li>
 * <li>A class change or main/alt change still pending from before approval was turned off is
 * decided first: until then, a different request of the same kind is refused and the same
 * request changes nothing, also with approval off, so approving the old change later cannot
 * undo a newer one.</li>
 * <li>Approving a main, or a change to main, demotes whatever main the member has by then (R4).</li>
 * <li>With approval required, a change between main and persona has to go through alt, and
 * turning a character into or out of a persona cannot change its class in the same edit.</li>
 * <li>Nothing stays pending for a removed character. When a member removes a character, its
 * pending changes and those of its personas are {@link ChangeStatus#WITHDRAWN}, decided by the
 * member, with no reason. When an officer rejects a new character, that change is
 * {@link ChangeStatus#REJECTED} with the officer's reason; the character is removed with its
 * personas, and their other pending changes (in practice the personas' own additions) are
 * {@link ChangeStatus#WITHDRAWN}, decided by the officer, with no reason, since the officer did
 * not judge them, they only lost their character. A withdrawn change cannot be decided.</li>
 * </ul>
 */
public class CharacterRegistration {

    /** Longest name the registry stores (R17). */
    public static final int MAX_NAME_LENGTH = 64;

    /** Longest rejection reason the registry stores (R11). */
    public static final int MAX_REASON_LENGTH = 500;

    static final String CONTACT_OFFICER =
            "%s is already registered by another member. If it is your character, contact an officer.";

    private static final Comparator<RegisteredCharacter> LIST_ORDER = Comparator
            .comparing(RegisteredCharacter::name)
            .thenComparing(RegisteredCharacter::type)
            .thenComparing(RegisteredCharacter::id);

    private final CharacterStore store;
    private final Clock clock;

    public CharacterRegistration(CharacterStore store, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Adds a main, alt or persona for the member (R3 to R7, R17). */
    public RegistryResult<RegisteredCharacter> add(AddCharacter command) {
        Objects.requireNonNull(command, "command");
        Optional<Member> member = store.findMember(command.serverId(), command.discordUserId());
        if (member.isEmpty()) {
            return RegistryResult.refused("You are not a member of this Discord server's guild yet.");
        }
        Optional<String> invalid = checkValues(command.name(), command.eqClass(), command.race(), command.type());
        if (invalid.isPresent()) {
            return RegistryResult.refused(invalid.get());
        }
        CharacterName name = CharacterName.of(command.name());
        boolean approval = store.isApprovalRequired(command.serverId());
        return command.type() == CharacterType.PERSONA
                ? addPersona(member.get(), name, command.eqClass(), command.race(), approval)
                : addMainOrAlt(member.get(), name, command.eqClass(), command.race(), command.type(), approval);
    }

    /** Replaces the name, class, race and type of one of the member's characters (R3 to R7, R17). */
    public RegistryResult<RegisteredCharacter> edit(EditCharacter command) {
        Objects.requireNonNull(command, "command");
        Optional<RegisteredCharacter> found =
                findOwnCharacter(command.serverId(), command.discordUserId(), command.characterId());
        if (found.isEmpty()) {
            return notYourCharacter();
        }
        Optional<String> invalid = checkValues(command.name(), command.eqClass(), command.race(), command.type());
        if (invalid.isPresent()) {
            return RegistryResult.refused(invalid.get());
        }
        RegisteredCharacter character = found.get();
        CharacterName name = CharacterName.of(command.name());
        EqClass wantedClass = command.eqClass();
        CharacterType wantedType = command.type();
        boolean classChange = wantedClass != character.eqClass();
        boolean typeChange = wantedType != character.type();
        if (character.isPending() && (classChange || typeChange)) {
            return waitingForApproval(character);
        }
        if (character.isPending()) {
            return applyEdit(character, name, wantedClass, wantedClass, command.race(), wantedType);
        }
        return store.isApprovalRequired(character.serverId())
                ? editWithApproval(character, name, wantedClass, command.race(), wantedType)
                : editWithoutApproval(character, name, wantedClass, command.race(), wantedType);
    }

    /**
     * Marks one of the member's characters as removed, with its personas. Removed characters
     * are kept, so past awards still show them (R16).
     */
    public RegistryResult<RegisteredCharacter> remove(long serverId, long discordUserId, long characterId) {
        Optional<RegisteredCharacter> found = findOwnCharacter(serverId, discordUserId, characterId);
        if (found.isEmpty()) {
            return notYourCharacter();
        }
        RegisteredCharacter character = found.get();
        return RegistryResult.success(removeWithPersonas(character, clock.instant(), character.memberId()));
    }

    /** Makes one of the member's mains or alts their main, and the old main an alt (R4). */
    public RegistryResult<RegisteredCharacter> makeMain(long serverId, long discordUserId, long characterId) {
        Optional<RegisteredCharacter> found = findOwnCharacter(serverId, discordUserId, characterId);
        if (found.isEmpty()) {
            return notYourCharacter();
        }
        RegisteredCharacter character = found.get();
        if (character.isPersona()) {
            return RegistryResult.refused("A persona cannot be your main. Make " + character.name()
                    + " your main instead.");
        }
        if (character.type() == CharacterType.MAIN) {
            return RegistryResult.success(character);
        }
        if (character.isPending()) {
            return waitingForApproval(character);
        }
        // A change between main and alt that is still pending, perhaps from before approval was
        // turned off, is decided first, so approving it later cannot undo this request.
        Optional<CharacterChange> pendingType = pendingOfKind(character, ChangeKind.CHANGE_TYPE);
        if (pendingType.isPresent()) {
            return pendingType.get().proposedType() == CharacterType.MAIN
                    ? RegistryResult.success(character)
                    : alreadyPending(character, "a change to " + typeLabel(pendingType.get().proposedType()));
        }
        if (store.isApprovalRequired(serverId)) {
            store.saveChange(CharacterChange.requested(character, ChangeKind.CHANGE_TYPE, CharacterType.MAIN, null,
                    character.memberId(), clock.instant()));
            return RegistryResult.success(character);
        }
        demoteMain(character.memberId(), character);
        return RegistryResult.success(store.save(character.withType(CharacterType.MAIN)));
    }

    /** The member's characters that are not removed, including personas, in list order (R16). */
    public List<RegisteredCharacter> list(long serverId, long discordUserId) {
        return store.findMember(serverId, discordUserId)
                .map(member -> store.findActiveOfMember(member.id()).stream()
                        .sorted(LIST_ORDER)
                        .toList())
                .orElse(List.of());
    }

    /**
     * An officer approves a pending change, which then applies (R10, R11). The officer role is
     * checked by the caller; here the officer must be a member of the change's server (R1).
     */
    public RegistryResult<ChangeDetails> approve(long serverId, long officerDiscordUserId, long changeId) {
        return decide(serverId, officerDiscordUserId, changeId, (officer, change, character) -> {
            Optional<String> refusal = apply(change, character);
            if (refusal.isPresent()) {
                return refusal;
            }
            store.saveChange(change.decided(ChangeStatus.APPROVED, officer.id(), null, clock.instant()));
            return Optional.empty();
        });
    }

    /**
     * An officer rejects a pending change, with an optional reason the member sees (R11).
     * Nothing about the character changes, except that a rejected new character is removed, so
     * it never becomes active and its name is free again (AC15).
     */
    public RegistryResult<ChangeDetails> reject(long serverId, long officerDiscordUserId, long changeId,
            String reason) {
        String why = reason == null || reason.isBlank() ? null : reason.strip();
        if (why != null && why.length() > MAX_REASON_LENGTH) {
            return RegistryResult.refused("A reason may be at most " + MAX_REASON_LENGTH + " characters long.");
        }
        return decide(serverId, officerDiscordUserId, changeId, (officer, change, character) -> {
            Instant now = clock.instant();
            store.saveChange(change.decided(ChangeStatus.REJECTED, officer.id(), why, now));
            if (change.kind() == ChangeKind.ADD) {
                removeWithPersonas(character, now, officer.id());
            }
            return Optional.empty();
        });
    }

    /**
     * The pending changes of all members in the server, oldest first (R10, R11). Withdrawn,
     * approved and rejected changes are not listed.
     */
    public List<ChangeDetails> pending(long serverId) {
        return store.findChangesInServer(serverId, ChangeStatus.PENDING);
    }

    /** The changes the member asked for, pending, decided and withdrawn, oldest first (R10, R11). */
    public List<ChangeDetails> changes(long serverId, long discordUserId) {
        return store.findMember(serverId, discordUserId)
                .map(member -> store.findChangesRequestedBy(member.id()))
                .orElse(List.of());
    }

    // ---------------------------------------------------------------- add

    private RegistryResult<RegisteredCharacter> addMainOrAlt(Member member, CharacterName name, EqClass eqClass,
            EqRace race, CharacterType type, boolean approval) {
        Optional<String> taken = checkNameFree(member, name, null);
        if (taken.isPresent()) {
            return RegistryResult.refused(taken.get());
        }
        if (!approval) {
            if (type == CharacterType.MAIN) {
                demoteMain(member.id(), null);
            }
            return RegistryResult.success(store.save(RegisteredCharacter.newMainOrAlt(member, name.value(), eqClass,
                    race, type, CharacterState.ACTIVE)));
        }
        // R10: the old main stays main until the new one is approved.
        RegisteredCharacter added = store.save(RegisteredCharacter.newMainOrAlt(member, name.value(), eqClass, race,
                type, CharacterState.PENDING));
        store.saveChange(CharacterChange.requested(added, ChangeKind.ADD, type, eqClass, member.id(),
                clock.instant()));
        return RegistryResult.success(added);
    }

    private RegistryResult<RegisteredCharacter> addPersona(Member member, CharacterName name, EqClass eqClass,
            EqRace race, boolean approval) {
        Optional<RegisteredCharacter> owner = findOwnMainOrAlt(member, name);
        if (owner.isEmpty()) {
            return noMainOrAltNamed(name);
        }
        Optional<String> clash = checkPersonaClass(owner.get(), eqClass, null);
        if (clash.isPresent()) {
            return RegistryResult.refused(clash.get());
        }
        // A persona of a character that waits for approval waits too, so it is decided after it.
        // With approval off, nothing new goes to the officers, so it is refused until then.
        if (!approval && owner.get().isPending()) {
            return RegistryResult.refused(owner.get().name() + " is waiting for an officer's approval. You can "
                    + "add a persona to it once an officer has decided.");
        }
        if (!approval) {
            return RegistryResult.success(store.save(RegisteredCharacter.newPersona(owner.get(), eqClass, race,
                    CharacterState.ACTIVE)));
        }
        RegisteredCharacter added = store.save(RegisteredCharacter.newPersona(owner.get(), eqClass, race,
                CharacterState.PENDING));
        store.saveChange(CharacterChange.requested(added, ChangeKind.ADD, null, eqClass, member.id(),
                clock.instant()));
        return RegistryResult.success(added);
    }

    // ---------------------------------------------------------------- edit

    /**
     * R9, R10: an edit of an active character while approval is required. The name, race and
     * persona changes apply at once; a class change and a change between main and alt are saved
     * as pending changes, and the character keeps its class and type until they are approved.
     */
    private RegistryResult<RegisteredCharacter> editWithApproval(RegisteredCharacter character, CharacterName name,
            EqClass wantedClass, EqRace race, CharacterType wantedType) {
        boolean classChange = wantedClass != character.eqClass();
        boolean typeChange = wantedType != character.type();
        boolean mainAltChange = typeChange && !character.isPersona() && wantedType != CharacterType.PERSONA;
        boolean personaChange = typeChange && !mainAltChange;
        if (personaChange && character.type() == CharacterType.MAIN) {
            return RegistryResult.refused(character.name() + " is your main. To make it a persona, make it an alt "
                    + "first. With approval required, an officer approves that.");
        }
        if (personaChange && wantedType == CharacterType.MAIN) {
            return RegistryResult.refused("A persona cannot become your main in one step. Make it an alt first, "
                    + "then your main. With approval required, an officer approves that.");
        }
        if (personaChange && classChange) {
            return RegistryResult.refused("With approval required, a class change waits for an officer, so "
                    + character.name() + " cannot " + (character.isPersona() ? "stop being" : "become")
                    + " a persona and change class at once. Keep the class " + label(character.eqClass())
                    + " for now, and change it afterwards.");
        }
        if (classChange && !RaceClassRules.isValid(race, character.eqClass())) {
            return raceDoesNotFitHeldClass(character, race);
        }
        Optional<CharacterChange> pendingClass = pendingOfKind(character, ChangeKind.CHANGE_CLASS);
        boolean requestClass = classChange
                && !pendingClass.map(c -> c.proposedClass() == wantedClass).orElse(false);
        if (requestClass && pendingClass.isPresent()) {
            return alreadyPending(character, "a change to " + label(pendingClass.get().proposedClass()));
        }
        Optional<CharacterChange> pendingType = pendingOfKind(character, ChangeKind.CHANGE_TYPE);
        boolean requestType = mainAltChange
                && !pendingType.map(c -> c.proposedType() == wantedType).orElse(false);
        if (requestType && pendingType.isPresent()) {
            return alreadyPending(character, "a change to " + typeLabel(pendingType.get().proposedType()));
        }
        CharacterType appliedType = mainAltChange ? character.type() : wantedType;
        RegistryResult<RegisteredCharacter> result =
                applyEdit(character, name, wantedClass, character.eqClass(), race, appliedType);
        if (result instanceof RegistryResult.Success<RegisteredCharacter>) {
            Instant now = clock.instant();
            long requestedBy = character.memberId();
            if (requestClass) {
                store.saveChange(CharacterChange.requested(character, ChangeKind.CHANGE_CLASS, null, wantedClass,
                        requestedBy, now));
            }
            if (requestType) {
                store.saveChange(CharacterChange.requested(character, ChangeKind.CHANGE_TYPE, wantedType, null,
                        requestedBy, now));
            }
        }
        return result;
    }

    /**
     * An edit of an active character while approval is not required: it applies at once (AC12).
     * A class change or a change between main and alt that is still pending, from before approval
     * was turned off, is decided first, as with approval required, so approving it later cannot
     * undo the edit: a different request of that kind is refused, and the same request leaves
     * the value as it is until the pending change is decided.
     */
    private RegistryResult<RegisteredCharacter> editWithoutApproval(RegisteredCharacter character, CharacterName name,
            EqClass wantedClass, EqRace race, CharacterType wantedType) {
        boolean classChange = wantedClass != character.eqClass();
        boolean mainAltChange = wantedType != character.type() && !character.isPersona()
                && wantedType != CharacterType.PERSONA;
        Optional<CharacterChange> pendingClass = classChange
                ? pendingOfKind(character, ChangeKind.CHANGE_CLASS)
                : Optional.empty();
        if (pendingClass.isPresent() && pendingClass.get().proposedClass() != wantedClass) {
            return alreadyPending(character, "a change to " + label(pendingClass.get().proposedClass()));
        }
        Optional<CharacterChange> pendingType = mainAltChange
                ? pendingOfKind(character, ChangeKind.CHANGE_TYPE)
                : Optional.empty();
        if (pendingType.isPresent() && pendingType.get().proposedType() != wantedType) {
            return alreadyPending(character, "a change to " + typeLabel(pendingType.get().proposedType()));
        }
        EqClass appliedClass = pendingClass.isPresent() ? character.eqClass() : wantedClass;
        CharacterType appliedType = pendingType.isPresent() ? character.type() : wantedType;
        if (appliedClass != wantedClass && !RaceClassRules.isValid(race, appliedClass)) {
            return raceDoesNotFitHeldClass(character, race);
        }
        return applyEdit(character, name, wantedClass, appliedClass, race, appliedType);
    }

    /**
     * Saves an edit. {@code wantedClass} is the class the member asked for and is checked
     * against the rules (R5); {@code appliedClass} is the class saved now, which differs while a
     * class change waits for approval (R10).
     */
    private RegistryResult<RegisteredCharacter> applyEdit(RegisteredCharacter character, CharacterName name,
            EqClass wantedClass, EqClass appliedClass, EqRace race, CharacterType type) {
        return type == CharacterType.PERSONA
                ? editIntoPersona(character, name, wantedClass, appliedClass, race)
                : editIntoMainOrAlt(character, name, wantedClass, appliedClass, race, type);
    }

    private RegistryResult<RegisteredCharacter> editIntoMainOrAlt(RegisteredCharacter character, CharacterName name,
            EqClass eqClass, EqClass appliedClass, EqRace race, CharacterType type) {
        Member member = new Member(character.memberId(), character.serverId());
        Optional<String> taken = checkNameFree(member, name, character);
        if (taken.isPresent()) {
            return RegistryResult.refused(taken.get());
        }
        List<RegisteredCharacter> personas = character.isPersona()
                ? List.of()
                : store.findActivePersonasOf(character.id());
        for (RegisteredCharacter persona : personas) {
            if (persona.eqClass() == eqClass) {
                return RegistryResult.refused(character.name() + " has " + withArticle(label(eqClass))
                        + " persona. A persona needs a different class from its character.");
            }
        }
        if (type == CharacterType.MAIN && character.type() != CharacterType.MAIN) {
            demoteMain(member.id(), character);
        }
        // The personas share the character's name (R5), so a rename renames them too.
        for (RegisteredCharacter persona : personas) {
            if (!persona.name().equals(name.value())) {
                store.save(persona.withName(name.value()));
            }
        }
        return RegistryResult.success(store.save(character.edited(name.value(), appliedClass, race, type, null)));
    }

    private RegistryResult<RegisteredCharacter> editIntoPersona(RegisteredCharacter character, CharacterName name,
            EqClass eqClass, EqClass appliedClass, EqRace race) {
        if (!character.isPersona() && !store.findActivePersonasOf(character.id()).isEmpty()) {
            return RegistryResult.refused(character.name()
                    + " has personas, so it cannot become a persona. Remove its personas first.");
        }
        Optional<RegisteredCharacter> owner = findOwnMainOrAlt(
                new Member(character.memberId(), character.serverId()), name);
        if (owner.isEmpty()) {
            return noMainOrAltNamed(name);
        }
        if (owner.get().sameAs(character)) {
            return RegistryResult.refused("A character cannot be a persona of itself. Give "
                    + character.name() + " the name of another of your mains or alts.");
        }
        Optional<String> clash = checkPersonaClass(owner.get(), eqClass, character);
        if (clash.isEmpty() && appliedClass != eqClass) {
            clash = checkPersonaClass(owner.get(), appliedClass, character);
        }
        if (clash.isPresent()) {
            return RegistryResult.refused(clash.get());
        }
        return RegistryResult.success(store.save(character.edited(owner.get().name(), appliedClass, race,
                CharacterType.PERSONA, owner.get().id())));
    }

    // ---------------------------------------------------------------- remove

    /**
     * Marks the character removed with its personas, since a persona needs its main or alt (R5,
     * R16). Their changes that are still pending are withdrawn by {@code decidedBy}, the member
     * who removed it or the officer who rejected it.
     */
    private RegisteredCharacter removeWithPersonas(RegisteredCharacter character, Instant now, long decidedBy) {
        for (RegisteredCharacter persona : store.findActivePersonasOf(character.id())) {
            withdrawPendingChanges(persona, now, decidedBy);
            store.save(persona.removed(now));
        }
        withdrawPendingChanges(character, now, decidedBy);
        return store.save(character.removed(now));
    }

    private void withdrawPendingChanges(RegisteredCharacter character, Instant now, long decidedBy) {
        for (CharacterChange change : store.findPendingChangesOf(character.id())) {
            store.saveChange(change.decided(ChangeStatus.WITHDRAWN, decidedBy, null, now));
        }
    }

    // ---------------------------------------------------------------- approval

    /** What an officer's decision does once the change and its character are loaded and checked. */
    @FunctionalInterface
    private interface Decision {
        /** Saves the decision, or returns why it cannot be made. */
        Optional<String> make(Member officer, CharacterChange change, RegisteredCharacter character);
    }

    /**
     * Loads and checks a change for a decision (R1, R10): the officer is a member of the server,
     * the change belongs to it, and it is still pending. The character is loaded for change before
     * the change itself, in the same order as edits, so the two cannot deadlock.
     */
    private RegistryResult<ChangeDetails> decide(long serverId, long officerDiscordUserId, long changeId,
            Decision decision) {
        Optional<Member> officer = store.findMember(serverId, officerDiscordUserId);
        if (officer.isEmpty()) {
            return RegistryResult.refused("You are not a member of this Discord server's guild.");
        }
        Optional<RegisteredCharacter> character = store.findChangeDetails(changeId)
                .flatMap(details -> store.findForChange(details.change().characterId()))
                .filter(c -> c.serverId() == serverId);
        Optional<CharacterChange> change = character.flatMap(c -> store.findChangeForChange(changeId));
        if (change.isEmpty()) {
            return RegistryResult.refused("There is no such change in this Discord server.");
        }
        if (!change.get().isPending()) {
            return RegistryResult.refused("This change has already been "
                    + change.get().status().name().toLowerCase(Locale.ROOT) + ".");
        }
        Optional<String> refusal = decision.make(officer.get(), change.get(), character.get());
        if (refusal.isPresent()) {
            return RegistryResult.refused(refusal.get());
        }
        return RegistryResult.success(store.findChangeDetails(changeId).orElseThrow());
    }

    /**
     * Applies an approved change to its character (R10), checking the rules again, since the
     * character may have changed while the change waited (R4 to R6).
     */
    private Optional<String> apply(CharacterChange change, RegisteredCharacter character) {
        if (character.isRemoved()) {
            return Optional.of(character.name() + " has been removed, so the change cannot be approved.");
        }
        return switch (change.kind()) {
            case ADD -> approveAdd(character);
            case CHANGE_CLASS -> approveClass(character, change.proposedClass());
            case CHANGE_TYPE -> approveType(character, change.proposedType());
        };
    }

    private Optional<String> approveAdd(RegisteredCharacter character) {
        if (character.isPersona()) {
            Optional<RegisteredCharacter> owner = store.findForChange(character.personaOfId());
            if (owner.isPresent() && owner.get().isPending()) {
                return Optional.of("Approve " + owner.get().name() + " itself before its persona.");
            }
        }
        if (character.type() == CharacterType.MAIN) {
            demoteMain(character.memberId(), character);
        }
        store.save(character.withState(CharacterState.ACTIVE));
        return Optional.empty();
    }

    private Optional<String> approveClass(RegisteredCharacter character, EqClass eqClass) {
        if (!RaceClassRules.isValid(character.race(), eqClass)) {
            return Optional.of(capitalise(withArticle(label(character.race()))) + " cannot be "
                    + withArticle(label(eqClass)) + " in EverQuest, and " + character.name() + " is "
                    + withArticle(label(character.race())) + " now. Reject the change instead.");
        }
        if (character.isPersona()) {
            Optional<RegisteredCharacter> owner = store.findForChange(character.personaOfId());
            Optional<String> clash = owner.flatMap(o -> checkPersonaClass(o, eqClass, character));
            if (clash.isPresent()) {
                return Optional.of(clash.get() + " Reject the change instead.");
            }
        } else {
            for (RegisteredCharacter persona : store.findActivePersonasOf(character.id())) {
                if (persona.eqClass() == eqClass) {
                    return Optional.of(character.name() + " has " + withArticle(label(eqClass))
                            + " persona now. A persona needs a different class from its character. "
                            + "Reject the change instead.");
                }
            }
        }
        store.save(character.withClass(eqClass));
        return Optional.empty();
    }

    private Optional<String> approveType(RegisteredCharacter character, CharacterType type) {
        if (character.isPersona()) {
            return Optional.of(character.name() + " is a persona now, so it cannot become "
                    + withArticle(typeLabel(type)) + ". Reject the change instead.");
        }
        if (character.type() == type) {
            return Optional.empty();
        }
        if (type == CharacterType.MAIN) {
            demoteMain(character.memberId(), character);
        }
        store.save(character.withType(type));
        return Optional.empty();
    }

    private Optional<CharacterChange> pendingOfKind(RegisteredCharacter character, ChangeKind kind) {
        return store.findPendingChangesOf(character.id()).stream()
                .filter(change -> change.kind() == kind)
                .findFirst();
    }

    // ---------------------------------------------------------------- rules

    /** R3, R6, R17: every value is given, the name is valid and the race can be the class. */
    static Optional<String> checkValues(String name, EqClass eqClass, EqRace race, CharacterType type) {
        if (name == null || name.isBlank()) {
            return Optional.of("Enter the character's name.");
        }
        CharacterName normalised;
        try {
            normalised = CharacterName.of(name);
        } catch (IllegalArgumentException e) {
            return Optional.of("A character name may contain letters only.");
        }
        // Both the name and its lower-case key are stored, so both must fit.
        if (normalised.value().length() > MAX_NAME_LENGTH
                || RegisteredCharacter.key(normalised.value()).length() > MAX_NAME_LENGTH) {
            return Optional.of("A character name may be at most " + MAX_NAME_LENGTH + " letters long.");
        }
        if (eqClass == null) {
            return Optional.of("Choose the character's class.");
        }
        if (race == null) {
            return Optional.of("Choose the character's race.");
        }
        if (type == null) {
            return Optional.of("Choose whether the character is a main, an alt or a persona.");
        }
        if (!RaceClassRules.isValid(race, eqClass)) {
            return Optional.of(capitalise(withArticle(label(race))) + " cannot be " + withArticle(label(eqClass))
                    + " in EverQuest.");
        }
        return Optional.empty();
    }

    /**
     * R7: no other main or alt in the server has the name. {@code self} is the character being
     * edited, which may keep its own name.
     */
    private Optional<String> checkNameFree(Member member, CharacterName name, RegisteredCharacter self) {
        for (RegisteredCharacter other : store.findActiveByName(member.serverId(), key(name))) {
            if (other.isPersona() || other.sameAs(self)) {
                continue;
            }
            if (other.memberId() != member.id()) {
                return Optional.of(CONTACT_OFFICER.formatted(name.value()));
            }
            return Optional.of("You already have a character named " + name.value()
                    + ". To play it as another class, add a persona.");
        }
        return Optional.empty();
    }

    /**
     * R5: a persona's class differs from its character's and from the character's other
     * personas. {@code self} is the persona being edited, if any.
     */
    private Optional<String> checkPersonaClass(RegisteredCharacter owner, EqClass eqClass, RegisteredCharacter self) {
        if (owner.eqClass() == eqClass) {
            return Optional.of(owner.name() + " is already " + withArticle(label(eqClass))
                    + ". A persona needs a different class.");
        }
        for (RegisteredCharacter persona : store.findActivePersonasOf(owner.id())) {
            if (persona.sameAs(self)) {
                continue;
            }
            if (persona.eqClass() == eqClass) {
                return Optional.of(owner.name() + " already has " + withArticle(label(eqClass)) + " persona.");
            }
        }
        return Optional.empty();
    }

    /**
     * R4: turns the member's main, if any and other than {@code keep}, into an alt. The
     * demotion is saved before the new main, so there is never more than one. A main that is
     * still waiting for approval is not the member's main yet, so it keeps its type (R10).
     */
    private void demoteMain(long memberId, RegisteredCharacter keep) {
        for (RegisteredCharacter main : store.findActiveOfMember(memberId)) {
            if (main.type() == CharacterType.MAIN && !main.isPending() && !main.sameAs(keep)) {
                store.save(main.withType(CharacterType.ALT));
            }
        }
    }

    // ---------------------------------------------------------------- lookups

    /**
     * A character that is not removed, in the server, and owned by the member. It is loaded for
     * change, so no persona is added to it while it is changed or removed (R5).
     */
    private Optional<RegisteredCharacter> findOwnCharacter(long serverId, long discordUserId, long characterId) {
        return store.findMember(serverId, discordUserId).flatMap(member -> store.findForChange(characterId)
                .filter(c -> !c.isRemoved())
                .filter(c -> c.serverId() == serverId)
                .filter(c -> c.memberId() == member.id()));
    }

    /**
     * R5: the member's own main or alt with this name, which a persona belongs to. It is loaded
     * for change, so it cannot be renamed or removed while the persona is saved.
     */
    private Optional<RegisteredCharacter> findOwnMainOrAlt(Member member, CharacterName name) {
        return store.findActiveByNameForChange(member.serverId(), key(name)).stream()
                .filter(c -> !c.isPersona())
                .filter(c -> c.memberId() == member.id())
                .findFirst();
    }

    // ---------------------------------------------------------------- wording

    private static RegistryResult<RegisteredCharacter> notYourCharacter() {
        return RegistryResult.refused("That character is not one of your characters.");
    }

    private static RegistryResult<RegisteredCharacter> waitingForApproval(RegisteredCharacter character) {
        return RegistryResult.refused(character.name() + " is waiting for an officer's approval. You can change "
                + "its class, or whether it is a main, an alt or a persona, once an officer has decided.");
    }

    private static RegistryResult<RegisteredCharacter> alreadyPending(RegisteredCharacter character,
            String what) {
        return RegistryResult.refused(character.name() + " already has " + what
                + " waiting for an officer's approval. Ask for another change once an officer has decided.");
    }

    private static RegistryResult<RegisteredCharacter> raceDoesNotFitHeldClass(RegisteredCharacter character,
            EqRace race) {
        return RegistryResult.refused(character.name() + " stays " + withArticle(label(character.eqClass()))
                + " until an officer approves the class change, and " + withArticle(label(race))
                + " cannot be " + withArticle(label(character.eqClass()))
                + " in EverQuest. Change the class first and the race once it is approved.");
    }

    private static String typeLabel(CharacterType type) {
        return type.name().toLowerCase(Locale.ROOT);
    }

    private static RegistryResult<RegisteredCharacter> noMainOrAltNamed(CharacterName name) {
        return RegistryResult.refused("You have no main or alt named " + name.value()
                + ". A persona needs one of your own characters' names. Add " + name.value() + " first.");
    }

    private static String key(CharacterName name) {
        return RegisteredCharacter.key(name.value());
    }

    private static String label(Enum<?> value) {
        String words = value.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        StringBuilder label = new StringBuilder(words.length());
        boolean upper = true;
        for (char c : words.toCharArray()) {
            label.append(upper ? Character.toUpperCase(c) : c);
            upper = c == ' ';
        }
        return label.toString();
    }

    private static String withArticle(String label) {
        return ("AEIOU".indexOf(label.charAt(0)) >= 0 ? "an " : "a ") + label;
    }

    private static String capitalise(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
