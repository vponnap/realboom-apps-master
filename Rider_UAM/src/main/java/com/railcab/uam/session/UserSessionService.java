package com.railcab.uam.session;

import com.railcab.uam.common.UamException;
import com.railcab.uam.enums.UamEnums.LogoutReason;
import com.railcab.uam.session.repository.UserSessionRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class UserSessionService implements UserSessionServiceUseCase {
    private final UserSessionRepository sessionRepository;

    public UserSessionService(UserSessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    public ListByUserOutput listByUser(ListByUserInput input) {
        return new ListByUserOutput(sessionRepository.findByUserIdAndActiveTrue(input.userId()));
    }

    public GetOutput get(GetInput input) {
        UserSession session = sessionRepository.findBySessionId(input.sessionId())
                .orElseThrow(() -> UamException.notFound("Session not found"));
        return new GetOutput(session);
    }

    public RevokeOutput revoke(RevokeInput input) {
        UserSession session = get(new GetInput(input.sessionId())).session();
        deactivate(session, LogoutReason.ADMIN_LOGOUT);
        sessionRepository.save(session);
        return new RevokeOutput();
    }

    public RevokeAllForUserOutput revokeAllForUser(RevokeAllForUserInput input) {
        List<UserSession> sessions = listByUser(new ListByUserInput(input.userId())).sessions();
        sessions.forEach(session -> deactivate(session, LogoutReason.ADMIN_LOGOUT));
        sessionRepository.saveAll(sessions);
        return new RevokeAllForUserOutput();
    }

    private void deactivate(UserSession session, LogoutReason reason) {
        LocalDateTime now = LocalDateTime.now();
        session.setActive(false);
        session.setRevoked(true);
        session.setForcedLogout(true);
        session.setLogoutAt(now);
        session.setLogoutReason(reason);
        session.setUpdatedAt(now);
    }
}
