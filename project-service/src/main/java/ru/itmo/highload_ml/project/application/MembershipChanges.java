package ru.itmo.highload_ml.project.application;

import java.util.UUID;
import ru.itmo.highload_ml.project.model.ProjectRole;

public record MembershipChanges<M extends MembershipChanges.Member>(Store<M> store) {
    public interface Member {
        ProjectRole getRole();
        void setRole(ProjectRole role);
    }

    public interface Store<M extends Member> {
        M lockMember(UUID projectId, UUID userId);
        long ownerCount(UUID projectId);
        void remove(M member);
    }

    public M changeRole(UUID projectId, UUID userId, ProjectRole next) {
        M member = store.lockMember(projectId, userId);
        if (next != ProjectRole.OWNER) requireRemovable(projectId, member);
        member.setRole(next);
        return member;
    }

    public void remove(UUID projectId, UUID userId) {
        M member = store.lockMember(projectId, userId);
        requireRemovable(projectId, member);
        store.remove(member);
    }

    private void requireRemovable(UUID projectId, Member member) {
        member.getRole().requireRemovable(projectId, () -> store.ownerCount(projectId));
    }
}
